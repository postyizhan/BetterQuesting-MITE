package com.github.postyizhan.betterquesting.network.operation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.PacketLimits;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MutationCodecTest {
    private static final UUID TOKEN = new UUID(0x0102030405060708L, 0x090a0b0c0d0e0f10L);
    private static final String OPERATION_ID = "operation-1";
    private static final String OPERATION_TYPE = "quest/complete";

    private static final int VERSION_OFFSET = 4;
    private static final int TYPE_OFFSET = 5;
    private static final int DIRECTION_OFFSET = 6;
    private static final int OPERATION_ID_LENGTH_OFFSET = 23;

    @Test
    void requestRoundTrips() {
        MutationRequest request = new MutationRequest(
            TOKEN, OPERATION_ID, OPERATION_TYPE, new byte[] {9, 8, 7});

        MutationRequest decoded = MutationCodec.decodeRequest(
            MutationCodec.encodeRequest(request)).orElseThrow();

        assertEquals(request, decoded);
        assertEquals(TOKEN, decoded.connectionToken());
        assertEquals(OPERATION_ID, decoded.operationId());
        assertEquals(OPERATION_TYPE, decoded.operationType());
        assertArrayEquals(new byte[] {9, 8, 7}, decoded.payload());
    }

    @Test
    void everyResultShapeRoundTrips() {
        MutationResult executed = MutationResult.executed(TOKEN, OPERATION_ID, new byte[] {1});
        MutationResult duplicate = MutationResult.duplicate(TOKEN, OPERATION_ID, new byte[] {2, 3});
        MutationResult empty = MutationResult.executed(TOKEN, OPERATION_ID, new byte[0]);

        assertEquals(executed, roundTrip(executed));
        assertEquals(duplicate, roundTrip(duplicate));
        assertEquals(empty, roundTrip(empty));
        for (MutationRejectionReason reason : MutationRejectionReason.values()) {
            if (reason == MutationRejectionReason.NONE) {
                continue;
            }
            MutationResult rejected = MutationResult.rejected(TOKEN, OPERATION_ID, reason);
            assertEquals(rejected, roundTrip(rejected));
        }
    }

    /** A result frame fed to the request decoder must be refused, and the reverse. */
    @Test
    void directionIsBoundToTheDecoderSoOppositeFramesAreRefused() {
        byte[] resultFrame = MutationCodec.encodeResult(
            MutationResult.executed(TOKEN, OPERATION_ID, new byte[] {1}));
        byte[] requestFrame = MutationCodec.encodeRequest(request());

        assertTrue(MutationCodec.decodeRequest(resultFrame).isEmpty());
        assertTrue(MutationCodec.decodeResult(requestFrame).isEmpty());
    }

    @Test
    void flippingTheDirectionByteAloneIsRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        frame[DIRECTION_OFFSET] = 1;

        assertTrue(MutationCodec.decodeRequest(frame).isEmpty());
    }

    @Test
    void flippingTheTypeByteAloneIsRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        frame[TYPE_OFFSET] = 1;

        assertTrue(MutationCodec.decodeRequest(frame).isEmpty());
    }

    @Test
    void wrongMagicIsRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        frame[0] ^= 0x7f;

        assertTrue(MutationCodec.decodeRequest(frame).isEmpty());
    }

    @Test
    void unknownWireVersionIsRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        frame[VERSION_OFFSET] = (byte) (MutationProtocol.MUTATION_WIRE_VERSION + 1);

        assertTrue(MutationCodec.decodeRequest(frame).isEmpty());
    }

    @Test
    void mutationWireVersionBumpedAndLegacyFramesAreRefused() {
        byte[] requestFrame = MutationCodec.encodeRequest(request());
        byte[] resultFrame = MutationCodec.encodeResult(
            MutationResult.executed(TOKEN, OPERATION_ID, new byte[] {1}));

        assertEquals(MutationProtocol.MUTATION_WIRE_VERSION,
            Byte.toUnsignedInt(requestFrame[VERSION_OFFSET]));
        assertEquals(MutationProtocol.MUTATION_WIRE_VERSION,
            Byte.toUnsignedInt(resultFrame[VERSION_OFFSET]));

        requestFrame[VERSION_OFFSET] = 1;
        resultFrame[VERSION_OFFSET] = 1;
        assertTrue(MutationCodec.decodeRequest(requestFrame).isEmpty());
        assertTrue(MutationCodec.decodeResult(resultFrame).isEmpty());
    }

    @Test
    void nullEmptyAndTruncatedInputAreRefused() {
        assertTrue(MutationCodec.decodeRequest(null).isEmpty());
        assertTrue(MutationCodec.decodeResult(null).isEmpty());
        assertTrue(MutationCodec.decodeRequest(new byte[0]).isEmpty());
        assertTrue(MutationCodec.decodeResult(new byte[0]).isEmpty());

        byte[] frame = MutationCodec.encodeRequest(request());
        for (int length = 1; length < frame.length; length++) {
            assertTrue(MutationCodec.decodeRequest(Arrays.copyOf(frame, length)).isEmpty(),
                "truncated frame of length " + length + " must be refused");
        }
    }

    @Test
    void trailingBytesAreRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        byte[] withTrailer = Arrays.copyOf(frame, frame.length + 1);

        assertTrue(MutationCodec.decodeRequest(withTrailer).isEmpty());
    }

    @Test
    void framesLongerThanTheEncodedBoundAreRefused() {
        assertTrue(MutationCodec.decodeRequest(
            new byte[MutationCodec.MAX_ENCODED_REQUEST_BYTES + 1]).isEmpty());
        assertTrue(MutationCodec.decodeResult(
            new byte[MutationCodec.MAX_ENCODED_RESULT_BYTES + 1]).isEmpty());
    }

    @Test
    void maximumPayloadRoundTripsAndTheEncodedFrameStaysWithinTheEnvelopeBound() {
        String maxOperationId = "a".repeat(MutationProtocol.MAX_OPERATION_ID_BYTES);
        String maxOperationType = "b".repeat(MutationProtocol.MAX_OPERATION_TYPE_BYTES);
        byte[] maxPayload = new byte[MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES];
        Arrays.fill(maxPayload, (byte) 0x5a);
        MutationRequest request =
            new MutationRequest(TOKEN, maxOperationId, maxOperationType, maxPayload);

        byte[] encoded = MutationCodec.encodeRequest(request);

        assertEquals(PacketLimits.MAX_ENVELOPE_BYTES, encoded.length);
        assertEquals(MutationCodec.MAX_ENCODED_REQUEST_BYTES, encoded.length);
        assertEquals(request, MutationCodec.decodeRequest(encoded).orElseThrow());
    }

    @Test
    void payloadOneByteOverTheBoundIsRejectedByTheValueType() {
        assertThrows(IllegalArgumentException.class, () -> new MutationRequest(
            TOKEN, OPERATION_ID, OPERATION_TYPE,
            new byte[MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES + 1]));
        assertThrows(IllegalArgumentException.class, () -> MutationResult.executed(
            TOKEN, OPERATION_ID, new byte[MutationProtocol.MAX_RESULT_PAYLOAD_BYTES + 1]));
    }

    @Test
    void outOfRangeOutcomeAndReasonOrdinalsAreRefused() {
        MutationResult result = MutationResult.executed(TOKEN, OPERATION_ID, new byte[0]);
        int outcomeOffset = OPERATION_ID_LENGTH_OFFSET + Short.BYTES + OPERATION_ID.length();

        byte[] badOutcome = MutationCodec.encodeResult(result);
        badOutcome[outcomeOffset] = (byte) OperationDeduplicator.Outcome.values().length;
        assertTrue(MutationCodec.decodeResult(badOutcome).isEmpty());

        byte[] badReason = MutationCodec.encodeResult(result);
        badReason[outcomeOffset + 1] = (byte) MutationRejectionReason.values().length;
        assertTrue(MutationCodec.decodeResult(badReason).isEmpty());
    }

    /** An outcome/reason pair the value type forbids must not survive decoding either. */
    @Test
    void contradictoryOutcomeAndReasonCombinationIsRefusedOnDecode() {
        MutationResult executed = MutationResult.executed(TOKEN, OPERATION_ID, new byte[0]);
        int reasonOffset = OPERATION_ID_LENGTH_OFFSET + Short.BYTES + OPERATION_ID.length() + 1;
        byte[] frame = MutationCodec.encodeResult(executed);
        frame[reasonOffset] = (byte) MutationRejectionReason.PERMISSION_DENIED.ordinal();

        assertTrue(MutationCodec.decodeResult(frame).isEmpty());
    }

    @Test
    void nonAsciiAndInvalidIdentifierBytesAreRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        int firstIdentifierByte = OPERATION_ID_LENGTH_OFFSET + Short.BYTES;

        byte[] nonAscii = frame.clone();
        nonAscii[firstIdentifierByte] = (byte) 0x80;
        assertTrue(MutationCodec.decodeRequest(nonAscii).isEmpty());

        byte[] withSpace = frame.clone();
        withSpace[firstIdentifierByte] = (byte) ' ';
        assertTrue(MutationCodec.decodeRequest(withSpace).isEmpty());
    }

    @Test
    void zeroLengthIdentifierIsRefused() {
        byte[] frame = MutationCodec.encodeRequest(request());
        frame[OPERATION_ID_LENGTH_OFFSET] = 0;
        frame[OPERATION_ID_LENGTH_OFFSET + 1] = 0;

        assertTrue(MutationCodec.decodeRequest(frame).isEmpty());
    }

    @Test
    void identifierCharacterSetMatchesPathShapedOperationTypes() {
        assertTrue(MutationProtocol.isValidOperationType("quest/complete"));
        assertTrue(MutationProtocol.isValidOperationType("betterquesting:quest/claim"));
        assertTrue(MutationProtocol.isValidOperationId(UUID.randomUUID().toString()));
        assertFalse(MutationProtocol.isValidOperationId(""));
        assertFalse(MutationProtocol.isValidOperationId(" "));
        assertFalse(MutationProtocol.isValidOperationId("has space"));
        assertFalse(MutationProtocol.isValidOperationId("new\nline"));
        assertFalse(MutationProtocol.isValidOperationId(null));
        assertFalse(MutationProtocol.isValidOperationId(
            "a".repeat(MutationProtocol.MAX_OPERATION_ID_BYTES + 1)));
    }

    @Test
    void encodingRejectsNullFrames() {
        assertThrows(NullPointerException.class, () -> MutationCodec.encodeRequest(null));
        assertThrows(NullPointerException.class, () -> MutationCodec.encodeResult(null));
    }

    private static MutationRequest request() {
        return new MutationRequest(TOKEN, OPERATION_ID, OPERATION_TYPE, new byte[] {1, 2, 3});
    }

    private static MutationResult roundTrip(MutationResult result) {
        return MutationCodec.decodeResult(MutationCodec.encodeResult(result)).orElseThrow();
    }
}
