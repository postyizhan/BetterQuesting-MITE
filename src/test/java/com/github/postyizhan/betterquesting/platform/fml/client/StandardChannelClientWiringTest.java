package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.standard.CheckboxClick;
import com.github.postyizhan.betterquesting.network.standard.CheckboxStatus;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ClickReply;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ClickRequest;
import com.github.postyizhan.betterquesting.platform.fml.mixin.client.NetClientHandlerLoginSyncMixin;
import com.github.postyizhan.betterquesting.standard.ScoreboardBQ;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

class StandardChannelClientWiringTest {
    private static final List<String> CHANNELS = List.of("betterquesting:score_sync", "betterquesting:task_checkbox");
    private static final UUID TOKEN = new UUID(1, 2);
    private static final UUID NEXT_TOKEN = new UUID(1, 3);
    private static final UUID VIEWER = new UUID(2, 1);
    private static final UUID QUEST = new UUID(3, 1);
    private final Object connection = new Object();
    private final Map<Object, UUID> tokens = new HashMap<>();
    private final Map<String, PacketSupplier> priorServer = new HashMap<>();
    private final Map<String, PacketSupplier> priorClient = new HashMap<>();
    private final List<UUID> scoreRequests = new ArrayList<>();
    private final List<ClickRequest> clicks = new ArrayList<>();
    private final StandardChannelClientWiring wiring = new StandardChannelClientWiring(tokens::get,
        packet -> deliver(PacketReader.serverReaders, packet));
    private Object recipient = connection;

    @BeforeEach
    void register() {
        for (String channel : CHANNELS) {
            priorServer.put(channel, PacketReader.serverReaders.get(channel));
            priorClient.put(channel, PacketReader.clientReaders.get(channel));
        }
        StandardChannelTransportPackets.registerServer((player, token) -> scoreRequests.add(token),
            (player, click) -> clicks.add(click));
        StandardChannelTransportPackets.registerClient((player, score) -> wiring.acceptScores(recipient, score),
            (player, result) -> wiring.acceptClick(recipient, result));
    }

    @AfterEach
    void restoreReaders() {
        restore(PacketReader.serverReaders, priorServer);
        restore(PacketReader.clientReaders, priorClient);
    }

    @Test
    void clientInitializationRegistersReadersAndConnectionHooks() throws IOException {
        CHANNELS.forEach(PacketReader.clientReaders::remove);
        StandardChannelClientWiring.registerReaders();
        CHANNELS.forEach(channel -> assertNotNull(PacketReader.clientReaders.get(channel)));
        assertEquals(Set.of("onInitializeClient:registerReaders"), wiringCalls(BetterQuestingClientMod.class));
        assertEquals(Set.of("betterquesting$onLogin:onLogin", "terminate:onTerminal"),
            wiringCalls(NetClientHandlerLoginSyncMixin.class));
    }

    @Test
    void scorePushIsOnlyCachedAfterHandshakeAndClearedOnDisconnect() {
        wiring.login(connection);
        assertFalse(wiring.sendScoreRequest());
        deliver(PacketReader.clientReaders, snapshot(TOKEN, 15));
        assertEquals(Map.of(), wiring.view());

        tokens.put(connection, TOKEN);
        deliver(PacketReader.clientReaders, snapshot(TOKEN, 15));
        assertEquals(Map.of("reputation", 15), wiring.view());
        assertTrue(wiring.sendScoreRequest());
        assertEquals(List.of(TOKEN), scoreRequests);

        wiring.close(connection);
        assertFalse(wiring.sendScoreRequest());
        deliver(PacketReader.clientReaders, snapshot(TOKEN, 33));
        assertEquals(Map.of(), wiring.view());
    }

    @Test
    void checkboxUsesCurrentTokenAndOnlyRecordsRepliesForSentClicks() {
        wiring.login(connection);
        assertTrue(wiring.sendClick(new CheckboxClick(QUEST, 2)).isEmpty());
        tokens.put(connection, TOKEN);
        long one = wiring.sendClick(new CheckboxClick(QUEST, 2)).orElseThrow();
        long two = wiring.sendClick(new CheckboxClick(QUEST, 3)).orElseThrow();
        assertEquals(2, clicks.size());
        assertEquals(TOKEN, clicks.get(0).token());
        assertEquals(one, clicks.get(0).id());
        assertEquals(QUEST, clicks.get(0).click().questId());
        assertEquals(2, clicks.get(0).click().taskId());

        reply(NEXT_TOKEN, one, CheckboxStatus.CHECKED);
        reply(TOKEN, two + 1, CheckboxStatus.CHECKED);
        assertTrue(wiring.reply().isEmpty());
        reply(TOKEN, two, CheckboxStatus.UNKNOWN_TASK);
        reply(TOKEN, one, CheckboxStatus.CHECKED);
        assertEquals(new ClickReply(TOKEN, two, CheckboxStatus.UNKNOWN_TASK), wiring.reply().orElseThrow());
        wiring.close(connection);
        assertTrue(wiring.reply().isEmpty());
    }

    @Test
    void oldConnectionOrTokenCannotPopulateANewConnectionsView() {
        wiring.login(connection);
        tokens.put(connection, TOKEN);
        deliver(PacketReader.clientReaders, snapshot(TOKEN, 15));
        Object next = new Object();
        tokens.put(next, NEXT_TOKEN);
        wiring.login(next);
        assertEquals(Map.of(), wiring.view());

        deliver(PacketReader.clientReaders, snapshot(NEXT_TOKEN, 32));
        recipient = next;
        deliver(PacketReader.clientReaders, snapshot(TOKEN, 34));
        assertEquals(Map.of(), wiring.view());
        wiring.close(connection);
        deliver(PacketReader.clientReaders, snapshot(NEXT_TOKEN, 82));
        assertEquals(Map.of("reputation", 82), wiring.view());
    }

    private static Packet snapshot(UUID token, int points) {
        return StandardChannelTransportPackets.scoreSnapshot(token, ScoreSyncPayload.of(
            List.of(ScoreboardBQ.entry(VIEWER, "reputation", points)), false));
    }

    private static void reply(UUID token, long id, CheckboxStatus status) {
        deliver(PacketReader.clientReaders, StandardChannelTransportPackets.clickReply(token, id, status));
    }

    private static void deliver(Map<String, PacketSupplier> readers, Packet packet) {
        var vanilla = packet.toVanilla();
        readers.get(vanilla.channel)
            .readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(vanilla.data)))).apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, Map<String, PacketSupplier> previous) {
        previous.forEach((channel, reader) -> {
            if (reader == null) readers.remove(channel);
            else readers.put(channel, reader);
        });
    }

    private static Set<String> wiringCalls(Class<?> type) throws IOException {
        var calls = new HashSet<String>();
        try (var bytes = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor,
                                                 String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name,
                                                    String descriptor, boolean isInterface) {
                            if (owner.equals(Type.getInternalName(StandardChannelClientWiring.class))) {
                                calls.add(method + ":" + name);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return calls;
    }
}
