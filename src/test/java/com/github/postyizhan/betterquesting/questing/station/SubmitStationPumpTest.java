package com.github.postyizhan.betterquesting.questing.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.github.postyizhan.betterquesting.questing.station.SubmitStationPump.PostTick;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationPump.SubmitOutcome;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationPump.TickPlan;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationPump.TickPlan.Step;

class SubmitStationPumpTest {

    /** Everything healthy: server side, bound, no edit mode, on a tick boundary, owner present. */
    private static TickPlan plan(long worldTime) {
        return SubmitStationPump.plan(false, true, false, worldTime, true, true, true, true, false, true);
    }

    private static TickPlan planAt(long worldTime, boolean owner, boolean quest, boolean task, boolean input,
                                   boolean output, boolean canAccept) {
        return SubmitStationPump.plan(false, true, false, worldTime, owner, quest, task, input, output, canAccept);
    }

    private static void assertSkip(TickPlan p) {
        assertEquals(Step.SKIP, p.step());
        assertFalse(p.refreshQuestCache());
    }

    @Nested
    class Gates {

        @Test
        void clientSideSkipsEvenOnRefreshBoundary() {
            assertSkip(SubmitStationPump.plan(true, true, false, 20L, true, true, true, true, false, true));
        }

        @Test
        void notSetupSkips() {
            assertSkip(SubmitStationPump.plan(false, false, false, 20L, true, true, true, true, false, true));
        }

        @Test
        void editModeSkips() {
            assertSkip(SubmitStationPump.plan(false, true, true, 20L, true, true, true, true, false, true));
        }

        @Test
        void offBoundaryWorldTimeSkips() {
            for (long t : new long[] { 1, 5, 9, 11, 15, 19, 21, 27, 101 }) {
                assertSkip(plan(t));
            }
        }

        @Test
        void offBoundarySkipsEvenWhenEverythingElseWouldSubmit() {
            TickPlan p = planAt(15L, true, true, true, true, false, true);
            assertEquals(Step.SKIP, p.step());
            assertFalse(p.refreshQuestCache());
        }

        @Test
        void missingOwnerSkips() {
            assertSkip(planAt(10L, false, true, true, true, false, true));
        }

        @Test
        void missingOwnerDoesNotRefreshEvenOnMultipleOf20() {
            for (long t : new long[] { 0L, 20L, 40L, 100L }) {
                assertSkip(planAt(t, false, true, true, true, false, true));
            }
        }
    }

    @Nested
    class Refresh {

        @Test
        void multipleOf20Refreshes() {
            assertTrue(plan(20L).refreshQuestCache());
            assertEquals(Step.SUBMIT, plan(20L).step());
        }

        @Test
        void multipleOf10ButNot20DoesNotRefresh() {
            assertFalse(plan(30L).refreshQuestCache());
            assertEquals(Step.SUBMIT, plan(30L).step());
        }

        @Test
        void fortyRefreshes() {
            assertTrue(plan(40L).refreshQuestCache());
        }

        @Test
        void refreshIsIndependentOfStepWhenQuestMissing() {
            TickPlan p = planAt(20L, true, false, true, true, false, true);
            assertTrue(p.refreshQuestCache());
            assertEquals(Step.IDLE, p.step());
        }

        @Test
        void noRefreshIsIndependentOfStepWhenQuestMissing() {
            TickPlan p = planAt(30L, true, false, true, true, false, true);
            assertFalse(p.refreshQuestCache());
            assertEquals(Step.IDLE, p.step());
        }

        @Test
        void refreshIsIndependentOfStepOnMoveToOutput() {
            TickPlan p = planAt(40L, true, true, true, true, false, false);
            assertTrue(p.refreshQuestCache());
            assertEquals(Step.MOVE_TO_OUTPUT, p.step());
        }
    }

    @Nested
    class StepPreconditions {

