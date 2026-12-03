package com.github.postyizhan.betterquesting.questing.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.questing.party.PartyRemoval.Outcome;
import com.github.postyizhan.betterquesting.questing.party.PartyRemoval.Result;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link PartyRemoval} to upstream
 * {@code betterquesting.network.handlers.NetPartyAction.kickUser} (NetPartyAction.java:223-272) and
 * {@code getPermission} (NetPartyAction.java:274-299).
 */
class PartyRemovalTest {
    private static final UUID OWNER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID ADMIN = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final UUID MEMBER = UUID.fromString("30000000-0000-0000-0000-000000000003");
    private static final UUID STRANGER = UUID.fromString("40000000-0000-0000-0000-000000000004");
    private static final UUID OUTSIDER = UUID.fromString("50000000-0000-0000-0000-000000000005");
    private static final UUID ADMIN2 = UUID.fromString("60000000-0000-0000-0000-000000000006");
    private static final UUID MEMBER2 = UUID.fromString("70000000-0000-0000-0000-000000000007");
    private static final UUID LONE = UUID.fromString("80000000-0000-0000-0000-000000000008");

    private static final int LEVEL_NONE = 0;
    private static final int LEVEL_MEMBER = 1;
    private static final int LEVEL_ADMIN = 2;
    private static final int LEVEL_OWNER = 3;
    private static final int LEVEL_OPERATOR = 4;

    private static PartyInstance fullParty() {
        PartyInstance party = new PartyInstance();
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        party.setStatus(ADMIN, EnumPartyStatus.ADMIN);
        party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        return party;
    }

