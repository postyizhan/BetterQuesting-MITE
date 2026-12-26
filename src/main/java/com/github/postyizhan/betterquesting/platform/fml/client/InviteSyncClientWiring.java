package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.party.InviteSyncOutcome;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.NetClientHandler;

/** Connection-local inbox and command results, confined to the client thread. */
public final class InviteSyncClientWiring {
    static final long NOTICE_DURATION_NANOS = 10_000_000_000L;
    private static final String STATUS_KEY = "betterquesting.gui.party.invite.";
    private static final InviteSyncClientWiring PRODUCTION = new InviteSyncClientWiring(
        Network::sendToServer, System::nanoTime, PartySyncClientWiring::refreshAfterInvite);
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();

    private final Consumer<Packet> sender;
    private final LongSupplier nanoClock;
    private final Consumer<Object> refreshParty;
    private final Set<Invitation> seen = new HashSet<>();
    private final Queue<Invitation> queued = new ArrayDeque<>();
    private Object owner;
    private long lastOperation;
    private long lastDelivery;
    private Map<Integer, Long> inbox = Map.of();
    private Reply result;
    private Status notice;
    private Invitation visible;
    private long visibleSince;
    private PendingAnswer pendingAnswer;
    private String answerStatus;

    record Invitation(int partyId, long expiryMillis) {}

    private record PendingAnswer(long id, long sentAt) {}

    InviteSyncClientWiring(Consumer<Packet> sender) {
        this(sender, System::nanoTime, connection -> {});
    }

    InviteSyncClientWiring(Consumer<Packet> sender, LongSupplier nanoClock, Consumer<Object> refreshParty) {
        this.sender = sender;
        this.nanoClock = nanoClock;
        this.refreshParty = refreshParty;
    }

    static void registerReader() {
        InviteSyncTransportPackets.registerClient((player, reply) -> {
            if (player instanceof EntityClientPlayerMP client && client.getEntityName() != null) {
                var identity = IDENTITIES.resolveUsername(client.getEntityName()).identity().orElse(null);
                if (identity != null) PRODUCTION.receive(client.sendQueue, identity.id(), reply);
            }
        });
    }

    public static void onLogin(NetClientHandler handler) {
        PRODUCTION.login(handler);
    }

    public static void onTerminal(NetClientHandler handler) {
        PRODUCTION.close(handler);
    }

    public static boolean invite(int partyId, String username) {
        return PRODUCTION.send(id -> Request.post(id, partyId, username, InviteSyncTransportPackets.MAX_DURATION_MILLIS));
    }

    public static boolean accept(int partyId) {
        return PRODUCTION.send(id -> Request.accept(id, partyId));
    }

    public static boolean decline(int partyId) {
        return PRODUCTION.send(id -> Request.decline(id, partyId));
    }

    /** Pending party IDs and their deadlines according to the server. */
    public static Map<Integer, Long> view() {
        return PRODUCTION.inbox();
    }

    public static Optional<Reply> lastResult() {
        return PRODUCTION.result();
    }

    public static Optional<Status> lastNotice() {
        return Optional.ofNullable(PRODUCTION.notice);
    }

    private static Consumer<Invitation> inviteNotifier = invitation -> {};

    static void setInviteNotifier(Consumer<Invitation> notifier) {
        inviteNotifier = notifier == null ? invitation -> {} : notifier;
    }

    static void revokeLocal(Object connection, int partyId) {
        PRODUCTION.revokePartyLocal(connection, partyId);
    }

    void revokePartyLocal(Object connection, int partyId) {
        if (owner == null || connection != owner || partyId < 0) return;
        if (!inbox.containsKey(partyId)) return;
        Map<Integer, Long> next = new HashMap<>(inbox);
        next.remove(partyId);
        inbox = Map.copyOf(next);
        queued.removeIf(invitation -> invitation.partyId() == partyId);
        if (visible != null && visible.partyId() == partyId) {
            visible = null;
        }
        ClientGuiRefresh.refreshIfNeeded();
    }

    static InviteSyncClientWiring current(Object connection) {
        return connection != null && connection == PRODUCTION.owner ? PRODUCTION : null;
    }

    void login(Object connection) {
        if (connection == owner) return;
        close(owner);
        owner = connection;
    }

    void close(Object connection) {
        if (connection != owner) return;
        owner = null;
        inbox = Map.of();
        result = null;
        notice = null;
        lastDelivery = 0;
        lastOperation = 0;
        seen.clear();
        queued.clear();
        visible = null;
        pendingAnswer = null;
        answerStatus = null;
    }

