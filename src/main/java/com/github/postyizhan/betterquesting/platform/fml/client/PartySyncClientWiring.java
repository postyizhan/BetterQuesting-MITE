package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel;
import com.github.postyizhan.betterquesting.network.party.PartySyncEntry;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncRules;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/** Owns the connection's remote party view on the client thread. */
public final class PartySyncClientWiring {
    static final long REQUEST_TIMEOUT_NANOS = 10_000_000_000L;
    // The server admits two requests per ten seconds for each connection.
    static final long REFRESH_INTERVAL_NANOS = 5_100_000_000L;
    private static final PartySyncClientWiring PRODUCTION = new PartySyncClientWiring(
        System::nanoTime, Network::sendToServer);

    private final LongSupplier nanoClock;
    private final Consumer<Packet> sender;
    private Object owner;
    private long nextId;
    private Pending pending;
    private Map<Integer, PartySyncEntry> entries = Map.of();
    private Status status;
    private Long lastSentAt;
    private boolean refreshRequested;

    private record Pending(long id, long started, PartySyncRequest selection) {}

    PartySyncClientWiring(LongSupplier nanoClock, Consumer<Packet> sender) {
        this.nanoClock = nanoClock;
        this.sender = sender;
    }

    static void registerReader() {
        PartySyncTransportPackets.registerClient((player, reply) -> {
            if (player instanceof EntityClientPlayerMP clientPlayer) {
                PRODUCTION.accept(clientPlayer.sendQueue, reply);
            }
        });
    }

    public static void onLogin(NetClientHandler handler) {
        Minecraft minecraft = Minecraft.getMinecraft();
        PRODUCTION.login(handler, minecraft != null && minecraft.isIntegratedServerRunning());
    }

    public static void onTerminal(NetClientHandler handler) {
        PRODUCTION.close(handler);
    }

    /** Requests a refresh when a remote connection is available and no request is pending. */
    public static boolean request(PartySyncRequest selection) {
        return PRODUCTION.send(selection);
    }

    public static Map<Integer, PartySyncEntry> view() {
        return PRODUCTION.entries();
    }

    /** An empty result means the connection has no outcome yet. */
    public static Optional<Status> lastStatus() {
        return PRODUCTION.status();
    }

    static PartySyncClientWiring current(Object connection) {
        return PRODUCTION.owns(connection) ? PRODUCTION : null;
    }

    static void refreshAfterInvite(Object connection) {
        if (PRODUCTION.owns(connection)) PRODUCTION.scheduleRefresh();
    }

    void login(Object connection, boolean integratedServer) {
        close(owner);
        owner = connection;
        if (connection != null && !integratedServer) {
            send(PartySyncRequest.everything());
        }
    }

    void close(Object connection) {
        if (connection != owner) return;
        owner = null;
        pending = null;
        entries = Map.of();
        status = null;
        lastSentAt = null;
        refreshRequested = false;
    }

    private boolean owns(Object connection) {
        return owner != null && owner == connection;
    }

    void refreshWhenReady(boolean panelOpen) {
        expirePending();
        if ((panelOpen || refreshRequested) && pending == null
            && (lastSentAt == null || nanoClock.getAsLong() - lastSentAt >= REFRESH_INTERVAL_NANOS)) {
            if (send(PartySyncRequest.everything())) refreshRequested = false;
        }
    }

    void scheduleRefresh() {
        refreshRequested = true;
    }

    boolean send(PartySyncRequest selection) {
        expirePending();
        if (owner == null || pending != null || selection == null) return false;
        long id = ++nextId;
        try {
            Packet packet = PartySyncTransportPackets.request(id, selection);
            lastSentAt = nanoClock.getAsLong();
            pending = new Pending(id, lastSentAt, selection);
            sender.accept(packet);
            return true;
        } catch (RuntimeException failure) {
            pending = null;
            status = Status.UNAVAILABLE;
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not send a party-sync request", failure);
            return false;
        }
    }

    void accept(Object connection, Reply reply) {
        if (owner == null || connection != owner) return;
        expirePending();
        if (pending == null || pending.id() != reply.id()) return;
        var result = reply.result();
        var payload = result.payload();
        var selection = pending.selection();
        boolean restricted = selection.idsSpecified();
        if (payload.merge() != PartySyncRules.mergeFlag(restricted)
            || (result.status() == Status.EMPTY_SELECTION && (!restricted || selection.partyIdCount() != 0))
            || (result.status() == Status.STALE_SELECTION && !restricted)) return;

        if (result.status().appliesSnapshot()) {
            Set<Integer> selected = new HashSet<>();
            for (int id : selection.partyIds()) selected.add(id);
            Map<Integer, PartySyncEntry> updates = new HashMap<>();
            for (PartySyncEntry entry : payload.entries()) {
                int id = entry.partyId();
                if (id < 0 || (restricted && !selected.contains(id)) || updates.putIfAbsent(id, entry) != null) {
                    return;
                }
            }
            if (PartySyncRules.clearsBeforeApply(payload.merge())) {
                entries = Map.copyOf(updates);
            } else {
                Map<Integer, PartySyncEntry> merged = new HashMap<>(entries);
                if (result.status() == Status.STALE_SELECTION) selected.forEach(merged::remove);
                merged.putAll(updates);
                entries = Map.copyOf(merged);
            }
        }
        pending = null;
        status = result.status();
    }

    Map<Integer, PartySyncEntry> entries() {
        return entries;
    }

    PartyPanel.Roster roster(UUID viewer, Map<UUID, String> online, Function<UUID, String> cachedName) {
        if (viewer == null) return null;
        for (PartySyncEntry entry : entries.values()) {
            var config = entry.config();
            if (config.hasKey(PartySyncSnapshot.INVITE_EXPIRY)) continue;
            PartyInstance party = new PartyInstance();
            party.readFromNBT(config);
            EnumPartyStatus role = party.getStatus(viewer);
            if (role == null) continue;

            var members = new ArrayList<PartyPanel.Member>();
            for (UUID id : party.getMembers()) {
                String onlineName = online.get(id);
                String name = onlineName != null ? onlineName : cachedName.apply(id);
                if (name == null || name.isBlank()) name = id.toString();
                members.add(new PartyPanel.Member(name, party.getStatus(id), onlineName != null));
            }
            return new PartyPanel.Roster(party.getProperties().getProperty(NativeProps.NAME),
                role == EnumPartyStatus.OWNER, party.getProperties().getProperty(PartyInstance.SHARE_REWARDS), members);
        }
        return null;
    }

    String panelStatus() {
        return switch (status().orElse(Status.EMPTY_SELECTION)) {
            case NO_PARTY, SNAPSHOT, STALE_SELECTION -> null;
            case EMPTY_SELECTION -> "betterquesting.gui.party.loading";
            case EXPIRED -> "betterquesting.gui.party.sync_timeout";
            case UNAVAILABLE -> "betterquesting.gui.party.sync_unavailable";
            case TOO_LARGE -> "betterquesting.gui.party.sync_too_large";
        };
    }

    Optional<Status> status() {
        expirePending();
        return Optional.ofNullable(status);
    }

    private void expirePending() {
        if (pending != null && nanoClock.getAsLong() - pending.started() >= REQUEST_TIMEOUT_NANOS) {
            pending = null;
            status = Status.EXPIRED;
        }
    }
}
