package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh;
import com.github.postyizhan.betterquesting.network.party.PartySyncEntry;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncRules;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;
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
    private Map<Integer, RosterSnapshot> rosters = Map.of();
    private Status status;
    private Long lastSentAt;
    private boolean refreshRequested;

    public record ActiveParty(
        int partyId,
        PartyInstance party,
        Integer partyTotal,
        Map<UUID, Integer> completed,
        Map<UUID, Integer> memberLives
    ) {}

    private record Pending(long id, long started, PartySyncRequest selection) {}

    private record RosterSnapshot(
        PartyInstance party,
        Integer partyTotal,
        Map<UUID, Integer> completed,
        Map<UUID, Integer> memberLives
    ) {}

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

    static void applyServerPush(Object connection, PartySyncReply reply) {
        PRODUCTION.receivePush(connection, reply);
    }

    static void handleServerDelete(Object connection, int partyId) {
        PRODUCTION.removeDeletedParty(connection, partyId);
    }

    static void handleServerKick(Object connection, int partyId, UUID localPlayerId) {
        PRODUCTION.removeKickedParty(connection, partyId, localPlayerId);
    }

    void receivePush(Object connection, PartySyncReply reply) {
        if (owner == null || connection != owner || reply == null) return;
        var payload = reply.payload();
        if (payload == null) return;
        if (reply.status().appliesSnapshot()) {
            Map<Integer, PartySyncEntry> updates = new HashMap<>();
            for (PartySyncEntry entry : payload.entries()) {
                int id = entry.partyId();
                if (id < 0 || updates.putIfAbsent(id, entry) != null) {
                    return;
                }
            }
            Map<Integer, PartySyncEntry> nextEntries;
            if (PartySyncRules.clearsBeforeApply(payload.merge())) {
                nextEntries = Map.copyOf(updates);
            } else {
                Map<Integer, PartySyncEntry> merged = new HashMap<>(entries);
                merged.putAll(updates);
                nextEntries = Map.copyOf(merged);
            }
            rosters = updateRosters(nextEntries.keySet(), updates);
            entries = nextEntries;
            pending = null;
            status = reply.status();
            ClientGuiRefresh.refreshIfNeeded();
        }
    }

    void removeDeletedParty(Object connection, int partyId) {
        if (owner == null || connection != owner || partyId < 0) return;
        if (!entries.containsKey(partyId) && !rosters.containsKey(partyId)) return;
        boolean wasMemberParty = rosters.containsKey(partyId);
        Map<Integer, PartySyncEntry> nextEntries = new HashMap<>(entries);
        nextEntries.remove(partyId);
        Map<Integer, RosterSnapshot> nextRosters = new HashMap<>(rosters);
        nextRosters.remove(partyId);
        entries = Map.copyOf(nextEntries);
        rosters = Map.copyOf(nextRosters);
        if (wasMemberParty) {
            status = Status.NO_PARTY;
        }
        ClientGuiRefresh.refreshIfNeeded();
    }

    void removeKickedParty(Object connection, int partyId, UUID localPlayerId) {
        if (owner == null || connection != owner || partyId < 0) return;
        RosterSnapshot snapshot = rosters.get(partyId);
        if (snapshot == null) return;
        if (localPlayerId == null || snapshot.party().getStatus(localPlayerId) == null) return;
        Map<Integer, PartySyncEntry> nextEntries = new HashMap<>(entries);
        nextEntries.remove(partyId);
        Map<Integer, RosterSnapshot> nextRosters = new HashMap<>(rosters);
        nextRosters.remove(partyId);
        entries = Map.copyOf(nextEntries);
        rosters = Map.copyOf(nextRosters);
        status = Status.NO_PARTY;
        ClientGuiRefresh.refreshIfNeeded();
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
        rosters = Map.of();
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
            Map<Integer, PartySyncEntry> nextEntries;
            if (PartySyncRules.clearsBeforeApply(payload.merge())) {
                nextEntries = Map.copyOf(updates);
            } else {
                Map<Integer, PartySyncEntry> merged = new HashMap<>(entries);
                if (result.status() == Status.STALE_SELECTION) selected.forEach(merged::remove);
                merged.putAll(updates);
                nextEntries = Map.copyOf(merged);
            }
            rosters = updateRosters(nextEntries.keySet(), updates);
            entries = nextEntries;
        }
        pending = null;
        status = result.status();
        ClientGuiRefresh.refreshIfNeeded();
    }

    Map<Integer, PartySyncEntry> entries() {
        return entries;
    }

    private Map<Integer, RosterSnapshot> updateRosters(Set<Integer> retained, Map<Integer, PartySyncEntry> updates) {
        var next = new HashMap<>(rosters);
        next.keySet().retainAll(retained);
        for (PartySyncEntry entry : updates.values()) {
            next.remove(entry.partyId());
            var config = entry.config();
            if (config.hasKey(PartySyncSnapshot.INVITE_EXPIRY)) continue;
            PartyInstance party = new PartyInstance();
            try {
                party.readFromNBT(config);
            } catch (RuntimeException invalidConfig) {
                BetterQuestingMod.LOGGER.warn("BetterQuesting could not read the roster for party {}",
                    entry.partyId(), invalidConfig);
                continue;
            }
            List<UUID> members = party.getMembers();
            if (members.isEmpty()) continue;
            Integer partyTotal = readCompletion(config, PartySyncSnapshot.COMPLETED_QUESTS);
            var counts = config.getCompoundTag(PartySyncSnapshot.MEMBER_COMPLETED_QUESTS);
            var completed = new HashMap<UUID, Integer>();
            for (UUID id : members) {
                completed.put(id, counts.getInteger(id.toString()));
            }
            var memberLives = new HashMap<UUID, Integer>();
            if (NbtCompat.getTagId(config, PartySyncSnapshot.MEMBER_LIVES) == 10) {
                var livesTag = config.getCompoundTag(PartySyncSnapshot.MEMBER_LIVES);
                for (UUID id : members) {
                    if (NbtCompat.getTagId(livesTag, id.toString()) == 3) {
                        memberLives.put(id, livesTag.getInteger(id.toString()));
                    }
                }
            }
            next.put(entry.partyId(), new RosterSnapshot(party, partyTotal, Map.copyOf(completed), Map.copyOf(memberLives)));
        }
        return Map.copyOf(next);
    }

    private static Integer readCompletion(NBTTagCompound tag, String key) {
        if (NbtCompat.getTagId(tag, key) != 3) return null;
        int count = tag.getInteger(key);
        return count >= 0 ? count : null;
    }

    Optional<ActiveParty> activeParty(UUID viewer) {
        if (viewer == null) return Optional.empty();
        for (int partyId : entries.keySet()) {
            RosterSnapshot snapshot = rosters.get(partyId);
            if (snapshot == null) continue;
            PartyInstance party = snapshot.party();
            EnumPartyStatus role = party.getStatus(viewer);
            if (role == null) continue;
            return Optional.of(new ActiveParty(
                partyId, party, snapshot.partyTotal(), snapshot.completed(), snapshot.memberLives()));
        }
        return Optional.empty();
    }

    Optional<String> invitePreviewName(int partyId) {
        PartySyncEntry entry = entries.get(partyId);
        if (entry == null) return Optional.empty();
        NBTTagCompound config = entry.config();
        if (!config.hasKey(PartySyncSnapshot.INVITE_EXPIRY)) return Optional.empty();
        if (NbtCompat.getTagId(config, "name") != 8) return Optional.empty();
        String name = config.getString("name");
        return name == null || name.isBlank() ? Optional.empty() : Optional.of(name);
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
