package com.github.postyizhan.betterquesting.network.questsync;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.Packet250CustomPayload;
import org.junit.jupiter.api.Test;

class QuestSyncTransportPacketsTest {
    private static final String C2S_KEY = "betterquesting:qreq";
    private static final String S2C_KEY = "betterquesting:qsync";
    private static final UUID ID_A = new UUID(11L, 1001L);
    private static final UUID ID_B = new UUID(-22L, 1002L);

    private final List<QuestSyncRequest> receivedRequests = new ArrayList<>();
    private final List<QuestingFragment> receivedFragments = new ArrayList<>();

    /** 上游的 betterquesting:quest_sync 有 24 字符，超过 1.6.4 接收侧上限，必须换短名。 */
    @Test
    void channelNamesStayWithinTheCustomPayloadNameBound() {
        assertEquals(C2S_KEY, QuestSyncTransportPackets.C2S_CHANNEL.toString());
        assertEquals(S2C_KEY, QuestSyncTransportPackets.S2C_CHANNEL.toString());
        assertEquals(19, QuestSyncTransportPackets.C2S_CHANNEL.toString().length());
        assertEquals(20, QuestSyncTransportPackets.S2C_CHANNEL.toString().length());
    }

    @Test
    void registerServerOnlyTouchesTheServerboundChannel() {
        PacketReader.serverReaders.remove(S2C_KEY);
        PacketReader.clientReaders.remove(C2S_KEY);

        QuestSyncTransportPackets.registerServer((player, request) -> { });

        assertTrue(PacketReader.serverReaders.containsKey(C2S_KEY));
        assertFalse(PacketReader.serverReaders.containsKey(S2C_KEY));
        assertFalse(PacketReader.clientReaders.containsKey(C2S_KEY));
    }

    @Test
    void registerClientOnlyTouchesTheClientboundChannel() {
        PacketReader.clientReaders.remove(C2S_KEY);
        PacketReader.serverReaders.remove(S2C_KEY);

        QuestSyncTransportPackets.registerClient((player, fragment) -> { });

        assertTrue(PacketReader.clientReaders.containsKey(S2C_KEY));
        assertFalse(PacketReader.clientReaders.containsKey(C2S_KEY));
        assertFalse(PacketReader.serverReaders.containsKey(S2C_KEY));
    }

    @Test
    void registerRegistersBothDirections() {
        PacketReader.serverReaders.remove(C2S_KEY);
        PacketReader.clientReaders.remove(S2C_KEY);

        QuestSyncTransportPackets.register();

        assertTrue(PacketReader.serverReaders.containsKey(C2S_KEY));
        assertTrue(PacketReader.clientReaders.containsKey(S2C_KEY));
        assertFalse(QuestSyncTransportPackets.isRejected(
            serverSupplier().readPacket(bufferOf(requestBytes(request())))));
        assertTrue(QuestSyncTransportPackets.isRejected(
            serverSupplier().readPacket(bufferOf(new byte[] {9}))));
        assertTrue(QuestSyncTransportPackets.isRejected(
            clientSupplier().readPacket(bufferOf(new byte[] {9}))));
    }

    @Test
    void serverSupplierHandsAnInboundRequestToTheReceiver() {
        QuestSyncRequest request = request();

        Packet packet = readOnServer(requestBytes(request));
        packet.apply(null);

        assertFalse(QuestSyncTransportPackets.isRejected(packet));
        assertEquals(1, receivedRequests.size());
        assertSameRequest(request, receivedRequests.get(0));
    }

    @Test
    void serverSupplierKeepsAnExplicitEmptyRestrictionApartFromEverything() {
        QuestSyncRequest request = new QuestSyncRequest(true, true, List.of(), true);

        Packet packet = readOnServer(requestBytes(request));
        packet.apply(null);

        assertFalse(QuestSyncTransportPackets.isRejected(packet));
        assertSameRequest(request, receivedRequests.get(0));
        assertFalse(receivedRequests.get(0).requestsEverything());
    }

