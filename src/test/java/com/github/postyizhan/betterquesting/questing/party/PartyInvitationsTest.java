package com.github.postyizhan.betterquesting.questing.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations.Invite;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations.Membership;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

class PartyInvitationsTest {
    private static final UUID ALICE = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID BOB = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final UUID CAROL = UUID.fromString("30000000-0000-0000-0000-000000000003");

    private static final PartyInvitations.MembershipLookup NOT_A_MEMBER =
        (partyId, playerId) -> Membership.of(null);
    private static final PartyInvitations.MembershipLookup PARTY_MISSING =
        (partyId, playerId) -> Membership.absent();
    private static final PartyInvitations.MembershipLookup ALREADY_A_MEMBER =
        (partyId, playerId) -> Membership.of(EnumPartyStatus.MEMBER);
    private static final PartyInvitations.MembershipLookup NULL_MEMBERSHIP = (partyId, playerId) -> null;
    private static final PartyInvitations.MembershipLookup THROWING = (partyId, playerId) -> {
        throw new IllegalStateException("database unavailable");
    };

    private final AtomicLong now = new AtomicLong(1_000_000L);
    private final PartyInvitations invitations = new PartyInvitations(now::get);

    @Test
    void nullClockIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PartyInvitations(null));
    }

    @Test
    void postInviteRecordsPartyAndAbsoluteExpiry() {
        assertTrue(invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER));

        List<Invite> invites = invitations.invitesFor(ALICE);
        assertEquals(1, invites.size());
        assertEquals(new Invite(ALICE, 7, 1_005_000L), invites.get(0));
    }

    @Test
    void nonPositiveDurationIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(ALICE, 1, 0L, NOT_A_MEMBER));
        assertFalse(invitations.postInvite(ALICE, 2, -1L, NOT_A_MEMBER));
        assertFalse(invitations.postInvite(ALICE, 3, Long.MIN_VALUE, NOT_A_MEMBER));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void existingMemberIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(ALICE, 7, 5_000L, ALREADY_A_MEMBER));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void missingPartyIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(ALICE, 7, 5_000L, PARTY_MISSING));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void nullMembershipIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(ALICE, 7, 5_000L, NULL_MEMBERSHIP));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void negativePartyIdIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(ALICE, -1, 5_000L, NOT_A_MEMBER));
        assertFalse(invitations.postInvite(ALICE, Integer.MIN_VALUE, 5_000L, NOT_A_MEMBER));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void duplicateInviteOverwritesExpiryAndStaysSingle() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        now.set(2_000_000L);

        assertTrue(invitations.postInvite(ALICE, 7, 1_000L, NOT_A_MEMBER));

        List<Invite> invites = invitations.invitesFor(ALICE);
        assertEquals(1, invites.size());
        assertEquals(2_001_000L, invites.get(0).expiryMillis());
    }

    @Test
    void throwingLookupIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(ALICE, 7, 5_000L, THROWING));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void nullPlayerOrLookupIsRejectedWithoutRecording() {
        assertFalse(invitations.postInvite(null, 7, 5_000L, NOT_A_MEMBER));
        assertFalse(invitations.postInvite(ALICE, 7, 5_000L, null));

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
        assertTrue(invitations.invitesFor(null).isEmpty());
    }

    @Test
    void validInviteIsConsumedOnce() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);

        assertTrue(invitations.acceptInvite(ALICE, 7));
        assertFalse(invitations.acceptInvite(ALICE, 7));
        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void expiredInviteIsStillConsumed() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        now.set(1_005_000L);

        assertFalse(invitations.acceptInvite(ALICE, 7));
        assertFalse(invitations.acceptInvite(ALICE, 7));
        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void activeSnapshotUsesTheServerClockWithoutConsumingExpiredInvites() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 8, 6_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 9, 6_000L, NOT_A_MEMBER);
        now.set(1_005_000L);

        var remote = new PartyInvitations(now::get);
        remote.readFromNBT(invitations.writeActiveInbox(ALICE), false);
        assertEquals(List.of(8), partyIds(remote.invitesFor(ALICE)));
        assertTrue(remote.invitesFor(BOB).isEmpty());
        assertEquals(PartyInvitations.Status.EXPIRED, invitations.statusOf(ALICE, 7));
        assertEquals(PartyInvitations.Status.EXPIRED, invitations.consumeInvite(ALICE, 7));
        assertEquals(PartyInvitations.Status.MISSING, invitations.statusOf(ALICE, 7));
        assertEquals(PartyInvitations.Status.PENDING, invitations.consumeInvite(ALICE, 8));
    }

    @Test
    void acceptingUnknownInviteFails() {
        assertFalse(invitations.acceptInvite(ALICE, 7));
        assertFalse(invitations.acceptInvite(null, 7));

        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        assertFalse(invitations.acceptInvite(ALICE, 8));
        assertEquals(List.of(7), partyIds(invitations.invitesFor(ALICE)));
    }

    @Test
    void acceptingOneInviteKeepsTheOthers() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 8, 5_000L, NOT_A_MEMBER);

        assertTrue(invitations.acceptInvite(ALICE, 7));

        assertEquals(List.of(8), partyIds(invitations.invitesFor(ALICE)));
    }

    @Test
    void revokeRemovesOnlyListedPartiesAndIgnoresNulls() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 8, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 9, 5_000L, NOT_A_MEMBER);

        invitations.revokeInvites(ALICE, 7, 42);
        invitations.revokeInvites(ALICE, (int[]) null);
        invitations.revokeInvites(null, 8);

        assertEquals(List.of(8, 9), partyIds(invitations.invitesFor(ALICE)));

        invitations.revokeInvites(ALICE, 8, 9);
        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void purgeRemovesPartyAcrossAllPlayers() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 8, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(CAROL, 9, 5_000L, NOT_A_MEMBER);

        invitations.purgeParty(7);

        assertEquals(List.of(8), partyIds(invitations.invitesFor(ALICE)));
        assertTrue(invitations.invitesFor(BOB).isEmpty());
        assertEquals(List.of(9), partyIds(invitations.invitesFor(CAROL)));
    }

    @Test
    void invitesSortByExpiryThenPartyIdAndAreImmutable() {
        now.set(5_000L);
        invitations.postInvite(ALICE, 30, 100L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 20, 100L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 10, 100L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 99, 50L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 40, 300L, NOT_A_MEMBER);

        List<Invite> invites = invitations.invitesFor(ALICE);

        assertEquals(List.of(99, 10, 20, 30, 40), partyIds(invites));
        assertThrows(UnsupportedOperationException.class, () -> invites.add(new Invite(ALICE, 1, 1L)));
        assertThrows(UnsupportedOperationException.class, () -> invitations.cleanExpired().add(new Invite(ALICE, 1, 1L)));
    }

    @Test
    void cleanExpiredRemovesOnlyExpiredAndReturnsThemSorted() {
        now.set(5_000L);
        invitations.postInvite(ALICE, 30, 100L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 20, 100L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 10, 100L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 40, 300L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 5, 100L, NOT_A_MEMBER);
        now.set(5_100L);

        List<Invite> revoked = invitations.cleanExpired();

        // deadline == now counts as expired: validity is expiry > now, so nothing may linger between the two.
        assertEquals(
            List.of(new Invite(BOB, 5, 5_100L), new Invite(ALICE, 10, 5_100L), new Invite(ALICE, 20, 5_100L), new Invite(ALICE, 30, 5_100L)),
            revoked);
        assertEquals(List.of(40), partyIds(invitations.invitesFor(ALICE)));
        assertTrue(invitations.invitesFor(BOB).isEmpty());
        assertEquals(List.of(ALICE.toString()), playerIds(invitations.writeToNBT(new NBTTagList(), null)));
        assertTrue(invitations.cleanExpired().isEmpty());
    }

    @Test
    void hugeDurationSaturatesInsteadOfWrapping() {
        assertTrue(invitations.postInvite(ALICE, 7, Long.MAX_VALUE, NOT_A_MEMBER));

        List<Invite> invites = invitations.invitesFor(ALICE);
        assertEquals(1, invites.size());
        assertEquals(Long.MAX_VALUE, invites.get(0).expiryMillis());
        assertTrue(invitations.acceptInvite(ALICE, 7));
    }

    @Test
    void exactFitDurationDoesNotSaturate() {
        assertTrue(invitations.postInvite(ALICE, 7, Long.MAX_VALUE - 1_000_000L - 1L, NOT_A_MEMBER));

        assertEquals(Long.MAX_VALUE - 1L, invitations.invitesFor(ALICE).get(0).expiryMillis());
    }

    @Test
    void durationOneOverExactFitSaturates() {
        assertTrue(invitations.postInvite(ALICE, 7, Long.MAX_VALUE - 1_000_000L + 1L, NOT_A_MEMBER));

        assertEquals(Long.MAX_VALUE, invitations.invitesFor(ALICE).get(0).expiryMillis());
    }

    @Test
    void negativeClockDoesNotTriggerSaturation() {
        now.set(-1_000_000L);

        assertTrue(invitations.postInvite(ALICE, 7, Long.MAX_VALUE, NOT_A_MEMBER));

        assertEquals(Long.MAX_VALUE - 1_000_000L, invitations.invitesFor(ALICE).get(0).expiryMillis());
    }

    @Test
    void nbtRoundTripPreservesAllPlayersAndInvites() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 8, 3_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 7, 9_000L, NOT_A_MEMBER);

        PartyInvitations loaded = roundTrip(invitations.writeToNBT(new NBTTagList(), null));

        assertEquals(invitations.invitesFor(ALICE), loaded.invitesFor(ALICE));
        assertEquals(invitations.invitesFor(BOB), loaded.invitesFor(BOB));
        assertEquals(
            canonical(invitations.writeToNBT(new NBTTagList(), null)),
            canonical(loaded.writeToNBT(new NBTTagList(), null)));
    }

    @Test
    void writeToNbtIsDeterministicAndSortedByUuidString() {
        invitations.postInvite(CAROL, 9, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 30, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(ALICE, 20, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 7, 5_000L, NOT_A_MEMBER);

        String first = canonical(invitations.writeToNBT(new NBTTagList(), null));
        String second = canonical(invitations.writeToNBT(new NBTTagList(), null));
        NBTTagList written = invitations.writeToNBT(new NBTTagList(), null);

        assertEquals(first, second);
        assertEquals(List.of(ALICE.toString(), BOB.toString(), CAROL.toString()), playerIds(written));
        assertEquals(List.of(20, 30), invitePartyIds(written, 0));
    }

    @Test
    void writeToNbtSkipsNullSubsetElements() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);

        NBTTagList written = invitations.writeToNBT(new NBTTagList(), Arrays.asList(null, BOB, null, ALICE));

        assertEquals(List.of(ALICE.toString(), BOB.toString()), playerIds(written));
        assertEquals(List.of(7), invitePartyIds(written, 0));
    }

    @Test
    void writeToNbtAppendsToTheGivenListAndHonoursNullSubset() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);

        NBTTagList target = new NBTTagList();
        target.appendTag(new NBTTagString("", "sentinel"));

        NBTTagList returned = invitations.writeToNBT(target, null);

        assertEquals(2, returned.tagCount());
        assertEquals("sentinel", returned.tagAt(0).toString());
    }

    @Test
    void writeToNbtHonoursPlayerSubset() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 8, 5_000L, NOT_A_MEMBER);

        NBTTagList written = invitations.writeToNBT(new NBTTagList(), List.of(BOB));

        assertEquals(List.of(BOB.toString()), playerIds(written));
        assertEquals(List.of(8), invitePartyIds(written, 0));
        assertEquals(0, invitations.writeToNBT(new NBTTagList(), List.of()).tagCount());
        assertThrows(IllegalArgumentException.class, () -> invitations.writeToNBT(null, null));
    }

    @Test
    void writeToNbtWritesSubsetPlayerWithoutInvitationsAsEmptyEntry() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);

        NBTTagList written = invitations.writeToNBT(new NBTTagList(), List.of(BOB));

        // Mirrors upstream: a subset player gets a compound even with nothing pending, so the client clears its inbox.
        assertEquals(List.of(BOB.toString()), playerIds(written));
        assertEquals(List.of(), invitePartyIds(written, 0));
    }

    @Test
    void readWithoutMergeClearsOldData() {
        invitations.postInvite(ALICE, 99, 5_000L, NOT_A_MEMBER);
        NBTTagList stored = invitations.writeToNBT(new NBTTagList(), null);

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.postInvite(BOB, 42, 5_000L, NOT_A_MEMBER);
        loaded.readFromNBT(stored, false);

        assertTrue(loaded.invitesFor(BOB).isEmpty());
        assertEquals(List.of(99), partyIds(loaded.invitesFor(ALICE)));
    }

    @Test
    void readWithMergeKeepsExistingAndOverwritesSameKey() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 8, 5_000L, NOT_A_MEMBER);
        NBTTagList stored = invitations.writeToNBT(new NBTTagList(), null);

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.postInvite(BOB, 8, 777L, NOT_A_MEMBER);
        loaded.postInvite(CAROL, 9, 5_000L, NOT_A_MEMBER);
        loaded.readFromNBT(stored, true);

        assertEquals(List.of(7), partyIds(loaded.invitesFor(ALICE)));
        assertEquals(1_005_000L, loaded.invitesFor(BOB).get(0).expiryMillis());
        assertEquals(List.of(9), partyIds(loaded.invitesFor(CAROL)));
    }

    @Test
    void readWithMergeReplacesTheWholeInboxOfPlayersPresentInNbt() {
        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.postInvite(BOB, 8, 5_000L, NOT_A_MEMBER);
        loaded.postInvite(CAROL, 4, 5_000L, NOT_A_MEMBER);

        NBTTagList stored = new NBTTagList();
        stored.appendTag(playerTag(BOB.toString(), listOf(inviteTag(9, 10L))));

        loaded.readFromNBT(stored, true);

        assertEquals(List.of(new Invite(BOB, 9, 10L)), loaded.invitesFor(BOB));
        assertEquals(List.of(4), partyIds(loaded.invitesFor(CAROL)));
    }

    @Test
    void readWithMergeReplacesInboxWithEmptyListAndKeepsAbsentPlayers() {
        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.postInvite(BOB, 8, 5_000L, NOT_A_MEMBER);
        loaded.postInvite(CAROL, 4, 5_000L, NOT_A_MEMBER);

        NBTTagList stored = new NBTTagList();
        stored.appendTag(playerTag(BOB.toString(), new NBTTagList()));

        loaded.readFromNBT(stored, true);

        assertTrue(loaded.invitesFor(BOB).isEmpty());
        assertEquals(List.of(BOB.toString(), CAROL.toString()), playerIds(loaded.writeToNBT(new NBTTagList(), null)));
        assertEquals(List.of(), invitePartyIds(loaded.writeToNBT(new NBTTagList(), null), 0));
        assertEquals(List.of(4), partyIds(loaded.invitesFor(CAROL)));
    }

    @Test
    void readWithMergeLetsTheLaterCompoundOfOnePlayerWin() {
        NBTTagList stored = new NBTTagList();
        stored.appendTag(playerTag(BOB.toString(), listOf(inviteTag(8, 10L))));
        stored.appendTag(playerTag(ALICE.toString(), listOf(inviteTag(1, 10L))));
        stored.appendTag(playerTag(BOB.toString(), listOf(inviteTag(9, 20L))));

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(stored, true);

        assertEquals(List.of(new Invite(BOB, 9, 20L)), loaded.invitesFor(BOB));
        assertEquals(List.of(new Invite(ALICE, 1, 10L)), loaded.invitesFor(ALICE));
    }

    @Test
    void readNullListClearsOnlyWhenNotMerging() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);

        invitations.readFromNBT(null, true);
        assertEquals(List.of(7), partyIds(invitations.invitesFor(ALICE)));

        invitations.readFromNBT(null, false);
        assertTrue(invitations.invitesFor(ALICE).isEmpty());
    }

    @Test
    void malformedEntriesAreSkippedWhileValidOnesLoad() {
        NBTTagList everything = new NBTTagList();
        everything.appendTag(new NBTTagString("", "not a compound"));
        everything.appendTag(playerTag("not-a-uuid", listOf(inviteTag(1, 10L))));
        everything.appendTag(tagWithWrongUuidType(CAROL.toString(), listOf(inviteTag(2, 10L))));
        everything.appendTag(playerTag(ALICE.toString(), new NBTTagString("", "not a list")));
        everything.appendTag(playerTag(ALICE.toString(), intTag(3)));
        everything.appendTag(playerTag(ALICE.toString(), listOf(
            inviteTagWithStringPartyId("seven"),
            inviteTag(-1, 10L),
            new NBTTagString("", "not a compound"),
            inviteTag(5, 10L))));
        everything.appendTag(playerTag(BOB.toString(), listOf(inviteTagWithStringExpiry(6))));

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(everything, false);

        assertEquals(List.of(5), partyIds(loaded.invitesFor(ALICE)));
        assertEquals(List.of(6), partyIds(loaded.invitesFor(BOB)));
        assertEquals(List.of(ALICE.toString(), BOB.toString()), playerIds(loaded.writeToNBT(new NBTTagList(), null)));
    }

    @Test
    void nonNumericExpiryIsStoredAsExpiredAndCleaned() {
        NBTTagList stored = new NBTTagList();
        stored.appendTag(playerTag(ALICE.toString(), listOf(inviteTagWithStringExpiry(7))));

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(stored, false);

        assertEquals(-1L, loaded.invitesFor(ALICE).get(0).expiryMillis());
        assertFalse(loaded.acceptInvite(ALICE, 7));

        loaded.readFromNBT(stored, true);
        assertEquals(List.of(new Invite(ALICE, 7, -1L)), loaded.cleanExpired());
        assertTrue(loaded.invitesFor(ALICE).isEmpty());
    }

    @Test
    void mistypedPartyIdIsSkippedEvenWhenExpiryIsValid() {
        NBTTagList stored = new NBTTagList();
        stored.appendTag(playerTag(ALICE.toString(), listOf(inviteTagWithStringPartyId("7"))));

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(stored, false);

        assertTrue(loaded.invitesFor(ALICE).isEmpty());
    }

    @Test
    void duplicatePartyIdWithinOnePlayerIsLastWriteWins() {
        NBTTagList stored = new NBTTagList();
        stored.appendTag(playerTag(ALICE.toString(), listOf(inviteTag(7, 10L), inviteTag(7, 20L))));

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(stored, false);

        assertEquals(List.of(new Invite(ALICE, 7, 20L)), loaded.invitesFor(ALICE));
    }

    @Test
    void byteAndShortNumericTagsAreRead() {
        NBTTagList stored = new NBTTagList();
        NBTTagCompound longExpiry = new NBTTagCompound();
        longExpiry.setTag("partyID", new NBTTagByte("", (byte) 9));
        longExpiry.setTag("expiry", new NBTTagLong("", 4_294_967_296L));
        stored.appendTag(playerTag(ALICE.toString(), listOf(
            inviteTagWithTags(new NBTTagByte("", (byte) 7), new NBTTagShort("", (short) 1234)),
            inviteTagWithTags(new NBTTagShort("", (short) 300), new NBTTagByte("", (byte) 5)),
            longExpiry)));

        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(stored, false);

        assertEquals(
            List.of(new Invite(ALICE, 300, 5L), new Invite(ALICE, 7, 1_234L), new Invite(ALICE, 9, 4_294_967_296L)),
            loaded.invitesFor(ALICE));
    }

    @Test
    void playerWithEmptyInviteListSurvivesRoundTrip() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        NBTTagList stored = invitations.writeToNBT(new NBTTagList(), null);
        ((NBTTagCompound) stored.tagAt(0)).setTag("invites", new NBTTagList());

        PartyInvitations loaded = roundTrip(stored);

        assertTrue(loaded.invitesFor(ALICE).isEmpty());
        assertEquals(List.of(ALICE.toString()), playerIds(loaded.writeToNBT(new NBTTagList(), null)));
    }

    @Test
    void resetClearsEverything() {
        invitations.postInvite(ALICE, 7, 5_000L, NOT_A_MEMBER);
        invitations.postInvite(BOB, 8, 5_000L, NOT_A_MEMBER);

        invitations.reset();

        assertTrue(invitations.invitesFor(ALICE).isEmpty());
        assertTrue(invitations.invitesFor(BOB).isEmpty());
        assertEquals(0, invitations.writeToNBT(new NBTTagList(), null).tagCount());
    }

    private PartyInvitations roundTrip(NBTTagList stored) {
        PartyInvitations loaded = new PartyInvitations(now::get);
        loaded.readFromNBT(stored, false);
        return loaded;
    }

    private static String canonical(NBTTagList list) {
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("invites", list);
        return new NbtJsonCodec().toJson(root, true).toString();
    }

    private static NBTTagCompound playerTag(String uuid, net.minecraft.NBTBase invites) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("uuid", uuid);
        tag.setTag("invites", invites);
        return tag;
    }

    private static NBTTagCompound tagWithWrongUuidType(String uuid, net.minecraft.NBTBase invites) {
        NBTTagCompound tag = playerTag(uuid, invites);
        tag.setTag("uuid", intTag(12345));
        return tag;
    }

    private static NBTTagCompound inviteTag(int partyId, long expiry) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("partyID", partyId);
        tag.setLong("expiry", expiry);
        return tag;
    }

    private static NBTTagCompound inviteTagWithTags(net.minecraft.NBTBase partyId, net.minecraft.NBTBase expiry) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("partyID", partyId);
        tag.setTag("expiry", expiry);
        return tag;
    }

    private static NBTTagCompound inviteTagWithStringPartyId(String partyId) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("partyID", new NBTTagString("", partyId));
        tag.setLong("expiry", 10L);
        return tag;
    }

    private static NBTTagCompound inviteTagWithStringExpiry(int partyId) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("partyID", partyId);
        tag.setTag("expiry", new NBTTagString("", "soon"));
        return tag;
    }

    private static net.minecraft.NBTBase intTag(int value) {
        return new net.minecraft.NBTTagInt("", value);
    }

    private static NBTTagList listOf(net.minecraft.NBTBase... tags) {
        NBTTagList list = new NBTTagList();
        for (net.minecraft.NBTBase tag : tags) {
            list.appendTag(tag);
        }
        return list;
    }

    private static List<String> playerIds(NBTTagList players) {
        List<String> ids = new ArrayList<>();
        for (net.minecraft.NBTBase element : NbtCompat.elements(players)) {
            ids.add(((NBTTagCompound) element).getString("uuid"));
        }
        return ids;
    }

    private static List<Integer> invitePartyIds(NBTTagList players, int index) {
        return partyIds(((NBTTagCompound) players.tagAt(index)).getTagList("invites"));
    }

    private static List<Integer> partyIds(NBTTagList inviteList) {
        List<Integer> ids = new ArrayList<>();
        for (net.minecraft.NBTBase element : NbtCompat.elements(inviteList)) {
            ids.add(((NBTTagCompound) element).getInteger("partyID"));
        }
        return ids;
    }

    private static List<Integer> partyIds(List<Invite> invites) {
        List<Integer> ids = new ArrayList<>();
        for (Invite invite : invites) {
            ids.add(invite.partyId());
        }
        return ids;
    }
}
