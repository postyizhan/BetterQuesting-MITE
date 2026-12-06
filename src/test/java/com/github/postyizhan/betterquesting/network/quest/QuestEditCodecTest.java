package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestEditCodecTest {

    private static final UUID ID_A = new UUID(1L, 1001L);
    private static final UUID ID_B = new UUID(2L, 1002L);
    private static final UUID ID_C = new UUID(3L, 1003L);

    @Test
    void sortCarriesOrderedQuestIdsAndItsLine() {
        var sort = new QuestEditPayload(Action.SORT, null, List.of(ID_B, ID_A), false, ID_C);
        NBTTagCompound raw = QuestEditCodec.encode(sort).orElseThrow();
        assertEquals(4, raw.getInteger("action"));
        assertEquals(ID_C, UuidValueType.QUEST_LINE.tryReadLongId(raw).orElseThrow());
        var decoded = QuestEditCodec.decode(raw).orElseThrow();
        assertEquals(Action.SORT, decoded.action());
        assertEquals(ID_C, decoded.lineId());
        assertEquals(List.of(ID_B, ID_A), decoded.questIds());
        raw.removeTag("questLineIDLow");
        assertTrue(QuestEditCodec.decode(raw).isEmpty());
    }

    @Test
    void moveRequiresTwoDifferentChapterIdsAndUsesOnlyTheTreeRequest() {
        var move = QuestEditPayload.move(ID_A, ID_B, List.of(ID_C));
        var request = new QuestEditRequest(3, move);
        assertTrue(request.packet(ID_A, "move").isEmpty());
        assertTrue(request.guiPacket(ID_A, "move").isEmpty());
        assertTrue(request.treePacket(ID_A, "move").isPresent());
        var raw = QuestEditCodec.encode(move).orElseThrow();
        assertEquals(5, raw.getInteger("action"));
        var decoded = QuestEditCodec.decode(raw).orElseThrow();
        assertEquals(ID_A, decoded.sourceLineId());
        assertEquals(ID_B, decoded.lineId());
        assertEquals(List.of(ID_C), decoded.questIds());
        raw.setTag("sourceLine", UuidValueType.QUEST_LINE.writeId(ID_B));
        assertTrue(QuestEditCodec.decode(raw).isEmpty());
        raw.removeTag("sourceLine");
        assertTrue(QuestEditCodec.decode(raw).isEmpty());
    }

    @Test
    void rejectsTruncatingActionCodesAndLossyUuidHalves() {
        var edit = rawEdit(dataList(entryTag(ID_A, namedConfig("A"))));
        edit.setLong("action", 1L << 32);
        assertTrue(QuestEditCodec.decode(edit).isEmpty());
        edit.setDouble("action", 0.75);
        assertTrue(QuestEditCodec.decode(edit).isEmpty());

        var id = UuidValueType.QUEST.writeId(ID_A);
        id.setDouble("questIDLow", 1001.5);
        assertTrue(QuestEditCodec.decode(rawDelete(dataList(id))).isEmpty());
    }

    private static UUID id(int number) {
        return new UUID(number, 10_000L + number);
    }

    private static NBTTagCompound namedConfig(String name) {
        NBTTagCompound config = new NBTTagCompound();
        config.setString("name", name);
        return config;
    }

    private static Entry entry(UUID questId, NBTTagCompound config) {
        return new Entry(questId, config);
    }

    private static NBTTagCompound entryTag(UUID questId, NBTTagCompound config) {
        NBTTagCompound tag = new NBTTagCompound();
        if (questId != null) {
            UuidValueType.QUEST.writeId(questId, tag);
        }
        if (config != null) {
            tag.setTag(QuestEditCodec.TAG_QUEST_CONFIG, config);
        }
        return tag;
    }

    private static NBTTagCompound rawEdit(NBTTagList data) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger(QuestEditCodec.TAG_ACTION, Action.EDIT.wireCode());
        raw.setTag(QuestEditCodec.TAG_QUEST_LIST, data);
        return raw;
    }

    private static NBTTagCompound rawDelete(NBTTagList questIds) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger(QuestEditCodec.TAG_ACTION, Action.DELETE.wireCode());
        raw.setTag(QuestEditCodec.TAG_QUEST_IDS, questIds);
        return raw;
    }

    private static NBTTagCompound rawComplete(NBTTagList questIds) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger(QuestEditCodec.TAG_ACTION, Action.COMPLETE.wireCode());
        raw.setTag(QuestEditCodec.TAG_QUEST_IDS, questIds);
        return raw;
    }

    private static NBTTagList dataList(NBTTagCompound... entries) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound entry : entries) {
            list.appendTag(entry);
        }
        return list;
    }

    @Nested
    class Encode {

        @Test
        void encodeEditWrapsEntriesUnderDataKeyAndWritesActionZero() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.EDIT, List.of(entry(ID_A, namedConfig("A"))), List.of(), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();

            assertEquals(0, encoded.getInteger(QuestEditCodec.TAG_ACTION));
            assertEquals(3, encoded.getTag(QuestEditCodec.TAG_ACTION).getId());
            assertEquals(9, encoded.getTag(QuestEditCodec.TAG_QUEST_LIST).getId());
            NBTTagList data = encoded.getTagList(QuestEditCodec.TAG_QUEST_LIST);
            assertEquals(1, data.tagCount());
            assertEquals(10, data.tagAt(0).getId());
        }

        @Test
        void encodeCreateUsesActionThree() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.CREATE, List.of(entry(null, namedConfig("A"))), List.of(), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();

            assertEquals(3, encoded.getInteger(QuestEditCodec.TAG_ACTION));
            assertEquals(9, encoded.getTag(QuestEditCodec.TAG_QUEST_LIST).getId());
        }

        @Test
        void encodeDeleteWritesActionOneAndQuestIdsWithoutState() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.DELETE, List.of(), List.of(ID_A, ID_B), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();

            assertEquals(1, encoded.getInteger(QuestEditCodec.TAG_ACTION));
            assertEquals(9, encoded.getTag(QuestEditCodec.TAG_QUEST_IDS).getId());
            assertEquals(2, encoded.getTagList(QuestEditCodec.TAG_QUEST_IDS).tagCount());
            assertFalse(encoded.hasKey(QuestEditCodec.TAG_COMPLETE));
        }

        @Test
        void encodeCompleteWritesStateTrue() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.COMPLETE, List.of(), List.of(ID_A), true);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();

            assertEquals(2, encoded.getInteger(QuestEditCodec.TAG_ACTION));
            assertEquals(1, encoded.getTag(QuestEditCodec.TAG_COMPLETE).getId());
            assertTrue(encoded.getBoolean(QuestEditCodec.TAG_COMPLETE));
        }

        @Test
        void encodeCompleteWritesStateFalse() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.COMPLETE, List.of(), List.of(ID_A), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();

            assertEquals(2, encoded.getInteger(QuestEditCodec.TAG_ACTION));
            assertEquals(1, encoded.getTag(QuestEditCodec.TAG_COMPLETE).getId());
            assertFalse(encoded.getBoolean(QuestEditCodec.TAG_COMPLETE));
        }

        @Test
        void encodeRejectsEmptyEntries() {
            assertTrue(QuestEditCodec.encode(
                    new QuestEditPayload(Action.EDIT, List.of(), List.of(), false)).isEmpty());
            assertTrue(QuestEditCodec.encode(
                    new QuestEditPayload(Action.CREATE, List.of(), List.of(), false)).isEmpty());
        }

        @Test
        void encodeRejectsEmptyQuestIds() {
            assertTrue(QuestEditCodec.encode(
                    new QuestEditPayload(Action.DELETE, List.of(), List.of(), false)).isEmpty());
            assertTrue(QuestEditCodec.encode(
                    new QuestEditPayload(Action.COMPLETE, List.of(), List.of(), true)).isEmpty());
        }

        @Test
        void encodeOmitsIdFieldsForNullEntryId() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.EDIT, List.of(entry(null, namedConfig("A"))), List.of(), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();
            NBTTagCompound entry = (NBTTagCompound) encoded
                    .getTagList(QuestEditCodec.TAG_QUEST_LIST).tagAt(0);

            assertFalse(entry.hasKey("questIDHigh"));
            assertFalse(entry.hasKey("questIDLow"));
        }

        @Test
        void encodeOmitsConfigWhenEntryConfigIsNull() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.EDIT, List.of(entry(ID_A, null)), List.of(), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();
            NBTTagCompound entry = (NBTTagCompound) encoded
                    .getTagList(QuestEditCodec.TAG_QUEST_LIST).tagAt(0);

            assertTrue(entry.hasKey("questIDHigh"));
            assertTrue(entry.hasKey("questIDLow"));
            assertFalse(entry.hasKey(QuestEditCodec.TAG_QUEST_CONFIG));
        }

        @Test
        void encodeDoesNotWriteBothKeyFamilies() {
            NBTTagCompound edit = QuestEditCodec.encode(new QuestEditPayload(
                    Action.EDIT, List.of(entry(ID_A, namedConfig("A"))), List.of(), false)).orElseThrow();
            assertFalse(edit.hasKey(QuestEditCodec.TAG_QUEST_IDS));
            assertTrue(edit.hasKey(QuestEditCodec.TAG_QUEST_LIST));

            NBTTagCompound delete = QuestEditCodec.encode(new QuestEditPayload(
                    Action.DELETE, List.of(), List.of(ID_A), false)).orElseThrow();
            assertFalse(delete.hasKey(QuestEditCodec.TAG_QUEST_LIST));
            assertTrue(delete.hasKey(QuestEditCodec.TAG_QUEST_IDS));
        }
    }

    @Nested
    class RoundTrip {

        @Test
        void editRoundTripPreservesEntryIdsAndConfigs() {
            QuestEditPayload payload = new QuestEditPayload(Action.EDIT,
                    List.of(entry(ID_A, namedConfig("A")), entry(ID_B, namedConfig("B"))),
                    List.of(), false);

            QuestEditPayload decoded = QuestEditCodec.decode(
                    QuestEditCodec.encode(payload).orElseThrow()).orElseThrow();

            assertEquals(Action.EDIT, decoded.action());
            assertEquals(2, decoded.entries().size());
            assertEquals(ID_A, decoded.entries().get(0).questId());
            assertEquals(ID_B, decoded.entries().get(1).questId());
            assertEquals("A", decoded.entries().get(0).config().getString("name"));
            assertEquals("B", decoded.entries().get(1).config().getString("name"));
        }

        @Test
        void createRoundTripKeepsNullEntryIds() {
            QuestEditPayload payload = new QuestEditPayload(Action.CREATE,
                    List.of(entry(null, namedConfig("A")), entry(null, null)), List.of(), false);

            QuestEditPayload decoded = QuestEditCodec.decode(
                    QuestEditCodec.encode(payload).orElseThrow()).orElseThrow();

            assertEquals(Action.CREATE, decoded.action());
            assertEquals(2, decoded.entries().size());
            assertNull(decoded.entries().get(0).questId());
            assertNull(decoded.entries().get(1).questId());
            assertEquals("A", decoded.entries().get(0).config().getString("name"));
            assertNull(decoded.entries().get(1).config());
        }

        @Test
        void deleteRoundTripPreservesOrder() {
            List<UUID> ids = List.of(id(3), id(1), id(2));
            QuestEditPayload payload = new QuestEditPayload(Action.DELETE, List.of(), ids, false);

            QuestEditPayload decoded = QuestEditCodec.decode(
                    QuestEditCodec.encode(payload).orElseThrow()).orElseThrow();

            assertEquals(Action.DELETE, decoded.action());
            assertEquals(ids, decoded.questIds());
            assertEquals(id(3), decoded.questIds().get(0));
            assertEquals(id(1), decoded.questIds().get(1));
            assertEquals(id(2), decoded.questIds().get(2));
        }

        @Test
        void completeRoundTripPreservesFlag() {
            QuestEditPayload truePayload = new QuestEditPayload(
                    Action.COMPLETE, List.of(), List.of(ID_A), true);
            QuestEditPayload decodedTrue = QuestEditCodec.decode(
                    QuestEditCodec.encode(truePayload).orElseThrow()).orElseThrow();
            assertEquals(Action.COMPLETE, decodedTrue.action());
            assertTrue(decodedTrue.complete());
            assertEquals(List.of(ID_A), decodedTrue.questIds());

            QuestEditPayload falsePayload = new QuestEditPayload(
                    Action.COMPLETE, List.of(), List.of(ID_B), false);
            QuestEditPayload decodedFalse = QuestEditCodec.decode(
                    QuestEditCodec.encode(falsePayload).orElseThrow()).orElseThrow();
            assertEquals(Action.COMPLETE, decodedFalse.action());
            assertFalse(decodedFalse.complete());
            assertEquals(List.of(ID_B), decodedFalse.questIds());
        }
    }

    @Nested
    class Malformed {

        @Test
        void nullPayloadIsRejected() {
            assertTrue(QuestEditCodec.decode(null).isEmpty());
        }

        @Test
        void missingActionKeyIsRejected() {
            assertTrue(QuestEditCodec.decode(new NBTTagCompound()).isEmpty());
        }

        @Test
        void nonNumericActionIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setString(QuestEditCodec.TAG_ACTION, "0");
            assertTrue(QuestEditCodec.decode(raw).isEmpty());
        }

        @Test
        void outOfRangeActionIsRejected() {
            // The payload carries a well-formed "data" list so only the action range check can reject it.
            NBTTagList validData = dataList(entryTag(ID_A, namedConfig("A")));
            for (int action : new int[] {-1, 5, 99}) {
                NBTTagCompound raw = rawEdit(validData);
                raw.setInteger(QuestEditCodec.TAG_ACTION, action);

                assertTrue(QuestEditCodec.decode(raw).isEmpty(), "action " + action);
            }
        }

        @Test
        void editMissingDataListIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(QuestEditCodec.TAG_ACTION, Action.EDIT.wireCode());
            assertTrue(QuestEditCodec.decode(raw).isEmpty());
        }

        @Test
        void editDataAsCompoundIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(QuestEditCodec.TAG_ACTION, Action.EDIT.wireCode());
            raw.setTag(QuestEditCodec.TAG_QUEST_LIST, new NBTTagCompound());
            assertTrue(QuestEditCodec.decode(raw).isEmpty());
        }

        @Test
        void editDataWithNonCompoundElementIsRejected() {
            NBTTagList withString = new NBTTagList();
            withString.appendTag(new NBTTagString("", "not a compound"));
            assertTrue(QuestEditCodec.decode(rawEdit(withString)).isEmpty());

            NBTTagList withInt = new NBTTagList();
            withInt.appendTag(new NBTTagInt("", 7));
            assertTrue(QuestEditCodec.decode(rawEdit(withInt)).isEmpty());
        }

        @Test
        void editConfigAsStringIsRejected() {
            NBTTagCompound element = new NBTTagCompound();
            element.setString(QuestEditCodec.TAG_QUEST_CONFIG, "not a compound");
            assertTrue(QuestEditCodec.decode(rawEdit(dataList(element))).isEmpty());
        }

        @Test
        void deleteMissingQuestIdsIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(QuestEditCodec.TAG_ACTION, Action.DELETE.wireCode());
            assertTrue(QuestEditCodec.decode(raw).isEmpty());
        }

        @Test
        void deleteQuestIdsWithNonCompoundElementIsRejected() {
            NBTTagList withString = new NBTTagList();
            withString.appendTag(new NBTTagString("", "not a compound"));
            assertTrue(QuestEditCodec.decode(rawDelete(withString)).isEmpty());
        }

        @Test
        void deleteQuestIdsMissingHighLowIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            element.removeTag("questIDLow");
            assertTrue(QuestEditCodec.decode(rawDelete(dataList(element))).isEmpty());
        }

        @Test
        void deleteQuestIdsWithStringHighIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            element.setString("questIDHigh", "not a number");
            assertTrue(QuestEditCodec.decode(rawDelete(dataList(element))).isEmpty());
        }

        @Test
        void completeMissingStateIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            assertTrue(QuestEditCodec.decode(rawComplete(dataList(element))).isEmpty());
        }

        @Test
        void completeStateAsIntIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            NBTTagCompound raw = rawComplete(dataList(element));
            raw.setInteger(QuestEditCodec.TAG_COMPLETE, 1);
            assertTrue(QuestEditCodec.decode(raw).isEmpty());
        }
    }

    @Nested
    class DefensiveCopy {

        @Test
        void mutatingInputEntryConfigDoesNotAffectPayload() {
            NBTTagCompound config = namedConfig("original");
            Entry entry = entry(ID_A, config);

            config.setString("name", "mutated");

            assertEquals("original", entry.config().getString("name"));
        }

        @Test
        void mutatingReturnedConfigDoesNotAffectPayload() {
            Entry entry = entry(ID_A, namedConfig("original"));

            NBTTagCompound returned = entry.config();
            returned.setString("name", "mutated");

            assertEquals("original", entry.config().getString("name"));
        }

        @Test
        void returnedEntriesAndQuestIdsAreUnmodifiable() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.EDIT, List.of(entry(ID_A, namedConfig("A"))), List.of(ID_B), false);

            assertThrows(UnsupportedOperationException.class,
                    () -> payload.entries().add(entry(ID_B, namedConfig("B"))));
            assertThrows(UnsupportedOperationException.class,
                    () -> payload.questIds().add(ID_C));
        }

        @Test
        void decodeProducesPayloadDetachedFromInputNbt() {
            NBTTagCompound config = namedConfig("original");
            NBTTagCompound raw = rawEdit(dataList(entryTag(ID_A, config)));

            QuestEditPayload decoded = QuestEditCodec.decode(raw).orElseThrow();
            assertEquals("original", decoded.entries().get(0).config().getString("name"));

            config.setString("name", "mutated");

            assertEquals("original", decoded.entries().get(0).config().getString("name"));
        }
    }

    @Nested
    class Boundary {

        @Test
        void emptyDataListIsAccepted() {
            QuestEditPayload decoded = QuestEditCodec.decode(rawEdit(new NBTTagList())).orElseThrow();

            assertEquals(Action.EDIT, decoded.action());
            assertTrue(decoded.entries().isEmpty());
        }

        @Test
        void emptyQuestIdsListIsAccepted() {
            QuestEditPayload decoded = QuestEditCodec.decode(rawDelete(new NBTTagList())).orElseThrow();

            assertEquals(Action.DELETE, decoded.action());
            assertTrue(decoded.questIds().isEmpty());
        }

        @Test
        void unknownExtraKeysAreIgnored() {
            NBTTagCompound raw = rawEdit(dataList(entryTag(ID_A, namedConfig("A"))));
            raw.setString("junk", "x");

            QuestEditPayload decoded = QuestEditCodec.decode(raw).orElseThrow();

            assertEquals(Action.EDIT, decoded.action());
            assertEquals(1, decoded.entries().size());
            assertEquals(ID_A, decoded.entries().get(0).questId());
            assertEquals("A", decoded.entries().get(0).config().getString("name"));
        }
    }

    /**
     * Cases added while resolving the review round: value-object normalization,
     * truncated entry ids, and the shapes the codec must keep accepting.
     */
    @Nested
    class ReviewFollowUps {

        @Test
        void encodeNullPayloadReturnsEmpty() {
            assertTrue(QuestEditCodec.encode(null).isEmpty());
        }

        @Test
        void encodedConfigIsDetachedFromEntryConfig() {
            NBTTagCompound config = namedConfig("original");
            QuestEditPayload payload = new QuestEditPayload(
                    Action.EDIT, List.of(entry(ID_A, config)), List.of(), false);

            NBTTagCompound encoded = QuestEditCodec.encode(payload).orElseThrow();
            NBTTagList data = encoded.getTagList(QuestEditCodec.TAG_QUEST_LIST);
            NBTTagCompound encodedConfig = ((NBTTagCompound) data.tagAt(0))
                    .getCompoundTag(QuestEditCodec.TAG_QUEST_CONFIG);
            encodedConfig.setString("name", "mutated");

            assertEquals("original", payload.entries().get(0).config().getString("name"));
        }

        @Test
        void constructorDropsFieldsThatTheActionDoesNotUse() {
            QuestEditPayload edit = new QuestEditPayload(
                    Action.EDIT, List.of(entry(ID_A, null)), List.of(ID_B), true);
            assertEquals(1, edit.entries().size());
            assertTrue(edit.questIds().isEmpty(), "EDIT must not carry target ids");
            assertFalse(edit.complete(), "EDIT must not carry the completion flag");

            QuestEditPayload delete = new QuestEditPayload(
                    Action.DELETE, List.of(entry(ID_A, null)), List.of(ID_B), true);
            assertTrue(delete.entries().isEmpty(), "DELETE must not carry entries");
            assertEquals(List.of(ID_B), delete.questIds());
            assertFalse(delete.complete(), "DELETE must not carry the completion flag");

            QuestEditPayload complete = new QuestEditPayload(
                    Action.COMPLETE, List.of(), List.of(ID_A), true);
            assertTrue(complete.complete());
        }

        @Test
        void constructorRejectsNullAction() {
            assertThrows(NullPointerException.class,
                    () -> new QuestEditPayload(null, List.of(), List.of(), false));
        }

        @Test
        void constructorRejectsNullEntriesForEdit() {
            assertThrows(NullPointerException.class,
                    () -> new QuestEditPayload(Action.EDIT, null, List.of(), false));
        }

        @Test
        void constructorRejectsNullQuestIdsForDelete() {
            assertThrows(NullPointerException.class,
                    () -> new QuestEditPayload(Action.DELETE, List.of(), null, false));
        }

        @Test
        void editEntryWithOnlyHighIdIsRejected() {
            NBTTagCompound halfId = new NBTTagCompound();
            halfId.setLong("questIDHigh", ID_A.getMostSignificantBits());

            assertTrue(QuestEditCodec.decode(rawEdit(dataList(halfId))).isEmpty());
        }

        @Test
        void editEntryWithOnlyLowIdIsRejected() {
            NBTTagCompound halfId = new NBTTagCompound();
            halfId.setLong("questIDLow", ID_A.getLeastSignificantBits());

            assertTrue(QuestEditCodec.decode(rawEdit(dataList(halfId))).isEmpty());
        }

        @Test
        void deleteQuestIdsAreUnmodifiable() {
            QuestEditPayload payload = new QuestEditPayload(
                    Action.DELETE, List.of(), List.of(ID_A, ID_B), false);

            assertThrows(UnsupportedOperationException.class,
                    () -> payload.questIds().add(ID_C));
        }

        @Test
        void editEntryWithNonNumericIdFieldIsRejected() {
            NBTTagCompound brokenId = new NBTTagCompound();
            brokenId.setString("questIDHigh", "not-a-long");
            brokenId.setLong("questIDLow", ID_A.getLeastSignificantBits());

            assertTrue(QuestEditCodec.decode(rawEdit(dataList(brokenId))).isEmpty());
        }

        @Test
        void completeWithEmptyQuestIdsAndValidStateIsAccepted() {
            NBTTagCompound raw = rawComplete(new NBTTagList());
            raw.setBoolean(QuestEditCodec.TAG_COMPLETE, true);

            QuestEditPayload decoded = QuestEditCodec.decode(raw).orElseThrow();

            assertEquals(Action.COMPLETE, decoded.action());
            assertTrue(decoded.questIds().isEmpty());
            assertTrue(decoded.complete());
        }
    }
}
