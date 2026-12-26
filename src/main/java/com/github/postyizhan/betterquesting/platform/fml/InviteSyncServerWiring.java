package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.party.InviteSyncMessage;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Command;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.questing.party.PartyAccess;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations.Membership;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/** Applies invitation commands and delivers inbox changes on the server tick thread. */
final class InviteSyncServerWiring {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final InviteSyncServerWiring PRODUCTION = new InviteSyncServerWiring(System::nanoTime);

    private final LongSupplier nanoClock;
    private final Map<Object, DeliveryState> deliveries = new IdentityHashMap<>();
    private RejectionThrottle rejections = newThrottle();
    private long nextDelivery;

    record Connection(Object handler, OperationDeduplicator.Session operations, Consumer<Packet> send) {
        UUID playerId() {
            return operations.playerIdentity().id();
        }
    }

    private static final class DeliveryState {
        final LinkedHashSet<Long> unacknowledged = new LinkedHashSet<>();
        final LinkedHashSet<Integer> expired = new LinkedHashSet<>();
    }

    InviteSyncServerWiring(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    static void registerReader() {
        InviteSyncTransportPackets.registerServer(PRODUCTION::receive, PRODUCTION::malformed);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server channel {}", InviteSyncTransportPackets.CHANNEL);
    }

    static void onPlayerLoggedOut(ServerPlayer player) {
        if (player != null) PRODUCTION.disconnect(player.playerNetServerHandler);
    }

    static void resetConnections() {
        PRODUCTION.deliveries.clear();
        PRODUCTION.rejections = newThrottle();
    }

    private static RejectionThrottle newThrottle() {
        return new RejectionThrottle(10_000_000_000L, 2, 20, 256);
    }

    static void sendOnLogin(ServerPlayer player) {
        if (!CommonBootstrap.partyManagerActiveForSync(player.mcServer)
            || !QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE)) return;
        Connection recipient = readyConnection(player);
        PartyInvitations book = PartyManager.INSTANCE.invitations();
        if (recipient != null && !book.activeInvitesFor(recipient.playerId()).isEmpty()) {
            PRODUCTION.pushInbox(recipient, book);
        }
    }

    static void onServerTick(MinecraftServer server) {
        if (server.getTickCounter() % 20 == 0 && CommonBootstrap.partyManagerActiveForSync(server)) {
            PRODUCTION.expire(PartyManager.INSTANCE.invitations(), id -> findOnline(server, id));
        }
    }

    private static Connection findOnline(MinecraftServer server, UUID id) {
        var configuration = server.getConfigurationManager();
        if (configuration == null) return null;
        for (Object entry : configuration.playerEntityList) {
            if (entry instanceof ServerPlayer player) {
                Connection connection = readyConnection(player);
                if (connection != null && connection.playerId().equals(id)) return connection;
            }
        }
        return null;
    }

    private static NetServerHandler liveHandler(ServerPlayer player) {
        if (player == null || player.mcServer == null) return null;
        NetServerHandler handler = player.playerNetServerHandler;
        return handler != null && handler.playerEntity == player && !handler.isConnectionClosed() ? handler : null;
    }

    private static Connection readyConnection(ServerPlayer player) {
        NetServerHandler handler = liveHandler(player);
        if (handler == null || LoginSyncServerWiring.currentConnectionToken(player.mcServer, handler).isEmpty()) {
            return null;
        }
        var session = MutationServerWiring.currentProductionSession(player.mcServer, handler).orElse(null);
        return session == null || session.isClosed() ? null
            : new Connection(handler, session, packet -> Network.sendToClient(player, packet));
    }

