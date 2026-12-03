package com.github.postyizhan.betterquesting.network.station;

import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload.Action;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationEditCodecTest {

    private static final UUID QUEST_ID = new UUID(0x1234_5678_9ABC_DEF0L, 0x0FED_CBA9_8765_4321L);
    private static final int TASK_ID = 7;
    private static final int POS_X = 120;
    private static final int POS_Y = -17;
    private static final int POS_Z = 2048;

    private static StationEditPayload reset() {
        return new StationEditPayload(Action.RESET, null, 0, POS_X, POS_Y, POS_Z);
    }

    private static StationEditPayload setup() {
        return new StationEditPayload(Action.SETUP, QUEST_ID, TASK_ID, POS_X, POS_Y, POS_Z);
    }

    private static NBTTagCompound resetTag() {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger(StationEditCodec.TAG_ACTION, Action.RESET.wireCode());
        raw.setInteger(StationEditCodec.TAG_TILE_POS_X, POS_X);
        raw.setInteger(StationEditCodec.TAG_TILE_POS_Y, POS_Y);
        raw.setInteger(StationEditCodec.TAG_TILE_POS_Z, POS_Z);
        return raw;
    }

    private static NBTTagCompound setupTag() {
        NBTTagCompound raw = resetTag();
        raw.setInteger(StationEditCodec.TAG_ACTION, Action.SETUP.wireCode());
        UuidValueType.QUEST.writeId(QUEST_ID, raw);
        raw.setInteger(StationEditCodec.TAG_TASK_ID, TASK_ID);
        return raw;
    }

    @Nested
    class Encode {

        @Test
        void encodeResetWritesActionAndCoordsOnly() {
            NBTTagCompound encoded = StationEditCodec.encode(reset());

            assertEquals(Action.RESET.wireCode(), encoded.getInteger(StationEditCodec.TAG_ACTION));
            assertEquals(POS_X, encoded.getInteger(StationEditCodec.TAG_TILE_POS_X));
            assertEquals(POS_Y, encoded.getInteger(StationEditCodec.TAG_TILE_POS_Y));
            assertEquals(POS_Z, encoded.getInteger(StationEditCodec.TAG_TILE_POS_Z));
            assertFalse(encoded.hasKey("questIDHigh"), "RESET must not carry the id");
            assertFalse(encoded.hasKey("questIDLow"), "RESET must not carry the id");
            assertFalse(encoded.hasKey(StationEditCodec.TAG_TASK_ID), "RESET must not carry a task id");
        }

        @Test
        void encodeSetupWritesIdAndTaskId() {
            NBTTagCompound encoded = StationEditCodec.encode(setup());

            assertEquals(Action.SETUP.wireCode(), encoded.getInteger(StationEditCodec.TAG_ACTION));
            assertEquals(4, encoded.getTag("questIDHigh").getId(), "questIDHigh must be a long tag");
            assertEquals(4, encoded.getTag("questIDLow").getId(), "questIDLow must be a long tag");
            assertEquals(QUEST_ID.getMostSignificantBits(), encoded.getLong("questIDHigh"));
            assertEquals(QUEST_ID.getLeastSignificantBits(), encoded.getLong("questIDLow"));
            assertEquals(3, encoded.getTag(StationEditCodec.TAG_TASK_ID).getId(), "taskID must be an int tag");
            assertEquals(TASK_ID, encoded.getInteger(StationEditCodec.TAG_TASK_ID));
            assertEquals(POS_X, encoded.getInteger(StationEditCodec.TAG_TILE_POS_X));
            assertEquals(POS_Y, encoded.getInteger(StationEditCodec.TAG_TILE_POS_Y));
            assertEquals(POS_Z, encoded.getInteger(StationEditCodec.TAG_TILE_POS_Z));
        }

        @Test
        void encodeNullPayloadThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> StationEditCodec.encode(null));

            assertEquals("payload", error.getMessage());
        }
    }

    @Nested
    class RoundTrip {

        @Test
        void resetRoundTrip() {
            StationEditPayload decoded = StationEditCodec.decode(StationEditCodec.encode(reset())).orElseThrow();

            assertEquals(Action.RESET, decoded.action());
            assertNull(decoded.questId());
            assertEquals(0, decoded.taskId());
            assertEquals(POS_X, decoded.x());
            assertEquals(POS_Y, decoded.y());
            assertEquals(POS_Z, decoded.z());
        }

        @Test
        void setupRoundTrip() {
            StationEditPayload decoded = StationEditCodec.decode(StationEditCodec.encode(setup())).orElseThrow();

            assertEquals(Action.SETUP, decoded.action());
            assertEquals(QUEST_ID, decoded.questId());
            assertEquals(QUEST_ID.getMostSignificantBits(), decoded.questId().getMostSignificantBits());
            assertEquals(QUEST_ID.getLeastSignificantBits(), decoded.questId().getLeastSignificantBits());
            assertEquals(TASK_ID, decoded.taskId());
            assertEquals(POS_X, decoded.x());
            assertEquals(POS_Y, decoded.y());
            assertEquals(POS_Z, decoded.z());
        }
    }

    @Nested
    class Malformed {

        @Test
        void nullPayloadIsRejected() {
            assertTrue(StationEditCodec.decode(null).isEmpty());
        }

        @Test
        void missingActionIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.removeTag(StationEditCodec.TAG_ACTION);

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void nonNumericActionIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.setString(StationEditCodec.TAG_ACTION, "1");

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void outOfRangeActionIsRejected() {
            for (int action : new int[] {-1, 2, 99}) {
                NBTTagCompound raw = setupTag();
                raw.setInteger(StationEditCodec.TAG_ACTION, action);

                assertTrue(StationEditCodec.decode(raw).isEmpty(), "action " + action);
            }
        }

        @Test
        void missingCoordinateIsRejected() {
            NBTTagCompound resetRaw = resetTag();
            resetRaw.removeTag(StationEditCodec.TAG_TILE_POS_Y);
            assertTrue(StationEditCodec.decode(resetRaw).isEmpty(), "RESET without tilePosY");

            NBTTagCompound setupRaw = setupTag();
            setupRaw.removeTag(StationEditCodec.TAG_TILE_POS_Y);
            assertTrue(StationEditCodec.decode(setupRaw).isEmpty(), "SETUP without tilePosY");
        }

        @Test
        void nonNumericCoordinateIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.setString(StationEditCodec.TAG_TILE_POS_Z, "2048");

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void setupMissingQuestIdIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.removeTag("questIDHigh");
            raw.removeTag("questIDLow");

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void setupHalfIdIsRejected() {
            NBTTagCompound onlyHigh = setupTag();
            onlyHigh.removeTag("questIDLow");
            assertTrue(StationEditCodec.decode(onlyHigh).isEmpty(), "only questIDHigh");

            NBTTagCompound onlyLow = setupTag();
            onlyLow.removeTag("questIDHigh");
            assertTrue(StationEditCodec.decode(onlyLow).isEmpty(), "only questIDLow");
        }

        @Test
        void setupMissingTaskIdIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.removeTag(StationEditCodec.TAG_TASK_ID);

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }
    }

    @Nested
    class Boundary {

        @Test
        void unknownExtraKeysAreIgnored() {
            NBTTagCompound raw = setupTag();
            raw.setString("junk", "x");
            raw.setTag("nested", new NBTTagCompound());

            StationEditPayload decoded = StationEditCodec.decode(raw).orElseThrow();

            assertEquals(Action.SETUP, decoded.action());
            assertEquals(QUEST_ID, decoded.questId());
            assertEquals(TASK_ID, decoded.taskId());
            assertEquals(POS_X, decoded.x());
            assertEquals(POS_Y, decoded.y());
            assertEquals(POS_Z, decoded.z());
        }

        @Test
        void resetIgnoresExtraneousIdFields() {
            NBTTagCompound raw = resetTag();
            UuidValueType.QUEST.writeId(QUEST_ID, raw);
            raw.setInteger(StationEditCodec.TAG_TASK_ID, TASK_ID);

            StationEditPayload decoded = StationEditCodec.decode(raw).orElseThrow();

            assertEquals(Action.RESET, decoded.action());
            assertNull(decoded.questId());
            assertEquals(0, decoded.taskId());
        }
    }

    /**
     * Cases added while resolving the review round: value-object normalization
     * and the remaining malformed numeric faces.
     */
    @Nested
    class ReviewFollowUps {

        @Test
        void constructorRejectsNullAction() {
            assertThrows(NullPointerException.class,
                    () -> new StationEditPayload(null, null, 0, POS_X, POS_Y, POS_Z));
        }

        @Test
        void constructorRejectsNullQuestIdForSetup() {
            assertThrows(NullPointerException.class,
                    () -> new StationEditPayload(Action.SETUP, null, TASK_ID, POS_X, POS_Y, POS_Z));
        }

        @Test
        void constructorNormalizesResetFields() {
            StationEditPayload payload =
                    new StationEditPayload(Action.RESET, QUEST_ID, TASK_ID, POS_X, POS_Y, POS_Z);

            assertNull(payload.questId());
            assertEquals(0, payload.taskId());
            assertEquals(POS_X, payload.x());
        }

        @Test
        void setupWithNonNumericTaskIdIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.setString(StationEditCodec.TAG_TASK_ID, "7");

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void setupWithNonNumericIdFieldIsRejected() {
            NBTTagCompound raw = setupTag();
            raw.setString("questIDHigh", "not-a-long");

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void missingXIsRejected() {
            NBTTagCompound raw = resetTag();
            raw.removeTag(StationEditCodec.TAG_TILE_POS_X);

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void missingZIsRejected() {
            NBTTagCompound raw = resetTag();
            raw.removeTag(StationEditCodec.TAG_TILE_POS_Z);

            assertTrue(StationEditCodec.decode(raw).isEmpty());
        }

        @Test
        void numericWidthsAreNarrowed() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(StationEditCodec.TAG_ACTION, Action.RESET.wireCode());
            raw.setByte(StationEditCodec.TAG_TILE_POS_X, (byte) 12);
            raw.setShort(StationEditCodec.TAG_TILE_POS_Y, (short) -300);
            raw.setLong(StationEditCodec.TAG_TILE_POS_Z, 4096L);

            StationEditPayload decoded = StationEditCodec.decode(raw).orElseThrow();

            assertEquals(12, decoded.x());
            assertEquals(-300, decoded.y());
            assertEquals(4096, decoded.z());
        }

        @Test
        void decodeDoesNotMutatePayload() {
            NBTTagCompound raw = setupTag();
            String before = raw.toString();

            StationEditCodec.decode(raw);

            assertEquals(before, raw.toString());
        }
    }
}
