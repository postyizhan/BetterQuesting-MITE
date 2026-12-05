package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.settings.SettingSyncCodec;
import com.github.postyizhan.betterquesting.network.settings.SettingSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.junit.jupiter.api.Test;

class SettingSyncServerWiringTest {
    private static final String CHANNEL = "betterquesting:setting_sync";
    private static final UUID TOKEN = new UUID(5, 3);

    @Test
    void productionReaderRegistersTheExactServerChannel() {
        PacketSupplier previous = PacketReader.serverReaders.remove(CHANNEL);
        try {
            SettingSyncServerWiring.registerReader();
            assertNotNull(PacketReader.serverReaders.get(CHANNEL));
        } finally {
            if (previous == null) PacketReader.serverReaders.remove(CHANNEL);
            else PacketReader.serverReaders.put(CHANNEL, previous);
        }
    }

    @Test
    void registeredReadReaderReturnsTheLatestSnapshotOnlyToTheRequester() {
        Object server = new Object();
        Object requester = new Object();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.PACK_NAME, "first");
        List<Packet> replies = new ArrayList<>();
        List<SettingSyncCodec.Snapshot> received = new ArrayList<>();
        var wiring = new SettingSyncServerWiring(owner -> {
            assertSame(server, owner);
            return LoginSettingsSnapshot.capture(settings);
        }, (recipient, packet) -> {
            assertSame(requester, recipient);
            assertEquals(CHANNEL, packet.toVanilla().channel);
            replies.add(packet);
        }, () -> 0L, (name, suppressed) -> { throw new AssertionError("unexpected rejection"); });

        PacketSupplier serverReader = PacketReader.serverReaders.get(CHANNEL);
        PacketSupplier clientReader = PacketReader.clientReaders.get(CHANNEL);
        try {
            SettingSyncTransportPackets.registerServer((ignored, request) ->
                wiring.receive(server, requester, "reader", TOKEN, request));
            SettingSyncTransportPackets.registerClient((ignored, snapshot) -> received.add(snapshot));
            deliver(PacketReader.serverReaders.get(CHANNEL), new byte[] { 1, 1, 0 });
            assertEquals(0, replies.size());

            byte[] request = SettingSyncTransportPackets.readRequest().toVanilla().data;
            deliver(PacketReader.serverReaders.get(CHANNEL), request);
            settings.setProperty(NativeProps.PACK_NAME, "changed");
            deliver(PacketReader.serverReaders.get(CHANNEL), request);
            assertEquals(2, replies.size());
            for (Packet reply : replies) {
                deliver(PacketReader.clientReaders.get(CHANNEL), reply.toVanilla().data);
            }
        } finally {
            if (serverReader == null) PacketReader.serverReaders.remove(CHANNEL);
            else PacketReader.serverReaders.put(CHANNEL, serverReader);
            if (clientReader == null) PacketReader.clientReaders.remove(CHANNEL);
            else PacketReader.clientReaders.put(CHANNEL, clientReader);
        }
        assertEquals(List.of(TOKEN, TOKEN), received.stream().map(SettingSyncCodec.Snapshot::connectionToken).toList());
        assertEquals(List.of("first", "changed"), received.stream().map(frame -> frame.settings().packName()).toList());
    }

    @Test
    void authenticatedWritesReceiveAnExplicitRefusalAndOneLogPerWindow() {
        var time = new AtomicLong();
        Object player = new Object();
        var replies = new ArrayList<Packet>();
        var logs = new ArrayList<Long>();
        var captured = new AtomicBoolean();
        var wiring = new SettingSyncServerWiring(owner -> {
            captured.set(true);
            return QuestSettingsLifecycle.DEFAULT_SNAPSHOT;
        }, (recipient, packet) -> {
            assertSame(player, recipient);
            replies.add(packet);
        }, time::get, (name, suppressed) -> {
            assertEquals("ordinary-player", name);
            logs.add(suppressed);
        });

        for (int request = 0; request < 3; request++) {
            wiring.receive(this, player, "ordinary-player", TOKEN, SettingSyncCodec.Request.WRITE);
        }
        assertEquals(List.of(0L), logs);
        time.set(60_000_000_000L);
        wiring.receive(this, player, "ordinary-player", TOKEN, SettingSyncCodec.Request.WRITE);

        assertEquals(4, replies.size());
        for (Packet reply : replies) assertArrayEquals(new byte[] { 1, 4 }, reply.toVanilla().data);
        assertEquals(List.of(0L, 2L), logs);
        assertFalse(captured.get());
    }

    private static void deliver(PacketSupplier reader, byte[] payload) {
        reader.readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(payload)))).apply(null);
    }
}
