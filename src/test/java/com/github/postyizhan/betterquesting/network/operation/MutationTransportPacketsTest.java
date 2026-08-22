package com.github.postyizhan.betterquesting.network.operation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.junit.jupiter.api.Test;

class MutationTransportPacketsTest {
    private static final UUID TOKEN = new UUID(11L, 12L);
    private static final String OPERATION_ID = "operation-1";
    private static final String OPERATION_TYPE = "quest/complete";

    private final List<MutationRequest> receivedRequests = new ArrayList<>();
    private final List<MutationResult> receivedResults = new ArrayList<>();

    /** The custom-payload channel name is length-limited, so both channels must stay short. */
    @Test
    void channelNamesStayWithinTheCustomPayloadNameBound() {
        assertEquals("betterquesting:mc2s", MutationTransportPackets.C2S_CHANNEL.toString());
        assertEquals("betterquesting:ms2c", MutationTransportPackets.S2C_CHANNEL.toString());
        assertTrue(MutationTransportPackets.C2S_CHANNEL.toString().length() <= 20);
        assertTrue(MutationTransportPackets.S2C_CHANNEL.toString().length() <= 20);
    }

    @Test
    void serverChannelAcceptsARequestAndHandsItToTheReceiver() {
        MutationRequest request = request();

        Packet packet = readOnServer(MutationCodec.encodeRequest(request));
        packet.apply(null);

        assertFalse(MutationTransportPackets.isRejected(packet));
        assertEquals(List.of(request), receivedRequests);
    }

    @Test
    void clientChannelAcceptsAResultAndHandsItToTheReceiver() {
        MutationResult result = MutationResult.executed(TOKEN, OPERATION_ID, new byte[] {5});

        Packet packet = readOnClient(MutationCodec.encodeResult(result));
        packet.apply(null);

        assertFalse(MutationTransportPackets.isRejected(packet));
        assertEquals(List.of(result), receivedResults);
    }

    /** Result bytes arriving on the serverbound channel must be refused before dispatch. */
    @Test
    void serverChannelRefusesResultBytes() {
        byte[] resultFrame = MutationCodec.encodeResult(
            MutationResult.executed(TOKEN, OPERATION_ID, new byte[] {5}));

        Packet packet = readOnServer(resultFrame);
        packet.apply(null);

        assertTrue(MutationTransportPackets.isRejected(packet));
        assertTrue(receivedRequests.isEmpty());
    }

    @Test
    void clientChannelRefusesRequestBytes() {
        Packet packet = readOnClient(MutationCodec.encodeRequest(request()));
        packet.apply(null);

        assertTrue(MutationTransportPackets.isRejected(packet));
        assertTrue(receivedResults.isEmpty());
    }

    /**
     * RustedIronCore replaces a null custom-payload body with an empty array before calling the
     * reader, so an empty frame is the shape a dropped payload actually takes.
     */
    @Test
    void emptyAndMalformedPayloadsAreRefused() {
        assertTrue(MutationTransportPackets.isRejected(readOnServer(new byte[0])));
        assertTrue(MutationTransportPackets.isRejected(readOnServer(new byte[] {1, 2, 3})));
        assertTrue(MutationTransportPackets.isRejected(readOnClient(new byte[0])));
    }

    @Test
    void nullBufferIsRefused() {
        MutationTransportPackets.registerServer((player, request) -> receivedRequests.add(request));
        PacketSupplier supplier = serverSupplier();

        Packet packet = supplier.readPacket(null);

        assertNotNull(packet);
        assertTrue(MutationTransportPackets.isRejected(packet));
    }

    @Test
    void overLongFramesAreRefused() {
        byte[] tooLong = new byte[MutationCodec.MAX_ENCODED_REQUEST_BYTES + 1];
        byte[] valid = MutationCodec.encodeRequest(request());
        System.arraycopy(valid, 0, tooLong, 0, valid.length);

        assertTrue(MutationTransportPackets.isRejected(readOnServer(tooLong)));
        assertTrue(receivedRequests.isEmpty());
    }

