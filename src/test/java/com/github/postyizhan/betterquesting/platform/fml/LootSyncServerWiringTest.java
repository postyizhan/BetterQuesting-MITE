package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Action;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Catalog;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.platform.fml.client.BetterQuestingClientMod;
import com.github.postyizhan.betterquesting.platform.fml.client.LootSyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.mixin.client.NetClientHandlerLoginSyncMixin;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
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
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

class LootSyncServerWiringTest {
    private static final String CHANNEL = "betterquesting:loot_sync";
    private static final UUID TOKEN = new UUID(13, 22);
    private static final UUID OLD_TOKEN = new UUID(13, 21);

    private final Object server = new Object();
    private final Object player = new Object();
    private final List<Packet> outgoing = new ArrayList<>();
    private final List<Reply> replies = new ArrayList<>();
    private final List<Long> warnings = new ArrayList<>();
    private PacketSupplier previousServer;
    private PacketSupplier previousClient;
    private Catalog catalog;
    private UUID currentToken = TOKEN;
    private String playerName = "Player";
    private long now;
    private int catalogLookups;

    private final LootSyncServerWiring wiring = new LootSyncServerWiring(owner -> {
        assertSame(server, owner);
        catalogLookups++;
        return catalog;
    }, (receiver, packet) -> {
        assertSame(player, receiver);
        outgoing.add(packet);
    }, () -> now, (name, suppressed) -> warnings.add(suppressed));

    @BeforeEach
    void registerReaders() {
        previousServer = PacketReader.serverReaders.get(CHANNEL);
        previousClient = PacketReader.clientReaders.get(CHANNEL);
        LootSyncTransportPackets.registerServer((sender, request) ->
            wiring.receive(server, player, playerName, currentToken, request));
        LootSyncTransportPackets.registerClient((recipient, reply) -> replies.add(reply));
    }

    @AfterEach
    void restoreReaders() {
        restore(PacketReader.serverReaders, previousServer);
        restore(PacketReader.clientReaders, previousClient);
    }

    @Test
    void productionHooksRegisterAndUseTheChannel() throws IOException {
        PacketReader.serverReaders.remove(CHANNEL);
        LootSyncServerWiring.registerReader();
        assertNotNull(PacketReader.serverReaders.get(CHANNEL));
        assertEquals(Set.of("initialize/registerReader", "loadQuestLoot/capture", "refreshLootCatalog/capture"),
            calls(CommonBootstrap.class, LootSyncServerWiring.class));
        assertEquals(Set.of("receiveFromRic/sendOnLogin"),
            calls(LoginSyncServerWiring.class, LootSyncServerWiring.class));
        assertEquals(Set.of("onInitializeClient/registerReader"),
            calls(BetterQuestingClientMod.class, LootSyncClientWiring.class));
        assertEquals(Set.of("betterquesting$onLogin/onLogin", "terminate/onTerminal"),
            calls(NetClientHandlerLoginSyncMixin.class, LootSyncClientWiring.class));
    }

    @Test
    void loginAndReadSendTheCurrentGroupListOnlyToTheRequester() {
        catalog = LootSyncTransportPackets.capture(registry("Orchard"));
        wiring.sendOnLogin(server, player, TOKEN);
        catalog = LootSyncTransportPackets.capture(registry("Garden"));
        send(LootSyncTransportPackets.request(TOKEN, Action.READ));
        receiveReplies();
        assertEquals(2, replies.size());
        assertEquals(List.of(TOKEN, TOKEN), replies.stream().map(Reply::token).toList());
        assertEquals(List.of(new Group(7, "Orchard", 0)), singlePartGroups(replies.get(0)));
        assertEquals(List.of(new Group(7, "Garden", 0)), singlePartGroups(replies.get(1)));
    }

    @Test
    void loginAndReadDistinguishAnUnavailableDatabaseFromALoadedEmptyOne() {
        wiring.sendOnLogin(server, player, TOKEN);
        send(LootSyncTransportPackets.request(TOKEN, Action.READ));
        catalog = LootSyncTransportPackets.capture(new LootRegistry());
        send(LootSyncTransportPackets.request(TOKEN, Action.READ));
        receiveReplies();
        assertEquals(List.of(Status.UNAVAILABLE, Status.UNAVAILABLE, Status.AVAILABLE),
            replies.stream().map(Reply::status).toList());
        assertEquals(List.of(), singlePartGroups(replies.get(2)));
    }

