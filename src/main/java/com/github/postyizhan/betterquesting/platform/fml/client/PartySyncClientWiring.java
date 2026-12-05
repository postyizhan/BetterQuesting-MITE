package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.party.PartySyncEntry;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncRules;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets.Reply;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/** Owns the connection's remote party view on the client thread. */
public final class PartySyncClientWiring {
    static final long REQUEST_TIMEOUT_NANOS = 10_000_000_000L;
    private static final PartySyncClientWiring PRODUCTION = new PartySyncClientWiring(
        System::nanoTime, Network::sendToServer);

    private final LongSupplier nanoClock;
    private final Consumer<Packet> sender;
    private Object owner;
    private long nextId;
    private Pending pending;
    private Map<Integer, PartySyncEntry> entries = Map.of();
    private Status status;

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

    void login(Object connection, boolean integratedServer) {
        close(owner);
        if (connection != null && !integratedServer) {
            owner = connection;
            send(PartySyncRequest.everything());
        }
    }

    void close(Object connection) {
        if (connection != owner) return;
        owner = null;
        pending = null;
        entries = Map.of();
        status = null;
    }

    boolean send(PartySyncRequest selection) {
        expirePending();
        if (owner == null || pending != null || selection == null) return false;
        long id = ++nextId;
        try {
            Packet packet = PartySyncTransportPackets.request(id, selection);
            pending = new Pending(id, nanoClock.getAsLong(), selection);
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