    @Test
    void clientSupplierDeliversASingleFragmentTransfer() {
        QuestSyncPayload payload = smallPayload();
        List<Packet> outbound = QuestSyncTransportPackets.s2c(payload);

        assertEquals(1, outbound.size());
        Packet inbound = readOnClient(packetBytes(outbound.get(0)));
        inbound.apply(null);

        assertFalse(QuestSyncTransportPackets.isRejected(inbound));
        assertEquals(1, receivedFragments.size());
        assertEquals(1, receivedFragments.get(0).fragmentCount());
        assertEquals(0, receivedFragments.get(0).fragmentIndex());
        assertArrayEquals(payloadBytes(payload), receivedFragments.get(0).bytes());
    }

    @Test
    void multiFragmentTransferReassemblesBackIntoTheOriginalPayload() {
        QuestSyncPayload payload = largePayload();
        byte[] wire = payloadBytes(payload);
        assertTrue(wire.length > QuestSyncTransportPackets.MAX_FRAGMENT_BYTES);

        List<Packet> outbound = QuestSyncTransportPackets.s2c(payload);
        int expectedFragments = 1 + (wire.length - 1) / QuestSyncTransportPackets.MAX_FRAGMENT_BYTES;
        assertEquals(expectedFragments, outbound.size());

        long transferId = QuestSyncTransportPackets.extractFragment(outbound.get(0)).orElseThrow().transferId();
        BoundedFragmentAssembler assembler = new BoundedFragmentAssembler(QuestSyncTransportPackets.FRAGMENT_LIMITS);
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        byte[] assembled = null;
        for (int index = 0; index < outbound.size(); index++) {
            Packet inbound = readOnClient(packetBytes(outbound.get(index)));
            inbound.apply(null);

            assertFalse(QuestSyncTransportPackets.isRejected(inbound));
            assertTrue(packetBytes(inbound).length <= QuestSyncTransportPackets.FRAGMENT_CODEC.maxEncodedBytes());
            QuestingFragment delivered = receivedFragments.get(index);
            assertEquals(transferId, delivered.transferId());
            assertEquals(index, delivered.fragmentIndex());
            assertEquals(outbound.size(), delivered.fragmentCount());
            BoundedFragmentAssembler.Result result = assembler.accept(delivered, index);
            if (index == outbound.size() - 1) {
                assertTrue(result.isCompleted());
            } else {
                assertEquals(BoundedFragmentAssembler.Outcome.ACCEPTED, result.outcome());
            }
            joined.writeBytes(delivered.bytes());
            assembled = result.payload().orElse(null);
        }

        assertArrayEquals(wire, joined.toByteArray());
        assertNotNull(assembled);
        assertArrayEquals(wire, assembled);
        QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(BoundedNbtWireCodec.decode(
            assembled, QuestSyncTransportPackets.PAYLOAD_LIMITS).orElseThrow()).orElseThrow();
        assertEquals(payload.merge(), decoded.merge());
        assertEquals(payload.resetCompletion(), decoded.resetCompletion());
        assertEquals(payload.entries().size(), decoded.entries().size());
        assertEquals(ID_A, decoded.entries().get(0).questId());
        assertArrayEquals(payload.entries().get(0).config().getByteArray("blob"),
            decoded.entries().get(0).config().getByteArray("blob"));
        assertEquals(payload.entries().get(0).config().getString("name"),
            decoded.entries().get(0).config().getString("name"));
    }

    @Test
    void transferIdsIncreaseMonotonically() {
        long first = QuestSyncTransportPackets.extractFragment(
            QuestSyncTransportPackets.s2c(smallPayload()).get(0)).orElseThrow().transferId();
        long second = QuestSyncTransportPackets.extractFragment(
            QuestSyncTransportPackets.s2c(smallPayload()).get(0)).orElseThrow().transferId();

        assertEquals(first + 1, second);
        assertTrue(first >= 1L);
    }

    @Test
    void clientChannelRefusesRequestBytes() {
        byte[] frame = requestBytes(request());

        Packet packet = readOnClient(frame);
        packet.apply(null);

        assertTrue(QuestSyncTransportPackets.isRejected(packet));
        assertTrue(receivedFragments.isEmpty());
    }

    @Test
    void serverChannelRefusesFragmentBytes() {
        byte[] frame = packetBytes(QuestSyncTransportPackets.s2c(smallPayload()).get(0));

        Packet packet = readOnServer(frame);
        packet.apply(null);

        assertTrue(QuestSyncTransportPackets.isRejected(packet));
        assertTrue(receivedRequests.isEmpty());
    }