    Invitation notification() {
        long now = nanoClock.getAsLong();
        if (pendingAnswer != null && now - pendingAnswer.sentAt() >= NOTICE_DURATION_NANOS) {
            pendingAnswer = null;
            answerStatus = STATUS_KEY + "timeout";
        }
        if (visible != null && (!hasInvitation(visible) || now - visibleSince >= NOTICE_DURATION_NANOS)) {
            visible = null;
        }
        if (visible == null && pendingAnswer == null) {
            visible = queued.poll();
            visibleSince = now;
        }
        return visible;
    }

    String answerStatus() {
        return pendingAnswer == null ? answerStatus : STATUS_KEY + "waiting";
    }

    void dismiss(Invitation invitation) {
        if (invitation != null && invitation.equals(notification())) {
            visible = null;
            notification();
        }
    }

    boolean answer(Invitation invitation, boolean accept) {
        if (owner == null || invitation == null || !invitation.equals(notification())) return false;
        pendingAnswer = new PendingAnswer(lastOperation + 1, nanoClock.getAsLong());
        visible = null;
        answerStatus = null;
        if (send(id -> accept ? Request.accept(id, invitation.partyId()) : Request.decline(id, invitation.partyId()))) {
            return true;
        }
        pendingAnswer = null;
        answerStatus = STATUS_KEY + "unavailable";
        notification();
        return false;
    }

    private boolean hasInvitation(Invitation invitation) {
        return Long.valueOf(invitation.expiryMillis()).equals(inbox.get(invitation.partyId()));
    }

    boolean send(LongFunction<Request> request) {
        if (owner == null) return false;
        long id = lastOperation + 1;
        try {
            Packet packet = InviteSyncTransportPackets.request(request.apply(id));
            lastOperation = id;
            sender.accept(packet);
            return true;
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not send an invite-sync request", failure);
            return false;
        }
    }

    void receive(Object connection, UUID viewer, Reply reply) {
        if (owner == null || connection != owner) return;
        if (reply.update() == null) {
            if (!reply.status().isAckResult() && reply.id() <= lastOperation
                && (result == null || reply.id() > result.id())) {
                result = reply;
                if (pendingAnswer != null && reply.id() == pendingAnswer.id()) {
                    pendingAnswer = null;
                    answerStatus = statusKey(reply.status());
                    notification();
                }
                if (reply.status() == Status.ACCEPTED) refreshParty.accept(connection);
                ClientGuiRefresh.refreshIfNeeded();
            }
            return;
        }
        if (reply.id() <= lastDelivery) return;

        Map<Integer, Long> next = new HashMap<>();
        switch (InviteSyncOutcome.plan(reply.update())) {
            case APPLY_INBOX -> {
                PartyInvitations incoming = new PartyInvitations(System::currentTimeMillis);
                incoming.readFromNBT(reply.update().inbox(), false);
                for (var invite : incoming.invitesFor(viewer)) next.put(invite.partyId(), invite.expiryMillis());
            }
            case REVOKE -> {
                next.putAll(inbox);
                for (int partyId : reply.update().revokedPartyIds()) next.remove(partyId);
            }
            case IGNORE -> { return; }
        }
        inbox = Map.copyOf(next);
        notice = reply.status();
        lastDelivery = reply.id();
        queued.removeIf(invitation -> !hasInvitation(invitation));
        if (notice == Status.INBOX) {
            next.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                Invitation invitation = new Invitation(entry.getKey(), entry.getValue());
                if (seen.add(invitation)) {
                    queued.add(invitation);
                    inviteNotifier.accept(invitation);
                }
            });
        }
        notification();
        ClientGuiRefresh.refreshIfNeeded();
        try {
            sender.accept(InviteSyncTransportPackets.request(Request.ack(lastDelivery)));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not acknowledge an invite-sync delivery", failure);
        }
    }

    Map<Integer, Long> inbox() {
        return inbox;
    }

    Optional<Reply> result() {
        return Optional.ofNullable(result);
    }

    private static String statusKey(Status status) {
        return STATUS_KEY + switch (status) {
            case ACCEPTED -> "accepted";
            case DECLINED -> "declined";
            case EXPIRED -> "expired";
            case NO_PARTY -> "no_party";
            case ALREADY_IN_PARTY -> "already_in_party";
            case DISABLED -> "disabled";
            case UNAVAILABLE -> "unavailable";
            case NO_INVITE -> "no_invite";
            case NOT_READY -> "not_ready";
            case OPERATION_REJECTED -> "operation_rejected";
            default -> "invalid";
        };
    }
}