    /** RIC does not isolate apply failures, so the packet must swallow receiver exceptions. */
    @Test
    void receiverFailuresDoNotEscapeApply() {
        MutationTransportPackets.registerServer((player, request) -> {
            throw new IllegalStateException("receiver blew up");
        });
        Packet packet = serverSupplier().readPacket(
            bufferOf(MutationCodec.encodeRequest(request())));

        packet.apply(null);

        MutationTransportPackets.registerClient((player, result) -> {
            throw new Error("receiver blew up harder");
        });
        Packet resultPacket = clientSupplier().readPacket(bufferOf(MutationCodec.encodeResult(
            MutationResult.rejected(TOKEN, OPERATION_ID, MutationRejectionReason.CLOSED))));

        resultPacket.apply(null);
    }

    @Test
    void outboundPacketsCarryTheirChannelAndRoundTripThroughExtraction() {
        MutationRequest request = request();
        MutationResult result = MutationResult.duplicate(TOKEN, OPERATION_ID, new byte[] {7});

        Packet outboundRequest = MutationTransportPackets.c2s(request);
        Packet outboundResult = MutationTransportPackets.s2c(result);

        assertEquals(MutationTransportPackets.C2S_CHANNEL, outboundRequest.getChannel());
        assertEquals(MutationTransportPackets.S2C_CHANNEL, outboundResult.getChannel());
        assertEquals(request,
            MutationTransportPackets.extractRequest(outboundRequest).orElseThrow());
        assertEquals(result, MutationTransportPackets.extractResult(outboundResult).orElseThrow());
        // Extraction is direction-bound as well.
        assertTrue(MutationTransportPackets.extractResult(outboundRequest).isEmpty());
        assertTrue(MutationTransportPackets.extractRequest(outboundResult).isEmpty());
    }

    @Test
    void nullOutboundFramesBecomeRejectedPackets() {
        assertTrue(MutationTransportPackets.isRejected(MutationTransportPackets.c2s(null)));
        assertTrue(MutationTransportPackets.isRejected(MutationTransportPackets.s2c(null)));
        assertTrue(MutationTransportPackets.extractRequest(
            MutationTransportPackets.c2s(null)).isEmpty());
    }

    @Test
    void inertRegistrationStillRefusesMalformedFrames() {
        MutationTransportPackets.register();

        assertTrue(MutationTransportPackets.isRejected(
            serverSupplier().readPacket(bufferOf(new byte[] {9}))));
        // A valid frame is accepted but the inert receiver does nothing.
        serverSupplier().readPacket(bufferOf(MutationCodec.encodeRequest(request()))).apply(null);
        assertTrue(receivedRequests.isEmpty());
    }

    private Packet readOnServer(byte[] encoded) {
        MutationTransportPackets.registerServer((player, request) -> receivedRequests.add(request));
        return serverSupplier().readPacket(bufferOf(encoded));
    }

    private Packet readOnClient(byte[] encoded) {
        MutationTransportPackets.registerClient((player, result) -> receivedResults.add(result));
        return clientSupplier().readPacket(bufferOf(encoded));
    }

    private static PacketSupplier serverSupplier() {
        return PacketReader.serverReaders.get(MutationTransportPackets.C2S_CHANNEL.toString());
    }

    private static PacketSupplier clientSupplier() {
        return PacketReader.clientReaders.get(MutationTransportPackets.S2C_CHANNEL.toString());
    }

    private static PacketByteBuf bufferOf(byte[] encoded) {
        return PacketByteBuf.in(new DataInputStream(
            new ByteArrayInputStream(Arrays.copyOf(encoded, encoded.length))));
    }

    private static MutationRequest request() {
        return new MutationRequest(TOKEN, OPERATION_ID, OPERATION_TYPE, new byte[] {1, 2, 3});
    }
}
