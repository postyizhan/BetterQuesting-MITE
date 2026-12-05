package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.party.InviteSyncMessage;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.platform.fml.mixin.client.NetClientHandlerLoginSyncMixin;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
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
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

class InviteSyncClientWiringTest {
    private static final String CHANNEL = "betterquesting:invite_sync";
    private static final UUID VIEWER = new UUID(0, 1);
    private static final UUID OTHER = new UUID(0, 2);
    private final Object connection = new Object();
    private final List<Packet> sent = new ArrayList<>();
    private final InviteSyncClientWiring wiring = new InviteSyncClientWiring(sent::add);

    @Test
    void productionRegistersTheClientReader() {
        var previous = PacketReader.clientReaders.remove(CHANNEL);
        try {
            InviteSyncClientWiring.registerReader();
            assertNotNull(PacketReader.clientReaders.get(CHANNEL));
        } finally {
            restore(PacketReader.clientReaders, previous);
        }
    }

    @Test
    void clientEntrypointAndConnectionHooksCallInviteWiring() throws IOException {
        assertEquals(Set.of("onInitializeClient:registerReader"), wiringCalls(BetterQuestingClientMod.class));
        assertEquals(Set.of("betterquesting$onLogin:onLogin", "terminate:onTerminal"),
            wiringCalls(NetClientHandlerLoginSyncMixin.class));
    }

    @Test
    void registeredPushAppliesOnlyToConnectionMemoryBeforeAckAndDisconnectClearsIt() {
        var oldServer = PacketReader.serverReaders.get(CHANNEL);
        var oldClient = PacketReader.clientReaders.get(CHANNEL);
        var localBook = PartyManager.INSTANCE.invitations();
        var localBefore = localBook.writeToNBT(new NBTTagList(), null);
        var requests = new ArrayList<Request>();
        var observedAtAck = new ArrayList<Map<Integer, Long>>();
        var client = new InviteSyncClientWiring(packet -> deliver(PacketReader.serverReaders, packet));
        try {
            client.login(connection);
            InviteSyncTransportPackets.registerServer((ignored, request) -> {
                requests.add(request);
                observedAtAck.add(client.inbox());
            }, ignored -> {});
            InviteSyncTransportPackets.registerClient((ignored, reply) -> client.receive(connection, VIEWER, reply));

            deliver(PacketReader.clientReaders, InviteSyncTransportPackets.update(1, Status.INBOX, inbox(17)));
            assertEquals(Map.of(17, 23L), client.inbox());
            deliver(PacketReader.clientReaders,
                InviteSyncTransportPackets.update(2, Status.EXPIRED, InviteSyncMessage.revoked(17)));
            assertEquals(List.of(Request.ack(1), Request.ack(2)), requests);
            assertEquals(List.of(Map.of(17, 23L), Map.of()), observedAtAck);

            deliver(PacketReader.clientReaders, InviteSyncTransportPackets.update(3, Status.INBOX, inbox(18)));
            assertEquals(Map.of(18, 23L), client.inbox());
            client.close(connection);
            assertTrue(client.inbox().isEmpty());
            assertFalse(client.send(id -> Request.accept(id, 18)));
            deliver(PacketReader.clientReaders, InviteSyncTransportPackets.update(4, Status.INBOX, inbox(19)));
            assertTrue(client.inbox().isEmpty());
            assertEquals(List.of(Request.ack(1), Request.ack(2), Request.ack(3)), requests);
            assertEquals(localBefore, localBook.writeToNBT(new NBTTagList(), null));
        } finally {
            restore(PacketReader.serverReaders, oldServer);
            restore(PacketReader.clientReaders, oldClient);
        }
    }

    @Test
    void staleConnectionsAndReplayCannotOverwriteOrAcknowledgeTheCurrentInbox() {
        wiring.login(connection);
        wiring.receive(connection, VIEWER, new Reply(1, Status.INBOX, inbox(10)));

        Object current = new Object();
        wiring.login(current);
        wiring.receive(current, VIEWER, new Reply(5, Status.INBOX, inbox(17)));
        wiring.receive(connection, VIEWER, new Reply(6, Status.INBOX, inbox(18)));
        wiring.receive(current, VIEWER, new Reply(4, Status.INBOX, inbox(19)));
        wiring.close(connection);

        assertEquals(2, sent.size());
        assertEquals(Map.of(17, 23L), wiring.inbox());
    }

    @Test
    void replyIdsTrackOperationsAndAckResultsCannotReplaceTheLastResult() {
        wiring.login(connection);
        assertTrue(wiring.send(id -> Request.accept(id, 17)));
        wiring.receive(connection, VIEWER, new Reply(3, Status.DECLINED, null));
        assertTrue(wiring.result().isEmpty());
        wiring.receive(connection, VIEWER, new Reply(1, Status.ACKNOWLEDGED, null));
        assertTrue(wiring.result().isEmpty());
        wiring.receive(connection, VIEWER, new Reply(1, Status.ACCEPTED, null));
        assertEquals(new Reply(1, Status.ACCEPTED, null), wiring.result().orElseThrow());
        wiring.close(connection);
        assertTrue(wiring.result().isEmpty());
    }

    private static InviteSyncMessage inbox(int partyId) {
        var book = new PartyInvitations(() -> 20L);
        book.postInvite(VIEWER, partyId, 3, (id, player) -> PartyInvitations.Membership.of(null));
        book.postInvite(OTHER, 22, 3, (id, player) -> PartyInvitations.Membership.of(null));
        return InviteSyncMessage.inbox(book.writeToNBT(new NBTTagList(), null));
    }

    private static void deliver(Map<String, PacketSupplier> readers, Packet packet) {
        var vanilla = packet.toVanilla();
        assertEquals(CHANNEL, vanilla.channel);
        readers.get(CHANNEL).readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(vanilla.data))))
            .apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, PacketSupplier previous) {
        if (previous == null) readers.remove(CHANNEL);
        else readers.put(CHANNEL, previous);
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
                            if (opcode == Opcodes.INVOKESTATIC
                                && owner.equals(Type.getInternalName(InviteSyncClientWiring.class))) {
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