        private static final boolean OWNER = true;
        private static final boolean QUEST = true;
        private static final boolean TASK = true;
        private static final boolean INPUT = true;
        private static final boolean OUTPUT_EMPTY = false;
        private static final boolean CAN_ACCEPT = true;

        @Test
        void missingQuestIsIdle() {
            assertEquals(Step.IDLE, planAt(30L, OWNER, false, TASK, INPUT, OUTPUT_EMPTY, CAN_ACCEPT).step());
        }

        @Test
        void missingTaskIsIdle() {
            assertEquals(Step.IDLE, planAt(30L, OWNER, QUEST, false, INPUT, OUTPUT_EMPTY, CAN_ACCEPT).step());
        }

        @Test
        void emptyInputIsIdle() {
            assertEquals(Step.IDLE, planAt(30L, OWNER, QUEST, TASK, false, OUTPUT_EMPTY, CAN_ACCEPT).step());
        }

        @Test
        void occupiedOutputIsIdle() {
            assertEquals(Step.IDLE, planAt(30L, OWNER, QUEST, TASK, INPUT, true, CAN_ACCEPT).step());
        }

        @Test
        void anySingleFailureAmongFourIsIdle() {
            boolean[] on = { true, false };
            for (boolean q : on) {
                for (boolean t : on) {
                    for (boolean in : on) {
                        for (boolean out : on) {
                            boolean allPresent = q && t && in && !out;
                            Step expected = allPresent ? Step.SUBMIT : Step.IDLE;
                            assertEquals(expected, planAt(30L, OWNER, q, t, in, out, true).step(),
                                "q=" + q + " t=" + t + " in=" + in + " out=" + out);
                        }
                    }
                }
            }
        }

        @Test
        void allPresentAndCanAcceptSubmits() {
            assertEquals(Step.SUBMIT, planAt(30L, OWNER, QUEST, TASK, INPUT, OUTPUT_EMPTY, true).step());
        }

        @Test
        void allPresentAndCannotAcceptMovesToOutput() {
            assertEquals(Step.MOVE_TO_OUTPUT, planAt(30L, OWNER, QUEST, TASK, INPUT, OUTPUT_EMPTY, false).step());
        }

        @Test
        void canAcceptIgnoredWhenIdle() {
            TickPlan accept = planAt(30L, OWNER, false, TASK, INPUT, OUTPUT_EMPTY, true);
            TickPlan reject = planAt(30L, OWNER, false, TASK, INPUT, OUTPUT_EMPTY, false);
            assertEquals(Step.IDLE, accept.step());
            assertEquals(Step.IDLE, reject.step());
            assertEquals(accept, reject);
        }
    }

    @Nested
    class AfterSubmit {

        @Test
        void completeWithUnchangedInputResetsAndBroadcasts() {
            SubmitOutcome o = SubmitStationPump.afterSubmit(true, false);
            assertTrue(o.resetStation());
            assertTrue(o.broadcast());
            assertTrue(o.needsUpdate());
        }

        @Test
        void completeWithChangedInputResetsAndBroadcasts() {
            SubmitOutcome o = SubmitStationPump.afterSubmit(true, true);
            assertTrue(o.resetStation());
            assertTrue(o.broadcast());
            assertTrue(o.needsUpdate());
        }

        @Test
        void incompleteWithChangedInputOnlyNeedsUpdate() {
            SubmitOutcome o = SubmitStationPump.afterSubmit(false, true);
            assertFalse(o.resetStation());
            assertFalse(o.broadcast());
            assertTrue(o.needsUpdate());
        }

        @Test
        void incompleteWithUnchangedInputDoesNothing() {
            SubmitOutcome o = SubmitStationPump.afterSubmit(false, false);
            assertFalse(o.resetStation());
            assertFalse(o.broadcast());
            assertFalse(o.needsUpdate());
        }
    }

    @Nested
    class Boundaries {

        @Test
        void worldTimeZeroIsDueAndRefreshes() {
            TickPlan p = plan(0L);
            assertEquals(Step.SUBMIT, p.step());
            assertTrue(p.refreshQuestCache());
        }

