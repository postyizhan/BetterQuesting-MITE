package com.github.postyizhan.betterquesting.network.operation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RejectionThrottleTest {
    private static final long WINDOW = 1000L;
    private static final int MAX_PER_WINDOW = 3;
    private static final int GENEROUS_GLOBAL = 1000;

    private final RejectionThrottle throttle =
        new RejectionThrottle(WINDOW, MAX_PER_WINDOW, GENEROUS_GLOBAL, 4);

    @Test
    void reportsUpToTheWindowBudgetThenSuppresses() {
        for (int index = 0; index < MAX_PER_WINDOW; index++) {
            RejectionThrottle.Decision decision = throttle.onRejection("alice", 0L);
            assertTrue(decision.shouldReport(), "refusal " + index + " should be reported");
            assertEquals(0L, decision.suppressedSincePreviousReport());
        }

        for (int index = 0; index < 10; index++) {
            RejectionThrottle.Decision decision = throttle.onRejection("alice", 0L);
            assertFalse(decision.shouldReport());
            assertEquals(0L, decision.suppressedSincePreviousReport());
        }
        assertEquals(10L, throttle.pendingSuppressed("alice"));
    }

    /** The dropped count must survive to the next allowed report rather than vanish. */
    @Test
    void suppressedCountIsCarriedOutOnTheNextReportAndThenCleared() {
        for (int index = 0; index < MAX_PER_WINDOW; index++) {
            throttle.onRejection("alice", 0L);
        }
        for (int index = 0; index < 7; index++) {
            throttle.onRejection("alice", 0L);
        }

        RejectionThrottle.Decision afterWindow = throttle.onRejection("alice", WINDOW);

        assertTrue(afterWindow.shouldReport());
        assertEquals(7L, afterWindow.suppressedSincePreviousReport());
        assertEquals(0L, throttle.pendingSuppressed("alice"));

        RejectionThrottle.Decision next = throttle.onRejection("alice", WINDOW);
        assertTrue(next.shouldReport());
        assertEquals(0L, next.suppressedSincePreviousReport(),
            "the carried count must not be reported twice");
    }

    @Test
    void aNewWindowRestoresTheBudget() {
        for (int index = 0; index < MAX_PER_WINDOW; index++) {
            throttle.onRejection("alice", 0L);
        }
        assertFalse(throttle.onRejection("alice", WINDOW - 1).shouldReport());

        assertTrue(throttle.onRejection("alice", WINDOW).shouldReport());
    }

    /** A broken clock must not turn logging into an exception path. */
    @Test
    void aBackwardsClockStartsAFreshWindowInsteadOfThrowing() {
        for (int index = 0; index < MAX_PER_WINDOW; index++) {
            throttle.onRejection("alice", 5_000L);
        }
        assertFalse(throttle.onRejection("alice", 5_000L).shouldReport());

        assertTrue(throttle.onRejection("alice", 1_000L).shouldReport());
    }

    @Test
    void budgetsAreIndependentPerKey() {
        for (int index = 0; index < MAX_PER_WINDOW; index++) {
            throttle.onRejection("noisy", 0L);
        }
        assertFalse(throttle.onRejection("noisy", 0L).shouldReport());

        assertTrue(throttle.onRejection("quiet", 0L).shouldReport(),
            "one abusive key must not consume another key's budget");
    }

    /**
     * The per-key table is LRU-bounded, so an attacker rotating through more identities than it holds
     * would get a fresh full quota every time — their evicted entry comes back as a brand-new window.
     * Rotating identities is cheap on an offline-mode server, so only the global budget closes this.
     */
    @Test
    void globalBudgetStopsIdentityRotationFromDefeatingTheThrottle() {
        RejectionThrottle bounded = new RejectionThrottle(WINDOW, MAX_PER_WINDOW, 5, 2);

        int reported = 0;
        for (int index = 0; index < 40; index++) {
            if (bounded.onRejection("identity-" + index, 0L).shouldReport()) {
                reported++;
            }
        }

        assertEquals(5, reported,
            "the global budget must cap total reports regardless of how many keys churn through");
        assertEquals(35L, bounded.pendingGlobalSuppressed(),
            "everything the global backstop dropped must still be accounted for");
    }

    @Test
    void theGlobalBudgetIsOnlyConsumedByReportsThatPassThePerKeyBudget() {
        RejectionThrottle bounded = new RejectionThrottle(WINDOW, 1, 3, 8);

        // One noisy key: only its first refusal may consume global budget.
        for (int index = 0; index < 10; index++) {
            bounded.onRejection("noisy", 0L);
        }

        assertTrue(bounded.onRejection("second", 0L).shouldReport());
        assertTrue(bounded.onRejection("third", 0L).shouldReport(),
            "a noisy key must not exhaust the global budget for everyone else");
        assertFalse(bounded.onRejection("fourth", 0L).shouldReport());
    }

    @Test
    void trackedKeysAreBoundedByEvictingTheLeastRecentlyUsed() {
        throttle.onRejection("k1", 0L);
        throttle.onRejection("k2", 0L);
        throttle.onRejection("k3", 0L);
        throttle.onRejection("k4", 0L);
        assertEquals(4, throttle.trackedKeyCount());

        // Touch k1 so k2 becomes the least recently used, then overflow the bound.
        throttle.onRejection("k1", 0L);
        throttle.onRejection("k5", 0L);

        assertEquals(4, throttle.trackedKeyCount());
        assertEquals(0L, throttle.pendingSuppressed("k2"), "k2 should have been evicted");
    }

    /** Eviction must not make an already-counted refusal disappear without trace. */
    @Test
    void evictingAKeyFoldsItsPendingCountIntoTheGlobalBucket() {
        RejectionThrottle bounded = new RejectionThrottle(WINDOW, 1, GENEROUS_GLOBAL, 2);
        bounded.onRejection("doomed", 0L);
        bounded.onRejection("doomed", 0L);
        bounded.onRejection("doomed", 0L);
        assertEquals(2L, bounded.pendingSuppressed("doomed"));

        bounded.onRejection("second", 0L);
        RejectionThrottle.Decision afterEviction = bounded.onRejection("third", 0L);

        assertEquals(0L, bounded.pendingSuppressed("doomed"), "doomed should have been evicted");
        assertTrue(afterEviction.shouldReport());
        assertEquals(2L, afterEviction.suppressedSincePreviousReport(),
            "the evicted key's pending count must be carried out by a later report, not lost");
    }

    /** With no report to carry it out, an evicted count stays visible in the global bucket. */
    @Test
    void anEvictedCountRemainsInTheGlobalBucketUntilSomethingReportsIt() {
        RejectionThrottle bounded = new RejectionThrottle(WINDOW, 1, 2, 2);
        bounded.onRejection("doomed", 0L);
        bounded.onRejection("doomed", 0L);
        bounded.onRejection("doomed", 0L);
        assertEquals(2L, bounded.pendingSuppressed("doomed"));

        // "second" consumes the last of the global budget, so the eviction triggered by "third"
        // has no following report to carry the folded count away.
        bounded.onRejection("second", 0L);
        assertFalse(bounded.onRejection("third", 0L).shouldReport());

        assertEquals(0L, bounded.pendingSuppressed("doomed"));
        assertEquals(3L, bounded.pendingGlobalSuppressed(),
            "two folded from the evicted key plus the refusal the global backstop dropped");
    }

    /**
     * The map is in access order, so querying with {@code get} would let a read-only diagnostic
     * reorder the LRU chain and change which key is evicted next.
     */
    @Test
    void queryingPendingCountDoesNotDisturbEvictionOrder() {
        RejectionThrottle bounded = new RejectionThrottle(WINDOW, 1, GENEROUS_GLOBAL, 2);
        bounded.onRejection("oldest", 0L);
        bounded.onRejection("keep", 0L);
        bounded.onRejection("keep", 0L);
        assertEquals(1L, bounded.pendingSuppressed("keep"));

        // If this lookup marked "oldest" as recently used, "keep" would be evicted below instead.
        bounded.pendingSuppressed("oldest");
        bounded.onRejection("third", 0L);

        assertEquals(1L, bounded.pendingSuppressed("keep"), "keep must not have been evicted");
    }

    @Test
    void restoredCountIsEmittedOnTheNextReport() {
        RejectionThrottle bounded = new RejectionThrottle(WINDOW, 1, GENEROUS_GLOBAL, 4);
        assertTrue(bounded.onRejection("alice", 0L).shouldReport());

        bounded.restoreSuppressed(4L);
        assertEquals(4L, bounded.pendingGlobalSuppressed());

        RejectionThrottle.Decision next = bounded.onRejection("alice", WINDOW);
        assertTrue(next.shouldReport());
        assertEquals(4L, next.suppressedSincePreviousReport());
        assertEquals(0L, bounded.pendingGlobalSuppressed());
    }

    @Test
    void rejectsInvalidBoundsAndNullKeys() {
        assertThrows(IllegalArgumentException.class, () -> new RejectionThrottle(0L, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new RejectionThrottle(1L, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new RejectionThrottle(1L, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new RejectionThrottle(1L, 1, 1, 0));
        // A global budget below the per-key budget would make the per-key budget unreachable.
        assertThrows(IllegalArgumentException.class, () -> new RejectionThrottle(1L, 5, 4, 1));
        assertThrows(NullPointerException.class, () -> throttle.onRejection(null, 0L));
        assertThrows(NullPointerException.class, () -> throttle.pendingSuppressed(null));
        assertThrows(IllegalArgumentException.class, () -> throttle.restoreSuppressed(-1L));
    }

    @Test
    void aSuppressedDecisionCannotClaimACarriedCount() {
        assertThrows(IllegalArgumentException.class,
            () -> new RejectionThrottle.Decision(false, 4L));
        assertThrows(IllegalArgumentException.class,
            () -> new RejectionThrottle.Decision(true, -1L));
    }

    @Test
    void productionReporterRateLimitsThroughItsThrottleAndRejectsNullArguments() {
        RejectionThrottle shared = new RejectionThrottle(WINDOW, 1, GENEROUS_GLOBAL, 4);
        ThrottledRejectionReporter reporter = new ThrottledRejectionReporter(shared);

        reporter.report("alice", MutationRejectionReason.PERMISSION_DENIED, 0L);
        reporter.report("alice", MutationRejectionReason.PERMISSION_DENIED, 0L);
        reporter.report("alice", MutationRejectionReason.PERMISSION_DENIED, 0L);

        assertEquals(2L, shared.pendingSuppressed("alice"),
            "only the first refusal in the window should have been logged");

        reporter.report("alice", MutationRejectionReason.PERMISSION_DENIED, WINDOW);
        assertEquals(0L, shared.pendingSuppressed("alice"));

        assertThrows(NullPointerException.class,
            () -> reporter.report(null, MutationRejectionReason.CLOSED, 0L));
        assertThrows(NullPointerException.class, () -> reporter.report("alice", null, 0L));
        assertThrows(NullPointerException.class, () -> new ThrottledRejectionReporter(null));
    }

    @Test
    void defaultReporterBoundsAreSaneAndItConstructsWithoutArguments() {
        assertTrue(ThrottledRejectionReporter.DEFAULT_WINDOW_NANOS > 0L);
        assertTrue(ThrottledRejectionReporter.DEFAULT_MAX_PER_WINDOW > 0);
        assertTrue(ThrottledRejectionReporter.DEFAULT_MAX_GLOBAL_PER_WINDOW
            >= ThrottledRejectionReporter.DEFAULT_MAX_PER_WINDOW);
        assertTrue(ThrottledRejectionReporter.DEFAULT_MAX_TRACKED_KEYS > 0);
        // Production wiring uses the no-argument constructor.
        assertNotNull(new ThrottledRejectionReporter());
    }
}
