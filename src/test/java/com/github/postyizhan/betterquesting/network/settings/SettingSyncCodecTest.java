package com.github.postyizhan.betterquesting.network.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettingSyncCodecTest {
    private static final UUID TOKEN = new UUID(1, 2);
    private static final int HEADER_BYTES = 18;
    private static final NbtLimits TEST_LIMITS = new NbtLimits(5, 40, 20, 0, 800, 0, 0, 2048);
    private static final LoginSettingsSnapshot SETTINGS = new LoginSettingsSnapshot(
        "\0".repeat(256), 7, false, true, true, 4, 11, "😃".repeat(128), 0.125F, 1F, 5, -6);

    @Test
    void snapshotRoundTripsAllVisibleFieldsAtTheirTextLimits() {
        byte[] frame = SettingSyncCodec.encodeSnapshot(TOKEN, SETTINGS);
        assertEquals(new SettingSyncCodec.Snapshot(TOKEN, SETTINGS),
            SettingSyncCodec.decodeSnapshot(frame).orElseThrow());
    }

    @Test
    void requestRequiresTheExactReadHeaderAndRecognizesWritesWithoutParsingTheirBody() {
        assertEquals(SettingSyncCodec.Request.READ,
            SettingSyncCodec.decodeRequest(new byte[] { 1, 1 }).orElseThrow());
        assertEquals(SettingSyncCodec.Request.WRITE,
            SettingSyncCodec.decodeRequest(new byte[] { 1, 3, -1 }).orElseThrow());
        assertTrue(SettingSyncCodec.decodeRequest(null).isEmpty());
        for (byte[] invalid : new byte[][] { {}, { 1 }, { 1, 1, 0 }, { 2, 1 }, { 1, 2 }, { 1, 4 } }) {
            assertTrue(SettingSyncCodec.decodeRequest(invalid).isEmpty());
        }
    }

    @Test
    void snapshotRejectsWrongDirectionVersionTruncationAndTrailingBytes() {
        byte[] frame = SettingSyncCodec.encodeSnapshot(TOKEN, SETTINGS);
        assertTrue(SettingSyncCodec.decodeSnapshot(new byte[] { 1, 1 }).isEmpty());
        assertTrue(SettingSyncCodec.decodeSnapshot(new byte[] { 1, 4 }).isEmpty());
        assertTrue(SettingSyncCodec.decodeSnapshot(Arrays.copyOf(frame, frame.length - 1)).isEmpty());
        assertTrue(SettingSyncCodec.decodeSnapshot(Arrays.copyOf(frame, frame.length + 1)).isEmpty());
        assertTrue(SettingSyncCodec.decodeSnapshot(Arrays.copyOf(frame, 4096)).isEmpty());
        frame[0] = 2;
        assertTrue(SettingSyncCodec.decodeSnapshot(frame).isEmpty());
    }

    @Test
    void snapshotEnvelopeRejectsMissingMistypedAndExtraProperties() {
        byte[] frame = SettingSyncCodec.encodeSnapshot(TOKEN, SETTINGS);
        var envelope = BoundedNbtWireCodec.decode(
            Arrays.copyOfRange(frame, HEADER_BYTES, frame.length), TEST_LIMITS).orElseThrow();
        var properties = envelope.getCompoundTag("data").getCompoundTag("betterquesting");
        assertEquals(11, properties.getInteger("livesMax"));

        properties.removeTag("livesMax");
        assertTrue(SettingSyncCodec.decodeSnapshot(withEnvelope(frame,
            BoundedNbtWireCodec.encode(envelope, TEST_LIMITS))).isEmpty());

        properties.setString("livesMax", "11");
        assertTrue(SettingSyncCodec.decodeSnapshot(withEnvelope(frame,
            BoundedNbtWireCodec.encode(envelope, TEST_LIMITS))).isEmpty());

        properties.setInteger("livesMax", 11);
        envelope.getCompoundTag("data").setString("private", "not visible");
        assertTrue(SettingSyncCodec.decodeSnapshot(withEnvelope(frame,
            BoundedNbtWireCodec.encode(envelope, TEST_LIMITS))).isEmpty());
    }

    private static byte[] withEnvelope(byte[] frame, byte[] envelope) {
        return ByteBuffer.allocate(HEADER_BYTES + envelope.length)
            .put(frame, 0, HEADER_BYTES).put(envelope).array();
    }
}
