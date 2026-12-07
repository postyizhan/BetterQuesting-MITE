package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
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
import java.util.List;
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

    private record Pending(long id, long started, PartySyncRequest selection) {}

    private record RosterSnapshot(PartyInstance party, Integer partyTotal, Map<UUID, Integer> completed,
                                  Map<UUID, Integer> lastCompleted) {}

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
    }

    Map<Integer, PartySyncEntry> entries() {
        return entries;
    }

    private Map<Integer, RosterSnapshot> updateRosters(Set<Integer> retained, Map<Integer, PartySyncEntry> updates) {
        var next = new HashMap<>(rosters);
        next.keySet().retainAll(retained);
        for (PartySyncEntry entry : updates.values()) {
            RosterSnapshot previous = next.remove(entry.partyId());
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
            // The legacy total determines each count only for an empty union or a one-member wire roster.
            Integer legacyCount = partyTotal != null
                && (partyTotal == 0 || NbtCompat.getListOrEmpty(config, "members").tagCount() == 1) ? partyTotal : null;
            var countKey = PartySyncSnapshot.MEMBER_COMPLETED_QUESTS;
            var counts = NbtCompat.getTagId(config, countKey) == 10 ? config.getCompoundTag(countKey) : null;
            var completed = new HashMap<UUID, Integer>();
            var lastCompleted = new HashMap<UUID, Integer>();
            for (UUID id : members) {
                Integer count = counts == null ? null : readCompletion(counts, id.toString());
                if (count == null) count = legacyCount;
                if (count != null) completed.put(id, count);
                Integer last = count;
                if (last == null && previous != null) last = previous.lastCompleted().get(id);
                if (last != null) lastCompleted.put(id, last);
            }
            next.put(entry.partyId(), new RosterSnapshot(party, partyTotal, Map.copyOf(completed),
                Map.copyOf(lastCompleted)));
        }
        return Map.copyOf(next);
    }

    private static Integer readCompletion(NBTTagCompound tag, String key) {
        if (NbtCompat.getTagId(tag, key) != 3) return null;
        int count = tag.getInteger(key);
        return count >= 0 ? count : null;
    }

    PartyPanel.Roster roster(UUID viewer, Map<UUID, String> online, Function<UUID, String> cachedName) {
        if (viewer == null) return null;
        for (int partyId : entries.keySet()) {
            RosterSnapshot snapshot = rosters.get(partyId);
            if (snapshot == null) continue;
            PartyInstance party = snapshot.party();
            EnumPartyStatus role = party.getStatus(viewer);
            if (role == null) continue;

            var members = new ArrayList<PartyPanel.Member>();
            for (UUID id : party.getMembers()) {
                String onlineName = online.get(id);
                String name = onlineName != null ? onlineName : cachedName.apply(id);
                if (name == null || name.isBlank()) name = id.toString();
                boolean isOnline = onlineName != null;
                Integer completion = (isOnline ? snapshot.completed() : snapshot.lastCompleted()).get(id);
                members.add(new PartyPanel.Member(name, party.getStatus(id), isOnline, completion, viewer.equals(id)));
            }
            return new PartyPanel.Roster(party.getProperties().getProperty(NativeProps.NAME),
                role == EnumPartyStatus.OWNER, party.getProperties().getProperty(PartyInstance.SHARE_REWARDS),
                snapshot.partyTotal(), members);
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
