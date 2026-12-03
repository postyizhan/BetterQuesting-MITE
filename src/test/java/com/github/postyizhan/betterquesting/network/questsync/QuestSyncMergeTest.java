package com.github.postyizhan.betterquesting.network.questsync;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestSyncMergeTest {

    @Test
    void mergeFlagTable() {
        assertFalse(QuestSyncMerge.mergeFlag(true, false));
        assertTrue(QuestSyncMerge.mergeFlag(true, true));
        assertTrue(QuestSyncMerge.mergeFlag(false, false));
        assertTrue(QuestSyncMerge.mergeFlag(false, true));
    }

    @Test
    void clearsBeforeApplyIsNegationOfMerge() {
        assertTrue(QuestSyncMerge.clearsBeforeApply(false));
        assertFalse(QuestSyncMerge.clearsBeforeApply(true));
    }

    @Test
    void mergesProgressTable() {
        // resetCompletion = true: never merge, regardless of the other two flags.
        assertFalse(QuestSyncMerge.mergesProgress(false, true, false));
        assertFalse(QuestSyncMerge.mergesProgress(false, true, true));
        assertFalse(QuestSyncMerge.mergesProgress(true, true, false));
        assertFalse(QuestSyncMerge.mergesProgress(true, true, true));

        // merge = true: always merge unless a completion reset is requested.
        assertTrue(QuestSyncMerge.mergesProgress(true, false, false));
        assertTrue(QuestSyncMerge.mergesProgress(true, false, true));

        // merge = false: the integrated server decides.
        assertFalse(QuestSyncMerge.mergesProgress(false, false, false));
        assertTrue(QuestSyncMerge.mergesProgress(false, false, true));
    }

    @Test
    void sendsNothingTable() {
        // Neither configs nor progress requested: nothing is sent, whatever the id set looks like.
        assertTrue(QuestSyncMerge.sendsNothing(false, false, false, false));
        assertTrue(QuestSyncMerge.sendsNothing(false, false, false, true));
        assertTrue(QuestSyncMerge.sendsNothing(false, false, true, false));
        assertTrue(QuestSyncMerge.sendsNothing(false, false, true, true));

        // Restricted to an empty id set: nothing is sent even when content is requested.
        assertTrue(QuestSyncMerge.sendsNothing(false, true, true, true));
        assertTrue(QuestSyncMerge.sendsNothing(true, false, true, true));
        assertTrue(QuestSyncMerge.sendsNothing(true, true, true, true));
        assertTrue(QuestSyncMerge.sendsNothing(false, false, true, true));

        // idsProvided = false: idsEmpty must not affect the result.
        assertFalse(QuestSyncMerge.sendsNothing(false, true, false, true));
        assertFalse(QuestSyncMerge.sendsNothing(true, false, false, true));
        assertFalse(QuestSyncMerge.sendsNothing(true, true, false, true));

        // Normal cases: content requested and the id set is usable.
        assertFalse(QuestSyncMerge.sendsNothing(false, true, true, false));
        assertFalse(QuestSyncMerge.sendsNothing(true, false, true, false));
        assertFalse(QuestSyncMerge.sendsNothing(true, true, true, false));
        assertFalse(QuestSyncMerge.sendsNothing(true, true, false, false));
        assertFalse(QuestSyncMerge.sendsNothing(true, true, false, true));
    }

    @Test
    void sendsNothingCoversTheTwoRemainingCombinations() {
        assertFalse(QuestSyncMerge.sendsNothing(false, true, false, false));
        assertFalse(QuestSyncMerge.sendsNothing(true, false, false, false));
    }
}
