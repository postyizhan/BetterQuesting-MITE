package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestSyncRequestCodecTest {

    private static final UUID ID_A = new UUID(1L, 1001L);
    private static final UUID ID_B = new UUID(2L, 1002L);
    private static final UUID ID_C = new UUID(3L, 1003L);

    private static NBTTagList idList(UUID... ids) {
        NBTTagList list = new NBTTagList();
        for (UUID id : ids) {
            list.appendTag(UuidValueType.QUEST.writeId(id));
        }
        return list;
    }

    private static NBTTagCompound rawRequest(boolean getConfig, boolean getProgress, NBTTagList requestIds) {
        NBTTagCompound raw = new NBTTagCompound();
        if (requestIds != null) {
            raw.setTag(QuestSyncRequestCodec.TAG_REQUEST_IDS, requestIds);
        }
        raw.setBoolean(QuestSyncRequestCodec.TAG_GET_CONFIG, getConfig);
        raw.setBoolean(QuestSyncRequestCodec.TAG_GET_PROGRESS, getProgress);
        return raw;
    }

    @Nested
    class Encode {

        @Test
        void encodeWritesBothFlags() {
            NBTTagCompound encoded = QuestSyncRequestCodec.encode(new QuestSyncRequest(false, false, List.of()));

            assertTrue(encoded.hasKey(QuestSyncRequestCodec.TAG_GET_CONFIG));
            assertTrue(encoded.hasKey(QuestSyncRequestCodec.TAG_GET_PROGRESS));
            assertEquals(1, encoded.getTag(QuestSyncRequestCodec.TAG_GET_CONFIG).getId());
            assertEquals(1, encoded.getTag(QuestSyncRequestCodec.TAG_GET_PROGRESS).getId());
            assertFalse(encoded.getBoolean(QuestSyncRequestCodec.TAG_GET_CONFIG));
            assertFalse(encoded.getBoolean(QuestSyncRequestCodec.TAG_GET_PROGRESS));

            NBTTagCompound encodedTrue = QuestSyncRequestCodec.encode(new QuestSyncRequest(true, true, List.of()));

            assertEquals(1, encodedTrue.getTag(QuestSyncRequestCodec.TAG_GET_CONFIG).getId());
            assertEquals(1, encodedTrue.getTag(QuestSyncRequestCodec.TAG_GET_PROGRESS).getId());
            assertTrue(encodedTrue.getBoolean(QuestSyncRequestCodec.TAG_GET_CONFIG));
            assertTrue(encodedTrue.getBoolean(QuestSyncRequestCodec.TAG_GET_PROGRESS));
        }

        @Test
        void encodeOmitsRequestIdsWhenRequestsEverything() {
            NBTTagCompound encoded = QuestSyncRequestCodec.encode(new QuestSyncRequest(true, true, List.of()));

            assertFalse(encoded.hasKey(QuestSyncRequestCodec.TAG_REQUEST_IDS));
            assertEquals(2, NbtCompat.sortedKeys(encoded).size());
        }

        @Test
        void encodeWritesIdsInOrder() {
            NBTTagCompound encoded = QuestSyncRequestCodec.encode(
                    new QuestSyncRequest(false, false, List.of(ID_C, ID_A, ID_B)));

            assertEquals(9, encoded.getTag(QuestSyncRequestCodec.TAG_REQUEST_IDS).getId());
            NBTTagList list = encoded.getTagList(QuestSyncRequestCodec.TAG_REQUEST_IDS);
            assertEquals(3, list.tagCount());
            assertEquals(ID_C, UuidValueType.QUEST.readId((NBTTagCompound) list.tagAt(0)));
            assertEquals(ID_A, UuidValueType.QUEST.readId((NBTTagCompound) list.tagAt(1)));
            assertEquals(ID_B, UuidValueType.QUEST.readId((NBTTagCompound) list.tagAt(2)));
        }

        @Test
        void encodeNullRequestThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> QuestSyncRequestCodec.encode(null));

            assertEquals("request", error.getMessage());
        }
    }

    @Nested
    class Decode {

        @Test
        void roundTripWithIds() {
            QuestSyncRequest original = new QuestSyncRequest(true, false, List.of(ID_B, ID_C, ID_A));

            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(QuestSyncRequestCodec.encode(original)).orElseThrow();

            assertTrue(decoded.getConfig());
            assertFalse(decoded.getProgress());
            assertEquals(List.of(ID_B, ID_C, ID_A), decoded.requestIds());
            assertFalse(decoded.requestsEverything());
        }

        @Test
        void roundTripWithoutIds() {
            QuestSyncRequest original = new QuestSyncRequest(false, true, List.of());

            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(QuestSyncRequestCodec.encode(original)).orElseThrow();

            assertFalse(decoded.getConfig());
            assertTrue(decoded.getProgress());
            assertTrue(decoded.requestIds().isEmpty());
            assertTrue(decoded.requestsEverything());
        }

        @Test
        void decodeDefaultsToEverythingWhenIdsMissing() {
            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(rawRequest(true, true, null)).orElseThrow();

            assertTrue(decoded.getConfig());
            assertTrue(decoded.getProgress());
            assertTrue(decoded.requestIds().isEmpty());
            assertTrue(decoded.requestsEverything());
        }

        @Test
        void decodeAcceptsEmptyIdList() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setBoolean(QuestSyncRequestCodec.TAG_GET_CONFIG, true);
            raw.setBoolean(QuestSyncRequestCodec.TAG_GET_PROGRESS, false);
            raw.setTag(QuestSyncRequestCodec.TAG_REQUEST_IDS, new NBTTagList());

            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(raw).orElseThrow();

            assertTrue(decoded.idsSpecified(), "an empty list was written on the wire");
            assertFalse(decoded.requestsEverything(), "an explicit empty restriction is not everything");
            assertTrue(decoded.requestIds().isEmpty());
        }

        @Test
        void emptyIdListRoundTripsAsSpecified() {
            QuestSyncRequest original = new QuestSyncRequest(true, true, List.of(), true);

            NBTTagCompound encoded = QuestSyncRequestCodec.encode(original);
            assertTrue(encoded.hasKey(QuestSyncRequestCodec.TAG_REQUEST_IDS),
                    "an explicit empty restriction must still be written");

            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(encoded).orElseThrow();
            assertTrue(decoded.idsSpecified());
            assertTrue(decoded.requestIds().isEmpty());
        }

        @Test
        void unknownExtraKeysAreIgnored() {
            NBTTagCompound raw = rawRequest(true, true, idList(ID_A));
            raw.setString("junk", "x");
            raw.setInteger("another", 7);

            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(raw).orElseThrow();

            assertTrue(decoded.getConfig());
            assertTrue(decoded.getProgress());
            assertEquals(List.of(ID_A), decoded.requestIds());
        }

        @Test
        void requestIdsAreUnmodifiable() {
            QuestSyncRequest decoded = QuestSyncRequestCodec.decode(rawRequest(true, true, idList(ID_A))).orElseThrow();

            assertThrows(UnsupportedOperationException.class, () -> decoded.requestIds().add(ID_B));
            assertThrows(UnsupportedOperationException.class, () -> decoded.requestIds().remove(0));
        }

        @Test
        void decodeDoesNotMutatePayload() {
            NBTTagCompound raw = rawRequest(true, false, idList(ID_A, ID_B));
            String before = raw.toString();

            QuestSyncRequestCodec.decode(raw);

            assertEquals(before, raw.toString());
        }
    }

    @Nested
    class Malformed {

        @Test
        void nullPayloadIsRejected() {
            assertTrue(QuestSyncRequestCodec.decode(null).isEmpty());
        }

        @Test
        void missingGetConfigIsRejected() {
            NBTTagCompound raw = rawRequest(true, true, null);
            raw.removeTag(QuestSyncRequestCodec.TAG_GET_CONFIG);
            assertTrue(QuestSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void getConfigAsIntIsRejected() {
            NBTTagCompound raw = rawRequest(true, true, null);
            raw.setInteger(QuestSyncRequestCodec.TAG_GET_CONFIG, 1);
            assertTrue(QuestSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void missingGetProgressIsRejected() {
            NBTTagCompound raw = rawRequest(true, true, null);
            raw.removeTag(QuestSyncRequestCodec.TAG_GET_PROGRESS);
            assertTrue(QuestSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void getProgressAsIntIsRejected() {
            NBTTagCompound raw = rawRequest(true, true, null);
            raw.setInteger(QuestSyncRequestCodec.TAG_GET_PROGRESS, 1);
            assertTrue(QuestSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void requestIdsAsCompoundIsRejected() {
            NBTTagCompound raw = rawRequest(true, true, null);
            raw.setTag(QuestSyncRequestCodec.TAG_REQUEST_IDS, new NBTTagCompound());
            assertTrue(QuestSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void requestIdsWithNonCompoundElementIsRejected() {
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagString("", "not a compound"));
            assertTrue(QuestSyncRequestCodec.decode(rawRequest(true, true, list)).isEmpty());
        }

        @Test
        void requestIdsElementMissingQuestIdLowIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            element.removeTag("questIDLow");
            NBTTagList list = new NBTTagList();
            list.appendTag(element);
            assertTrue(QuestSyncRequestCodec.decode(rawRequest(true, true, list)).isEmpty());
        }

        @Test
        void requestIdsElementWithNonNumericQuestIdHighIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            element.setString("questIDHigh", "not a number");
            NBTTagList list = new NBTTagList();
            list.appendTag(element);
            assertTrue(QuestSyncRequestCodec.decode(rawRequest(true, true, list)).isEmpty());
        }

        @Test
        void requestIdsElementMissingQuestIdHighIsRejected() {
            NBTTagCompound element = UuidValueType.QUEST.writeId(ID_A);
            element.removeTag("questIDHigh");
            NBTTagList list = new NBTTagList();
            list.appendTag(element);
            assertTrue(QuestSyncRequestCodec.decode(rawRequest(true, true, list)).isEmpty());
        }
    }
}
