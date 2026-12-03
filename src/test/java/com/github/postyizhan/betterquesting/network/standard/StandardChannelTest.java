package com.github.postyizhan.betterquesting.network.standard;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StandardChannelTest {

    private static final int TAG_BYTE = 1;
    private static final int TAG_INT = 3;
    private static final int TAG_LONG = 4;
    private static final int TAG_LIST = 9;

    private static final UUID QUEST_ID = new UUID(0x1234_5678_9ABC_DEF0L, 0x0FED_CBA9_8765_4321L);

    private static NBTTagCompound score(String name, int value) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("name", name);
        entry.setInteger("score", value);
        return entry;
    }

    private static NBTTagList list(net.minecraft.NBTBase... elements) {
        NBTTagList list = new NBTTagList();
        for (net.minecraft.NBTBase element : elements) {
            list.appendTag(element);
        }
        return list;
    }

    private static NBTTagCompound rawScore(boolean merge, NBTTagList data) {
        NBTTagCompound raw = new NBTTagCompound();
        if (data != null) {
            raw.setTag(ScoreSyncCodec.TAG_DATA, data);
        }
        raw.setBoolean(ScoreSyncCodec.TAG_MERGE, merge);
        return raw;
    }

    private static NBTTagCompound click(UUID questId, int taskId) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setLong("questIDHigh", questId.getMostSignificantBits());
        raw.setLong("questIDLow", questId.getLeastSignificantBits());
        raw.setInteger(CheckboxClickCodec.TAG_TASK_ID, taskId);
        return raw;
    }

    @Nested
    class ScoreSync {

        @Test
        void roundTripPreservesOrderAndEntryFields() {
            ScoreSyncPayload original = ScoreSyncPayload.of(List.of(
                    new ScoreSyncPayload.ScoreSyncEntry(score("deaths", 3)),
                    new ScoreSyncPayload.ScoreSyncEntry(score("kills", 12)),
                    new ScoreSyncPayload.ScoreSyncEntry(score("quests", 7))), false);

            ScoreSyncPayload decoded = ScoreSyncCodec.decode(ScoreSyncCodec.encode(original)).orElseThrow();

            assertEquals(3, decoded.entries().size());
            assertEquals("deaths", decoded.entries().get(0).data().getString("name"));
            assertEquals(3, decoded.entries().get(0).data().getInteger("score"));
            assertEquals("kills", decoded.entries().get(1).data().getString("name"));
            assertEquals(12, decoded.entries().get(1).data().getInteger("score"));
            assertEquals("quests", decoded.entries().get(2).data().getString("name"));
            assertEquals(7, decoded.entries().get(2).data().getInteger("score"));
            assertFalse(decoded.merge());
        }

        @Test
        void emptyEntriesMergeTrueEncodesZeroLengthData() {
            NBTTagCompound encoded = ScoreSyncCodec.encode(ScoreSyncPayload.of(List.of(), true));

            assertTrue(encoded.hasKey(ScoreSyncCodec.TAG_DATA));
            assertEquals(TAG_LIST, encoded.getTag(ScoreSyncCodec.TAG_DATA).getId());
            assertEquals(0, encoded.getTagList(ScoreSyncCodec.TAG_DATA).tagCount());
            assertTrue(encoded.getBoolean(ScoreSyncCodec.TAG_MERGE));
            assertEquals(2, NbtCompat.sortedKeys(encoded).size());
        }

        @Test
        void ofComputesMergeFromPlayerSelected() {
            List<ScoreSyncPayload.ScoreSyncEntry> entries = List.of(
                    new ScoreSyncPayload.ScoreSyncEntry(score("kills", 1)));

            assertTrue(ScoreSyncPayload.of(entries, true).merge());
            assertFalse(ScoreSyncPayload.of(entries, false).merge());
        }

        @Test
        void fromWireKeepsWireMerge() {
            assertTrue(ScoreSyncPayload.fromWire(List.of(), true).merge());
            assertFalse(ScoreSyncPayload.fromWire(List.of(), false).merge());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> ScoreSyncCodec.encode(null));

            assertEquals("payload", error.getMessage());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(ScoreSyncCodec.decode(null).isEmpty());
        }

        @Test
        void missingMergeIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(ScoreSyncCodec.TAG_DATA, new NBTTagList());

            assertTrue(ScoreSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void mergeAsIntIsRejected() {
            NBTTagCompound raw = rawScore(true, new NBTTagList());
            raw.setInteger(ScoreSyncCodec.TAG_MERGE, 1);

            assertTrue(ScoreSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void missingDataIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setBoolean(ScoreSyncCodec.TAG_MERGE, true);

            assertTrue(ScoreSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void dataIsCompoundInsteadOfListIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(ScoreSyncCodec.TAG_DATA, new NBTTagCompound());
            raw.setBoolean(ScoreSyncCodec.TAG_MERGE, true);

            assertTrue(ScoreSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void elementIsStringIsRejected() {
            assertTrue(ScoreSyncCodec.decode(rawScore(true, list(new NBTTagString("", "x")))).isEmpty());
        }

        @Test
        void badElementAfterGoodIsRejectedAsWhole() {
            NBTTagCompound raw = rawScore(false, list(score("kills", 1), new NBTTagString("", "x")));

            assertTrue(ScoreSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void emptyCompoundElementIsAccepted() {
            ScoreSyncPayload decoded = ScoreSyncCodec.decode(rawScore(true, list(new NBTTagCompound())))
                    .orElseThrow();

            assertEquals(1, decoded.entries().size());
            assertEquals(0, NbtCompat.sortedKeys(decoded.entries().get(0).data()).size());
            assertTrue(decoded.merge());
        }

        @Test
        void entryConstructorDoesNotShareStateWithInput() {
            NBTTagCompound source = score("kills", 1);
            ScoreSyncPayload.ScoreSyncEntry entry = new ScoreSyncPayload.ScoreSyncEntry(source);
            source.setInteger("score", 99);

            assertEquals(1, entry.data().getInteger("score"));
        }

        @Test
        void entriesAccessorDoesNotShareStateWithPayload() {
            ScoreSyncPayload payload = ScoreSyncPayload.of(
                    List.of(new ScoreSyncPayload.ScoreSyncEntry(score("kills", 1))), true);

            payload.entries().get(0).data().setInteger("score", 99);

            assertEquals(1, payload.entries().get(0).data().getInteger("score"));
        }

        @Test
        void decodeDoesNotShareStateWithInput() {
            NBTTagCompound raw = rawScore(true, list(score("kills", 1)));
            ScoreSyncPayload decoded = ScoreSyncCodec.decode(raw).orElseThrow();

            NbtCompat.getCompoundAt(raw.getTagList(ScoreSyncCodec.TAG_DATA), 0).setInteger("score", 99);

            assertEquals(1, decoded.entries().get(0).data().getInteger("score"));
        }

        @Test
        void encodeOutputDoesNotShareStateWithPayload() {
            ScoreSyncPayload payload = ScoreSyncPayload.of(
                    List.of(new ScoreSyncPayload.ScoreSyncEntry(score("kills", 1))), true);
            NBTTagCompound encoded = ScoreSyncCodec.encode(payload);

            NbtCompat.getCompoundAt(encoded.getTagList(ScoreSyncCodec.TAG_DATA), 0).setInteger("score", 99);

            assertEquals(1, payload.entries().get(0).data().getInteger("score"));
        }

        @Test
        void entriesAreUnmodifiable() {
            ScoreSyncPayload payload = ScoreSyncPayload.of(List.of(), true);

            assertThrows(UnsupportedOperationException.class, () -> payload.entries().clear());
        }

        @Test
        void ofRejectsNullEntriesAndNullElement() {
            List<ScoreSyncPayload.ScoreSyncEntry> withNull = new ArrayList<>();
            withNull.add(null);

            assertThrows(NullPointerException.class, () -> ScoreSyncPayload.of(null, true));
            assertThrows(NullPointerException.class, () -> ScoreSyncPayload.of(withNull, true));
            assertThrows(NullPointerException.class, () -> new ScoreSyncPayload.ScoreSyncEntry(null));
        }

        @Test
        void decodeDoesNotMutateInput() {
            NBTTagCompound raw = rawScore(true, list(score("kills", 1), score("deaths", 2)));
            NBTTagCompound before = (NBTTagCompound) raw.copy();

            ScoreSyncCodec.decode(raw);

            assertEquals(before.toString(), raw.toString());
        }

        @Test
        void unknownOuterKeysAreIgnored() {
            NBTTagCompound raw = rawScore(false, list(score("kills", 1)));
            raw.setString("junk", "x");

            ScoreSyncPayload decoded = ScoreSyncCodec.decode(raw).orElseThrow();

            assertFalse(decoded.merge());
            assertEquals(1, decoded.entries().size());
        }
    }

    @Nested
    class Checkbox {

        @Test
        void roundTripPreservesQuestIdAndTaskId() {
            CheckboxClick decoded = CheckboxClickCodec.decode(
                    CheckboxClickCodec.encode(new CheckboxClick(QUEST_ID, 0))).orElseThrow();

            assertEquals(QUEST_ID, decoded.questId());
            assertEquals(0, decoded.taskId());
        }

        @Test
        void roundTripZeroUuid() {
            UUID zero = new UUID(0L, 0L);

            CheckboxClick decoded = CheckboxClickCodec.decode(
                    CheckboxClickCodec.encode(new CheckboxClick(zero, 5))).orElseThrow();

            assertEquals(zero, decoded.questId());
            assertEquals(5, decoded.taskId());
        }

        @Test
        void roundTripMaxTaskId() {
            CheckboxClick decoded = CheckboxClickCodec.decode(
                    CheckboxClickCodec.encode(new CheckboxClick(QUEST_ID, Integer.MAX_VALUE))).orElseThrow();

            assertEquals(QUEST_ID, decoded.questId());
            assertEquals(Integer.MAX_VALUE, decoded.taskId());
        }

        @Test
        void encodeWritesIdFieldsAsLongAndTaskIdAsInt() {
            NBTTagCompound encoded = CheckboxClickCodec.encode(new CheckboxClick(QUEST_ID, 4));

            assertEquals(TAG_LONG, encoded.getTag("questIDHigh").getId());
            assertEquals(TAG_LONG, encoded.getTag("questIDLow").getId());
            assertEquals(QUEST_ID.getMostSignificantBits(), encoded.getLong("questIDHigh"));
            assertEquals(QUEST_ID.getLeastSignificantBits(), encoded.getLong("questIDLow"));
            assertEquals(TAG_INT, encoded.getTag(CheckboxClickCodec.TAG_TASK_ID).getId());
            assertEquals(3, NbtCompat.sortedKeys(encoded).size());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> CheckboxClickCodec.encode(null));

            assertEquals("click", error.getMessage());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(CheckboxClickCodec.decode(null).isEmpty());
        }

        @Test
        void missingHighIdIsRejected() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.removeTag("questIDHigh");

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void missingLowIdIsRejected() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.removeTag("questIDLow");

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void bothIdFieldsMissingIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(CheckboxClickCodec.TAG_TASK_ID, 1);

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void nonNumericIdFieldIsRejected() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.setString("questIDLow", "not a number");

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void intIdFieldIsRejectedWithoutThrowing() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.setTag("questIDHigh", new NBTTagInt("", 5));

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void missingTaskIdIsRejected() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.removeTag(CheckboxClickCodec.TAG_TASK_ID);

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void byteTaskIdIsRejected() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.setTag(CheckboxClickCodec.TAG_TASK_ID, new NBTTagByte("", (byte) 1));

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void longTaskIdIsRejected() {
            NBTTagCompound raw = click(QUEST_ID, 1);
            raw.setTag(CheckboxClickCodec.TAG_TASK_ID, new NBTTagLong("", 1L));

            assertTrue(CheckboxClickCodec.decode(raw).isEmpty());
        }

        @Test
        void negativeTaskIdIsRejected() {
            assertTrue(CheckboxClickCodec.decode(click(QUEST_ID, -1)).isEmpty());
        }

        @Test
        void unknownKeysAreIgnored() {
            NBTTagCompound raw = click(QUEST_ID, 3);
            raw.setString("junk", "x");
            raw.setInteger("another", 7);

            CheckboxClick decoded = CheckboxClickCodec.decode(raw).orElseThrow();

            assertEquals(QUEST_ID, decoded.questId());
            assertEquals(3, decoded.taskId());
        }

        @Test
        void decodeDoesNotMutateInput() {
            NBTTagCompound raw = click(QUEST_ID, 3);
            NBTTagCompound before = (NBTTagCompound) raw.copy();

            CheckboxClickCodec.decode(raw);

            assertEquals(before.toString(), raw.toString());
        }

        @Test
        void nullQuestIdThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> new CheckboxClick(null, 0));

            assertEquals("questId", error.getMessage());
        }

        @Test
        void negativeTaskIdThrowsAtConstruction() {
            assertThrows(IllegalArgumentException.class, () -> new CheckboxClick(QUEST_ID, -1));
            assertThrows(IllegalArgumentException.class, () -> new CheckboxClick(QUEST_ID, Integer.MIN_VALUE));
        }
    }

    @Nested
    class Rules {

        @Test
        void scoreSyncMergesFollowsPlayerSelected() {
            assertTrue(StandardChannelRules.scoreSyncMerges(true));
            assertFalse(StandardChannelRules.scoreSyncMerges(false));
        }

        @Test
        void clearsBeforeApplyIsNegatedMerge() {
            assertTrue(StandardChannelRules.clearsBeforeApply(false));
            assertFalse(StandardChannelRules.clearsBeforeApply(true));
        }

        @Test
        void acceptsClickWhenAllGatesPass() {
            assertTrue(StandardChannelRules.acceptsCheckboxClick(true, true, 0));
        }

        @Test
        void acceptsClickWithMaxTaskId() {
            assertTrue(StandardChannelRules.acceptsCheckboxClick(true, true, Integer.MAX_VALUE));
        }

        @Test
        void rejectsNegativeTaskId() {
            assertFalse(StandardChannelRules.acceptsCheckboxClick(true, true, -1));
        }

        @Test
        void rejectsUnresolvedQuest() {
            assertFalse(StandardChannelRules.acceptsCheckboxClick(false, true, 0));
        }

        @Test
        void rejectsNonCheckboxTask() {
            assertFalse(StandardChannelRules.acceptsCheckboxClick(true, false, 0));
        }

        @Test
        void rejectsWhenEverythingIsFalse() {
            assertFalse(StandardChannelRules.acceptsCheckboxClick(false, false, -1));
        }
    }
}