        @Test
        void worldTimeTenIsDueWithoutRefresh() {
            TickPlan p = plan(10L);
            assertEquals(Step.SUBMIT, p.step());
            assertFalse(p.refreshQuestCache());
        }

        @Test
        void worldTimeTwentyIsDueAndRefreshes() {
            TickPlan p = plan(20L);
            assertEquals(Step.SUBMIT, p.step());
            assertTrue(p.refreshQuestCache());
        }

        @Test
        void negativeTenIsDueWithoutRefresh() {
            // -10 % 10 == 0 (due), -10 % 20 == -10 (no refresh)
            TickPlan p = plan(-10L);
            assertEquals(Step.SUBMIT, p.step());
            assertFalse(p.refreshQuestCache());
        }

        @Test
        void negativeTwentyIsDueAndRefreshes() {
            // -20 % 20 == 0
            TickPlan p = plan(-20L);
            assertEquals(Step.SUBMIT, p.step());
            assertTrue(p.refreshQuestCache());
        }

        @Test
        void negativeThirtyIsDueWithoutRefresh() {
            // -30 % 10 == 0, -30 % 20 == -10
            TickPlan p = plan(-30L);
            assertEquals(Step.SUBMIT, p.step());
            assertFalse(p.refreshQuestCache());
        }

        @Test
        void negativeOffBoundarySkips() {
            assertSkip(plan(-15L));
            assertSkip(plan(-1L));
        }

        @Test
        void negativeOneDoesNotRefreshEvenThoughJavaModuloIsNotFloorMod() {
            // floorMod(-1, 10) would be 9 -> SKIP either way; -15 % 10 == -5 -> SKIP
            assertSkip(plan(-15L));
            assertSkip(plan(-25L));
        }

        @Test
        void longMaxValueSkips() {
            // Long.MAX_VALUE % 10 == 7
            assertEquals(7L, Long.MAX_VALUE % 10L);
            assertSkip(plan(Long.MAX_VALUE));
        }

        @Test
        void longMinValueSkips() {
            // Long.MIN_VALUE % 10 == -8 (not 0): Java % keeps the sign of the dividend
            assertEquals(-8L, Long.MIN_VALUE % 10L);
            assertSkip(plan(Long.MIN_VALUE));
        }

        @Test
        void longMaxValueMinusTwoSkips() {
            // Long.MAX_VALUE - 2 == 9223372036854775805, % 10 == 5 -> not due
            assertSkip(plan(Long.MAX_VALUE - 2L));
        }

        @Test
        void negativeOfMultipleOf20Refreshes() {
            assertTrue(plan(-40L).refreshQuestCache());
        }
    }

    @Nested
    class PostTickTail {

        private static final boolean NO_UPDATE = false;
        private static final boolean PENDING_UPDATE = true;
        private static final boolean PRESENT = true;
        private static final boolean ABSENT = false;
        private static final boolean COMPLETE = true;
        private static final boolean INCOMPLETE = false;

        @Test
        void noPendingUpdateNeverMarksDirtyEvenWithQuestAndCache() {
            PostTick p = SubmitStationPump.postTick(NO_UPDATE, PRESENT, PRESENT, PRESENT, INCOMPLETE);
            assertFalse(p.markQuestDirty());
            assertFalse(p.resetStation());
            assertFalse(p.broadcast());
        }

        @Test
        void pendingUpdateWithoutQuestDoesNotMarkDirty() {
            PostTick p = SubmitStationPump.postTick(PENDING_UPDATE, ABSENT, PRESENT, PRESENT, INCOMPLETE);
            assertFalse(p.markQuestDirty());
            assertFalse(p.resetStation());
            assertFalse(p.broadcast());
        }

        @Test
        void pendingUpdateWithoutQuestCacheDoesNotMarkDirty() {
            PostTick p = SubmitStationPump.postTick(PENDING_UPDATE, PRESENT, ABSENT, PRESENT, INCOMPLETE);
            assertFalse(p.markQuestDirty());
            assertFalse(p.resetStation());
            assertFalse(p.broadcast());
        }

