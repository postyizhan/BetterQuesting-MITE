package com.github.postyizhan.betterquesting.network.claim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RewardClaimCodecTest {
    private static final UUID QUEST_ID = new UUID(0x0123456789abcdefL, 0xfedcba9876543210L);

    private static final int MAGIC_OFFSET = 0;
    private static final int VERSION_OFFSET = 4;
    private static final int TYPE_OFFSET = 5;
    private static final int DIRECTION_OFFSET = 6;
    private static final int CHOICE_INDEX_OFFSET = 23;
    private static final int STATUS_OFFSET = 23;

    @Test
    void roundTripsRequestWithoutChoice() {
        assertRequestRoundTrips(QUEST_ID, -1);
    }

    @Test
    void roundTripsRequestWithFirstChoice() {
        assertRequestRoundTrips(QUEST_ID, 0);
    }

    @Test
    void roundTripsRequestWithLaterChoice() {
        assertRequestRoundTrips(QUEST_ID, 12);
    }

    @Test
    void roundTripsResultForEveryStatus() {
        for (RewardClaimStatus status : RewardClaimStatus.values()) {
            RewardClaimResult decoded = RewardClaimCodec
                .decodeResult(RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST_ID, status)))
                .orElseThrow(() -> new AssertionError("status " + status + " failed to round-trip"));

            assertEquals(QUEST_ID, decoded.questId());
            assertEquals(status, decoded.status());
        }
    }

    @Test
    void encodesRequestGoldenBytes() {
        byte[] encoded = RewardClaimCodec.encodeRequest(RewardClaimRequest.of(QUEST_ID, 12));

        assertArrayEquals(new byte[]{
            'B', 'Q', 'C', '1', 0x01, 0x00, 0x00,
            0x01, 0x23, 0x45, 0x67, (byte) 0x89, (byte) 0xab, (byte) 0xcd, (byte) 0xef,
            (byte) 0xfe, (byte) 0xdc, (byte) 0xba, (byte) 0x98, 0x76, 0x54, 0x32, 0x10,
            0x00, 0x00, 0x00, 0x0c
        }, encoded);
    }

    @Test
    void encodesResultGoldenBytes() {
        byte[] encoded = RewardClaimCodec.encodeResult(
            new RewardClaimResult(QUEST_ID, RewardClaimStatus.PARTIAL_FAILURE));

        assertArrayEquals(new byte[]{
            'B', 'Q', 'C', '1', 0x01, 0x01, 0x01,
            0x01, 0x23, 0x45, 0x67, (byte) 0x89, (byte) 0xab, (byte) 0xcd, (byte) 0xef,
            (byte) 0xfe, (byte) 0xdc, (byte) 0xba, (byte) 0x98, 0x76, 0x54, 0x32, 0x10,
            0x03
        }, encoded);
    }

    @Test
    void maxEncodedBytesMatchActualEncodingLength() {
        assertEquals(27, RewardClaimCodec.MAX_ENCODED_REQUEST_BYTES);
        assertEquals(24, RewardClaimCodec.MAX_ENCODED_RESULT_BYTES);
        assertEquals(RewardClaimCodec.MAX_ENCODED_REQUEST_BYTES,
            RewardClaimCodec.encodeRequest(RewardClaimRequest.of(QUEST_ID, -1)).length);
        assertEquals(RewardClaimCodec.MAX_ENCODED_RESULT_BYTES,
            RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST_ID, RewardClaimStatus.CLAIMED)).length);
    }

    @Test
    void failsClosedOnMalformedRequest() {
        byte[] valid = request();
        assertRequestRejected(null);
        assertRequestRejected(new byte[0]);
        assertRequestRejected(truncated(valid));
        assertRequestRejected(extended(valid));
        assertRequestRejected(withInt(valid, MAGIC_OFFSET, 0x42514330));
        assertRequestRejected(withByte(valid, VERSION_OFFSET, 2));
        assertRequestRejected(withByte(valid, TYPE_OFFSET, 1));
        assertRequestRejected(withByte(valid, DIRECTION_OFFSET, 1));
        assertRequestRejected(withInt(valid, CHOICE_INDEX_OFFSET, -2));
    }

    @Test
    void failsClosedOnMalformedResult() {
        byte[] valid = result();
        assertResultRejected(null);
        assertResultRejected(new byte[0]);
        assertResultRejected(truncated(valid));
        assertResultRejected(extended(valid));
        assertResultRejected(withInt(valid, MAGIC_OFFSET, 0x42514330));
        assertResultRejected(withByte(valid, VERSION_OFFSET, 2));
        assertResultRejected(withByte(valid, TYPE_OFFSET, 0));
        assertResultRejected(withByte(valid, DIRECTION_OFFSET, 0));
        assertResultRejected(withByte(valid, STATUS_OFFSET, 7));
        assertResultRejected(withByte(valid, STATUS_OFFSET, (byte) 0xff));
    }

    @Test
    void directionIsBoundAtMethodLevel() {
        byte[] request = request();
        byte[] result = result();

        assertTrue(RewardClaimCodec.decodeRequest(result).isEmpty());
        assertTrue(RewardClaimCodec.decodeResult(request).isEmpty());
        assertTrue(RewardClaimCodec.decodeRequest(request).isPresent());
        assertTrue(RewardClaimCodec.decodeResult(result).isPresent());
    }

    @Test
    void readOnlyChecksAreBoundToTheirOwnTypeDirectionAndLength() {
        var request = new RewardClaimCheck(QUEST_ID, -17);
        byte[] check = RewardClaimCodec.encodeCheck(request);
        assertEquals(27, check.length);
        assertEquals(request, RewardClaimCodec.decodeCheck(check).orElseThrow());
        assertTrue(RewardClaimCodec.decodeRequest(RewardClaimCodec.encodeCheck(
            new RewardClaimCheck(QUEST_ID, 42))).isEmpty());
        assertTrue(RewardClaimCodec.decodeCheck(request()).isEmpty());
        assertTrue(RewardClaimCodec.decodeCheck(withByte(check, DIRECTION_OFFSET, 1)).isEmpty());
        assertTrue(RewardClaimCodec.decodeCheck(extended(check)).isEmpty());
        for (var state : RewardClaimCheck.State.values()) {
            var result = new RewardClaimCheck.Result(request, state);
            byte[] frame = RewardClaimCodec.encodeCheckResult(result);
            assertEquals(28, frame.length);
            assertEquals(result, RewardClaimCodec.decodeCheckResult(frame).orElseThrow());
            assertTrue(RewardClaimCodec.decodeResult(frame).isEmpty());
            assertTrue(RewardClaimCodec.decodeCheckResult(withByte(frame, DIRECTION_OFFSET, 0)).isEmpty());
            assertTrue(RewardClaimCodec.decodeCheckResult(withByte(frame, 27, 6)).isEmpty());
            assertTrue(RewardClaimCodec.decodeCheckResult(extended(frame)).isEmpty());
            assertTrue(RewardClaimCodec.decodeCheckResult(truncated(frame)).isEmpty());
        }
    }

    @Test
    void statusWireCodesAreFixed() {
        assertEquals(0, RewardClaimStatus.CLAIMED.wireCode());
        assertEquals(1, RewardClaimStatus.ALREADY_CLAIMED.wireCode());
        assertEquals(2, RewardClaimStatus.NOT_CLAIMABLE.wireCode());
        assertEquals(3, RewardClaimStatus.PARTIAL_FAILURE.wireCode());
        assertEquals(4, RewardClaimStatus.REJECTED.wireCode());
        assertEquals(5, RewardClaimStatus.CHOICE_REQUIRED.wireCode());
        assertEquals(6, RewardClaimStatus.INTERRUPTED.wireCode());
        assertEquals(Optional.of(RewardClaimStatus.CLAIMED), RewardClaimStatus.fromWireCode(0));
        assertEquals(Optional.of(RewardClaimStatus.REJECTED), RewardClaimStatus.fromWireCode(4));
        assertTrue(RewardClaimStatus.fromWireCode(-1).isEmpty());
        assertTrue(RewardClaimStatus.fromWireCode(7).isEmpty());
    }

    @Test
    void selectionFrameValidatesExactLengthDirectionAndUniqueSlotIds() {
        var request = new RewardClaimRequest(QUEST_ID, Map.of(4, 1, 8, 0));
        byte[] frame = RewardClaimCodec.encodeRequest(request);
        assertEquals(request, RewardClaimCodec.decodeRequest(frame).orElseThrow());
        assertRequestRejected(truncated(frame));
        assertRequestRejected(extended(frame));
        assertRequestRejected(withByte(frame, DIRECTION_OFFSET, 1));
        assertRequestRejected(withByte(frame, 24, 0));
        assertRequestRejected(withInt(frame, 33, 4));
        assertRequestRejected(withInt(frame, 29, -1));
    }

    @Test
    void rejectsInvalidValuesAtConstruction() {
        assertThrows(NullPointerException.class, () -> RewardClaimRequest.of(null, 0));
        assertThrows(IllegalArgumentException.class, () -> RewardClaimRequest.of(QUEST_ID, -2));
        assertThrows(IllegalArgumentException.class, () -> RewardClaimRequest.of(QUEST_ID, Integer.MIN_VALUE));
        assertThrows(NullPointerException.class, () -> new RewardClaimResult(null, RewardClaimStatus.CLAIMED));
        assertThrows(NullPointerException.class, () -> new RewardClaimResult(QUEST_ID, null));
    }

    @Test
    void encodeRejectsNull() {
        assertThrows(NullPointerException.class, () -> RewardClaimCodec.encodeRequest(null));
        assertThrows(NullPointerException.class, () -> RewardClaimCodec.encodeResult(null));
    }

    private static void assertRequestRoundTrips(UUID questId, int choiceIndex) {
        RewardClaimRequest decoded = RewardClaimCodec
            .decodeRequest(RewardClaimCodec.encodeRequest(RewardClaimRequest.of(questId, choiceIndex)))
            .orElseThrow(() -> new AssertionError("choiceIndex " + choiceIndex + " failed to round-trip"));

        assertEquals(questId, decoded.questId());
        assertEquals(choiceIndex, decoded.choiceIndex());
    }

    private static void assertRequestRejected(byte[] encoded) {
        Optional<RewardClaimRequest> decoded =
            assertDoesNotThrow(() -> RewardClaimCodec.decodeRequest(encoded));
        assertTrue(decoded.isEmpty(), "request should be rejected: " + Arrays.toString(encoded));
    }

    private static void assertResultRejected(byte[] encoded) {
        Optional<RewardClaimResult> decoded =
            assertDoesNotThrow(() -> RewardClaimCodec.decodeResult(encoded));
        assertTrue(decoded.isEmpty(), "result should be rejected: " + Arrays.toString(encoded));
    }

    private static byte[] request() {
        return RewardClaimCodec.encodeRequest(RewardClaimRequest.of(QUEST_ID, 0));
    }

    private static byte[] result() {
        return RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST_ID, RewardClaimStatus.CLAIMED));
    }

    private static byte[] truncated(byte[] encoded) {
        return Arrays.copyOf(encoded, encoded.length - 1);
    }

    private static byte[] extended(byte[] encoded) {
        return Arrays.copyOf(encoded, encoded.length + 1);
    }

    private static byte[] withByte(byte[] encoded, int offset, int value) {
        byte[] copy = encoded.clone();
        copy[offset] = (byte) value;
        return copy;
    }

    private static byte[] withInt(byte[] encoded, int offset, int value) {
        byte[] copy = encoded.clone();
        ByteBuffer.wrap(copy).putInt(offset, value);
        return copy;
    }
}
