package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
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

class QuestSyncPayloadTest {

    private static final int TAG_BYTE = 1;
    private static final int TAG_LONG = 4;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    private static final UUID ID_A = new UUID(1L, 1001L);
    private static final UUID ID_B = new UUID(-2L, 1002L);
    private static final UUID ID_C = new UUID(Long.MIN_VALUE, Long.MAX_VALUE);

    private static NBTTagCompound compound(String key, int value) {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setInteger(key, value);
        return compound;
    }

    private static NBTTagList list(NBTBase... elements) {
        NBTTagList list = new NBTTagList();
        for (NBTBase element : elements) {
            list.appendTag(element);
        }
        return list;
    }

    private static NBTTagCompound element(UUID questId, NBTTagCompound config, NBTTagCompound progress) {
        NBTTagCompound element = new NBTTagCompound();
        UuidValueType.QUEST.writeId(questId, element);
        if (config != null) {
            element.setTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG, config);
        }
        if (progress != null) {
            element.setTag(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS, progress);
        }
        return element;
    }

    private static NBTTagCompound rawPayload(boolean merge, boolean resetCompletion, NBTTagList data) {
        NBTTagCompound raw = new NBTTagCompound();
        if (data != null) {
            raw.setTag(QuestSyncPayloadCodec.TAG_QUEST_LIST, data);
        }
        raw.setBoolean(QuestSyncPayloadCodec.TAG_MERGE, merge);
        raw.setBoolean(QuestSyncPayloadCodec.TAG_RESET_COMPLETION, resetCompletion);
        return raw;
    }

    @Nested
    class Encode {

        @Test
        void encodeAlwaysWritesThreeKeys() {
            NBTTagCompound encoded = QuestSyncPayloadCodec.encode(QuestSyncPayload.of(List.of(), true, false, true));

            assertTrue(encoded.hasKey(QuestSyncPayloadCodec.TAG_QUEST_LIST));
            assertTrue(encoded.hasKey(QuestSyncPayloadCodec.TAG_MERGE));
            assertTrue(encoded.hasKey(QuestSyncPayloadCodec.TAG_RESET_COMPLETION));
            assertEquals(TAG_LIST, encoded.getTag(QuestSyncPayloadCodec.TAG_QUEST_LIST).getId());
            assertEquals(TAG_BYTE, encoded.getTag(QuestSyncPayloadCodec.TAG_MERGE).getId());
            assertEquals(TAG_BYTE, encoded.getTag(QuestSyncPayloadCodec.TAG_RESET_COMPLETION).getId());
            assertFalse(encoded.getBoolean(QuestSyncPayloadCodec.TAG_MERGE));
            assertTrue(encoded.getBoolean(QuestSyncPayloadCodec.TAG_RESET_COMPLETION));
            assertEquals(3, NbtCompat.sortedKeys(encoded).size());
        }

        @Test
        void encodeOmitsAbsentCompounds() {
            NBTTagCompound encoded = QuestSyncPayloadCodec.encode(QuestSyncPayload.of(
                    List.of(new QuestSyncEntry(ID_A, compound("c", 1), null)), false, false, false));

            NBTTagCompound element = compoundAt(encoded.getTagList(QuestSyncPayloadCodec.TAG_QUEST_LIST), 0);
            assertEquals(ID_A, UuidValueType.QUEST.readId(element));
            assertEquals(TAG_LONG, element.getTag("questIDHigh").getId());
            assertEquals(TAG_LONG, element.getTag("questIDLow").getId());
            assertEquals(TAG_COMPOUND, element.getTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG).getId());
            assertFalse(element.hasKey(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS));
            assertEquals(3, NbtCompat.sortedKeys(element).size());
        }

        @Test
        void roundTripConfigOnly() {
            QuestSyncPayload original = QuestSyncPayload.of(
                    List.of(new QuestSyncEntry(ID_A, compound("c", 1), null)), true, false, false);

            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(QuestSyncPayloadCodec.encode(original)).orElseThrow();

            assertEquals(1, decoded.entries().size());
            assertEquals(ID_A, decoded.entries().get(0).questId());
            assertTrue(decoded.entries().get(0).hasConfig());
            assertEquals(1, decoded.entries().get(0).config().getInteger("c"));
            assertFalse(decoded.entries().get(0).hasProgress());
            assertNull(decoded.entries().get(0).progress());
            assertFalse(decoded.merge());
            assertFalse(decoded.resetCompletion());
        }

        @Test
        void roundTripProgressOnly() {
            QuestSyncPayload original = QuestSyncPayload.of(
                    List.of(new QuestSyncEntry(ID_B, null, compound("p", 2))), false, true, true);

            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(QuestSyncPayloadCodec.encode(original)).orElseThrow();

            assertEquals(1, decoded.entries().size());
            assertEquals(ID_B, decoded.entries().get(0).questId());
            assertFalse(decoded.entries().get(0).hasConfig());
            assertNull(decoded.entries().get(0).config());
            assertTrue(decoded.entries().get(0).hasProgress());
            assertEquals(2, decoded.entries().get(0).progress().getInteger("p"));
            assertTrue(decoded.merge());
            assertTrue(decoded.resetCompletion());
        }

        @Test
        void roundTripConfigAndProgressPreservingOrderAndExtremeIds() {
            QuestSyncPayload original = QuestSyncPayload.of(List.of(
                    new QuestSyncEntry(ID_C, compound("c", 3), compound("p", 3)),
                    new QuestSyncEntry(ID_A, compound("c", 1), compound("p", 1)),
                    new QuestSyncEntry(ID_B, compound("c", 2), compound("p", 2))), false, true, false);

            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(QuestSyncPayloadCodec.encode(original)).orElseThrow();

            assertEquals(3, decoded.entries().size());
            assertEquals(List.of(ID_C, ID_A, ID_B),
                    List.of(decoded.entries().get(0).questId(), decoded.entries().get(1).questId(), decoded.entries().get(2).questId()));
            assertEquals(3, decoded.entries().get(0).config().getInteger("c"));
            assertEquals(3, decoded.entries().get(0).progress().getInteger("p"));
            assertEquals(1, decoded.entries().get(1).config().getInteger("c"));
            assertEquals(1, decoded.entries().get(1).progress().getInteger("p"));
            assertEquals(2, decoded.entries().get(2).config().getInteger("c"));
            assertEquals(2, decoded.entries().get(2).progress().getInteger("p"));
            assertTrue(decoded.merge());
            assertFalse(decoded.resetCompletion());
        }

        @Test
        void roundTripEmptyEntries() {
            QuestSyncPayload original = QuestSyncPayload.of(List.of(), true, false, false);

            NBTTagCompound encoded = QuestSyncPayloadCodec.encode(original);
            assertEquals(0, encoded.getTagList(QuestSyncPayloadCodec.TAG_QUEST_LIST).tagCount());

            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(encoded).orElseThrow();
            assertTrue(decoded.entries().isEmpty());
            assertFalse(decoded.merge(), "全库仅配置的空回包是全量替换，客户端会清库");
        }

        @Test
        void ofComputesMergeFromConfigAndIdsProvided() {
            List<QuestSyncEntry> entries = List.of(new QuestSyncEntry(ID_A, compound("c", 1), null));

            assertFalse(QuestSyncPayload.of(entries, true, false, false).merge(), "全库仅配置 = 全量替换");
            assertTrue(QuestSyncPayload.of(entries, true, true, false).merge(), "限定 ID 仍合并");
            assertTrue(QuestSyncPayload.of(entries, false, false, false).merge(), "带进度仍合并");
            assertTrue(QuestSyncPayload.of(entries, false, true, false).merge());
        }

        @Test
        void ofKeepsResetCompletion() {
            List<QuestSyncEntry> entries = List.of(new QuestSyncEntry(ID_A, compound("c", 1), null));

            assertTrue(QuestSyncPayload.of(entries, true, false, true).resetCompletion());
            assertFalse(QuestSyncPayload.of(entries, false, true, false).resetCompletion());
        }

        @Test
        void fromWireKeepsWireFlags() {
            assertTrue(QuestSyncPayload.fromWire(List.of(), true, false).merge());
            assertFalse(QuestSyncPayload.fromWire(List.of(), false, false).merge());
            assertTrue(QuestSyncPayload.fromWire(List.of(), true, true).resetCompletion());
            assertFalse(QuestSyncPayload.fromWire(List.of(), true, false).resetCompletion());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> QuestSyncPayloadCodec.encode(null));

            assertEquals("payload", error.getMessage());
        }

        @Test
        void encodeOutputDoesNotShareStateWithEntry() {
            NBTTagCompound source = compound("c", 1);
            QuestSyncEntry entry = new QuestSyncEntry(ID_A, source, null);
            source.setInteger("c", 99);

            NBTTagCompound encoded = QuestSyncPayloadCodec.encode(QuestSyncPayload.of(List.of(entry), true, false, false));
            NBTTagCompound encodedElement = compoundAt(encoded.getTagList(QuestSyncPayloadCodec.TAG_QUEST_LIST), 0);
            assertEquals(1, encodedElement.getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG).getInteger("c"));

            encodedElement.getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG).setInteger("c", 77);
            assertEquals(1, entry.config().getInteger("c"));
        }

        @Test
        void encodeEncodesASnapshotOfMutableSource() {
            NBTTagCompound source = compound("c", 1);
            QuestSyncEntry entry = new QuestSyncEntry(ID_A, source, null);
            NBTTagCompound first = QuestSyncPayloadCodec.encode(QuestSyncPayload.of(List.of(entry), true, false, false));
            source.setInteger("c", 99);

            NBTTagCompound second = QuestSyncPayloadCodec.encode(QuestSyncPayload.of(List.of(entry), true, false, false));
            assertEquals(1, encodedConfig(first).getInteger("c"));
            assertEquals(1, encodedConfig(second).getInteger("c"));
        }

        @Test
        void entriesAreUnmodifiableAndRejectNulls() {
            QuestSyncPayload payload = QuestSyncPayload.of(List.of(new QuestSyncEntry(ID_A, null, null)), true, false, false);

            assertThrows(UnsupportedOperationException.class, () -> payload.entries().clear());
            assertThrows(NullPointerException.class, () -> QuestSyncPayload.of(null, true, false, false));
            assertThrows(NullPointerException.class, () -> QuestSyncPayload.fromWire(null, true, false));

            List<QuestSyncEntry> withNull = new ArrayList<>();
            withNull.add(null);
            assertThrows(NullPointerException.class, () -> QuestSyncPayload.of(withNull, true, false, false));
            assertThrows(NullPointerException.class, () -> QuestSyncPayload.fromWire(withNull, true, false));
        }

        @Test
        void entryRejectsNullQuestIdButAllowsAbsentCompounds() {
            assertThrows(NullPointerException.class, () -> new QuestSyncEntry(null, compound("c", 1), null));

            QuestSyncEntry entry = new QuestSyncEntry(ID_A, null, null);
            assertFalse(entry.hasConfig());
            assertFalse(entry.hasProgress());
            assertNull(entry.config());
            assertNull(entry.progress());
        }

        @Test
        void entryDeepCopiesOnConstructAndAccess() {
            NBTTagCompound source = compound("c", 1);
            QuestSyncEntry entry = new QuestSyncEntry(ID_A, source, null);
            source.setInteger("c", 99);
            assertEquals(1, entry.config().getInteger("c"));

            entry.config().setInteger("c", 77);
            assertEquals(1, entry.config().getInteger("c"));
        }
    }

    @Nested
    class DecodeRejected {

        @Test
        void nullPayloadIsRejected() {
            assertTrue(QuestSyncPayloadCodec.decode(null).isEmpty());
        }

        @Test
        void missingMergeIsRejected() {
            NBTTagCompound raw = rawPayload(true, false, new NBTTagList());
            raw.removeTag(QuestSyncPayloadCodec.TAG_MERGE);
            assertTrue(QuestSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void mergeAsIntIsRejected() {
            NBTTagCompound raw = rawPayload(true, false, new NBTTagList());
            raw.setInteger(QuestSyncPayloadCodec.TAG_MERGE, 1);
            assertTrue(QuestSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void missingResetCompletionIsRejected() {
            NBTTagCompound raw = rawPayload(true, false, new NBTTagList());
            raw.removeTag(QuestSyncPayloadCodec.TAG_RESET_COMPLETION);
            assertTrue(QuestSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void resetCompletionAsIntIsRejected() {
            NBTTagCompound raw = rawPayload(true, false, new NBTTagList());
            raw.setInteger(QuestSyncPayloadCodec.TAG_RESET_COMPLETION, 0);
            assertTrue(QuestSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void missingDataIsRejected() {
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, null)).isEmpty());
        }

        @Test
        void dataIsCompoundIsRejected() {
            NBTTagCompound raw = rawPayload(true, false, null);
            raw.setTag(QuestSyncPayloadCodec.TAG_QUEST_LIST, new NBTTagCompound());
            assertTrue(QuestSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void elementIsStringIsRejected() {
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(new NBTTagString("", "x")))).isEmpty());
        }

        @Test
        void elementMissingQuestIdHighIsRejected() {
            NBTTagCompound element = element(ID_A, compound("c", 1), null);
            element.removeTag("questIDHigh");
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element))).isEmpty());
        }

        @Test
        void elementMissingQuestIdLowIsRejected() {
            NBTTagCompound element = element(ID_A, compound("c", 1), null);
            element.removeTag("questIDLow");
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element))).isEmpty());
        }

        @Test
        void questIdHighAsIntIsRejected() {
            // MITE 陷阱：getLong 对 int 抛 ReportedException，decode 必须在读之前按 tagId 拒绝
            NBTTagCompound element = element(ID_A, compound("c", 1), null);
            element.setTag("questIDHigh", new NBTTagInt("", 1));
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element))).isEmpty());
        }

        @Test
        void questIdLowAsByteIsRejected() {
            NBTTagCompound element = element(ID_A, null, compound("p", 1));
            element.setTag("questIDLow", new NBTTagByte("", (byte) 1));
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element))).isEmpty());
        }

        @Test
        void elementWithoutConfigAndProgressIsRejected() {
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element(ID_A, null, null)))).isEmpty());
        }

        @Test
        void configAsListIsRejected() {
            NBTTagCompound element = element(ID_A, null, null);
            element.setTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG, new NBTTagList());
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element))).isEmpty());
        }

        @Test
        void progressAsStringIsRejected() {
            NBTTagCompound element = element(ID_A, null, null);
            element.setString(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS, "not a compound");
            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element))).isEmpty());
        }

        @Test
        void badElementAfterGoodIsRejectedAsWhole() {
            NBTTagCompound bad = element(ID_B, null, null);
            bad.setString(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS, "not a compound");

            assertTrue(QuestSyncPayloadCodec.decode(rawPayload(true, false, list(element(ID_A, compound("c", 1), null), bad))).isEmpty());
        }
    }

    @Nested
    class DecodeAccepted {

        @Test
        void emptyDataWithMergeTrueIsAccepted() {
            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(rawPayload(true, false, new NBTTagList())).orElseThrow();

            assertTrue(decoded.entries().isEmpty());
            assertTrue(decoded.merge());
            assertFalse(decoded.resetCompletion());
        }

        @Test
        void emptyDataWithMergeFalseIsAccepted() {
            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(rawPayload(false, true, new NBTTagList())).orElseThrow();

            assertTrue(decoded.entries().isEmpty());
            assertFalse(decoded.merge());
            assertTrue(decoded.resetCompletion());
        }

        @Test
        void elementWithUnknownExtraKeysIsAccepted() {
            NBTTagCompound element = element(ID_A, compound("c", 1), null);
            element.setInteger("extra", 1);
            element.setString("questID", "junk");
            NBTTagCompound raw = rawPayload(false, true, list(element));
            raw.setString("junk", "x");
            raw.setInteger("another", 7);

            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(raw).orElseThrow();

            assertFalse(decoded.merge());
            assertTrue(decoded.resetCompletion());
            assertEquals(1, decoded.entries().size());
            assertEquals(ID_A, decoded.entries().get(0).questId());
            assertEquals(1, decoded.entries().get(0).config().getInteger("c"));
        }

        @Test
        void elementWithProgressOnlyIsAccepted() {
            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(
                    rawPayload(true, false, list(element(ID_B, null, compound("p", 2))))).orElseThrow();

            assertEquals(1, decoded.entries().size());
            assertEquals(ID_B, decoded.entries().get(0).questId());
            assertFalse(decoded.entries().get(0).hasConfig());
            assertEquals(2, decoded.entries().get(0).progress().getInteger("p"));
        }

        @Test
        void emptyCompoundsAreAccepted() {
            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(
                    rawPayload(true, false, list(element(ID_A, new NBTTagCompound(), new NBTTagCompound())))).orElseThrow();

            assertEquals(1, decoded.entries().size());
            assertTrue(decoded.entries().get(0).hasConfig());
            assertTrue(decoded.entries().get(0).hasProgress());
            assertTrue(NbtCompat.sortedKeys(decoded.entries().get(0).config()).isEmpty());
            assertTrue(NbtCompat.sortedKeys(decoded.entries().get(0).progress()).isEmpty());
        }

        @Test
        void decodePreservesExtremeLongIds() {
            QuestSyncPayload decoded = QuestSyncPayloadCodec.decode(
                    rawPayload(true, false, list(element(ID_C, compound("c", 1), null)))).orElseThrow();

            assertEquals(ID_C, decoded.entries().get(0).questId());
        }

        @Test
        void decodeDoesNotMutatePayload() {
            NBTTagCompound raw = rawPayload(true, false, list(
                    element(ID_A, compound("c", 1), compound("p", 2)),
                    element(ID_B, null, compound("p", 3))));

            QuestSyncPayloadCodec.decode(raw);

            assertEquals(3, NbtCompat.sortedKeys(raw).size());
            assertEquals(TAG_BYTE, raw.getTag(QuestSyncPayloadCodec.TAG_MERGE).getId());
            assertTrue(raw.getBoolean(QuestSyncPayloadCodec.TAG_MERGE));
            assertEquals(TAG_BYTE, raw.getTag(QuestSyncPayloadCodec.TAG_RESET_COMPLETION).getId());
            assertFalse(raw.getBoolean(QuestSyncPayloadCodec.TAG_RESET_COMPLETION));
            assertEquals(TAG_LIST, raw.getTag(QuestSyncPayloadCodec.TAG_QUEST_LIST).getId());
            NBTTagList rawList = raw.getTagList(QuestSyncPayloadCodec.TAG_QUEST_LIST);
            assertEquals(2, rawList.tagCount());
            assertEquals(4, NbtCompat.sortedKeys(compoundAt(rawList, 0)).size());
            assertEquals(1, compoundAt(rawList, 0).getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG).getInteger("c"));
            assertEquals(2, compoundAt(rawList, 0).getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS).getInteger("p"));
            assertEquals(3, NbtCompat.sortedKeys(compoundAt(rawList, 1)).size());
            assertFalse(compoundAt(rawList, 1).hasKey(QuestSyncPayloadCodec.TAG_QUEST_CONFIG));
            assertEquals(3, compoundAt(rawList, 1).getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS).getInteger("p"));
        }

        @Test
        void decodedEntriesDoNotShareStateWithPayload() {
            NBTTagCompound raw = rawPayload(true, false, list(element(ID_A, compound("c", 1), compound("p", 2))));
            QuestSyncEntry decoded = QuestSyncPayloadCodec.decode(raw).orElseThrow().entries().get(0);

            NBTTagCompound rawElement = compoundAt(raw.getTagList(QuestSyncPayloadCodec.TAG_QUEST_LIST), 0);
            rawElement.getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG).setInteger("c", 99);
            rawElement.getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS).setInteger("p", 99);
            assertEquals(1, decoded.config().getInteger("c"));
            assertEquals(2, decoded.progress().getInteger("p"));

            decoded.config().setInteger("c", 77);
            decoded.progress().setInteger("p", 77);
            assertEquals(99, rawElement.getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG).getInteger("c"));
            assertEquals(99, rawElement.getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_PROGRESS).getInteger("p"));
        }
    }

    private static NBTTagCompound compoundAt(NBTTagList list, int index) {
        return NbtCompat.getCompoundAt(list, index);
    }

    private static NBTTagCompound encodedConfig(NBTTagCompound encoded) {
        return compoundAt(encoded.getTagList(QuestSyncPayloadCodec.TAG_QUEST_LIST), 0)
                .getCompoundTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG);
    }
}
