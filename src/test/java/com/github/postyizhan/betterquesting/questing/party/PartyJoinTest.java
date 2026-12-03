package com.github.postyizhan.betterquesting.questing.party;

import org.junit.jupiter.api.Test;

import java.util.function.BooleanSupplier;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for {@link PartyJoin}. Verifies the exact outcome and flag sets
 * for the create and accept-invite plans, the null-check contract, the
 * "invite is not consumed when already in a party" rule and the propagation of
 * failures from the injected invite-consumption function.
 */
class PartyJoinTest {

    /**
     * Asserts the outcome and all eight effect flags in declaration order.
     */
    private static void assertResult(PartyJoin.Result result, PartyJoin.Outcome outcome,
                                     boolean inviteConsumed, boolean resetProgress,
                                     boolean syncPlayerQuests, boolean setMemberRole,
                                     boolean syncPartyQuests, boolean syncPartyState,
                                     boolean syncNames, boolean syncInviteInbox) {
        assertSame(outcome, result.outcome());
        assertEquals(inviteConsumed, result.inviteConsumed(), "inviteConsumed");
        assertEquals(resetProgress, result.resetProgress(), "resetProgress");
        assertEquals(syncPlayerQuests, result.syncPlayerQuests(), "syncPlayerQuests");
        assertEquals(setMemberRole, result.setMemberRole(), "setMemberRole");
        assertEquals(syncPartyQuests, result.syncPartyQuests(), "syncPartyQuests");
        assertEquals(syncPartyState, result.syncPartyState(), "syncPartyState");
        assertEquals(syncNames, result.syncNames(), "syncNames");
        assertEquals(syncInviteInbox, result.syncInviteInbox(), "syncInviteInbox");
    }

    /**
     * Asserts that exactly one effect flag is true, identified by its index in
     * declaration order (0 = inviteConsumed ... 7 = syncInviteInbox).
     */
    private static void assertOnlyFlag(PartyJoin.Result result, int expectedIndex) {
        boolean[] flags = {
                result.inviteConsumed(), result.resetProgress(), result.syncPlayerQuests(),
                result.setMemberRole(), result.syncPartyQuests(), result.syncPartyState(),
                result.syncNames(), result.syncInviteInbox()
        };
        for (int index = 0; index < flags.length; index++) {
            assertEquals(index == expectedIndex, flags[index], "flag " + index);
        }
    }

    @Test
    void createWhileAlreadyInPartyIsNoOp() {
        PartyJoin.Result result = PartyJoin.create(true);
        assertResult(result, PartyJoin.Outcome.ALREADY_IN_PARTY,
                false, false, false, false, false, false, false, false);
    }

    @Test
    void createWithoutPartyOnlySyncsPartyState() {
        PartyJoin.Result result = PartyJoin.create(false);
        assertResult(result, PartyJoin.Outcome.CREATED,
                false, false, false, false, false, true, false, false);
        assertOnlyFlag(result, 5);
    }

    @Test
    void acceptWhileAlreadyInPartyDoesNotTouchSupplier() {
        AtomicInteger calls = new AtomicInteger();
        BooleanSupplier neverCalled = () -> {
            calls.incrementAndGet();
            throw new AssertionError("supplier must not be invoked when already in a party");
        };
        PartyJoin.Result result = PartyJoin.accept(true, neverCalled);
        assertResult(result, PartyJoin.Outcome.ALREADY_IN_PARTY,
                false, false, false, false, false, false, false, true);
        assertEquals(0, calls.get());
        assertOnlyFlag(result, 7);
    }

    @Test
    void acceptWithRejectionOnlySyncsInviteInbox() {
        AtomicInteger calls = new AtomicInteger();
        PartyJoin.Result result = PartyJoin.accept(false, () -> {
            calls.incrementAndGet();
            return false;
        });
        assertResult(result, PartyJoin.Outcome.INVITE_REJECTED,
                false, false, false, false, false, false, false, true);
        assertEquals(1, calls.get());
        assertOnlyFlag(result, 7);
    }

    @Test
    void acceptWithAcceptanceSetsEveryFlag() {
        AtomicInteger calls = new AtomicInteger();
        PartyJoin.Result result = PartyJoin.accept(false, () -> {
            calls.incrementAndGet();
            return true;
        });
        assertResult(result, PartyJoin.Outcome.JOINED,
                true, true, true, true, true, true, true, true);
        assertEquals(1, calls.get());
    }

    @Test
    void nullSupplierThrowsForBothPartyStates() {
        assertThrows(NullPointerException.class, () -> PartyJoin.accept(false, null));
        assertThrows(NullPointerException.class, () -> PartyJoin.accept(true, null));
    }

    @Test
    void supplierFailurePropagatesUnchanged() {
        IllegalStateException failure = new IllegalStateException("injected check defect");
        RuntimeException thrown = assertThrows(IllegalStateException.class,
                () -> PartyJoin.accept(false, () -> {
                    throw failure;
                }));
        assertSame(failure, thrown);
    }
}