    @Test
    void emptyAndMalformedPayloadsAreRefused() {
        assertTrue(QuestSyncTransportPackets.isRejected(readOnServer(new byte[0])));
        assertTrue(QuestSyncTransportPackets.isRejected(readOnServer(new byte[] {1, 2, 3})));
        assertTrue(QuestSyncTransportPackets.isRejected(readOnClient(new byte[0])));
        assertTrue(QuestSyncTransportPackets.isRejected(readOnClient(new byte[] {1, 2, 3})));
    }

    /**
     * 入站超长必须拒绝，而不是截断。两种形态都测：
     * 一是远超上限的帧（尾部补零），
     * 二是一个「前 MAX 字节是完整合法请求、再多挂一个字节」的帧——如果 reader 是截断到上限
     * 而不是拒绝，这一帧会被当成合法请求送进 receiver。
     */
    @Test
    void overLongFramesAreRefusedRatherThanTruncated() {
        byte[] validFragment = packetBytes(QuestSyncTransportPackets.s2c(smallPayload()).get(0));

        assertTrue(QuestSyncTransportPackets.isRejected(readOnServer(
            Arrays.copyOf(requestBytes(request()), QuestSyncTransportPackets.MAX_REQUEST_BYTES + 1))));
        assertTrue(receivedRequests.isEmpty());
        assertTrue(QuestSyncTransportPackets.isRejected(readOnClient(
            Arrays.copyOf(validFragment, QuestSyncTransportPackets.FRAGMENT_CODEC.maxEncodedBytes() + 1))));
        assertTrue(receivedFragments.isEmpty());

        // 一条正好压到 MAX_REQUEST_BYTES 的合法请求必须被接受并送达；再多挂一个字节则必须拒绝——
        // 如果 reader 是截断到上限而不是拒绝，这个多一字节的帧会被当成合法请求送进 receiver。
        byte[] exact = exactLimitRequestBytes();
        Packet exactPacket = readOnServer(exact);
        assertFalse(QuestSyncTransportPackets.isRejected(exactPacket));
        exactPacket.apply(null);
        assertEquals(1, receivedRequests.size());

        Packet oneOver = readOnServer(Arrays.copyOf(exact, exact.length + 1));
        assertTrue(QuestSyncTransportPackets.isRejected(oneOver));
        oneOver.apply(null);
        assertEquals(1, receivedRequests.size());
    }

    @Test
    void nullBufferIsRefused() {
        QuestSyncTransportPackets.registerServer((player, request) -> receivedRequests.add(request));
        QuestSyncTransportPackets.registerClient((player, fragment) -> receivedFragments.add(fragment));

        assertTrue(QuestSyncTransportPackets.isRejected(serverSupplier().readPacket(null)));
        assertTrue(QuestSyncTransportPackets.isRejected(clientSupplier().readPacket(null)));
    }

    @Test
    void nullOutboundFramesAreRejectedOrSendNothing() {
        assertTrue(QuestSyncTransportPackets.isRejected(QuestSyncTransportPackets.c2s(null)));
        assertTrue(QuestSyncTransportPackets.s2c(null).isEmpty());
        assertTrue(QuestSyncTransportPackets.extractRequest(QuestSyncTransportPackets.c2s(null)).isEmpty());
    }

    @Test
    void oversizedOutboundFramesAreRejectedOrSendNothing() {
        // 744 个 id 是能装进单包的第一档超限（见 exactLimitRequestBytes 的实测数字）。
        assertTrue(QuestSyncTransportPackets.isRejected(QuestSyncTransportPackets.c2s(
            new QuestSyncRequest(true, true, idList(744)))));
        // 远超 listItems 上限。
        assertTrue(QuestSyncTransportPackets.isRejected(QuestSyncTransportPackets.c2s(
            new QuestSyncRequest(true, true, idList(
                QuestSyncTransportPackets.REQUEST_LIMITS.maxListItems() + 1)))));
        // 单个 byte array 超过 PAYLOAD_LIMITS 的数组上限。
        assertTrue(QuestSyncTransportPackets.s2c(overLargePayload()).isEmpty());
        // 超过整条回包的字节上限。
        assertTrue(QuestSyncTransportPackets.s2c(overTransferPayload()).isEmpty());
    }

