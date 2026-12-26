package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.network.party.PartySyncEntry;
import com.github.postyizhan.betterquesting.network.party.PartySyncPayload;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.platform.fml.mixin.client.NetClientHandlerLoginSyncMixin;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

class PartySyncClientWiringTest {
    private static final String CHANNEL = "betterquesting:party_sync";
    private final Object connection = new Object();
    private final AtomicLong clock = new AtomicLong();
    private final List<Packet> sent = new ArrayList<>();
    private final PartySyncClientWiring wiring = new PartySyncClientWiring(clock::get, sent::add);

    @Test
    void productionRegistersTheClientReader() {
        var previous = PacketReader.clientReaders.remove(CHANNEL);
        try {
            PartySyncClientWiring.registerReader();
            assertNotNull(PacketReader.clientReaders.get(CHANNEL));
        } finally {
            restore(PacketReader.clientReaders, previous);
        }
    }

    @Test
    void clientEntrypointsCallThePartyReaderAndConnectionHooks() throws IOException {
        assertEquals(Set.of("onInitializeClient:registerReader"), wiringCalls(BetterQuestingClientMod.class));
        assertEquals(Set.of("betterquesting$onLogin:onLogin", "terminate:onTerminal"),
            wiringCalls(NetClientHandlerLoginSyncMixin.class));
    }

    @Test
    void registeredReplyUpdatesOnlyTheRemoteViewAndDisconnectClearsIt() {
        var local = PartyManager.INSTANCE;
        int localId = local.nextID();
        var saved = local.createNew(localId);
        saved.setStatus(new UUID(0, 17), EnumPartyStatus.OWNER);
        var previousServer = PacketReader.serverReaders.get(CHANNEL);
        var previousClient = PacketReader.clientReaders.get(CHANNEL);
        try {
            var localBefore = local.writeToNBT(new NBTTagList(), null);
            wiring.login(connection, false);
            assertEquals(1, sent.size());
            PartySyncTransportPackets.registerServer((player, request) -> {
                assertTrue(request.selection().requestsEverything());
                deliver(PacketReader.clientReaders,
                    PartySyncTransportPackets.reply(request.id(), snapshot(Status.SNAPSHOT, false, 1)));
            });
            PartySyncTransportPackets.registerClient((player, reply) -> wiring.accept(connection, reply));
            deliver(PacketReader.serverReaders, sent.get(0));
            assertEquals(Set.of(1), wiring.entries().keySet());
            assertEquals(Status.SNAPSHOT, wiring.status().orElseThrow());
            assertEquals(localBefore, local.writeToNBT(new NBTTagList(), null));

            wiring.close(connection);
            assertEquals(Set.of(), wiring.entries().keySet());
            assertTrue(wiring.status().isEmpty());
            assertFalse(wiring.send(PartySyncRequest.everything()));
            wiring.accept(connection, new Reply(1, snapshot(Status.SNAPSHOT, false, 1)));
            assertTrue(wiring.entries().isEmpty());
            assertEquals(localBefore, local.writeToNBT(new NBTTagList(), null));
            assertSame(saved, local.getValue(localId));
        } finally {
            restore(PacketReader.serverReaders, previousServer);
            restore(PacketReader.clientReaders, previousClient);
            local.removeID(localId);
        }
    }

    @Test
    void mergeKeepsUnrequestedEntriesAndStaleSelectionsRemoveOnlyTheirMissingIds() {
        wiring.login(connection, false);
        assertFalse(wiring.send(PartySyncRequest.everything()));
        wiring.accept(connection, new Reply(1, snapshot(Status.SNAPSHOT, false, 1, 2, 3)));

        assertTrue(wiring.send(PartySyncRequest.restrictedTo()));
        wiring.accept(connection, new Reply(2, snapshot(Status.EMPTY_SELECTION, true)));
        assertEquals(Status.EMPTY_SELECTION, wiring.status().orElseThrow());
        assertEquals(Set.of(1, 2, 3), wiring.entries().keySet());

        assertTrue(wiring.send(PartySyncRequest.restrictedTo(1, 2)));
        wiring.accept(connection, new Reply(3, snapshot(Status.STALE_SELECTION, true, 2)));
        assertEquals(Status.STALE_SELECTION, wiring.status().orElseThrow());
        assertEquals(Set.of(2, 3), wiring.entries().keySet());

        assertTrue(wiring.send(PartySyncRequest.everything()));
        wiring.accept(connection, new Reply(4, snapshot(Status.NO_PARTY, false)));
        assertEquals(Status.NO_PARTY, wiring.status().orElseThrow());
        assertTrue(wiring.entries().isEmpty());
    }

    @Test
    void expiredReplyDoesNotPopulateTheViewAndARefreshCanSucceed() {
        wiring.login(connection, false);
        clock.set(PartySyncClientWiring.REQUEST_TIMEOUT_NANOS);
        wiring.accept(connection, new Reply(1, snapshot(Status.SNAPSHOT, false, 1)));
        assertEquals(Status.EXPIRED, wiring.status().orElseThrow());
        assertTrue(wiring.entries().isEmpty());

        assertTrue(wiring.send(PartySyncRequest.everything()));
        wiring.accept(connection, new Reply(2, snapshot(Status.SNAPSHOT, false, 2)));
        assertEquals(Set.of(2), wiring.entries().keySet());
    }