        @Test
        void pendingUpdateWithQuestAndCacheMarksDirty() {
            PostTick p = SubmitStationPump.postTick(PENDING_UPDATE, PRESENT, PRESENT, PRESENT, INCOMPLETE);
            assertTrue(p.markQuestDirty());
            assertFalse(p.resetStation());
            assertFalse(p.broadcast());
        }

        @Test
        void markQuestDirtyTruthTable() {
            for (boolean needsUpdate : new boolean[] { false, true }) {
                for (boolean quest : new boolean[] { false, true }) {
                    for (boolean cache : new boolean[] { false, true }) {
                        boolean expected = needsUpdate && quest && cache;
                        PostTick p = SubmitStationPump.postTick(needsUpdate, quest, cache, PRESENT, INCOMPLETE);
                        assertEquals(expected, p.markQuestDirty(),
                            "needsUpdate=" + needsUpdate + " quest=" + quest + " cache=" + cache);
                        assertFalse(p.resetStation());
                    }
                }
            }
        }

        @Test
        void completedTaskResetsAndBroadcastsWithoutPendingUpdate() {
            PostTick p = SubmitStationPump.postTick(NO_UPDATE, PRESENT, PRESENT, PRESENT, COMPLETE);
            assertTrue(p.resetStation());
            assertTrue(p.broadcast());
            assertFalse(p.markQuestDirty());
        }

        @Test
        void resetAndMarkDirtyAreIndependentAndCanBothHold() {
            PostTick p = SubmitStationPump.postTick(PENDING_UPDATE, PRESENT, PRESENT, PRESENT, COMPLETE);
            assertTrue(p.markQuestDirty());
            assertTrue(p.resetStation());
            assertTrue(p.broadcast());
        }

        @Test
        void absentTaskNeverResetsEvenWhenReportedComplete() {
            // Upstream line 300 guards on t != null before isComplete.
            PostTick p = SubmitStationPump.postTick(NO_UPDATE, PRESENT, PRESENT, ABSENT, COMPLETE);
            assertFalse(p.resetStation());
            assertFalse(p.broadcast());
        }

        @Test
        void incompleteTaskNeverResets() {
            PostTick p = SubmitStationPump.postTick(NO_UPDATE, PRESENT, PRESENT, PRESENT, INCOMPLETE);
            assertFalse(p.resetStation());
            assertFalse(p.broadcast());
        }

        @Test
        void resetStationTruthTable() {
            for (boolean task : new boolean[] { false, true }) {
                for (boolean complete : new boolean[] { false, true }) {
                    boolean expected = task && complete;
                    PostTick p = SubmitStationPump.postTick(NO_UPDATE, PRESENT, PRESENT, task, complete);
                    assertEquals(expected, p.resetStation(), "task=" + task + " complete=" + complete);
                    assertEquals(expected, p.broadcast(), "task=" + task + " complete=" + complete);
                }
            }
        }

        @Test
        void broadcastAlwaysEqualsResetStation() {
            for (boolean needsUpdate : new boolean[] { false, true }) {
                for (boolean quest : new boolean[] { false, true }) {
                    for (boolean cache : new boolean[] { false, true }) {
                        for (boolean task : new boolean[] { false, true }) {
                            for (boolean complete : new boolean[] { false, true }) {
                                PostTick p = SubmitStationPump.postTick(needsUpdate, quest, cache, task, complete);
                                assertEquals(p.resetStation(), p.broadcast());
                            }
                        }
                    }
                }
            }
        }

        @Test
        void submitCompletionResetsAndBroadcastsTwiceInSameTick() {
            // Upstream behavior: the submission branch (lines 270-281) resets and broadcasts once,
            // then the tick tail (lines 300-312) sees the task still complete and does both again.
            // The duplication is real and must not be optimized away.
            SubmitOutcome submitted = SubmitStationPump.afterSubmit(true, true);
            assertTrue(submitted.resetStation());
            assertTrue(submitted.broadcast());
            assertTrue(submitted.needsUpdate());

            PostTick tail = SubmitStationPump.postTick(submitted.needsUpdate(), true, true, true, true);
            assertTrue(tail.resetStation());
            assertTrue(tail.broadcast());
            assertTrue(tail.markQuestDirty());
        }
    }

