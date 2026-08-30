package com.github.postyizhan.betterquesting.network.operation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OperationDeduplicatorTest {
    private static final OperationDeduplicationLimits LIMITS =
        new OperationDeduplicationLimits(2, 10L);
    private static final PlayerIdentity PLAYER_ONE =
        new PlayerIdentity(new UUID(0L, 1L), "player_one");
    private static final PlayerIdentity PLAYER_TWO =
        new PlayerIdentity(new UUID(0L, 2L), "player_two");

    @Test
    void successfulOperationIsBoundToSessionPlayerAndTypeAndIsReturnedAsDuplicate() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(LIMITS);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        AtomicInteger calls = new AtomicInteger();

        OperationDeduplicator.Result<Integer> first = session.execute(
            "operation-1", "quest/complete", 0L, () -> calls.incrementAndGet());
        OperationDeduplicator.Result<Integer> duplicate = session.execute(
            "operation-1", "quest/complete", 1L, () -> calls.incrementAndGet());

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, first.outcome());
        assertEquals(1, first.value().orElseThrow());
        assertEquals(OperationDeduplicator.Outcome.DUPLICATE, duplicate.outcome());
        assertEquals(1, duplicate.value().orElseThrow());
        assertEquals(1, calls.get());
        assertEquals("connection-1", session.connectionSessionId());
        assertEquals(PLAYER_ONE, session.playerIdentity());

        assertEquals(OperationDeduplicator.Outcome.REJECTED,
            session.execute("operation-1", "quest/claim", 2L, () -> 2).outcome());
        assertEquals(OperationDeduplicator.RejectionReason.OPERATION_ID_OWNERSHIP_CONFLICT,
            session.execute("operation-1", "quest/claim", 3L, () -> 2).rejectionReason());
    }

    @Test
    void failedMutationIsNotCachedAndCanRetry() throws Exception {
        OperationDeduplicator.Session session =
            new OperationDeduplicator(LIMITS).openSession("connection-1", PLAYER_ONE);
        AtomicInteger calls = new AtomicInteger();

        assertThrows(IllegalStateException.class, () -> session.execute(
            "operation-1", "quest/complete", 0L, () -> {
                calls.incrementAndGet();
                throw new IllegalStateException("not committed");
            }));
        OperationDeduplicator.Result<Integer> retry = session.execute(
            "operation-1", "quest/complete", 1L, () -> calls.incrementAndGet());

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, retry.outcome());
        assertEquals(2, retry.value().orElseThrow());
        assertEquals(2, calls.get());
    }

    @Test
    void expiryAndEntryLimitAreDeterministic() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(LIMITS);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        session.execute("first", "edit", 0L, () -> "first");
        session.execute("second", "edit", 1L, () -> "second");
        session.execute("third", "edit", 2L, () -> "third");
        assertEquals(2, deduplicator.cachedOperationCount());
        assertEquals(OperationDeduplicator.Outcome.EXECUTED,
            session.execute("first", "edit", 3L, () -> "replayed").outcome());
        assertEquals(OperationDeduplicator.Outcome.DUPLICATE,
            session.execute("third", "edit", 4L, () -> "replayed").outcome());

        assertEquals(1, deduplicator.expire(12L));
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(1, deduplicator.expire(13L));
        assertEquals(0, deduplicator.cachedOperationCount());
        assertEquals(OperationDeduplicator.Outcome.EXECUTED,
            session.execute("third", "edit", 13L, () -> "after-expiry").outcome());
    }

    @Test
    void resultByteBudgetRejectsBeforeCachingAndCanBeRetriedAfterExpiry() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(4, 10L, 3L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        OperationDeduplicator.Result<byte[]> first = session.execute(
            "first", "edit", 0L, () -> new byte[] {1, 2});
        OperationDeduplicator.Result<byte[]> overBudget = session.execute(
            "second", "edit", 1L, () -> new byte[] {3, 4});

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, first.outcome());
        assertEquals(OperationDeduplicator.Outcome.REJECTED, overBudget.outcome());
        assertEquals(OperationDeduplicator.RejectionReason.RESULT_BYTE_BUDGET_EXCEEDED,
            overBudget.rejectionReason());
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(2L, deduplicator.cachedResultBytes());

        assertEquals(1, deduplicator.expire(10L));
        assertEquals(0L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.EXECUTED,
            session.execute("second", "edit", 10L, () -> new byte[] {3, 4}).outcome());
        assertEquals(2L, deduplicator.cachedResultBytes());
    }

    @Test
    void resultByteBudgetIsPreflightedBeforeBusinessCode() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(4, 10L, 3L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        AtomicInteger sideEffects = new AtomicInteger();

        session.execute("first", "edit", 0L, () -> new byte[] {1, 2});
        OperationDeduplicator.Result<byte[]> rejected = session.execute(
            "second", "edit", 1L, () -> {
                sideEffects.incrementAndGet();
                return new byte[] {3, 4};
            });

        assertEquals(OperationDeduplicator.Outcome.REJECTED, rejected.outcome());
        assertEquals(OperationDeduplicator.RejectionReason.RESULT_BYTE_BUDGET_EXCEEDED,
            rejected.rejectionReason());
        assertEquals(0, sideEffects.get());
    }

    @Test
    void fullEntryCacheEvictsOldestBeforeCheckingResultByteBudget() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(1, 10L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        session.execute("first", "edit", 0L, () -> new byte[] {1, 2, 3, 4});
        OperationDeduplicator.Result<byte[]> second = session.execute(
            "second", "edit", 1L, () -> new byte[] {5, 6, 7, 8, 9});

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, second.outcome());
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(5L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.EXECUTED,
            session.execute("first", "edit", 2L, () -> new byte[0]).outcome());
    }

    @Test
    void failedMutationDoesNotApplyPlannedEntryEviction() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(1, 10L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        session.execute("first", "edit", 0L, () -> new byte[] {1, 2, 3, 4});
        assertThrows(IllegalStateException.class, () -> session.execute(
            "second", "edit", 1L, () -> {
                throw new IllegalStateException("mutation failed");
            }));

        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(4L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.DUPLICATE,
            session.execute("first", "edit", 2L, () -> new byte[0]).outcome());
    }

    @Test
    void resultSizerPreflightFailureDoesNotEnterBusinessCode() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(LIMITS);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        AtomicInteger sideEffects = new AtomicInteger();
        OperationDeduplicator.ResultSizer<String> failingSizer = new OperationDeduplicator.ResultSizer<>() {
            @Override
            public long bytes(String value) {
                return value.length();
            }

            @Override
            public long upperBound() {
                throw new IllegalStateException("sizer unavailable");
            }
        };

        assertThrows(IllegalStateException.class, () -> session.execute(
            "operation-1", "edit", 0L, () -> {
                sideEffects.incrementAndGet();
                return "value";
            }, failingSizer));
        assertEquals(0, sideEffects.get());
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    @Test
    void resultSizerFailureDoesNotApplyPlannedEvictionOrBecomeARejection() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(1, 10L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        session.execute("first", "edit", 0L, 4L, () -> "old!", String::length);
        OperationDeduplicator.ResultSizer<String> failingSizer = new OperationDeduplicator.ResultSizer<>() {
            @Override
            public long bytes(String value) {
                throw new IllegalStateException("sizer failed");
            }

            @Override
            public long upperBound() {
                return 5L;
            }
        };

        assertThrows(IllegalStateException.class, () -> session.execute(
            "second", "edit", 1L, () -> "new", failingSizer));
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(4L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.DUPLICATE,
            session.execute("first", "edit", 2L, () -> "replayed").outcome());
    }

    @Test
    void resultByteReservationsAreReleasedWhenSessionOrDeduplicatorCloses() throws Exception {
        OperationDeduplicationLimits limits = new OperationDeduplicationLimits(4, 10L, 8L);
        OperationDeduplicator deduplicator = new OperationDeduplicator(limits);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        session.execute("operation-1", "edit", 0L, () -> new byte[] {1, 2, 3});
        assertEquals(3L, deduplicator.cachedResultBytes());
        session.close();
        assertEquals(0L, deduplicator.cachedResultBytes());

        OperationDeduplicator.Session second = deduplicator.openSession("connection-2", PLAYER_ONE);
        second.execute("operation-2", "edit", 1L, () -> new byte[] {4, 5, 6, 7});
        assertEquals(4L, deduplicator.cachedResultBytes());
        deduplicator.close();
        assertEquals(0L, deduplicator.cachedResultBytes());
    }

    @Test
    void entryEvictionReleasesItsResultByteReservation() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(1, 10L, 9L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        session.execute("first", "edit", 0L, () -> new byte[] {1, 2, 3, 4});
        session.execute("second", "edit", 1L, () -> new byte[] {5, 6, 7, 8, 9});

        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(5L, deduplicator.cachedResultBytes());
    }

    @Test
    void failedMutationDoesNotConsumeResultByteBudget() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(2, 10L, 2L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        assertThrows(IllegalStateException.class, () -> session.execute(
            "operation-1", "edit", 0L, () -> {
                throw new IllegalStateException("not committed");
            }));
        assertEquals(0L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.EXECUTED,
            session.execute("operation-1", "edit", 1L, () -> new byte[] {1, 2}).outcome());
    }

    @Test
    void customResultSizerAccountsNonByteResults() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(2, 10L, 3L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        OperationDeduplicator.Result<String> first = session.execute(
            "first", "edit", 0L, () -> "abc", String::length);
        OperationDeduplicator.Result<String> overBudget = session.execute(
            "second", "edit", 1L, () -> "d", String::length);

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, first.outcome());
        assertEquals(OperationDeduplicator.Outcome.REJECTED, overBudget.outcome());
        assertEquals(3L, deduplicator.cachedResultBytes());
    }

    @Test
    void reentrantCallbackCanExpirePlannedEvictionWithoutCorruptingAccounting() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(1, 100L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        session.execute("old", "edit", 0L, () -> new byte[] {1, 2, 3, 4});
        OperationDeduplicator.Result<byte[]> result = session.execute(
            "new", "edit", 1L, 4L, () -> {
                assertEquals(1, deduplicator.expire(100L));
                return new byte[] {5, 6, 7, 8};
            });

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(4L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.DUPLICATE,
            session.execute("new", "edit", 101L, () -> new byte[0]).outcome());
    }

    @Test
    void reentrantSizerCanCommitAnotherOperationWithoutStaleEvictionFailure() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(1, 100L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        session.execute("old", "edit", 0L, () -> new byte[] {1, 2, 3, 4});

        OperationDeduplicator.Result<byte[]> result = session.execute(
            "new", "edit", 1L, 4L, () -> new byte[] {5, 6, 7, 8}, value -> {
                try {
                    OperationDeduplicator.Result<byte[]> nested = session.execute(
                        "nested", "edit", 1L, 1L, () -> new byte[] {9});
                    assertEquals(OperationDeduplicator.Outcome.EXECUTED, nested.outcome());
                } catch (Exception failure) {
                    throw new AssertionError(failure);
                }
                return value.length;
            });

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(4L, deduplicator.cachedResultBytes());
        assertEquals(OperationDeduplicator.Outcome.DUPLICATE,
            session.execute("new", "edit", 2L, () -> new byte[0]).outcome());
    }

    @Test
    void sameKeyReentryIsRejectedWithoutRunningOrDoubleCountingNestedMutation() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(2, 100L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        AtomicInteger nestedCalls = new AtomicInteger();
        AtomicReference<OperationDeduplicator.Result<byte[]>> nestedResult =
            new AtomicReference<>();

        OperationDeduplicator.Result<byte[]> result = session.execute(
            "same", "edit", 0L, 2L, () -> {
                nestedResult.set(session.execute(
                    "same", "edit", 0L, 3L, () -> {
                        nestedCalls.incrementAndGet();
                        return new byte[] {9, 9, 9};
                    }));
                return new byte[] {1, 2};
            });

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
        assertEquals(OperationDeduplicator.Outcome.REJECTED, nestedResult.get().outcome());
        assertEquals(OperationDeduplicator.RejectionReason.OPERATION_IN_PROGRESS,
            nestedResult.get().rejectionReason());
        assertEquals(0, nestedCalls.get());
        assertEquals(1, deduplicator.cachedOperationCount());
        assertEquals(2L, deduplicator.cachedResultBytes());
    }

    @Test
    void mutationCallbackDoesNotHoldStateLockAgainstOtherMaintenanceThread() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(LIMITS);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);
        CountDownLatch callbackEntered = new CountDownLatch(1);
        CountDownLatch expiryFinished = new CountDownLatch(1);
        AtomicReference<Throwable> maintenanceFailure = new AtomicReference<>();
        Thread maintenance = new Thread(() -> {
            try {
                callbackEntered.await();
                deduplicator.expire(0L);
                expiryFinished.countDown();
            } catch (Throwable failure) {
                maintenanceFailure.set(failure);
            }
        });
        maintenance.start();

        OperationDeduplicator.Result<byte[]> result = session.execute(
            "operation-1", "edit", 0L, 2L, () -> {
                callbackEntered.countDown();
                assertTrue(expiryFinished.await(2L, TimeUnit.SECONDS));
                return new byte[] {1, 2};
            });
        maintenance.join(2000L);

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
        assertFalse(maintenance.isAlive());
        assertFalse(maintenanceFailure.get() != null, () -> String.valueOf(maintenanceFailure.get()));
    }

    @Test
    void closeDuringReentrantSizingAbortsCommitAndReleasesReservation() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(2, 100L, 5L));
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", PLAYER_ONE);

        assertThrows(OperationDeduplicator.ClosedException.class, () -> session.execute(
            "close", "edit", 0L, 4L, () -> new byte[] {1, 2, 3, 4}, value -> {
                deduplicator.close();
                return value.length;
            }));

        assertTrue(deduplicator.isClosed());
        assertEquals(0, deduplicator.cachedOperationCount());
        assertEquals(0L, deduplicator.cachedResultBytes());
    }

    @Test
    void closeClearsStateAndPreventsOldSessionReuse() throws Exception {
        OperationDeduplicator deduplicator = new OperationDeduplicator(LIMITS);
        OperationDeduplicator.Session oldSession = deduplicator.openSession("connection-1", PLAYER_ONE);
        oldSession.execute("operation-1", "edit", 0L, () -> "old");
        oldSession.close();

        assertEquals(0, deduplicator.cachedOperationCount());
        assertThrows(IllegalStateException.class,
            () -> oldSession.execute("operation-1", "edit", 1L, () -> "must-not-run"));

        OperationDeduplicator.Session newSession = deduplicator.openSession("connection-1", PLAYER_ONE);
        assertEquals(OperationDeduplicator.Outcome.EXECUTED,
            newSession.execute("operation-1", "edit", 2L, () -> "new").outcome());

        newSession.disconnect();
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    @Test
    void concurrentDuplicateCallsCommitOnlyOnce() throws Exception {
        OperationDeduplicator.Session session =
            new OperationDeduplicator(LIMITS).openSession("connection-1", PLAYER_ONE);
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        OperationDeduplicator.Result<?>[] results = new OperationDeduplicator.Result<?>[2];

        Thread first = new Thread(() -> runConcurrent(start, failure, () -> results[0] = session.execute(
            "operation-1", "edit", 0L, () -> {
                calls.incrementAndGet();
                return "committed";
            })));
        Thread second = new Thread(() -> runConcurrent(start, failure, () -> results[1] = session.execute(
            "operation-1", "edit", 0L, () -> {
                calls.incrementAndGet();
                return "committed";
            })));
        first.start();
        second.start();
        start.countDown();
        first.join();
        second.join();

        assertFalse(failure.get() != null, () -> String.valueOf(failure.get()));
        assertEquals(1, calls.get());
        assertTrue((results[0].outcome() == OperationDeduplicator.Outcome.EXECUTED
            && results[1].outcome() == OperationDeduplicator.Outcome.DUPLICATE)
            || (results[1].outcome() == OperationDeduplicator.Outcome.EXECUTED
            && results[0].outcome() == OperationDeduplicator.Outcome.DUPLICATE));
    }

    @Test
    void rejectsBlankValuesAndNonPositiveLimits() {
        assertThrows(IllegalArgumentException.class, () -> new OperationDeduplicationLimits(0, 1L));
        assertThrows(IllegalArgumentException.class, () -> new OperationDeduplicationLimits(-1, 1L));
        assertThrows(IllegalArgumentException.class, () -> new OperationDeduplicationLimits(1, 0L));
        assertThrows(IllegalArgumentException.class, () -> new OperationDeduplicationLimits(1, -1L));
        assertThrows(IllegalArgumentException.class,
            () -> new OperationDeduplicationLimits(1, 1L, 0L));
        assertThrows(IllegalArgumentException.class,
            () -> new OperationDeduplicationLimits(1, 1L, -1L));

        OperationDeduplicator.Session session =
            new OperationDeduplicator(LIMITS).openSession("connection-1", PLAYER_ONE);
        assertThrows(IllegalArgumentException.class,
            () -> session.execute(" ", "edit", 0L, () -> "value"));
        assertThrows(IllegalArgumentException.class,
            () -> session.execute("operation-1", " ", 0L, () -> "value"));
        assertThrows(NullPointerException.class,
            () -> session.execute("operation-1", "edit", 0L, null));
        assertThrows(IllegalArgumentException.class,
            () -> new OperationDeduplicator(LIMITS).openSession("", PLAYER_ONE));
        assertThrows(NullPointerException.class,
            () -> new OperationDeduplicator(LIMITS).openSession(null, PLAYER_ONE));
        assertThrows(NullPointerException.class,
            () -> new OperationDeduplicator(LIMITS).openSession("connection-1", null));

        OperationDeduplicator duplicateSession = new OperationDeduplicator(LIMITS);
        duplicateSession.openSession("connection-1", PLAYER_ONE);
        assertThrows(IllegalStateException.class,
            () -> duplicateSession.openSession("connection-1", PLAYER_TWO));
        assertThrows(IllegalArgumentException.class, () -> {
            duplicateSession.expire(1L);
            duplicateSession.expire(0L);
        });
    }

    private static void runConcurrent(
        CountDownLatch start,
        AtomicReference<Throwable> failure,
        ThrowingRunnable action
    ) {
        try {
            start.await();
            action.run();
        } catch (Throwable thrown) {
            failure.compareAndSet(null, thrown);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
