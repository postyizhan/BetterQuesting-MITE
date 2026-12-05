package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NameSyncTest {

    private static final int TAG_LIST = 9;
    private static final UUID ID_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID ID_B = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID ID_C = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    private static NBTTagList list(net.minecraft.NBTBase... elements) {
        NBTTagList list = new NBTTagList();
        for (net.minecraft.NBTBase element : elements) {
            list.appendTag(element);
        }
        return list;
    }

    private static NBTTagList stringList(String... values) {
        NBTTagList list = new NBTTagList();
        for (String value : values) {
            list.appendTag(new NBTTagString("", value));
        }
        return list;
    }

    private static NBTTagList uuidList(UUID... values) {
        NBTTagList list = new NBTTagList();
        for (UUID value : values) {
            list.appendTag(new NBTTagString("", value.toString()));
        }
        return list;
    }

    private static NBTTagCompound rawRequest(NBTTagList uuids, NBTTagList names) {
        NBTTagCompound raw = new NBTTagCompound();
        if (uuids != null) {
            raw.setTag(NameSyncRequestCodec.TAG_UUIDS, uuids);
        }
        if (names != null) {
            raw.setTag(NameSyncRequestCodec.TAG_NAMES, names);
        }
        return raw;
    }

    private static NBTTagCompound rawPayload(boolean merge, NBTTagList data) {
        NBTTagCompound raw = new NBTTagCompound();
        if (data != null) {
            raw.setTag(NameSyncPayloadCodec.TAG_DATA, data);
        }
        raw.setBoolean(NameSyncPayloadCodec.TAG_MERGE, merge);
        return raw;
    }

    private static NBTTagCompound entry(String uuid, String name, boolean op) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid);
        entry.setString("name", name);
        entry.setBoolean("isOP", op);
        return entry;
    }

    private static NameSyncRequest decodeRequest(NBTTagCompound raw) {
        return NameSyncRequestCodec.decode(raw).orElseThrow();
    }

    private static NameSyncPayload decodePayload(NBTTagCompound raw) {
        return NameSyncPayloadCodec.decode(raw).orElseThrow();
    }

    @Nested
    class RequestCodec {

        @Test
        void encodeEverythingWritesNoKeys() {
            NBTTagCompound encoded = NameSyncRequestCodec.encode(NameSyncRequest.everything());

            assertTrue(NbtCompat.sortedKeys(encoded).isEmpty());
        }

        @Test
        void encodeByIdsWritesOnlyUuidsInOrder() {
            NBTTagCompound encoded = NameSyncRequestCodec.encode(NameSyncRequest.byIds(List.of(ID_B, ID_A)));

            assertEquals(List.of("uuids"), NbtCompat.sortedKeys(encoded));
            assertEquals(TAG_LIST, encoded.getTag(NameSyncRequestCodec.TAG_UUIDS).getId());
            NBTTagList list = encoded.getTagList(NameSyncRequestCodec.TAG_UUIDS);
            assertEquals(2, list.tagCount());
            assertEquals(ID_B.toString(), list.tagAt(0).toString());
            assertEquals(ID_A.toString(), list.tagAt(1).toString());
        }

        @Test
        void encodeByNamesWritesOnlyNamesInOrder() {
            NBTTagCompound encoded = NameSyncRequestCodec.encode(NameSyncRequest.byNames(List.of("zeta", "alpha")));

            assertEquals(List.of("names"), NbtCompat.sortedKeys(encoded));
            NBTTagList list = encoded.getTagList(NameSyncRequestCodec.TAG_NAMES);
            assertEquals(2, list.tagCount());
            assertEquals("zeta", list.tagAt(0).toString());
            assertEquals("alpha", list.tagAt(1).toString());
        }

        @Test
        void encodeByNamesSkipsEmptyNames() {
            NBTTagCompound encoded = NameSyncRequestCodec.encode(NameSyncRequest.byNames(List.of("", "alpha")));

            assertEquals(List.of("names"), NbtCompat.sortedKeys(encoded));
            NBTTagList list = encoded.getTagList(NameSyncRequestCodec.TAG_NAMES);
            assertEquals(1, list.tagCount());
            assertEquals("alpha", ((NBTTagString) list.tagAt(0)).data);
        }

        @Test
        void encodeOfWritesBothKeys() {
            NBTTagCompound encoded = NameSyncRequestCodec.encode(
                    NameSyncRequest.of(List.of(ID_A), List.of("alpha")));

            assertEquals(List.of("names", "uuids"), NbtCompat.sortedKeys(encoded));
            assertEquals(1, encoded.getTagList(NameSyncRequestCodec.TAG_UUIDS).tagCount());
            assertEquals(1, encoded.getTagList(NameSyncRequestCodec.TAG_NAMES).tagCount());
        }

        @Test
        void encodeWritesKeyForEmptyLists() {
            NBTTagCompound encoded = NameSyncRequestCodec.encode(NameSyncRequest.of(List.of(), List.of()));

            assertEquals(List.of("names", "uuids"), NbtCompat.sortedKeys(encoded));
            assertEquals(TAG_LIST, encoded.getTag(NameSyncRequestCodec.TAG_UUIDS).getId());
            assertEquals(0, encoded.getTagList(NameSyncRequestCodec.TAG_UUIDS).tagCount());
            assertEquals(TAG_LIST, encoded.getTag(NameSyncRequestCodec.TAG_NAMES).getId());
            assertEquals(0, encoded.getTagList(NameSyncRequestCodec.TAG_NAMES).tagCount());
        }

        @Test
        void roundTripEverything() {
            NameSyncRequest decoded = decodeRequest(NameSyncRequestCodec.encode(NameSyncRequest.everything()));

            assertTrue(decoded.requestsEverything());
            assertFalse(decoded.uuidsSpecified());
            assertFalse(decoded.namesSpecified());
            assertTrue(decoded.uuids().isEmpty());
            assertTrue(decoded.names().isEmpty());
        }

        @Test
        void roundTripByIds() {
            NameSyncRequest decoded = decodeRequest(
                    NameSyncRequestCodec.encode(NameSyncRequest.byIds(List.of(ID_A, ID_C))));

            assertTrue(decoded.uuidsSpecified());
            assertFalse(decoded.namesSpecified());
            assertFalse(decoded.requestsEverything());
            assertEquals(List.of(ID_A, ID_C), decoded.uuids());
            assertTrue(decoded.names().isEmpty());
        }

        @Test
        void roundTripByNames() {
            NameSyncRequest decoded = decodeRequest(
                    NameSyncRequestCodec.encode(NameSyncRequest.byNames(List.of("alpha", "beta"))));

            assertFalse(decoded.uuidsSpecified());
            assertTrue(decoded.namesSpecified());
            assertFalse(decoded.requestsEverything());
            assertEquals(List.of("alpha", "beta"), decoded.names());
            assertTrue(decoded.uuids().isEmpty());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> NameSyncRequestCodec.encode(null));

            assertEquals("request", error.getMessage());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(NameSyncRequestCodec.decode(null).isEmpty());
        }

        @Test
        void uuidsAsCompoundIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(NameSyncRequestCodec.TAG_UUIDS, new NBTTagCompound());

            assertTrue(NameSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void uuidElementAsIntIsRejected() {
            assertTrue(NameSyncRequestCodec.decode(rawRequest(list(new NBTTagInt("", 1)), null)).isEmpty());
        }

        @Test
        void uuidElementAsNonUuidStringIsRejected() {
            assertTrue(NameSyncRequestCodec.decode(rawRequest(stringList("not-a-uuid"), null)).isEmpty());
        }

        @Test
        void uuidElementWithNullDataIsRejected() {
            assertTrue(NameSyncRequestCodec.decode(rawRequest(list(new NBTTagString("")), null)).isEmpty());
        }

        @Test
        void nameElementWithNullDataIsRejected() {
            assertTrue(NameSyncRequestCodec.decode(rawRequest(null, list(new NBTTagString("")))).isEmpty());
        }

        @Test
        void badUuidAfterGoodIsRejected() {
            NBTTagList mixed = list(new NBTTagString("", ID_A.toString()), new NBTTagString("", "junk"));

            assertTrue(NameSyncRequestCodec.decode(rawRequest(mixed, null)).isEmpty());
        }

        @Test
        void namesAsCompoundIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(NameSyncRequestCodec.TAG_NAMES, new NBTTagCompound());

            assertTrue(NameSyncRequestCodec.decode(raw).isEmpty());
        }

        @Test
        void namesElementAsIntIsRejected() {
            assertTrue(NameSyncRequestCodec.decode(rawRequest(null, list(new NBTTagInt("", 1)))).isEmpty());
        }

        @Test
        void namesElementAsEmptyStringIsAccepted() {
            NameSyncRequest decoded = decodeRequest(rawRequest(null, stringList("", "alpha")));

            assertTrue(decoded.namesSpecified());
            assertEquals(List.of("", "alpha"), decoded.names());
        }

        @Test
        void missingBothKeysRequestsEverything() {
            NameSyncRequest decoded = decodeRequest(new NBTTagCompound());

            assertTrue(decoded.requestsEverything());
            assertFalse(decoded.uuidsSpecified());
            assertFalse(decoded.namesSpecified());
        }

        @Test
        void onlyUuidsLeavesNamesUnspecified() {
            NameSyncRequest decoded = decodeRequest(rawRequest(uuidList(ID_A), null));

            assertTrue(decoded.uuidsSpecified());
            assertFalse(decoded.namesSpecified());
        }

        @Test
        void onlyNamesLeavesUuidsUnspecified() {
            NameSyncRequest decoded = decodeRequest(rawRequest(null, stringList("alpha")));

            assertFalse(decoded.uuidsSpecified());
            assertTrue(decoded.namesSpecified());
        }

        @Test
        void emptyListsDecodeAsSpecified() {
            NameSyncRequest decoded = decodeRequest(rawRequest(new NBTTagList(), new NBTTagList()));

            assertTrue(decoded.uuidsSpecified());
            assertTrue(decoded.namesSpecified());
            assertFalse(decoded.requestsEverything());
        }

        @Test
        void oneDimensionEmptyOtherMissingIsNotEverything() {
            NameSyncRequest decoded = decodeRequest(rawRequest(new NBTTagList(), null));

            assertFalse(decoded.requestsEverything());
            assertTrue(decoded.uuidsSpecified());
            assertFalse(decoded.namesSpecified());
        }

        @Test
        void unknownKeysAreIgnored() {
            NBTTagCompound raw = rawRequest(uuidList(ID_A), stringList("alpha"));
            raw.setString("junk", "x");
            raw.setInteger("another", 7);

            NameSyncRequest decoded = decodeRequest(raw);

            assertEquals(List.of(ID_A), decoded.uuids());
            assertEquals(List.of("alpha"), decoded.names());
        }

        @Test
        void decodeDoesNotMutatePayload() {
            NBTTagCompound raw = rawRequest(uuidList(ID_A, ID_B), stringList("alpha", "beta"));
            String before = raw.toString();

            NameSyncRequestCodec.decode(raw);

            assertEquals(before, raw.toString());
        }

        @Test
        void listsAreDefensiveCopies() {
            List<UUID> uuids = new ArrayList<>(List.of(ID_A));
            List<String> names = new ArrayList<>(List.of("alpha"));
            NameSyncRequest request = NameSyncRequest.of(uuids, names);
            uuids.add(ID_B);
            names.add("beta");

            assertEquals(List.of(ID_A), request.uuids());
            assertEquals(List.of("alpha"), request.names());
        }

        @Test
        void accessorsReturnUnmodifiableLists() {
            NameSyncRequest request = NameSyncRequest.byIds(List.of(ID_A));

            assertThrows(UnsupportedOperationException.class, () -> request.uuids().clear());
            assertThrows(UnsupportedOperationException.class, () -> request.names().clear());
        }

        @Test
        void constructorRejectsNullUuidElement() {
            List<UUID> withNull = new ArrayList<>();
            withNull.add(null);
            assertThrows(NullPointerException.class, () -> NameSyncRequest.byIds(withNull));
        }

        @Test
        void constructorRejectsNullNameElement() {
            List<String> withNull = new ArrayList<>();
            withNull.add(null);
            assertThrows(NullPointerException.class, () -> NameSyncRequest.byNames(withNull));
        }

        @Test
        void nullListsAreTreatedAsEmpty() {
            NameSyncRequest request = new NameSyncRequest(null, null, true, true);

            assertTrue(request.uuids().isEmpty());
            assertTrue(request.names().isEmpty());
        }
    }

    @Nested
    class Rules {

        @Test
        void hasSelectionIsFalseWhenNothingSpecified() {
            assertFalse(NameSyncRules.hasSelection(false, false));
        }

        @Test
        void hasSelectionIsTrueWhenOnlyUuidsSpecified() {
            assertTrue(NameSyncRules.hasSelection(true, false));
        }

        @Test
        void hasSelectionIsTrueWhenOnlyNamesSpecified() {
            assertTrue(NameSyncRules.hasSelection(false, true));
        }

        @Test
        void hasSelectionIsTrueWhenBothSpecified() {
            assertTrue(NameSyncRules.hasSelection(true, true));
        }

        @Test
        void mergeFlagFollowsSelection() {
            assertFalse(NameSyncRules.mergeFlag(false));
            assertTrue(NameSyncRules.mergeFlag(true));
        }

        @Test
        void clearsBeforeApplyIsNegatedMerge() {
            assertTrue(NameSyncRules.clearsBeforeApply(false));
            assertFalse(NameSyncRules.clearsBeforeApply(true));
        }
    }

    @Nested
    class PayloadCodec {

        @Test
        void roundTripPreservesOrderAndEntryFields() {
            NameSyncPayload original = NameSyncPayload.of(List.of(
                    new NameSyncEntry(entry(ID_B.toString(), "bravo", false)),
                    new NameSyncEntry(entry(ID_A.toString(), "alpha", true)),
                    new NameSyncEntry(entry(ID_C.toString(), "charlie", false))), false);

            NameSyncPayload decoded = decodePayload(NameSyncPayloadCodec.encode(original));

            assertEquals(3, decoded.entries().size());
            assertEquals(ID_B.toString(), decoded.entries().get(0).entry().getString("uuid"));
            assertEquals("bravo", decoded.entries().get(0).entry().getString("name"));
            assertFalse(decoded.entries().get(0).entry().getBoolean("isOP"));
            assertEquals(ID_A.toString(), decoded.entries().get(1).entry().getString("uuid"));
            assertEquals("alpha", decoded.entries().get(1).entry().getString("name"));
            assertTrue(decoded.entries().get(1).entry().getBoolean("isOP"));
            assertEquals(ID_C.toString(), decoded.entries().get(2).entry().getString("uuid"));
            assertEquals("charlie", decoded.entries().get(2).entry().getString("name"));
            assertFalse(decoded.entries().get(2).entry().getBoolean("isOP"));
            assertFalse(decoded.merge());
        }

        @Test
        void emptyEntriesMergeTrueWritesEmptyList() {
            NBTTagCompound encoded = NameSyncPayloadCodec.encode(NameSyncPayload.of(List.of(), true));

            assertTrue(encoded.hasKey(NameSyncPayloadCodec.TAG_DATA));
            assertEquals(TAG_LIST, encoded.getTag(NameSyncPayloadCodec.TAG_DATA).getId());
            assertEquals(0, encoded.getTagList(NameSyncPayloadCodec.TAG_DATA).tagCount());
            assertTrue(encoded.getBoolean(NameSyncPayloadCodec.TAG_MERGE));
            assertEquals(List.of("data", "merge"), NbtCompat.sortedKeys(encoded));
        }

        @Test
        void ofComputesMergeFromSelection() {
            List<NameSyncEntry> entries = List.of(new NameSyncEntry(entry(ID_A.toString(), "alpha", false)));

            assertTrue(NameSyncPayload.of(entries, true).merge());
            assertFalse(NameSyncPayload.of(entries, false).merge());
        }

        @Test
        void fromWireKeepsWireMerge() {
            assertTrue(NameSyncPayload.fromWire(List.of(), true).merge());
            assertFalse(NameSyncPayload.fromWire(List.of(), false).merge());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(NameSyncPayloadCodec.decode(null).isEmpty());
        }

        @Test
        void missingMergeIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(NameSyncPayloadCodec.TAG_DATA, new NBTTagList());

            assertTrue(NameSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void mergeAsIntIsRejected() {
            NBTTagCompound raw = rawPayload(true, new NBTTagList());
            raw.setInteger(NameSyncPayloadCodec.TAG_MERGE, 1);

            assertTrue(NameSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void missingDataIsRejected() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setBoolean(NameSyncPayloadCodec.TAG_MERGE, true);

            assertTrue(NameSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void dataAsCompoundIsRejected() {
            NBTTagCompound raw = rawPayload(true, null);
            raw.setTag(NameSyncPayloadCodec.TAG_DATA, new NBTTagCompound());

            assertTrue(NameSyncPayloadCodec.decode(raw).isEmpty());
        }

        @Test
        void elementAsStringIsRejected() {
            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(new NBTTagString("", "x")))).isEmpty());
        }

        @Test
        void elementAsIntIsRejected() {
            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(new NBTTagInt("", 1)))).isEmpty());
        }

        @Test
        void badElementAfterGoodIsRejectedAsWhole() {
            NBTTagCompound good = entry(ID_A.toString(), "alpha", false);

            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(good, new NBTTagString("", "x")))).isEmpty());
        }

        @Test
        void entryConstructorDeepCopiesInput() {
            NBTTagCompound source = entry(ID_A.toString(), "alpha", false);
            NameSyncEntry nameEntry = new NameSyncEntry(source);
            source.setString("name", "changed");

            assertEquals("alpha", nameEntry.entry().getString("name"));
        }

        @Test
        void entriesAccessorDoesNotShareState() {
            NameSyncPayload payload = NameSyncPayload.of(List.of(new NameSyncEntry(entry(ID_A.toString(), "alpha", false))), true);

            payload.entries().get(0).entry().setString("name", "changed");

            assertEquals("alpha", payload.entries().get(0).entry().getString("name"));
        }

        @Test
        void decodeDeepCopiesEntries() {
            NBTTagCompound raw = rawPayload(true, list(entry(ID_A.toString(), "alpha", false)));
            NameSyncPayload decoded = decodePayload(raw);

            NbtCompat.getCompoundAt(raw.getTagList(NameSyncPayloadCodec.TAG_DATA), 0).setString("name", "changed");

            assertEquals("alpha", decoded.entries().get(0).entry().getString("name"));
        }

        @Test
        void encodeOutputDoesNotShareStateWithPayload() {
            NameSyncPayload payload = NameSyncPayload.of(List.of(new NameSyncEntry(entry(ID_A.toString(), "alpha", false))), true);
            NBTTagCompound encoded = NameSyncPayloadCodec.encode(payload);

            NbtCompat.getCompoundAt(encoded.getTagList(NameSyncPayloadCodec.TAG_DATA), 0).setString("name", "changed");

            assertEquals("alpha", payload.entries().get(0).entry().getString("name"));
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> NameSyncPayloadCodec.encode(null));

            assertEquals("payload", error.getMessage());
        }

        @Test
        void entriesAreUnmodifiable() {
            NameSyncPayload payload = NameSyncPayload.of(List.of(), true);

            assertThrows(UnsupportedOperationException.class, () -> payload.entries().clear());
        }

        @Test
        void ofRejectsNullEntriesAndNullElement() {
            List<NameSyncEntry> withNull = new ArrayList<>();
            withNull.add(null);
            assertThrows(NullPointerException.class, () -> NameSyncPayload.of(null, true));
            assertThrows(NullPointerException.class, () -> NameSyncPayload.of(withNull, true));
        }

        @Test
        void fromWireRejectsNullListAndNullElement() {
            List<NameSyncEntry> withNull = new ArrayList<>();
            withNull.add(null);
            assertThrows(NullPointerException.class, () -> NameSyncPayload.fromWire(null, true));
            assertThrows(NullPointerException.class, () -> NameSyncPayload.fromWire(withNull, true));
        }

        @Test
        void entryRejectsNullCompound() {
            assertThrows(NullPointerException.class, () -> new NameSyncEntry(null));
        }

        @Test
        void decodeEmptyDataKeepsMergeFlag() {
            assertTrue(decodePayload(rawPayload(true, new NBTTagList())).merge());
            assertFalse(decodePayload(rawPayload(false, new NBTTagList())).merge());
        }

        @Test
        void encodeEmptyEntriesWithMergeFalse() {
            NBTTagCompound encoded = NameSyncPayloadCodec.encode(NameSyncPayload.of(List.of(), false));

            assertTrue(encoded.hasKey(NameSyncPayloadCodec.TAG_DATA));
            assertEquals(TAG_LIST, encoded.getTag(NameSyncPayloadCodec.TAG_DATA).getId());
            assertEquals(0, encoded.getTagList(NameSyncPayloadCodec.TAG_DATA).tagCount());
            assertFalse(encoded.getBoolean(NameSyncPayloadCodec.TAG_MERGE));
            assertEquals(List.of("data", "merge"), NbtCompat.sortedKeys(encoded));
        }

        @Test
        void entryWithMissingInnerKeysIsRejected() {
            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(new NBTTagCompound()))).isEmpty());
        }

        @Test
        void entryWithWrongInnerTypesIsRejected() {
            NBTTagCompound wrongTypes = new NBTTagCompound();
            wrongTypes.setInteger("uuid", 123);
            wrongTypes.setInteger("name", 456);

            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(wrongTypes))).isEmpty());
        }

        @Test
        void entryWithUnparseableUuidIsRejected() {
            assertTrue(NameSyncPayloadCodec.decode(
                rawPayload(true, list(entry("not-a-uuid", "alpha", false)))).isEmpty());
        }

        @Test
        void entryWithAbbreviatedUuidIsRejected() {
            // Java 17 的 UUID.fromString 接受 "1-1-1-1-1"；规范化文本与原文不一致必须拒绝
            assertTrue(NameSyncPayloadCodec.decode(
                rawPayload(true, list(entry("1-1-1-1-1", "alpha", false)))).isEmpty());
        }

        @Test
        void entryWithEmptyNameIsAccepted() {
            // 旧存档的 NameCache 可能存有空名；服务端会原样写出，不能因此整包拒绝
            NameSyncPayload decoded = decodePayload(
                rawPayload(true, list(entry(ID_A.toString(), "", false))));

            assertEquals(1, decoded.entries().size());
            assertEquals("", decoded.entries().get(0).entry().getString("name"));
        }

        @Test
        void entryWithNonStringUuidIsRejected() {
            NBTTagCompound element = entry(ID_A.toString(), "alpha", false);
            element.setInteger(NameSyncPayloadCodec.TAG_UUID, 7);

            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(element))).isEmpty());
        }

        @Test
        void entryWithNonByteOpFlagIsRejected() {
            NBTTagCompound element = entry(ID_A.toString(), "alpha", false);
            element.setBoolean(NameSyncPayloadCodec.TAG_IS_OP, true);
            element.setInteger(NameSyncPayloadCodec.TAG_IS_OP, 1);

            assertTrue(NameSyncPayloadCodec.decode(rawPayload(true, list(element))).isEmpty());
        }

        @Test
        void badEntryAfterGoodIsRejectedBeforeAnyApply() {
            NBTTagCompound good = entry(ID_A.toString(), "alpha", false);
            NBTTagCompound bad = entry(ID_B.toString(), "bravo", false);
            bad.setString(NameSyncPayloadCodec.TAG_UUID, "not-a-uuid");

            assertTrue(NameSyncPayloadCodec.decode(rawPayload(false, list(good, bad))).isEmpty());
        }

        @Test
        void unknownOuterKeysAreIgnored() {
            NBTTagCompound raw = rawPayload(true, list(entry(ID_A.toString(), "alpha", false)));
            raw.setString("junk", "x");

            NameSyncPayload decoded = decodePayload(raw);

            assertEquals(1, decoded.entries().size());
            assertEquals("alpha", decoded.entries().get(0).entry().getString("name"));
        }

        @Test
        void decodeDoesNotMutatePayload() {
            NBTTagCompound raw = rawPayload(true, list(entry(ID_A.toString(), "alpha", false)));
            String before = raw.toString();

            NameSyncPayloadCodec.decode(raw);

            assertEquals(before, raw.toString());
        }
    }
}
