package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.party.InviteSyncOutcome;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.NetClientHandler;

/** Connection-local inbox and command results, confined to the client thread. */
public final class InviteSyncClientWiring {
    private static final InviteSyncClientWiring PRODUCTION = new InviteSyncClientWiring(Network::sendToServer);
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();

    private final Consumer<Packet> sender;
    private Object owner;
    private long lastOperation;
    private long lastDelivery;
    private Map<Integer, Long> inbox = Map.of();
    private Reply result;
    private Status notice;

    InviteSyncClientWiring(Consumer<Packet> sender) {
        this.sender = sender;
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
                && (result == null || reply.id() > result.id())) result = reply;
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
        sender.accept(InviteSyncTransportPackets.request(Request.ack(lastDelivery)));
    }

    Map<Integer, Long> inbox() {
        return inbox;
    }

    Optional<Reply> result() {
        return Optional.ofNullable(result);
    }
}