    private static void assertFullParty(PartyInstance party) {
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(OWNER));
        assertEquals(EnumPartyStatus.ADMIN, party.getStatus(ADMIN));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN, MEMBER), new HashSet<>(party.getMembers()));
    }

    private static PartyInstance fullPartyWithPeers() {
        PartyInstance party = fullParty();
        party.setStatus(ADMIN2, EnumPartyStatus.ADMIN);
        party.setStatus(MEMBER2, EnumPartyStatus.MEMBER);
        return party;
    }

    private static void assertFullPartyWithPeers(PartyInstance party) {
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(OWNER));
        assertEquals(EnumPartyStatus.ADMIN, party.getStatus(ADMIN));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(MEMBER));
        assertEquals(EnumPartyStatus.ADMIN, party.getStatus(ADMIN2));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(MEMBER2));
        assertEquals(Set.of(OWNER, ADMIN, ADMIN2, MEMBER, MEMBER2), new HashSet<>(party.getMembers()));
    }

    private static void assertNoFollowUp(Result result, Outcome expected) {
        assertEquals(expected, result.outcome());
        assertFalse(result.syncParty());
        assertFalse(result.notifyTarget());
        assertFalse(result.partyDeleted());
    }

    @Test
    void nullPartyReportsNoParty() {
        Result result = PartyRemoval.remove(null, OWNER, LEVEL_OWNER, MEMBER, LEVEL_MEMBER, true);

        assertNoFollowUp(result, Outcome.NO_PARTY);
    }

    @Test
    void nullTargetReportsUnknownTargetAndKeepsMembers() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OWNER, LEVEL_OWNER, null, LEVEL_MEMBER, true);

        assertNoFollowUp(result, Outcome.UNKNOWN_TARGET);
        assertFullParty(party);
    }

    @Test
    void ownerKicksMember() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OWNER, LEVEL_OWNER, MEMBER, LEVEL_MEMBER, true);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN), new HashSet<>(party.getMembers()));
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(OWNER));
        assertEquals(EnumPartyStatus.ADMIN, party.getStatus(ADMIN));
    }

    @Test
    void adminKicksMember() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, ADMIN, LEVEL_ADMIN, MEMBER, LEVEL_MEMBER, true);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN), new HashSet<>(party.getMembers()));
    }

    @Test
    void memberCannotKickMember() {
        PartyInstance party = fullPartyWithPeers();

        Result result = PartyRemoval.remove(party, MEMBER, LEVEL_MEMBER, MEMBER2, LEVEL_MEMBER, true);

        assertNoFollowUp(result, Outcome.INSUFFICIENT_PERMISSION);
        assertFullPartyWithPeers(party);
    }

    @Test
    void adminCannotKickAdmin() {
        PartyInstance party = fullPartyWithPeers();

        Result result = PartyRemoval.remove(party, ADMIN, LEVEL_ADMIN, ADMIN2, LEVEL_ADMIN, true);

        assertNoFollowUp(result, Outcome.INSUFFICIENT_PERMISSION);
        assertFullPartyWithPeers(party);
    }

    @Test
    void ownerKicksAdmin() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OWNER, LEVEL_OWNER, ADMIN, LEVEL_ADMIN, true);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(ADMIN));
        assertEquals(Set.of(OWNER, MEMBER), new HashSet<>(party.getMembers()));
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(OWNER));
    }

    @Test
    void memberLeavesAndNotifiesWhenOnline() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, MEMBER, LEVEL_MEMBER, MEMBER, LEVEL_MEMBER, true);

        assertEquals(Outcome.LEFT, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN), new HashSet<>(party.getMembers()));
    }

    @Test
    void memberLeavesOfflineAndDoesNotNotify() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, MEMBER, LEVEL_MEMBER, MEMBER, LEVEL_MEMBER, false);

        assertEquals(Outcome.LEFT, result.outcome());
        assertTrue(result.syncParty());
        assertFalse(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN), new HashSet<>(party.getMembers()));
    }

    @Test
    void ownerLeavesAndAdminBecomesOwner() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OWNER, LEVEL_OWNER, OWNER, LEVEL_OWNER, true);

        assertEquals(Outcome.LEFT, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(OWNER));
        assertEquals(Set.of(ADMIN, MEMBER), new HashSet<>(party.getMembers()));
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(ADMIN));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(MEMBER));
    }

    @Test
    void lastMemberLeavingDeletesParty() {
        PartyInstance party = new PartyInstance();
        party.setStatus(LONE, EnumPartyStatus.OWNER);

        Result result = PartyRemoval.remove(party, LONE, LEVEL_OWNER, LONE, LEVEL_OWNER, true);

        assertEquals(Outcome.PARTY_DELETED, result.outcome());
        assertTrue(result.partyDeleted());
        assertFalse(result.syncParty());
        assertFalse(result.notifyTarget());
        assertTrue(party.getMembers().isEmpty());
        assertNull(party.getStatus(LONE));
    }

    @Test
    void nullSenderIsTreatedAsKickNotLeave() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, null, LEVEL_OWNER, MEMBER, LEVEL_MEMBER, true);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN), new HashSet<>(party.getMembers()));
    }

    @Test
    void adminKickingNonMemberSyncsAnyway() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, ADMIN, LEVEL_ADMIN, STRANGER, LEVEL_NONE, true);

        assertEquals(Outcome.NOT_A_MEMBER, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertFullParty(party);
    }

    @Test
    void memberKickingNonMemberIsAllowedByUpstream() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, MEMBER, LEVEL_MEMBER, STRANGER, LEVEL_NONE, true);

        assertEquals(Outcome.NOT_A_MEMBER, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertFullParty(party);
    }

    @Test
    void nonMemberKickingNonMemberIsRejected() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OUTSIDER, LEVEL_NONE, STRANGER, LEVEL_NONE, true);

        assertNoFollowUp(result, Outcome.INSUFFICIENT_PERMISSION);
        assertFullParty(party);
    }

    @Test
    void offlineMemberIsRemovedWithoutNotification() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OWNER, LEVEL_OWNER, MEMBER, LEVEL_MEMBER, false);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertTrue(result.syncParty());
        assertFalse(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(MEMBER));
        assertEquals(Set.of(OWNER, ADMIN), new HashSet<>(party.getMembers()));
    }

    @Test
    void operatorKicksOwner() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, ADMIN, LEVEL_OPERATOR, OWNER, LEVEL_OWNER, true);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(OWNER));
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(ADMIN));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(MEMBER));
    }

    @Test
    void operatorWhoIsMemberLeaves() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, ADMIN, LEVEL_OPERATOR, ADMIN, LEVEL_OPERATOR, true);

        assertEquals(Outcome.LEFT, result.outcome());
        assertTrue(result.syncParty());
        assertTrue(result.notifyTarget());
        assertFalse(result.partyDeleted());
        assertNull(party.getStatus(ADMIN));
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(OWNER));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(MEMBER));
    }

    @Test
    void operatorTargetLevelBlocksNonOperatorOwner() {
        PartyInstance party = fullParty();

        Result result = PartyRemoval.remove(party, OWNER, LEVEL_OWNER, MEMBER, LEVEL_OPERATOR, true);

        assertNoFollowUp(result, Outcome.INSUFFICIENT_PERMISSION);
        assertFullParty(party);
    }

    @Test
    void emptyPartyKickingNonMemberIsDeleted() {
        PartyInstance party = new PartyInstance();

        Result result = PartyRemoval.remove(party, STRANGER, LEVEL_OPERATOR, MEMBER, LEVEL_NONE, true);

        assertEquals(Outcome.PARTY_DELETED, result.outcome());
        assertTrue(result.partyDeleted());
        assertFalse(result.syncParty());
        assertFalse(result.notifyTarget());
        assertTrue(party.getMembers().isEmpty());
    }

    @Test
    void kickingMemberLeavesOtherStatusesUntouched() {
        PartyInstance party = fullParty();
        party.setStatus(STRANGER, EnumPartyStatus.MEMBER);

        Result result = PartyRemoval.remove(party, ADMIN, LEVEL_ADMIN, MEMBER, LEVEL_MEMBER, true);

        assertEquals(Outcome.REMOVED, result.outcome());
        assertNull(party.getStatus(MEMBER));
        assertEquals(EnumPartyStatus.OWNER, party.getStatus(OWNER));
        assertEquals(EnumPartyStatus.ADMIN, party.getStatus(ADMIN));
        assertEquals(EnumPartyStatus.MEMBER, party.getStatus(STRANGER));
        assertEquals(Set.of(OWNER, ADMIN, STRANGER), new HashSet<>(party.getMembers()));
    }
}