    @Test
    void receiverFailuresDoNotEscapeApply() {
        QuestSyncTransportPackets.registerServer((player, request) -> {
            throw new IllegalStateException("receiver blew up");
        });
        Packet requestPacket = serverSupplier().readPacket(bufferOf(requestBytes(request())));

        assertDoesNotThrow(() -> requestPacket.apply(null));

        QuestSyncTransportPackets.registerClient((player, fragment) -> {
            throw new Error("receiver blew up harder");
        });
        Packet fragmentPacket = clientSupplier().readPacket(bufferOf(packetBytes(
            QuestSyncTransportPackets.s2c(smallPayload()).get(0))));

        assertDoesNotThrow(() -> fragmentPacket.apply(null));
    }

    @Test
    void extractionIsDirectionBoundAndSkipsRejectedPackets() {
        Packet outboundRequest = QuestSyncTransportPackets.c2s(request());
        Packet outboundFragment = QuestSyncTransportPackets.s2c(smallPayload()).get(0);

        assertEquals(QuestSyncTransportPackets.C2S_CHANNEL, outboundRequest.getChannel());
        assertEquals(QuestSyncTransportPackets.S2C_CHANNEL, outboundFragment.getChannel());
        assertSameRequest(request(), QuestSyncTransportPackets.extractRequest(outboundRequest).orElseThrow());
        QuestingFragment fragment = QuestSyncTransportPackets.extractFragment(outboundFragment).orElseThrow();
        assertEquals(1, fragment.fragmentCount());
        assertArrayEquals(payloadBytes(smallPayload()), fragment.bytes());
        assertTrue(QuestSyncTransportPackets.extractFragment(outboundRequest).isEmpty());
        assertTrue(QuestSyncTransportPackets.extractRequest(outboundFragment).isEmpty());
        assertTrue(QuestSyncTransportPackets.extractRequest(
            QuestSyncTransportPackets.c2s(null)).isEmpty());
        assertTrue(QuestSyncTransportPackets.extractFragment(
            QuestSyncTransportPackets.c2s(null)).isEmpty());
    }

    @Test
    void reregisteringTheServerReaderReplacesItWithoutThrowing() {
        List<QuestSyncRequest> first = new ArrayList<>();
        List<QuestSyncRequest> second = new ArrayList<>();
        QuestSyncTransportPackets.registerServer((player, request) -> first.add(request));
        PacketSupplier firstSupplier = PacketReader.serverReaders.get(C2S_KEY);

        assertDoesNotThrow(() ->
            QuestSyncTransportPackets.registerServer((player, request) -> second.add(request)));
        PacketSupplier replacement = PacketReader.serverReaders.get(C2S_KEY);

        assertNotSame(firstSupplier, replacement);
        replacement.readPacket(bufferOf(requestBytes(request()))).apply(null);

        assertTrue(first.isEmpty());
        assertEquals(1, second.size());
    }

    @Test
    void rejectedPacketsStayInertAndWriteNothing() {
        Packet rejectedRequest = QuestSyncTransportPackets.c2s(null);

        assertTrue(QuestSyncTransportPackets.isRejected(rejectedRequest));
        assertDoesNotThrow(() -> rejectedRequest.apply(null));
        assertEquals(0, packetBytes(rejectedRequest).length);
    }

    private static byte[] requestBytes(QuestSyncRequest request) {
        return BoundedNbtWireCodec.encode(
            QuestSyncRequestCodec.encode(request), QuestSyncTransportPackets.REQUEST_LIMITS);
    }

    private static byte[] payloadBytes(QuestSyncPayload payload) {
        return BoundedNbtWireCodec.encode(
            QuestSyncPayloadCodec.encode(payload), QuestSyncTransportPackets.PAYLOAD_LIMITS);
    }