    @Test
    void editsAndImportsAlwaysReturnReadOnlyAndShareTheWarningBudget() {
        catalog = LootSyncTransportPackets.capture(registry("Original"));
        byte[] edit = LootSyncTransportPackets.request(TOKEN, Action.EDIT).toVanilla().data;
        byte[] withIgnoredBody = Arrays.copyOf(edit, PacketLimits.MAX_ENVELOPE_BYTES);
        Arrays.fill(withIgnoredBody, edit.length, withIgnoredBody.length, (byte) 0x7f);
        deliver(PacketReader.serverReaders.get(CHANNEL), withIgnoredBody);
        playerName = "PLAYER";
        send(LootSyncTransportPackets.request(TOKEN, Action.IMPORT));
        send(LootSyncTransportPackets.request(TOKEN, Action.EDIT));
        assertEquals(List.of(0L), warnings);
        now = 60_000_000_000L;
        catalog = null;
        send(LootSyncTransportPackets.request(TOKEN, Action.IMPORT));
        receiveReplies();
        assertEquals(List.of(Status.READ_ONLY, Status.READ_ONLY, Status.READ_ONLY, Status.READ_ONLY),
            replies.stream().map(Reply::status).toList());
        assertEquals(List.of(0L, 2L), warnings);
        assertEquals(0, catalogLookups);
    }

    @Test
    void wrongDirectionMalformedReadAndOtherConnectionTokensDoNotDispatch() {
        byte[] read = LootSyncTransportPackets.request(TOKEN, Action.READ).toVanilla().data;
        var reader = PacketReader.serverReaders.get(CHANNEL);
        deliver(reader, null);
        deliver(reader, Arrays.copyOf(read, read.length - 1));
        deliver(reader, Arrays.copyOf(read, read.length + 1));
        read[0]++;
        deliver(reader, read);
        send(LootSyncTransportPackets.result(TOKEN, Status.UNAVAILABLE));
        send(LootSyncTransportPackets.request(OLD_TOKEN, Action.EDIT));
        send(LootSyncTransportPackets.request(OLD_TOKEN, Action.READ));
        currentToken = null;
        send(LootSyncTransportPackets.request(TOKEN, Action.READ));
        send(LootSyncTransportPackets.request(TOKEN, Action.IMPORT));
        assertTrue(outgoing.isEmpty());
        assertTrue(warnings.isEmpty());
        assertEquals(0, catalogLookups);
    }

    @Test
    void largeCatalogSendsOneBoundedFragmentPerMatchingRequest() {
        catalog = LootSyncTransportPackets.capture(registry("组".repeat(20_000)));
        wiring.sendOnLogin(server, player, TOKEN);
        assertEquals(1, outgoing.size());
        assertEquals(PacketLimits.MAX_ENVELOPE_BYTES, outgoing.get(0).toVanilla().data.length);
        receiveReplies();
        var first = replies.get(0).fragment();
        assertEquals(2, first.fragmentCount());
        assertEquals(0, first.fragmentIndex());

        send(LootSyncTransportPackets.next(TOKEN, first.transferId() + 1, 1));
        send(LootSyncTransportPackets.next(TOKEN, first.transferId(), 0));
        send(LootSyncTransportPackets.next(TOKEN, first.transferId(), 2));
        assertTrue(outgoing.isEmpty());
        send(LootSyncTransportPackets.next(TOKEN, first.transferId(), 1));
        receiveReplies();
        assertEquals(2, replies.size());
        assertEquals(1, replies.get(1).fragment().fragmentIndex());
        assertEquals(first.transferId(), replies.get(1).fragment().transferId());
    }

    private static LootRegistry registry(String name) {
        LootRegistry registry = new LootRegistry();
        LootGroup group = new LootGroup();
        group.name = name;
        registry.add(7, group);
        return registry;
    }

    private static List<Group> singlePartGroups(Reply reply) {
        assertEquals(Status.AVAILABLE, reply.status());
        assertEquals(1, reply.fragment().fragmentCount());
        return LootSyncCodec.decode(reply.fragment().bytes()).orElseThrow();
    }

    private void send(Packet packet) {
        var vanilla = packet.toVanilla();
        assertEquals(CHANNEL, vanilla.channel);
        deliver(PacketReader.serverReaders.get(CHANNEL), vanilla.data);
    }

    private void receiveReplies() {
        var reader = PacketReader.clientReaders.get(CHANNEL);
        outgoing.forEach(packet -> deliver(reader, packet.toVanilla().data));
        outgoing.clear();
    }

    private static void deliver(PacketSupplier reader, byte[] wire) {
        PacketByteBuf buffer = wire == null ? null : PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(wire)));
        reader.readPacket(buffer).apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, PacketSupplier previous) {
        if (previous == null) readers.remove(CHANNEL);
        else readers.put(CHANNEL, previous);
    }

    private static Set<String> calls(Class<?> source, Class<?> target) throws IOException {
        var calls = new HashSet<String>();
        try (var bytes = source.getResourceAsStream(source.getSimpleName() + ".class")) {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor,
                    String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name,
                            String descriptor, boolean isInterface) {
                            if (owner.equals(Type.getInternalName(target))) calls.add(method + "/" + name);
                        }

                        @Override
                        public void visitInvokeDynamicInsn(String name, String descriptor,
                            Handle bootstrap, Object... arguments) {
                            for (Object argument : arguments) {
                                if (argument instanceof Handle handle && handle.getOwner().equals(Type.getInternalName(target))) {
                                    calls.add(method + "/" + handle.getName());
                                }
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return calls;
    }
}
