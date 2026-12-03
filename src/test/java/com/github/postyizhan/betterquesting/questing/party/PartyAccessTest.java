package com.github.postyizhan.betterquesting.questing.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import org.junit.jupiter.api.Test;

class PartyAccessTest {

    @Test
    void levelOfCoversEveryStatusWithAndWithoutOperator() {
        assertEquals(4, PartyAccess.levelOf(EnumPartyStatus.MEMBER, true));
        assertEquals(4, PartyAccess.levelOf(EnumPartyStatus.ADMIN, true));
        assertEquals(4, PartyAccess.levelOf(EnumPartyStatus.OWNER, true));
        assertEquals(4, PartyAccess.levelOf(null, true));

        assertEquals(1, PartyAccess.levelOf(EnumPartyStatus.MEMBER, false));
        assertEquals(2, PartyAccess.levelOf(EnumPartyStatus.ADMIN, false));
        assertEquals(3, PartyAccess.levelOf(EnumPartyStatus.OWNER, false));
        assertEquals(0, PartyAccess.levelOf(null, false));
    }

    @Test
    void canDeletePartyRequiresOwnerOrOperator() {
        assertFalse(PartyAccess.canDeleteParty(0));
        assertFalse(PartyAccess.canDeleteParty(1));
        assertFalse(PartyAccess.canDeleteParty(2));
        assertTrue(PartyAccess.canDeleteParty(3));
        assertTrue(PartyAccess.canDeleteParty(4));
        assertFalse(PartyAccess.canDeleteParty(-1));
    }

    @Test
    void canEditPartyRequiresAdminOrAbove() {
        assertFalse(PartyAccess.canEditParty(0));
        assertFalse(PartyAccess.canEditParty(1));
        assertTrue(PartyAccess.canEditParty(2));
        assertTrue(PartyAccess.canEditParty(3));
        assertTrue(PartyAccess.canEditParty(4));
        assertFalse(PartyAccess.canEditParty(-1));
    }

    @Test
    void canInviteRequiresAdminOrAbove() {
        assertFalse(PartyAccess.canInvite(0));
        assertFalse(PartyAccess.canInvite(1));
        assertTrue(PartyAccess.canInvite(2));
        assertTrue(PartyAccess.canInvite(3));
        assertTrue(PartyAccess.canInvite(4));
        assertFalse(PartyAccess.canInvite(-1));
    }

    @Test
    void leavingIsAlwaysAllowedRegardlessOfLevels() {
        assertTrue(PartyAccess.canKick(1, 4, true));
        assertTrue(PartyAccess.canKick(0, 4, true));
    }

    @Test
    void canKickRequiresStrictlyHigherLevel() {
        assertTrue(PartyAccess.canKick(2, 1, false));
        assertFalse(PartyAccess.canKick(1, 1, false));
        assertFalse(PartyAccess.canKick(1, 2, false));
        assertTrue(PartyAccess.canKick(3, 2, false));
        assertFalse(PartyAccess.canKick(2, 3, false));
        assertTrue(PartyAccess.canKick(4, 3, false));
    }

    @Test
    void kickingNonMemberStillRequiresStrictlyHigherLevel() {
        assertTrue(PartyAccess.canKick(3, 0, false));
        assertTrue(PartyAccess.canKick(1, 0, false));
        assertFalse(PartyAccess.canKick(0, 0, false));
    }

    @Test
    void canAcceptInviteHasNoGate() {
        assertTrue(PartyAccess.canAcceptInvite());
    }

    @Test
    void kickMatrixSelfTrueCoversAll25SenderTargetPairs() {
        for (int sender = 0; sender <= 4; sender++) {
            for (int target = 0; target <= 4; target++) {
                assertTrue(PartyAccess.canKick(sender, target, true),
                    "sender=" + sender + " target=" + target);
            }
        }
    }

    @Test
    void kickMatrixSelfFalseCoversAll25SenderTargetPairsWithStrictComparison() {
        for (int sender = 0; sender <= 4; sender++) {
            for (int target = 0; target <= 4; target++) {
                boolean expected = target < sender;
                assertEquals(expected, PartyAccess.canKick(sender, target, false),
                    "sender=" + sender + " target=" + target);
            }
        }
    }

    @Test
    void canKickWithNegativeLevelsFollowsStrictComparison() {
        assertTrue(PartyAccess.canKick(-1, -2, false));
        assertFalse(PartyAccess.canKick(-5, -2, false));
        assertFalse(PartyAccess.canKick(-3, -3, false));
        assertTrue(PartyAccess.canKick(-2, -3, false));
        assertFalse(PartyAccess.canKick(-3, -2, false));
        assertTrue(PartyAccess.canKick(0, -1, false));
        assertFalse(PartyAccess.canKick(-1, 0, false));
        assertTrue(PartyAccess.canKick(-5, -2, true));
        assertTrue(PartyAccess.canKick(-1, -2, true));
    }
}
