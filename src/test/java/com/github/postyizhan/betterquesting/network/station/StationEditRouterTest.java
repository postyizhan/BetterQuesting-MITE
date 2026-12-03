package com.github.postyizhan.betterquesting.network.station;

import com.github.postyizhan.betterquesting.network.station.StationEditPayload.Action;
import com.github.postyizhan.betterquesting.network.station.StationEditRouter.Outcome;
import com.github.postyizhan.betterquesting.network.station.StationEditRouter.Route;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationEditRouterTest {

    private static final UUID QUEST_ID = new UUID(12L, 3456L);

    private static StationEditPayload reset() {
        return new StationEditPayload(Action.RESET, null, 0, 10, 20, 30);
    }

    private static StationEditPayload setup() {
        return new StationEditPayload(Action.SETUP, QUEST_ID, 4, 10, 20, 30);
    }

    private static Outcome decide(StationEditPayload payload, boolean usable,
                                  boolean resolved, boolean unlockedAndComplete) {
        Outcome outcome = StationEditRouter.decide(payload, usable, resolved, unlockedAndComplete);
        assertNotNull(outcome);
        return outcome;
    }

    @Test
    void nullPayloadIsIgnored() {
        for (boolean usable : new boolean[] {true, false}) {
            for (boolean resolved : new boolean[] {true, false}) {
                Outcome outcome = decide(null, usable, resolved, true);

                assertEquals(Route.IGNORE, outcome.route(), "usable=" + usable + " resolved=" + resolved);
                assertFalse(outcome.warnSuspicious());
            }
        }
    }

    @Test
    void unusableTileIsIgnoredForBothActions() {
        for (boolean resolved : new boolean[] {true, false}) {
            for (boolean unlockedAndComplete : new boolean[] {true, false}) {
                Outcome resetOutcome = decide(reset(), false, resolved, unlockedAndComplete);
                Outcome setupOutcome = decide(setup(), false, resolved, unlockedAndComplete);

                assertEquals(Route.IGNORE, resetOutcome.route());
                assertFalse(resetOutcome.warnSuspicious());
                assertEquals(Route.IGNORE, setupOutcome.route());
                assertFalse(setupOutcome.warnSuspicious());
            }
        }
    }

    @Test
    void resetIsRoutedWithoutConsultingResolution() {
        Outcome outcome = decide(reset(), true, false, false);

        assertEquals(Route.RESET, outcome.route());
        assertFalse(outcome.warnSuspicious());
    }

    @Test
    void setupWithMissingQuestOrTaskIsIgnored() {
        Outcome unresolvedLocked = decide(setup(), true, false, false);
        Outcome unresolvedComplete = decide(setup(), true, false, true);

        assertEquals(Route.IGNORE, unresolvedLocked.route());
        assertFalse(unresolvedLocked.warnSuspicious());
        assertEquals(Route.IGNORE, unresolvedComplete.route());
        assertFalse(unresolvedComplete.warnSuspicious());
    }

    @Test
    void setupOfUnlockedAndCompleteTaskIsQuiet() {
        Outcome outcome = decide(setup(), true, true, true);

        assertEquals(Route.SETUP, outcome.route());
        assertFalse(outcome.warnSuspicious());
    }

    @Test
    void setupOfLockedOrIncompleteTaskStillSetsUpButWarns() {
        // Upstream's two checks are folded into one flag, so a locked quest and an
        // incomplete task reach the router as the same input; both must warn yet set up.
        Outcome lockedQuest = decide(setup(), true, true, false);
        Outcome incompleteTask = decide(setup(), true, true, false);

        assertEquals(Route.SETUP, lockedQuest.route(), "locked quest must still be set up");
        assertTrue(lockedQuest.warnSuspicious(), "locked quest must warn");
        assertEquals(Route.SETUP, incompleteTask.route(), "incomplete task must still be set up");
        assertTrue(incompleteTask.warnSuspicious(), "incomplete task must warn");
    }

    @Test
    void warnSuspiciousIsNeverTrueForResetOrIgnore() {
        for (boolean resolved : new boolean[] {true, false}) {
            for (boolean unlockedAndComplete : new boolean[] {true, false}) {
                Outcome resetOutcome = decide(reset(), true, resolved, unlockedAndComplete);
                Outcome nullOutcome = decide(null, true, resolved, unlockedAndComplete);
                Outcome unusableOutcome = decide(setup(), false, resolved, unlockedAndComplete);
                Outcome unresolvedOutcome = decide(setup(), true, false, unlockedAndComplete);

                assertFalse(resetOutcome.warnSuspicious(), "RESET");
                assertFalse(nullOutcome.warnSuspicious(), "null payload");
                assertFalse(unusableOutcome.warnSuspicious(), "unusable tile");
                assertFalse(unresolvedOutcome.warnSuspicious(), "unresolved quest/task");
                assertEquals(Route.RESET, resetOutcome.route());
                assertEquals(Route.IGNORE, nullOutcome.route());
                assertEquals(Route.IGNORE, unusableOutcome.route());
                assertEquals(Route.IGNORE, unresolvedOutcome.route());
            }
        }
    }
}
