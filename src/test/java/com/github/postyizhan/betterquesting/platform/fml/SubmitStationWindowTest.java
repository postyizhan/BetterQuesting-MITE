package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow.OpenData;
import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow.SyncData;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubmitStationWindowTest {
    private static final UUID QUEST_ID = new UUID(0x1234L, 0x5678L);

    @Test
    void roundTripsOpenAndSyncFrames() {
        OpenData unboundOpen = new OpenData(1, -12, 64, 33, false, null, -1);
        OpenData decodedUnbound = (OpenData) roundTrip(unboundOpen);
        assertEquals(unboundOpen, decodedUnbound);

        OpenData boundOpen = new OpenData(100, 10, 70, -5, true, QUEST_ID, 3);
        OpenData decodedBound = (OpenData) roundTrip(boundOpen);
        assertEquals(boundOpen, decodedBound);

        SyncData syncUnbind = new SyncData(7, false, null, -1);
        assertEquals(syncUnbind, roundTrip(syncUnbind));

        SyncData syncBind = new SyncData(7, true, QUEST_ID, 2);
        assertEquals(syncBind, roundTrip(syncBind));
    }

    @Test
    void rejectsMissingMalformedAndOutOfRangeFrames() {
        assertNull(SubmitStationWindow.readMessage(null));
        assertNull(read());
        assertNull(read((byte) 1));
        assertNull(read((byte) 2, (byte) 1, (byte) 1));
        assertNull(read((byte) 1, (byte) 9, (byte) 1));
        assertNull(read((byte) 1, (byte) 2, (byte) 0, (byte) 0));
        assertNull(read((byte) 1, (byte) 2, (byte) 101, (byte) 0));
        assertNull(read((byte) 1, (byte) 2, (byte) 1, (byte) 2));
        assertNull(read((byte) 1, (byte) 2, (byte) 1, (byte) 0, (byte) 0));
        assertFalse(SubmitStationWindow.readMessage(
            new DataInputStream(new ByteArrayInputStream(new byte[] { 1, 2, 5, 1 }))) != null);
        // Truncated KIND_OPEN and negative taskId
        assertNull(read((byte) 1, (byte) 1, (byte) 5, (byte) 0, (byte) 0, (byte) 0));
        assertNull(read((byte) 1, (byte) 2, (byte) 5, (byte) 1,
            (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 1,
            (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 2,
            (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF));
    }

    private static SubmitStationWindow.Message roundTrip(SubmitStationWindow.Message message) {
        var vanilla = SubmitStationWindow.packetForTest(message).toVanilla();
        return SubmitStationWindow.readMessage(new DataInputStream(new ByteArrayInputStream(vanilla.data)));
    }

    private static SubmitStationWindow.Message read(byte... frame) {
        return SubmitStationWindow.readMessage(new DataInputStream(new ByteArrayInputStream(frame)));
    }
}