    @Test
    void pushErrorDoesNotClearPendingAndKickFailsClosedOnNullPlayer() {
        UUID viewer = new UUID(5, 1);
        wiring.login(connection, false);
        // Error push must not clear the in-flight request from login().
        wiring.receivePush(connection, PartySyncReply.empty(Status.TOO_LARGE, PartySyncRequest.everything()));
        assertTrue(wiring.status().isEmpty());

        NBTTagCompound config = new NBTTagCompound();
        NBTTagCompound counts = new NBTTagCompound();
        counts.setInteger(viewer.toString(), 0);
        config.setTag(PartySyncSnapshot.MEMBER_COMPLETED_QUESTS, counts);
        var members = new NBTTagList();
        NBTTagCompound m = new NBTTagCompound();
        m.setString("uuid", viewer.toString());
        m.setString("status", EnumPartyStatus.OWNER.name());
        members.appendTag(m);
        config.setTag("members", members);
        var push = new PartySyncReply(Status.SNAPSHOT, PartySyncPayload.of(List.of(new PartySyncEntry(9, config)), false));
        wiring.receivePush(connection, push);
        assertTrue(wiring.activeParty(viewer).isPresent());

        // Null viewer ID must fail closed and retain party state.
        wiring.removeKickedParty(connection, 9, null);
        assertTrue(wiring.activeParty(viewer).isPresent());

        wiring.removeKickedParty(connection, 9, viewer);
        assertTrue(wiring.activeParty(viewer).isEmpty());
        assertEquals(Status.NO_PARTY, wiring.status().orElseThrow());

        wiring.receivePush(connection, push);
        assertTrue(wiring.activeParty(viewer).isPresent());
        wiring.removeDeletedParty(connection, 9);
        assertTrue(wiring.activeParty(viewer).isEmpty());
        assertEquals(Status.NO_PARTY, wiring.status().orElseThrow());
    }

    @Test
    void oldConnectionCannotChangeOrCloseTheNewViewAndIntegratedLoginSendsNothing() {
        wiring.login(connection, false);
        Object next = new Object();
        wiring.login(next, false);
        wiring.accept(next, new Reply(1, snapshot(Status.SNAPSHOT, false, 1)));
        wiring.accept(connection, new Reply(2, snapshot(Status.SNAPSHOT, false, 1)));
        wiring.accept(next, new Reply(2, snapshot(Status.SNAPSHOT, false, 2)));
        wiring.close(connection);
        assertEquals(Set.of(2), wiring.entries().keySet());

        wiring.login(new Object(), true);
        assertTrue(wiring.entries().isEmpty());
        wiring.refreshWhenReady(false);
        assertEquals(2, sent.size());
        wiring.refreshWhenReady(true);
        assertEquals(3, sent.size());
    }

    @Test
    void rejectsOutOfScopeRepliesAndDuplicatesWithoutConsumingTheRequest() {
        wiring.login(connection, false);
        wiring.accept(connection, new Reply(1, snapshot(Status.SNAPSHOT, false, 1)));
        assertTrue(wiring.send(PartySyncRequest.restrictedTo(2)));
        wiring.accept(connection, new Reply(2, snapshot(Status.SNAPSHOT, true, 2, 3)));
        wiring.accept(connection, new Reply(2, snapshot(Status.SNAPSHOT, true, 2, 2)));
        wiring.accept(connection, new Reply(2, snapshot(Status.SNAPSHOT, false, 2)));
        assertEquals(Set.of(1), wiring.entries().keySet());
        wiring.accept(connection, new Reply(2, snapshot(Status.SNAPSHOT, true, 2)));
        assertEquals(Set.of(1, 2), wiring.entries().keySet());
    }

    private static PartySyncReply snapshot(Status status, boolean merge, int... ids) {
        var entries = new ArrayList<PartySyncEntry>();
        for (int id : ids) {
            var config = new NBTTagCompound();
            config.setTag(PartySyncSnapshot.MEMBER_COMPLETED_QUESTS, new NBTTagCompound());
            entries.add(new PartySyncEntry(id, config));
        }
        return new PartySyncReply(status, PartySyncPayload.of(entries, merge));
    }

    private static Set<String> wiringCalls(Class<?> type) throws IOException {
        Set<String> calls = new HashSet<>();
        try (var bytes = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor,
                                                 String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name,
                                                    String descriptor, boolean isInterface) {
                            if (opcode == Opcodes.INVOKESTATIC
                                && owner.equals(Type.getInternalName(PartySyncClientWiring.class))) {
                                calls.add(method + ":" + name);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return calls;
    }

    private static void deliver(Map<String, PacketSupplier> readers, Packet packet) {
        var vanilla = packet.toVanilla();
        assertEquals(CHANNEL, vanilla.channel);
        readers.get(CHANNEL).readPacket(PacketByteBuf.in(
            new DataInputStream(new ByteArrayInputStream(vanilla.data)))).apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, PacketSupplier previous) {
        if (previous == null) readers.remove(CHANNEL);
        else readers.put(CHANNEL, previous);
    }
}
