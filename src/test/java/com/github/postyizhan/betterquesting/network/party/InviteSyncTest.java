package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InviteSyncTest {

    private static final int TAG_INT = 3;
    private static final int TAG_LIST = 9;
    private static final int TAG_INT_ARRAY = 11;

    private static NBTTagList list(NBTBase... elements) {
        NBTTagList list = new NBTTagList();
        for (NBTBase element : elements) {
            list.appendTag(element);
        }
        return list;
    }

    private static NBTTagCompound inboxPayload(NBTTagList data) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);
        raw.setTag(InviteSyncCodec.TAG_INBOX, data);
        return raw;
    }

    private static NBTTagCompound revokedPayload(int... ids) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_REVOKED);
        raw.setIntArray(InviteSyncCodec.TAG_REVOKED_IDS, ids);
        return raw;
    }

    private static NBTTagCompound player(String uuid, int... partyIds) {
        NBTTagCompound player = new NBTTagCompound();
        player.setString("uuid", uuid);
        NBTTagList invites = new NBTTagList();
        for (int partyId : partyIds) {
            NBTTagCompound invite = new NBTTagCompound();
            invite.setInteger("partyID", partyId);
            invites.appendTag(invite);
        }
        player.setTag("invites", invites);
        return player;
    }

    private static NBTTagList inviteListOf(NBTTagList inbox, int index) {
        return NbtCompat.getCompoundAt(inbox, index).getTagList("invites");
    }

    @Nested
    class Message {

        @Test
        void inboxCopiesInputList() {
            NBTTagList source = list(player("00000000-0000-0000-0000-000000000001", 5));
            InviteSyncMessage message = InviteSyncMessage.inbox(source);
            source.appendTag(player("00000000-0000-0000-0000-000000000002", 6));

            assertEquals(1, message.inbox().tagCount());
        }

        @Test
        void inboxCopiesElementsIndependentlyOfInput() {
            NBTTagCompound original = player("00000000-0000-0000-0000-000000000001", 5);
            InviteSyncMessage message = InviteSyncMessage.inbox(list(original));
            original.setString("uuid", "00000000-0000-0000-0000-000000000009");
            original.getTagList("invites").appendTag(new NBTTagCompound());

            assertEquals("00000000-0000-0000-0000-000000000001",
                    NbtCompat.getCompoundAt(message.inbox(), 0).getString("uuid"));
            assertEquals(1, inviteListOf(message.inbox(), 0).tagCount());
        }

        @Test
        void inboxReturnedCopyDoesNotShareElementsWithMessage() {
            InviteSyncMessage message = InviteSyncMessage.inbox(list(player("00000000-0000-0000-0000-000000000001", 5)));
            NBTTagList first = message.inbox();

            NbtCompat.getCompoundAt(first, 0).setString("uuid", "mutated");

            assertEquals("00000000-0000-0000-0000-000000000001",
                    NbtCompat.getCompoundAt(message.inbox(), 0).getString("uuid"));
        }

        @Test
        void inboxReturnsFreshCopyOnEachAccess() {
            InviteSyncMessage message = InviteSyncMessage.inbox(list(player("00000000-0000-0000-0000-000000000001", 5)));

            message.inbox().appendTag(player("00000000-0000-0000-0000-000000000002", 6));

            assertEquals(1, message.inbox().tagCount());
        }

        @Test
        void nullInboxIsEmptyList() {
            InviteSyncMessage message = InviteSyncMessage.inbox(null);

            assertEquals(InviteSyncMessage.Kind.INBOX, message.kind());
            assertEquals(0, message.inbox().tagCount());
            assertEquals(0, message.revokedCount());
        }

        @Test
        void revokedKeepsOrderAndReturnsCopies() {
            InviteSyncMessage message = InviteSyncMessage.revoked(3, 7);

            assertEquals(InviteSyncMessage.Kind.REVOKED, message.kind());
            assertArrayEquals(new int[] {3, 7}, message.revokedPartyIds());
            assertEquals(2, message.revokedCount());

            message.revokedPartyIds()[0] = 99;
            assertArrayEquals(new int[] {3, 7}, message.revokedPartyIds());
        }

        @Test
        void revokedDefensiveCopiesVarargs() {
            int[] source = {3, 7};
            InviteSyncMessage message = InviteSyncMessage.revoked(source);
            source[0] = 99;

            assertArrayEquals(new int[] {3, 7}, message.revokedPartyIds());
        }

        @Test
        void emptyRevokedIsStillRevoked() {
            InviteSyncMessage message = InviteSyncMessage.revoked();

            assertEquals(InviteSyncMessage.Kind.REVOKED, message.kind());
            assertEquals(0, message.revokedCount());
            assertEquals(0, message.revokedPartyIds().length);
        }

        @Test
        void nullRevokedIsEmpty() {
            InviteSyncMessage message = InviteSyncMessage.revoked(null);

            assertEquals(InviteSyncMessage.Kind.REVOKED, message.kind());
            assertEquals(0, message.revokedCount());
            assertEquals(0, message.revokedPartyIds().length);
        }

        @Test
        void inboxHasNoRevokedIds() {
            assertEquals(0, InviteSyncMessage.inbox(list()).revokedPartyIds().length);
        }

        @Test
        void revokedHasEmptyInbox() {
            assertEquals(0, InviteSyncMessage.revoked(3, 7).inbox().tagCount());
        }
    }

    @Nested
    class Codec {

        @Test
        void encodeInboxWritesActionAndDataOnly() {
            NBTTagCompound encoded = InviteSyncCodec.encode(InviteSyncMessage.inbox(list()));

            assertEquals(TAG_INT, NbtCompat.getTagId(encoded, InviteSyncCodec.TAG_ACTION));
            assertEquals(InviteSyncCodec.ACTION_INBOX, encoded.getInteger(InviteSyncCodec.TAG_ACTION));
            assertEquals(TAG_LIST, NbtCompat.getTagId(encoded, InviteSyncCodec.TAG_INBOX));
            assertFalse(encoded.hasKey(InviteSyncCodec.TAG_REVOKED_IDS));
            assertEquals(List.of("action", "data"), NbtCompat.sortedKeys(encoded));
        }

        @Test
        void encodeRevokedWritesActionAndIdsOnly() {
            NBTTagCompound encoded = InviteSyncCodec.encode(InviteSyncMessage.revoked(3, 7));

            assertEquals(TAG_INT, NbtCompat.getTagId(encoded, InviteSyncCodec.TAG_ACTION));
            assertEquals(InviteSyncCodec.ACTION_REVOKED, encoded.getInteger(InviteSyncCodec.TAG_ACTION));
            assertEquals(TAG_INT_ARRAY, NbtCompat.getTagId(encoded, InviteSyncCodec.TAG_REVOKED_IDS));
            assertArrayEquals(new int[] {3, 7}, encoded.getIntArray(InviteSyncCodec.TAG_REVOKED_IDS));
            assertFalse(encoded.hasKey(InviteSyncCodec.TAG_INBOX));
            assertEquals(List.of("IDs", "action"), NbtCompat.sortedKeys(encoded));
        }

        @Test
        void encodeRevokedWritesEmptyIdsKey() {
            NBTTagCompound encoded = InviteSyncCodec.encode(InviteSyncMessage.revoked());

            assertTrue(encoded.hasKey(InviteSyncCodec.TAG_REVOKED_IDS));
            assertEquals(TAG_INT_ARRAY, NbtCompat.getTagId(encoded, InviteSyncCodec.TAG_REVOKED_IDS));
            assertEquals(0, encoded.getIntArray(InviteSyncCodec.TAG_REVOKED_IDS).length);
            assertFalse(encoded.hasKey(InviteSyncCodec.TAG_INBOX));
        }

        @Test
        void encodeInboxWritesEmptyDataKey() {
            NBTTagCompound encoded = InviteSyncCodec.encode(InviteSyncMessage.inbox(null));

            assertTrue(encoded.hasKey(InviteSyncCodec.TAG_INBOX));
            assertEquals(0, encoded.getTagList(InviteSyncCodec.TAG_INBOX).tagCount());
        }

        @Test
        void encodeOutputDoesNotShareListContainerWithMessage() {
            InviteSyncMessage message = InviteSyncMessage.inbox(list(player("00000000-0000-0000-0000-000000000001", 5)));
            NBTTagCompound encoded = InviteSyncCodec.encode(message);

            encoded.getTagList(InviteSyncCodec.TAG_INBOX).appendTag(new NBTTagString("", "junk"));

            assertEquals(1, message.inbox().tagCount());
        }

        @Test
        void encodeOutputDoesNotShareElementsWithMessage() {
            InviteSyncMessage message = InviteSyncMessage.inbox(list(player("00000000-0000-0000-0000-000000000001", 5)));
            NBTTagCompound encoded = InviteSyncCodec.encode(message);

            NbtCompat.getCompoundAt(encoded.getTagList(InviteSyncCodec.TAG_INBOX), 0).setString("uuid", "tampered");

            assertEquals("00000000-0000-0000-0000-000000000001",
                    NbtCompat.getCompoundAt(message.inbox(), 0).getString("uuid"));
        }

        @Test
        void roundTripInboxPreservesElementCountAndValues() {
            NBTTagList source = list(
                    player("00000000-0000-0000-0000-000000000001", 5, 9),
                    player("00000000-0000-0000-0000-000000000002", 3));

            InviteSyncMessage decoded = InviteSyncCodec
                    .decode(InviteSyncCodec.encode(InviteSyncMessage.inbox(source))).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.INBOX, decoded.kind());
            NBTTagList inbox = decoded.inbox();
            assertEquals(2, inbox.tagCount());
            assertEquals(2, inviteListOf(inbox, 0).tagCount());
            assertEquals(5, NbtCompat.getCompoundAt(inviteListOf(inbox, 0), 0).getInteger("partyID"));
            assertEquals(9, NbtCompat.getCompoundAt(inviteListOf(inbox, 0), 1).getInteger("partyID"));
            assertEquals(1, inviteListOf(inbox, 1).tagCount());
            assertEquals(3, NbtCompat.getCompoundAt(inviteListOf(inbox, 1), 0).getInteger("partyID"));
            assertEquals(0, decoded.revokedCount());
        }

        @Test
        void roundTripRevokedNonEmpty() {
            InviteSyncMessage decoded = InviteSyncCodec
                    .decode(InviteSyncCodec.encode(InviteSyncMessage.revoked(3, 7, -1))).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.REVOKED, decoded.kind());
            assertArrayEquals(new int[] {3, 7, -1}, decoded.revokedPartyIds());
            assertEquals(3, decoded.revokedCount());
        }

        @Test
        void roundTripRevokedEmpty() {
            InviteSyncMessage decoded = InviteSyncCodec
                    .decode(InviteSyncCodec.encode(InviteSyncMessage.revoked())).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.REVOKED, decoded.kind());
            assertEquals(0, decoded.revokedCount());
        }

        @Test
        void encodeNullThrows() {
            NullPointerException error = assertThrows(NullPointerException.class,
                    () -> InviteSyncCodec.encode(null));

            assertEquals("message", error.getMessage());
        }

        @Test
        void decodeNullIsEmpty() {
            assertTrue(InviteSyncCodec.decode(null).isEmpty());
        }

        @Test
        void missingActionIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setTag(InviteSyncCodec.TAG_INBOX, list());

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void byteActionIsEmpty() {
            NBTTagCompound raw = inboxPayload(list());
            raw.setTag(InviteSyncCodec.TAG_ACTION, new NBTTagByte("", (byte) 0));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void stringActionIsEmpty() {
            NBTTagCompound raw = inboxPayload(list());
            raw.setString(InviteSyncCodec.TAG_ACTION, "0");

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void shortActionIsEmpty() {
            NBTTagCompound raw = inboxPayload(list());
            raw.setTag(InviteSyncCodec.TAG_ACTION, new NBTTagShort("", (short) 0));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void longActionIsEmpty() {
            NBTTagCompound raw = inboxPayload(list());
            raw.setTag(InviteSyncCodec.TAG_ACTION, new NBTTagLong("", 1L));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void floatActionIsEmpty() {
            NBTTagCompound raw = inboxPayload(list());
            raw.setTag(InviteSyncCodec.TAG_ACTION, new NBTTagFloat("", 0.0F));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void doubleActionIsEmpty() {
            NBTTagCompound raw = inboxPayload(list());
            raw.setTag(InviteSyncCodec.TAG_ACTION, new NBTTagDouble("", 1.0D));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void unknownActionFiveIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, 5);
            raw.setTag(InviteSyncCodec.TAG_INBOX, list());

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void negativeActionIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, -1);
            raw.setIntArray(InviteSyncCodec.TAG_REVOKED_IDS, new int[] {1});

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void inboxMissingDataIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void inboxDataAsCompoundIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);
            raw.setTag(InviteSyncCodec.TAG_INBOX, new NBTTagCompound());

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void inboxDataAsIntArrayIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);
            raw.setIntArray(InviteSyncCodec.TAG_INBOX, new int[] {1});

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void revokedMissingIdsIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_REVOKED);

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void revokedIdsAsListIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_REVOKED);
            raw.setTag(InviteSyncCodec.TAG_REVOKED_IDS, new NBTTagList());

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void revokedIdsAsStringIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_REVOKED);
            raw.setString(InviteSyncCodec.TAG_REVOKED_IDS, "1,2,3");

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void revokedIdsAsCompoundIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_REVOKED);
            raw.setTag(InviteSyncCodec.TAG_REVOKED_IDS, new NBTTagCompound());

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void inboxDataAsStringIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);
            raw.setString(InviteSyncCodec.TAG_INBOX, "[]");

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void inboxDataAsIntIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);
            raw.setTag(InviteSyncCodec.TAG_INBOX, new NBTTagInt("", 0));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void revokedIdsAsByteArrayIsEmpty() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_REVOKED);
            raw.setTag(InviteSyncCodec.TAG_REVOKED_IDS, new NBTTagByteArray("", new byte[] {1, 2}));

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());
        }

        @Test
        void inboxWithNonCompoundElementsIsAccepted() {
            // 锁定「不检查元素类型」的决定：元素形状由 PartyInvitations.readFromNBT 自己负责，
            // 本层只做不透明搬运，所以 string 元素照单全收。
            InviteSyncMessage decoded = InviteSyncCodec
                    .decode(inboxPayload(list(new NBTTagString("", "x"), new NBTTagByte("", (byte) 1))))
                    .orElseThrow();

            assertEquals(InviteSyncMessage.Kind.INBOX, decoded.kind());
            assertEquals(2, decoded.inbox().tagCount());
            assertEquals(8, decoded.inbox().tagAt(0).getId());
            assertEquals(1, decoded.inbox().tagAt(1).getId());
        }

        @Test
        void inboxEmptyListIsAccepted() {
            InviteSyncMessage decoded = InviteSyncCodec.decode(inboxPayload(new NBTTagList())).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.INBOX, decoded.kind());
            assertEquals(0, decoded.inbox().tagCount());
        }

        @Test
        void revokedEmptyIdsIsAccepted() {
            InviteSyncMessage decoded = InviteSyncCodec.decode(revokedPayload()).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.REVOKED, decoded.kind());
            assertEquals(0, decoded.revokedCount());
        }

        @Test
        void decodeDoesNotMutatePayloadInbox() {
            NBTTagCompound raw = inboxPayload(list(
                    player("00000000-0000-0000-0000-000000000001", 5, 9),
                    player("00000000-0000-0000-0000-000000000002", 3)));

            InviteSyncCodec.decode(raw);

            NBTTagList data = raw.getTagList(InviteSyncCodec.TAG_INBOX);
            assertEquals(2, data.tagCount());
            assertEquals("00000000-0000-0000-0000-000000000001", NbtCompat.getCompoundAt(data, 0).getString("uuid"));
            assertEquals(5, NbtCompat.getCompoundAt(inviteListOf(data, 0), 0).getInteger("partyID"));
            assertEquals(9, NbtCompat.getCompoundAt(inviteListOf(data, 0), 1).getInteger("partyID"));
            assertEquals("00000000-0000-0000-0000-000000000002", NbtCompat.getCompoundAt(data, 1).getString("uuid"));
            assertEquals(3, NbtCompat.getCompoundAt(inviteListOf(data, 1), 0).getInteger("partyID"));
            assertEquals(1, inviteListOf(data, 1).tagCount());
        }

        @Test
        void decodedInboxDoesNotShareElementsWithPayload() {
            NBTTagCompound raw = inboxPayload(list(player("00000000-0000-0000-0000-000000000001", 5)));
            InviteSyncMessage decoded = InviteSyncCodec.decode(raw).orElseThrow();

            NbtCompat.getCompoundAt(decoded.inbox(), 0).setString("uuid", "mutated");

            NBTTagList data = raw.getTagList(InviteSyncCodec.TAG_INBOX);
            assertEquals("00000000-0000-0000-0000-000000000001", NbtCompat.getCompoundAt(data, 0).getString("uuid"));
        }

        @Test
        void decodeDoesNotMutatePayloadRevoked() {
            NBTTagCompound raw = revokedPayload(3, 7);
            InviteSyncMessage decoded = InviteSyncCodec.decode(raw).orElseThrow();

            assertArrayEquals(new int[] {3, 7}, raw.getIntArray(InviteSyncCodec.TAG_REVOKED_IDS));

            decoded.revokedPartyIds()[0] = 99;

            assertArrayEquals(new int[] {3, 7}, raw.getIntArray(InviteSyncCodec.TAG_REVOKED_IDS));
            assertArrayEquals(new int[] {3, 7}, decoded.revokedPartyIds());
        }

        @Test
        void decodeDoesNotMutateMalformedPayloadUnknownAction() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, 5);
            raw.setTag(InviteSyncCodec.TAG_INBOX, list(player("00000000-0000-0000-0000-000000000001", 5)));
            raw.setIntArray(InviteSyncCodec.TAG_REVOKED_IDS, new int[] {1, 2});

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());

            assertEquals(5, raw.getInteger(InviteSyncCodec.TAG_ACTION));
            assertEquals(TAG_INT, NbtCompat.getTagId(raw, InviteSyncCodec.TAG_ACTION));
            assertTrue(raw.hasKey(InviteSyncCodec.TAG_INBOX));
            assertEquals(TAG_LIST, NbtCompat.getTagId(raw, InviteSyncCodec.TAG_INBOX));
            assertEquals(1, raw.getTagList(InviteSyncCodec.TAG_INBOX).tagCount());
            assertTrue(raw.hasKey(InviteSyncCodec.TAG_REVOKED_IDS));
            assertArrayEquals(new int[] {1, 2}, raw.getIntArray(InviteSyncCodec.TAG_REVOKED_IDS));
            assertEquals(List.of("IDs", "action", "data"), NbtCompat.sortedKeys(raw));
        }

        @Test
        void decodeDoesNotMutateMalformedPayloadInboxMissingData() {
            NBTTagCompound raw = new NBTTagCompound();
            raw.setInteger(InviteSyncCodec.TAG_ACTION, InviteSyncCodec.ACTION_INBOX);
            raw.setString("junk", "x");

            assertTrue(InviteSyncCodec.decode(raw).isEmpty());

            assertEquals(InviteSyncCodec.ACTION_INBOX, raw.getInteger(InviteSyncCodec.TAG_ACTION));
            assertEquals(TAG_INT, NbtCompat.getTagId(raw, InviteSyncCodec.TAG_ACTION));
            assertFalse(raw.hasKey(InviteSyncCodec.TAG_INBOX));
            assertFalse(raw.hasKey(InviteSyncCodec.TAG_REVOKED_IDS));
            assertEquals("x", raw.getString("junk"));
            assertEquals(List.of("action", "junk"), NbtCompat.sortedKeys(raw));
        }

        @Test
        void decodeInboxDoesNotShareListContainerWithInput() {
            NBTTagList source = list(player("00000000-0000-0000-0000-000000000001", 5));
            InviteSyncMessage decoded = InviteSyncCodec.decode(inboxPayload(source)).orElseThrow();

            source.appendTag(player("00000000-0000-0000-0000-000000000002", 6));

            assertEquals(1, decoded.inbox().tagCount());
            assertEquals("00000000-0000-0000-0000-000000000001",
                    NbtCompat.getCompoundAt(decoded.inbox(), 0).getString("uuid"));
        }

        @Test
        void decodeRevokedDoesNotShareArrayWithInput() {
            NBTTagCompound raw = revokedPayload(3, 7);
            InviteSyncMessage decoded = InviteSyncCodec.decode(raw).orElseThrow();

            raw.getIntArray(InviteSyncCodec.TAG_REVOKED_IDS)[0] = 99;

            assertArrayEquals(new int[] {3, 7}, decoded.revokedPartyIds());
        }

        @Test
        void unknownExtraKeysIgnoredForInbox() {
            NBTTagCompound raw = inboxPayload(list(player("00000000-0000-0000-0000-000000000001", 5)));
            raw.setString("junk", "x");
            raw.setInteger("another", 7);

            InviteSyncMessage decoded = InviteSyncCodec.decode(raw).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.INBOX, decoded.kind());
            assertEquals(1, decoded.inbox().tagCount());
        }

        @Test
        void unknownExtraKeysIgnoredForRevoked() {
            NBTTagCompound raw = revokedPayload(3);
            raw.setString("junk", "x");
            raw.setTag(InviteSyncCodec.TAG_INBOX, list());

            InviteSyncMessage decoded = InviteSyncCodec.decode(raw).orElseThrow();

            assertEquals(InviteSyncMessage.Kind.REVOKED, decoded.kind());
            assertArrayEquals(new int[] {3}, decoded.revokedPartyIds());
        }
    }

    @Nested
    class Outcome {

        @Test
        void planNullIsIgnore() {
            assertEquals(InviteSyncOutcome.Plan.IGNORE, InviteSyncOutcome.plan(null));
        }

        @Test
        void planInboxIsApplyInbox() {
            assertEquals(InviteSyncOutcome.Plan.APPLY_INBOX,
                    InviteSyncOutcome.plan(InviteSyncMessage.inbox(list())));
        }

        @Test
        void planRevokedEmptyIdsIsRevoke() {
            assertEquals(InviteSyncOutcome.Plan.REVOKE,
                    InviteSyncOutcome.plan(InviteSyncMessage.revoked()));
        }

        @Test
        void inboxMerges() {
            assertTrue(InviteSyncOutcome.mergesInbox());
        }

        @Test
        void bothBranchesNotifyDatabase() {
            assertTrue(InviteSyncOutcome.notifiesDatabase());
        }

        @Test
        void planRevokedNonEmptyIdsIsRevoke() {
            assertEquals(InviteSyncOutcome.Plan.REVOKE,
                    InviteSyncOutcome.plan(InviteSyncMessage.revoked(3)));
        }
    }
}