    /**
     * 一条线上编码后<b>正好</b> {@code MAX_REQUEST_BYTES} 字节的合法请求，用于精确压线。
     *
     * <p>构造是实测得出的：请求基线 32 字节，{@code requestIDs} 列表头 18 字节，之后每个 id 元素
     * 44 字节，所以 743 个 id 编码后是 32742 字节；再加一个 16 字符、被 codec 忽略的字符串键
     * {@code "pad"}（3 字节头 + 2 字节长度 + 16）正好补到 32766。</p>
     */
    private static byte[] exactLimitRequestBytes() {
        NBTTagCompound raw = QuestSyncRequestCodec.encode(
            new QuestSyncRequest(true, true, idList(743)));
        raw.setString("pad", "x".repeat(16));
        byte[] encoded = BoundedNbtWireCodec.encode(raw, QuestSyncTransportPackets.REQUEST_LIMITS);
        assertEquals(QuestSyncTransportPackets.MAX_REQUEST_BYTES, encoded.length);
        return encoded;
    }

    private static List<UUID> idList(int count) {
        List<UUID> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            ids.add(new UUID(index, index));
        }
        return ids;
    }

    private static NBTTagCompound compound(String key, int value) {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setInteger(key, value);
        return compound;
    }

    private static QuestSyncPayload smallPayload() {
        return QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(ID_A, compound("c", 1), null)), true, false);
    }

    private static QuestSyncPayload largePayload() {
        NBTTagCompound config = new NBTTagCompound();
        config.setString("name", "x".repeat(32_767));
        config.setByteArray("blob", new byte[70_000]);
        return QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(ID_A, config, null)), true, false);
    }

    private static QuestSyncPayload overLargePayload() {
        NBTTagCompound config = new NBTTagCompound();
        config.setByteArray("blob", new byte[QuestSyncTransportPackets.PAYLOAD_LIMITS.maxByteArrayLength() + 1]);
        return QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(ID_A, config, null)), true, false);
    }

    /** 每个 byte array 都在数组上限内，但加起来超过 {@code MAX_TRANSFER_BYTES}。 */
    private static QuestSyncPayload overTransferPayload() {
        int chunk = QuestSyncTransportPackets.PAYLOAD_LIMITS.maxByteArrayLength();
        List<QuestSyncEntry> entries = new ArrayList<>();
        for (int index = 0; index * (chunk + 8) <= QuestSyncTransportPackets.MAX_TRANSFER_BYTES + chunk; index++) {
            NBTTagCompound config = new NBTTagCompound();
            config.setByteArray("blob", new byte[chunk]);
            entries.add(new QuestSyncEntry(new UUID(index, index), config, null));
        }
        return QuestSyncPayload.fromWire(entries, true, false);
    }

    private static QuestSyncRequest request() {
        return new QuestSyncRequest(true, false, List.of(ID_B, ID_A));
    }

    private Packet readOnServer(byte[] encoded) {
        QuestSyncTransportPackets.registerServer((player, request) -> receivedRequests.add(request));
        return serverSupplier().readPacket(bufferOf(encoded));
    }

    private Packet readOnClient(byte[] encoded) {
        QuestSyncTransportPackets.registerClient((player, fragment) -> receivedFragments.add(fragment));
        return clientSupplier().readPacket(bufferOf(encoded));
    }

    private static PacketSupplier serverSupplier() {
        PacketSupplier supplier = PacketReader.serverReaders.get(C2S_KEY);
        assertNotNull(supplier, "server reader is not registered");
        return supplier;
    }

    private static PacketSupplier clientSupplier() {
        PacketSupplier supplier = PacketReader.clientReaders.get(S2C_KEY);
        assertNotNull(supplier, "client reader is not registered");
        return supplier;
    }

    private static PacketByteBuf bufferOf(byte[] encoded) {
        return PacketByteBuf.in(new DataInputStream(
            new ByteArrayInputStream(Arrays.copyOf(encoded, encoded.length))));
    }

    private static byte[] packetBytes(Packet packet) {
        Packet250CustomPayload vanilla = packet.toVanilla();
        return vanilla.data;
    }

    private static void assertSameRequest(QuestSyncRequest expected, QuestSyncRequest actual) {
        assertEquals(expected.getConfig(), actual.getConfig());
        assertEquals(expected.getProgress(), actual.getProgress());
        assertEquals(expected.requestIds(), actual.requestIds());
        assertEquals(expected.idsSpecified(), actual.idsSpecified());
    }
}