    static void pushInboxToPlayer(MinecraftServer server, ServerPlayer player) {
        if (!CommonBootstrap.partyManagerActiveForSync(server)
            || !QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE)) return;
        Connection recipient = readyConnection(player);
        if (recipient != null) {
            PRODUCTION.pushInbox(recipient, PartyManager.INSTANCE.invitations());
        }
    }

    static void pushRevokedToPlayer(ServerPlayer player, int partyId) {
        Connection recipient = readyConnection(player);
        if (recipient != null) {
            PRODUCTION.push(recipient, Status.EXPIRED, InviteSyncMessage.revoked(partyId));
        }
    }

    private void receive(EntityPlayer sender, Request request) {
        if (!(sender instanceof ServerPlayer player)) return;
        NetServerHandler handler = liveHandler(player);
        if (handler == null) return;
        Connection actor = readyConnection(player);
        if (actor == null) {
            report(handler, Status.NOT_READY, null);
            Network.sendToClient(player, InviteSyncTransportPackets.result(request.id(), Status.NOT_READY));
            return;
        }

        MinecraftServer server = player.mcServer;
        var configuration = server.getConfigurationManager();
        PartyManager parties = configuration != null && CommonBootstrap.partyManagerActiveForSync(server)
            ? PartyManager.INSTANCE : null;
        boolean operator = configuration != null && configuration.isPlayerOpped(player.getCommandSenderName());
        if (request.command() == Command.ACCEPT && !CommonBootstrap.questProgressActiveForPartySync(server)) {
            report(handler, Status.UNAVAILABLE, null);
            Network.sendToClient(player, InviteSyncTransportPackets.result(request.id(), Status.UNAVAILABLE));
            return;
        }
        handle(actor, request, parties, QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE), operator,
            username -> readyConnection(configuration.getPlayerForUsername(username)),
            username -> configuration.getBannedPlayers().isBanned(username),
            (partyId, acceptedPlayerId) -> PartyActionServerWiring.afterInviteAccepted(
                server, player, acceptedPlayerId, partyId, parties));
    }

    private void malformed(EntityPlayer sender) {
        if (sender instanceof ServerPlayer player && liveHandler(player) != null) {
            report(player.playerNetServerHandler, Status.INVALID, null);
        }
    }

    void handle(Connection actor, Request request, PartyManager parties, boolean enabled, boolean operator,
                Function<String, Connection> online, Predicate<String> blocked) {
        handle(actor, request, parties, enabled, operator, online, blocked, null);
    }

    void handle(Connection actor, Request request, PartyManager parties, boolean enabled, boolean operator,
                Function<String, Connection> online, Predicate<String> blocked,
                BiConsumer<Integer, UUID> onAccepted) {
        Status status;
        if (request.command() == Command.ACK) {
            DeliveryState state = deliveries.get(actor.handler());
            status = state != null && state.unacknowledged.remove(request.id())
                ? Status.ACKNOWLEDGED : Status.UNKNOWN_DELIVERY;
        } else {
            try {
                // '#' is outside the general mutation protocol's operation ID alphabet.
                status = actor.operations().execute("invite_sync#" + request.id(),
                    "invite_sync/" + request.command(), nanoClock.getAsLong(), 1L,
                    () -> apply(actor, request, parties, enabled, operator, online, blocked, onAccepted),
                    ignored -> 1L)
                    .value().orElse(Status.OPERATION_REJECTED);
            } catch (Exception failure) {
                report(actor.handler(), Status.UNAVAILABLE, failure);
                send(actor, InviteSyncTransportPackets.result(request.id(), Status.UNAVAILABLE));
                return;
            }
        }
        switch (status) {
            case SENT, ACCEPTED, DECLINED, EXPIRED, ACKNOWLEDGED -> { }
            default -> report(actor.handler(), status, null);
        }
        send(actor, InviteSyncTransportPackets.result(request.id(), status));
    }

    private Status apply(Connection actor, Request request, PartyManager parties, boolean enabled, boolean operator,
                         Function<String, Connection> online, Predicate<String> blocked,
                         BiConsumer<Integer, UUID> onAccepted) {
        if (parties == null) return Status.UNAVAILABLE;
        if (!enabled) return Status.DISABLED;
        if (request.partyId() < 0) return Status.INVALID;
        return request.command() == Command.POST
            ? post(actor, request, parties, operator, online, blocked)
            : resolve(actor, request, parties, onAccepted);
    }

    private Status post(Connection actor, Request request, PartyManager parties, boolean operator,
                        Function<String, Connection> online, Predicate<String> blocked) {
        String username = request.username();
        long duration = request.durationMillis();
        if (username == null || !USERNAME.matcher(username).matches()
            || duration <= 0 || duration > InviteSyncTransportPackets.MAX_DURATION_MILLIS) return Status.INVALID;

        int partyId = request.partyId();
        var party = parties.getValue(partyId);
        if (party == null || party.getMembers().isEmpty()) return Status.NO_PARTY;
        if (!PartyAccess.canInvite(PartyAccess.levelOf(party.getStatus(actor.playerId()), operator))) {
            return Status.FORBIDDEN;
        }
        if (blocked.test(username)) return Status.BLOCKED;
        Connection target = online.apply(username);
        if (target == null) return Status.OFFLINE;
        UUID targetId = target.playerId();
        if (targetId.equals(actor.playerId()) || party.getStatus(targetId) != null) return Status.ALREADY_IN_PARTY;

        PartyInvitations book = parties.invitations();
        if (book.statusOf(targetId, partyId) == PartyInvitations.Status.MISSING
            && book.invitesFor(targetId).size() >= InviteSyncTransportPackets.MAX_INBOX_ENTRIES) return Status.INBOX_FULL;
        if (!book.postInvite(targetId, partyId, duration, (id, playerId) -> Membership.of(party.getStatus(playerId)))) {
            return Status.UNAVAILABLE;
        }
        deliveryState(target).expired.remove(partyId);
        pushInbox(target, book);
        return Status.SENT;
    }

    private Status resolve(Connection actor, Request request, PartyManager parties,
                           BiConsumer<Integer, UUID> onAccepted) {
        PartyInvitations book = parties.invitations();
        int partyId = request.partyId();
        UUID playerId = actor.playerId();
        var state = book.statusOf(playerId, partyId);
        if (state == PartyInvitations.Status.MISSING) {
            DeliveryState delivery = deliveries.get(actor.handler());
            return delivery != null && delivery.expired.contains(partyId) ? Status.EXPIRED : Status.NO_INVITE;
        }

        boolean accept = request.command() == Command.ACCEPT;
        if (state == PartyInvitations.Status.PENDING && accept && parties.getParty(playerId) != null) {
            return Status.ALREADY_IN_PARTY;
        }
        var party = accept ? parties.getValue(partyId) : null;
        Status result;
        switch (book.consumeInvite(playerId, partyId)) {
            case MISSING -> { return Status.NO_INVITE; }
            case EXPIRED -> {
                remember(deliveryState(actor).expired, partyId);
                result = Status.EXPIRED;
            }
            case PENDING -> {
                if (!accept) {
                    result = Status.DECLINED;
                } else if (party == null || party.getMembers().isEmpty()) {
                    result = Status.NO_PARTY;
                } else {
                    if (onAccepted != null) {
                        onAccepted.accept(partyId, playerId);
                    } else {
                        party.setStatus(playerId, EnumPartyStatus.MEMBER);
                    }
                    result = Status.ACCEPTED;
                }
            }
            default -> throw new IllegalStateException("Unknown invitation status");
        }
        push(actor, result, InviteSyncMessage.revoked(partyId));
        return result;
    }

    void expire(PartyInvitations book, Function<UUID, Connection> online) {
        Map<UUID, List<Integer>> expired = new HashMap<>();
        for (var invite : book.cleanExpired()) {
            expired.computeIfAbsent(invite.playerId(), ignored -> new ArrayList<>()).add(invite.partyId());
        }
        expired.forEach((id, partyIds) -> {
            Connection recipient = online.apply(id);
            if (recipient == null) return;
            var state = deliveryState(recipient);
            partyIds.forEach(partyId -> remember(state.expired, partyId));
            push(recipient, Status.EXPIRED, InviteSyncMessage.revoked(partyIds.stream().mapToInt(Integer::intValue).toArray()));
        });
    }

    void disconnect(Object handler) {
        deliveries.remove(handler);
    }

    private DeliveryState deliveryState(Connection recipient) {
        return deliveries.computeIfAbsent(recipient.handler(), ignored -> new DeliveryState());
    }

    private void pushInbox(Connection recipient, PartyInvitations book) {
        push(recipient, Status.INBOX, InviteSyncMessage.inbox(book.writeActiveInbox(recipient.playerId())));
    }

    private void push(Connection recipient, Status status, InviteSyncMessage message) {
        long id = ++nextDelivery;
        var packet = InviteSyncTransportPackets.update(id, status, message);
        var pending = deliveryState(recipient).unacknowledged;
        remember(pending, id);
        if (!send(recipient, packet)) pending.remove(id);
    }

    private static <T> void remember(LinkedHashSet<T> entries, T value) {
        entries.add(value);
        if (entries.size() > InviteSyncTransportPackets.MAX_INBOX_ENTRIES) entries.remove(entries.iterator().next());
    }

    private boolean send(Connection recipient, Packet packet) {
        try {
            recipient.send().accept(packet);
            return true;
        } catch (RuntimeException failure) {
            report(recipient.handler(), Status.UNAVAILABLE, failure);
            return false;
        }
    }

    private void report(Object handler, Status status, Throwable failure) {
        String key = Integer.toHexString(System.identityHashCode(handler));
        var decision = rejections.onRejection(key, nanoClock.getAsLong());
        if (decision.shouldReport()) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting invite-sync refused connection=" + key + " status=" + status
                + " (" + decision.suppressedSincePreviousReport() + " suppressed)", failure);
        }
    }
}
