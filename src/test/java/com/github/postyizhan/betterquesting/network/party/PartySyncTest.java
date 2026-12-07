package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import net.minecraft.NBTTagByte;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartySyncTest {

    private static final int TAG_LIST = 9;
    private static final int TAG_INT_ARRAY = 11;

    private static NBTTagCompound config(String key, int value) {
        NBTTagCompound config = new NBTTagCompound();
        config.setInteger(key, value);
        config.setTag(PartySyncSnapshot.MEMBER_COMPLETED_QUESTS, new NBTTagCompound());
        return config;
    }

    private static NBTTagCompound rawPayload(boolean merge, NBTTagList data) {
        NBTTagCompound raw = new NBTTagCompound();
        if (data != null) {
            raw.setTag(PartySyncPayloadCodec.TAG_PARTY_LIST, data);
        }
        raw.setBoolean(PartySyncPayloadCodec.TAG_MERGE, merge);
        return raw;
    }

    private static NBTTagList list(net.minecraft.NBTBase... elements) {
        NBTTagList list = new NBTTagList();
        for (net.minecraft.NBTBase element : elements) {
            list.appendTag(element);
        }
        return list;
    }

    private static NBTTagCompound element(int partyId, NBTTagCompound config) {
        NBTTagCompound element = new NBTTagCompound();
        element.setInteger(PartySyncPayloadCodec.TAG_PARTY_ID, partyId);
        if (config != null) {
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config);
        }
        return element;
    }

    private static int decodeFirstPartyId(NBTTagCompound element) {
        return PartySyncPayloadCodec.decode(rawPayload(true, list(element)))
                .orElseThrow().entries().get(0).partyId();
    }

    @Nested
    class RequestCodec {

        @Test
        void encodeOmitsPartyIdsWhenRequestsEverything() {
            NBTTagCompound encoded = PartySyncRequestCodec.encode(PartySyncRequest.everything());

            assertFalse(encoded.hasKey(PartySyncRequestCodec.TAG_PARTY_IDS));
            assertTrue(NbtCompat.sortedKeys(encoded).isEmpty());
        }

        @Test
        void encodeWritesRestrictedIdsInOrder() {
            NBTTagCompound encoded = PartySyncRequestCodec.encode(PartySyncRequest.restrictedTo(3, 7));

            assertEquals(TAG_INT_ARRAY, encoded.getTag(PartySyncRequestCodec.TAG_PARTY_IDS).getId());
            assertArrayEquals(new int[] {3, 7}, encoded.getIntArray(PartySyncRequestCodec.TAG_PARTY_IDS));
        }

        @Test
        void encodeWritesKeyForEmptyRestriction() {
            NBTTagCompound encoded = PartySyncRequestCodec.encode(PartySyncRequest.restrictedTo());

            assertTrue(encoded.hasKey(PartySyncRequestCodec.TAG_PARTY_IDS));
            assertEquals(TAG_INT_ARRAY, encoded.getTag(PartySyncRequestCodec.TAG_PARTY_IDS).getId());
            assertEquals(0, encoded.getIntArray(PartySyncRequestCodec.TAG_PARTY_IDS).length);
        }

        @Test
        void roundTripEverything() {
            PartySyncRequest decoded = PartySyncRequestCodec.decode(
                    PartySyncRequestCodec.encode(PartySyncRequest.everything())).orElseThrow();

            assertTrue(decoded.requestsEverything());
            assertFalse(decoded.idsSpecified());
            assertEquals(0, decoded.partyIdCount());
        }

        @Test
        void roundTripEmptyRestriction() {
            PartySyncRequest decoded = PartySyncRequestCodec.decode(
                    PartySyncRequestCodec.encode(PartySyncRequest.restrictedTo())).orElseThrow();

            assertTrue(decoded.idsSpecified());
            assertEquals(0, decoded.partyIdCount());
            assertFalse(decoded.requestsEverything());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(PartySyncRequestCodec.decode(null).isEmpty());
        }

        @Test
        void missingKeyDecodesToEverything() {
            assertTrue(PartySyncRequestCodec.decode(new NBTTagCompound()).orElseThrow().requestsEverything());
        }

        @Test
        void listInsteadOfIntArrayIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(PartySyncRequestCodec.TAG_PARTY_IDS, new NBTTagList());

            assertTrue(PartySyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void stringInsteadOfIntArrayIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setString(PartySyncRequestCodec.TAG_PARTY_IDS, "1,2,3");

            assertTrue(PartySyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void intArrayWithNegativesAndMinValueIsPreservedInOrder() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setIntArray(PartySyncRequestCodec.TAG_PARTY_IDS, new int[] {-5, Integer.MIN_VALUE, 0, 12});

            PartySyncRequest decoded = PartySyncRequestCodec.decode(raw).orElseThrow();

            assertTrue(decoded.idsSpecified());
            assertArrayEquals(new int[] {-5, Integer.MIN_VALUE, 0, 12}, decoded.partyIds());
        }

        @Test
        void unknownExtraKeysAreIgnored() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setIntArray(PartySyncRequestCodec.TAG_PARTY_IDS, new int[] {3});
            raw.setString("junk", "x");
            raw.setInteger("another", 7);

            assertArrayEquals(new int[] {3}, PartySyncRequestCodec.decode(raw).orElseThrow().partyIds());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> PartySyncRequestCodec.encode(null));

            assertEquals("request", error.getMessage());
        }

        @Test
        void partyIdsReturnsDefensiveCopies() {
            int[] source = {1, 2};
            PartySyncRequest request = PartySyncRequest.restrictedTo(source);
            source[0] = 99;

            int[] exposed = request.partyIds();
            exposed[1] = 77;

            assertArrayEquals(new int[] {1, 2}, request.partyIds());
            assertEquals(2, request.partyIdCount());
        }

        @Test
        void nullPartyIdsIsTreatedAsEmpty() {
            PartySyncRequest request = new PartySyncRequest(null, true);

            assertEquals(0, request.partyIdCount());
            assertTrue(request.idsSpecified());
        }
    }

    @Nested
    class Rules {

        @Test
        void emptyIdsRequestSendsNothing() {
            assertTrue(PartySyncRules.sendsNothing(true, true, false, false));
        }

        @Test
        void emptyPlayersSendsNothing() {
            assertTrue(PartySyncRules.sendsNothing(false, false, true, true));
        }

        @Test
        void emptyFlagIgnoredWhenNotProvided() {
            assertFalse(PartySyncRules.sendsNothing(false, true, false, false), "idsEmpty ignored when idsProvided is false");
            assertFalse(PartySyncRules.sendsNothing(false, false, false, true), "playersEmpty ignored when playersProvided is false");
        }

        @Test
        void bothEmptyFlagsIgnoredWhenNotProvided() {
            assertFalse(PartySyncRules.sendsNothing(false, true, false, true));
        }

        @Test
        void nonEmptyIdsWithNullPlayersSendsPacket() {
            assertFalse(PartySyncRules.sendsNothing(true, false, false, false));
        }

        @Test
        void allFalseSendsSomething() {
            assertFalse(PartySyncRules.sendsNothing(false, false, false, false));
        }

        @Test
        void mergeFlagFollowsIdsProvided() {
            assertFalse(PartySyncRules.mergeFlag(false));
            assertTrue(PartySyncRules.mergeFlag(true));
        }

        @Test
        void clearsBeforeApplyIsNegatedMerge() {
            assertTrue(PartySyncRules.clearsBeforeApply(false));
            assertFalse(PartySyncRules.clearsBeforeApply(true));
        }
    }

    @Nested
    class PayloadCodec {

        @Test
        void roundTripPreservesOrderIdsAndConfig() {
            PartySyncPayload original = PartySyncPayload.of(List.of(
                    new PartySyncEntry(7, config("name", 1)),
                    new PartySyncEntry(3, config("name", 2)),
                    new PartySyncEntry(9, config("name", 3))), false);

            PartySyncPayload decoded = PartySyncPayloadCodec.decode(PartySyncPayloadCodec.encode(original)).orElseThrow();

            assertEquals(3, decoded.entries().size());
            assertEquals(7, decoded.entries().get(0).partyId());
            assertEquals(1, decoded.entries().get(0).config().getInteger("name"));
            assertEquals(3, decoded.entries().get(1).partyId());
            assertEquals(2, decoded.entries().get(1).config().getInteger("name"));
            assertEquals(9, decoded.entries().get(2).partyId());
            assertEquals(3, decoded.entries().get(2).config().getInteger("name"));
            assertFalse(decoded.merge());
        }

        @Test
        void emptyEntriesMergeTrue() {
            PartySyncPayload original = PartySyncPayload.of(List.of(), true);

            NBTTagCompound encoded = PartySyncPayloadCodec.encode(original);
            assertTrue(encoded.hasKey(PartySyncPayloadCodec.TAG_PARTY_LIST));
            assertEquals(TAG_LIST, encoded.getTag(PartySyncPayloadCodec.TAG_PARTY_LIST).getId());
            assertEquals(0, encoded.getTagList(PartySyncPayloadCodec.TAG_PARTY_LIST).tagCount());
            assertTrue(encoded.getBoolean(PartySyncPayloadCodec.TAG_MERGE));
            assertEquals(2, NbtCompat.sortedKeys(encoded).size());
        }

        @Test
        void ofComputesMergeFromIdsProvided() {
            List<PartySyncEntry> entries = List.of(new PartySyncEntry(1, config("k", 1)));

            assertTrue(PartySyncPayload.of(entries, true).merge());
            assertFalse(PartySyncPayload.of(entries, false).merge());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(PartySyncPayloadCodec.decode(null).isEmpty());
        }

        @Test
        void missingMergeIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(PartySyncPayloadCodec.TAG_PARTY_LIST, new NBTTagList());

            assertTrue(PartySyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void mergeAsIntIsRejected() {
            NBTTagCompound raw = rawPayload(true, new NBTTagList());
            raw.setInteger(PartySyncPayloadCodec.TAG_MERGE, 1);

            assertTrue(PartySyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void missingDataIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setBoolean(PartySyncPayloadCodec.TAG_MERGE, true);

            assertTrue(PartySyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void dataIsCompoundInsteadOfListIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(PartySyncPayloadCodec.TAG_PARTY_LIST, new NBTTagCompound());
            raw.setBoolean(PartySyncPayloadCodec.TAG_MERGE, true);

            assertTrue(PartySyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void elementIsStringIsRejected() {
            assertTrue(PartySyncPayloadCodec.decode(rawPayload(true, list(new NBTTagString("", "x")))).isEmpty());
        }

        @Test
        void elementMissingPartyIdIsRejected() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertTrue(PartySyncPayloadCodec.decode(rawPayload(true, list(element))).isEmpty());
        }

        @Test
        void elementPartyIdAsStringIsRejected() {
            NBTTagCompound element = new NBTTagCompound();
            element.setString(PartySyncPayloadCodec.TAG_PARTY_ID, "5");
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertTrue(PartySyncPayloadCodec.decode(rawPayload(true, list(element))).isEmpty());
        }

        @Test
        void elementMissingConfigIsRejected() {
            assertTrue(PartySyncPayloadCodec.decode(rawPayload(true, list(element(5, null)))).isEmpty());
        }

        @Test
        void elementConfigIsListIsRejected() {
            NBTTagCompound element = new NBTTagCompound();
            element.setInteger(PartySyncPayloadCodec.TAG_PARTY_ID, 5);
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, new NBTTagList());

            assertTrue(PartySyncPayloadCodec.decode(rawPayload(true, list(element))).isEmpty());
        }

        @Test
        void badElementAfterGoodIsRejectedAsWhole() {
            NBTTagCompound good = element(1, config("name", 1));
            NBTTagCompound bad = new NBTTagCompound();
            bad.setInteger(PartySyncPayloadCodec.TAG_PARTY_ID, 2);
            bad.setString(PartySyncPayloadCodec.TAG_PARTY_CONFIG, "not a compound");

            assertTrue(PartySyncPayloadCodec.decode(rawPayload(true, list(good, bad))).isEmpty());
        }

        @Test
        void deepCopyConstructorDoesNotShareStateWithInput() {
            NBTTagCompound source = config("name", 1);
            PartySyncEntry entry = new PartySyncEntry(5, source);
            source.setInteger("name", 99);

            assertEquals(1, entry.config().getInteger("name"));
        }

        @Test
        void entriesAreUnmodifiable() {
            PartySyncPayload payload = PartySyncPayload.of(List.of(new PartySyncEntry(1, config("k", 1))), true);

            assertThrows(UnsupportedOperationException.class, () -> payload.entries().clear());
        }

        @Test
        void ofRejectsNullEntriesAndNullElement() {
            List<PartySyncEntry> withNull = new ArrayList<>();
            withNull.add(null);
            assertThrows(NullPointerException.class, () -> PartySyncPayload.of(null, true));
            assertThrows(NullPointerException.class, () -> PartySyncPayload.of(withNull, true));
        }

        @Test
        void entryRejectsNullConfig() {
            assertThrows(NullPointerException.class, () -> new PartySyncEntry(1, null));
        }

        @Test
        void entriesAreDeepCopiedOnAccess() {
            PartySyncPayload payload = PartySyncPayload.of(List.of(new PartySyncEntry(5, config("name", 1))), true);

            payload.entries().get(0).config().setInteger("name", 99);

            assertEquals(1, payload.entries().get(0).config().getInteger("name"));
        }

        @Test
        void decodeDeepCopiesConfig() {
            NBTTagCompound raw = rawPayload(true, list(element(5, config("name", 1))));
            PartySyncPayload decoded = PartySyncPayloadCodec.decode(raw).orElseThrow();

            NBTTagList rawList = raw.getTagList(PartySyncPayloadCodec.TAG_PARTY_LIST);
            NbtCompat.getCompoundAt(rawList, 0)
                    .getCompoundTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG).setInteger("name", 99);

            assertEquals(1, decoded.entries().get(0).config().getInteger("name"));
        }

        @Test
        void encodeOutputDoesNotShareStateWithPayload() {
            PartySyncEntry entry = new PartySyncEntry(5, config("name", 1));
            PartySyncPayload payload = PartySyncPayload.of(List.of(entry), true);
            NBTTagCompound encoded = PartySyncPayloadCodec.encode(payload);

            NBTTagList encodedList = encoded.getTagList(PartySyncPayloadCodec.TAG_PARTY_LIST);
            NbtCompat.getCompoundAt(encodedList, 0)
                    .getCompoundTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG).setInteger("name", 99);

            assertEquals(1, payload.entries().get(0).config().getInteger("name"));
        }

        @Test
        void bytePartyIdIsNarrowedLikeUpstream() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_ID, new NBTTagByte("", (byte) 5));
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertEquals(5, decodeFirstPartyId(element));
        }

        @Test
        void longPartyIdIsNarrowedLikeUpstream() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_ID, new NBTTagLong("", 7L));
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertEquals(7, decodeFirstPartyId(element));
        }

        @Test
        void longPartyIdIsTruncatedToLowBits() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_ID, new NBTTagLong("", 0x1_0000_0007L));
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertEquals(7, decodeFirstPartyId(element));
        }

        @Test
        void shortPartyIdIsNarrowedLikeUpstream() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_ID, new NBTTagShort("", (short) 12));
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertEquals(12, decodeFirstPartyId(element));
        }

        @Test
        void floatPartyIdIsFlooredLikeUpstream() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_ID, new NBTTagFloat("", -1.5F));
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertEquals(-2, decodeFirstPartyId(element));
        }

        @Test
        void negativeDoublePartyIdFloorsDown() {
            NBTTagCompound element = new NBTTagCompound();
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_ID, new NBTTagDouble("", -2.1D));
            element.setTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG, config("name", 1));

            assertEquals(-3, decodeFirstPartyId(element));
        }

        @Test
        void decodeEmptyDataWithMergeTrueKeepsRegistry() {
            PartySyncPayload decoded = PartySyncPayloadCodec.decode(rawPayload(true, new NBTTagList())).orElseThrow();

            assertTrue(decoded.entries().isEmpty());
            assertTrue(decoded.merge());
        }

        @Test
        void decodeEmptyDataWithMergeFalseClearsRegistry() {
            PartySyncPayload decoded = PartySyncPayloadCodec.decode(rawPayload(false, new NBTTagList())).orElseThrow();

            assertTrue(decoded.entries().isEmpty());
            assertFalse(decoded.merge());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> PartySyncPayloadCodec.encode(null));

            assertEquals("payload", error.getMessage());
        }

        @Test
        void encodeRejectsMemberSnapshotWithoutCompletionCounts() {
            var payload = PartySyncPayload.of(List.of(new PartySyncEntry(5, new NBTTagCompound())), false);

            assertThrows(IllegalArgumentException.class, () -> PartySyncPayloadCodec.encode(payload));
        }

        @Test
        void fromWireRejectsNullEntries() {
            assertThrows(NullPointerException.class, () -> PartySyncPayload.fromWire(null, true));
        }

        @Test
        void unknownKeysAreIgnored() {
            NBTTagCompound element = element(5, config("name", 1));
            element.setInteger("extra", 1);
            NBTTagCompound raw = rawPayload(false, list(element));
            raw.setString("junk", "x");

            PartySyncPayload decoded = PartySyncPayloadCodec.decode(raw).orElseThrow();

            assertFalse(decoded.merge());
            assertEquals(1, decoded.entries().size());
            assertEquals(5, decoded.entries().get(0).partyId());
            assertEquals(1, decoded.entries().get(0).config().getInteger("name"));
        }

        @Test
        void fromWireKeepsWireMerge() {
            assertTrue(PartySyncPayload.fromWire(List.of(), true).merge());
            assertFalse(PartySyncPayload.fromWire(List.of(), false).merge());
        }

        @Test
        void decodeDoesNotMutatePayload() {
            NBTTagCompound raw = rawPayload(true, list(element(5, config("name", 1)), element(6, config("name", 2))));
            NBTTagCompound before = (NBTTagCompound) raw.copy();

            PartySyncPayloadCodec.decode(raw);

            assertEquals(before.toString(), raw.toString());
        }
    }
}
