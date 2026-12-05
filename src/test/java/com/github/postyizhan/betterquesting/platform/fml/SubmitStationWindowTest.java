package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import org.junit.jupiter.api.Test;

class SubmitStationWindowTest {
    @Test
    void acceptsVanillaWindowRange() {
        assertEquals(1, read((byte) 1, (byte) 1));
        assertEquals(100, read((byte) 1, (byte) 100));
    }

    @Test
    void rejectsMissingMalformedAndOutOfRangeFrames() {
        assertEquals(0, SubmitStationWindow.readWindowId(null));
        assertEquals(0, read());
        assertEquals(0, read((byte) 1));
        assertEquals(0, read((byte) 2, (byte) 1));
        assertEquals(0, read((byte) 1, (byte) 0));
        assertEquals(0, read((byte) 1, (byte) 101));
        assertEquals(0, read((byte) 1, (byte) 1, (byte) 0));
    }

    private static int read(byte... frame) {
        return SubmitStationWindow.readWindowId(new DataInputStream(new ByteArrayInputStream(frame)));
    }
}