    @Nested
    class ValueObjects {

        @Test
        void postTickFieldsAreReadable() {
            PostTick p = SubmitStationPump.postTick(true, true, false, true, true);
            assertFalse(p.markQuestDirty());
            assertTrue(p.resetStation());
            assertTrue(p.broadcast());
        }

        @Test
        void postTickEqualTicksAreEqual() {
            assertEquals(SubmitStationPump.postTick(true, true, true, false, false),
                SubmitStationPump.postTick(true, true, true, false, true));
            assertEquals(SubmitStationPump.postTick(false, true, true, true, true),
                SubmitStationPump.postTick(false, false, false, true, true));
        }

        @Test
        void postTickHashCodeFollowsEquality() {
            assertEquals(SubmitStationPump.postTick(true, true, true, false, false).hashCode(),
                SubmitStationPump.postTick(true, true, true, false, true).hashCode());
        }

        @Test
        void postTickDifferentTicksAreNotEqual() {
            assertNotEquals(SubmitStationPump.postTick(true, true, true, false, false),
                SubmitStationPump.postTick(true, false, true, false, false));
            assertNotEquals(SubmitStationPump.postTick(false, false, false, true, true),
                SubmitStationPump.postTick(false, false, false, false, true));
            assertNotEquals(SubmitStationPump.postTick(false, false, false, false, false), null);
            assertNotEquals(SubmitStationPump.postTick(false, false, false, false, false), "not a post tick");
        }

        @Test
        void postTickToStringContainsAllFields() {
            String s = SubmitStationPump.postTick(true, true, true, true, true).toString();
            assertTrue(s.contains("markQuestDirty=true"));
            assertTrue(s.contains("resetStation=true"));
            assertTrue(s.contains("broadcast=true"));
        }

        @Test
        void tickPlanFieldsAreReadable() {
            TickPlan p = plan(20L);
            assertTrue(p.refreshQuestCache());
            assertEquals(Step.SUBMIT, p.step());
        }

        @Test
        void tickPlanEqualPlansAreEqual() {
            assertEquals(plan(20L), plan(40L));
        }

        @Test
        void tickPlanDifferentPlansAreNotEqual() {
            assertNotEquals(plan(20L), plan(30L));
            assertNotEquals(plan(30L), planAt(30L, true, true, true, true, false, false));
            assertNotEquals(plan(20L), null);
            assertNotEquals(plan(20L), "not a plan");
        }

        @Test
        void tickPlanHashCodeFollowsEquality() {
            assertEquals(plan(20L).hashCode(), plan(40L).hashCode());
        }

        @Test
        void submitOutcomeFieldsAreReadable() {
            SubmitOutcome o = SubmitStationPump.afterSubmit(false, true);
            assertFalse(o.resetStation());
            assertFalse(o.broadcast());
            assertTrue(o.needsUpdate());
        }

        @Test
        void submitOutcomeEqualOutcomesAreEqual() {
            assertEquals(SubmitStationPump.afterSubmit(true, false), SubmitStationPump.afterSubmit(true, true));
            assertEquals(SubmitStationPump.afterSubmit(false, true).hashCode(),
                SubmitStationPump.afterSubmit(false, true).hashCode());
        }

        @Test
        void submitOutcomeDifferentOutcomesAreNotEqual() {
            assertNotEquals(SubmitStationPump.afterSubmit(false, true), SubmitStationPump.afterSubmit(false, false));
            assertNotEquals(SubmitStationPump.afterSubmit(false, false), null);
            assertNotEquals(SubmitStationPump.afterSubmit(false, false), "not an outcome");
        }
    }
}
