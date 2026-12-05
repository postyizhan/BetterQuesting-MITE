package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Action;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Catalog;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LootSyncClientWiringTest {
    private static final String CHANNEL = "betterquesting:loot_sync";
    private static final UUID TOKEN = new UUID(21, 12);
    private static final UUID SECOND_TOKEN = new UUID(21, 33);

    private final Object initial = new Object();
    private final Map<Object, UUID> tokens = new IdentityHashMap<>();
    private final List<Request> requests = new ArrayList<>();
    private PacketSupplier previousClient;
    private PacketSupplier previousServer;
    private Object receivingConnection = initial;
    private long now;
    private final LootSyncClientWiring wiring = new LootSyncClientWiring(
        tokens::get, packet -> deliver(PacketReader.serverReaders, packet), () -> now);

    @BeforeEach
    void registerReaders() {
        previousClient = PacketReader.clientReaders.get(CHANNEL);
        previousServer = PacketReader.serverReaders.get(CHANNEL);
        LootSyncTransportPackets.registerClient((player, reply) -> wiring.receive(receivingConnection, reply));
        LootSyncTransportPackets.registerServer((player, request) -> requests.add(request));
        wiring.login(initial);
    }

    @AfterEach
    void restoreReaders() {
        restore(PacketReader.clientReaders, previousClient);
        restore(PacketReader.serverReaders, previousServer);
    }

    @Test
    void productionReaderRegistersTheExactClientChannel() {
        PacketReader.clientReaders.remove(CHANNEL);
        LootSyncClientWiring.registerReader();
        assertNotNull(PacketReader.clientReaders.get(CHANNEL));
    }

    @Test
    void disconnectClearsTheAppliedSummaryAndPreventsLatePacketsFromRestoringIt() {
        Packet snapshot = catalog("Orchard").first(TOKEN);
        deliver(snapshot);
        assertTrue(wiring.view().isEmpty());
        assertFalse(wiring.refresh());

        tokens.put(initial, TOKEN);
        deliver(snapshot);
        assertEquals(new LootSyncClientWiring.View(Status.AVAILABLE, List.of(new Group(19, "Orchard", 0))),
            wiring.view().orElseThrow());
        assertTrue(wiring.refresh());
        assertEquals(List.of(new Request(TOKEN, Action.READ, 0, 0)), requests);

        wiring.close(initial);
        assertTrue(wiring.view().isEmpty(), "disconnect must clear the previous group's summary");
        assertFalse(wiring.refresh());
        deliver(snapshot);
        assertTrue(wiring.view().isEmpty());
    }

    @Test
    void ignoresOldHandlersAndTokensAfterReconnect() {
        tokens.put(initial, TOKEN);
        deliver(catalog("First").first(TOKEN));
        Object second = new Object();
        tokens.put(second, SECOND_TOKEN);
        wiring.login(second);
        assertTrue(wiring.view().isEmpty());

        deliver(catalog("Old handler").first(SECOND_TOKEN));
        receivingConnection = second;
        deliver(catalog("Old token").first(TOKEN));
        assertTrue(wiring.view().isEmpty());

        wiring.close(initial);
        deliver(catalog("Second").first(SECOND_TOKEN));
        assertEquals(List.of(new Group(19, "Second", 0)), wiring.view().orElseThrow().groups());
    }

    @Test
    void writeRefusalPreservesTheViewAndUnavailableClearsIt() {
        tokens.put(initial, TOKEN);
        deliver(catalog("Orchard").first(TOKEN));
        deliver(LootSyncTransportPackets.result(TOKEN, Status.READ_ONLY));
        assertEquals(List.of(new Group(19, "Orchard", 0)), wiring.view().orElseThrow().groups());
        deliver(LootSyncTransportPackets.result(SECOND_TOKEN, Status.UNAVAILABLE));
        assertEquals(Status.AVAILABLE, wiring.view().orElseThrow().status());

        Catalog partial = catalog("Large".repeat(8_000));
        deliver(partial.first(TOKEN));
        assertEquals(1, requests.size());
        deliver(LootSyncTransportPackets.result(TOKEN, Status.UNAVAILABLE));
        assertEquals(new LootSyncClientWiring.View(Status.UNAVAILABLE, List.of()), wiring.view().orElseThrow());
        deliver(partial.next(requests.get(0)));
        assertEquals(Status.UNAVAILABLE, wiring.view().orElseThrow().status());
        assertEquals(1, requests.size());

        deliver(LootSyncTransportPackets.capture(new LootRegistry()).first(TOKEN));
        assertEquals(new LootSyncClientWiring.View(Status.AVAILABLE, List.of()), wiring.view().orElseThrow());
    }

    @Test
    void pullsOneFragmentAtATimeAndPublishesOnlyTheCompleteList() {
        tokens.put(initial, TOKEN);
        deliver(catalog("Small").first(TOKEN));
        String name = "果园🍎".repeat(10_000);
        Catalog large = catalog(name);
        Packet first = large.first(TOKEN);
        deliver(first);
        deliver(first);
        assertEquals(1, requests.size());
        assertFalse(wiring.refresh());
        assertEquals(List.of(new Group(19, "Small", 0)), wiring.view().orElseThrow().groups());

        Request continuation = requests.get(0);
        assertEquals(1, continuation.fragmentIndex());
        deliver(large.next(continuation));
        assertEquals(2, requests.size());
        assertEquals(List.of(new Group(19, "Small", 0)), wiring.view().orElseThrow().groups());
        assertEquals(2, requests.get(1).fragmentIndex());
        deliver(large.next(requests.get(1)));
        assertEquals(2, requests.size());
        assertEquals(List.of(new Group(19, name, 0)), wiring.view().orElseThrow().groups());
    }

    @Test
    void idleAssemblyExpiresAndAnExplicitRefreshCanStartOver() {
        tokens.put(initial, TOKEN);
        Catalog large = catalog("果".repeat(18_000));
        deliver(large.first(TOKEN));
        Request stale = requests.get(0);
        now = LootSyncTransportPackets.FRAGMENT_LIMITS.idleTimeoutNanos();
        wiring.expire();
        deliver(large.next(stale));
        assertTrue(wiring.view().isEmpty());
        assertTrue(wiring.refresh());
        assertEquals(Action.READ, requests.get(1).action());
        deliver(large.first(TOKEN));
        deliver(large.next(requests.get(2)));
        assertEquals(Status.AVAILABLE, wiring.view().orElseThrow().status());
    }

    @Test
    void clientReaderRejectsBadHeadersWrongDirectionAndOversizedPayloads() {
        tokens.put(initial, TOKEN);
        deliver(LootSyncTransportPackets.request(TOKEN, Action.READ));
        var reader = PacketReader.clientReaders.get(CHANNEL);
        reader.readPacket(null).apply(null);

        byte[] valid = catalog("Orchard").first(TOKEN).toVanilla().data;
        deliver(reader, Arrays.copyOf(valid, valid.length + 1));
        deliver(reader, Arrays.copyOf(valid, valid.length - 1));
        deliver(reader, Arrays.copyOf(valid, 32767));
        valid[0]++;
        deliver(reader, valid);
        assertTrue(wiring.view().isEmpty());
        assertTrue(requests.isEmpty());
    }

    private static Catalog catalog(String name) {
        LootRegistry registry = new LootRegistry();
        LootGroup group = new LootGroup();
        group.name = name;
        registry.add(19, group);
        return LootSyncTransportPackets.capture(registry);
    }

    private static void restore(Map<String, PacketSupplier> readers, PacketSupplier previous) {
        if (previous == null) readers.remove(CHANNEL);
        else readers.put(CHANNEL, previous);
    }

    private static void deliver(Map<String, PacketSupplier> readers, Packet packet) {
        var wire = packet.toVanilla();
        deliver(readers.get(wire.channel), wire.data);
    }

    private void deliver(Packet packet) {
        deliver(PacketReader.clientReaders, packet);
    }

    private static void deliver(PacketSupplier reader, byte[] wire) {
        reader.readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(wire)))).apply(null);
    }
}
