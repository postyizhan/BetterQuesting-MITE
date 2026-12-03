package com.github.postyizhan.betterquesting.questing.edit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class EditVersionGuardTest {
    private static final String KEY = "quest-1";

    private static EditVersionGuard<String> freshGuard() {
        return new EditVersionGuard<>();
    }

    @Nested
    class UnknownKey {
        @Test
        void versionIsZeroAndTokenZeroIsCurrent() {
            EditVersionGuard<String> guard = freshGuard();

            assertEquals(0L, guard.versionOf(KEY));
            assertTrue(guard.isCurrent(KEY, 0L));
            assertFalse(guard.isCurrent(KEY, 1L));
            assertEquals(0, guard.trackedKeyCount());
        }
    }

    @Nested
    class Commit {
        @Test
        void firstCommitWithTokenZeroIsApplied() {
            EditVersionGuard<String> guard = freshGuard();

            EditVersionGuard.Result result = guard.commit(KEY, 0L);

            assertEquals(EditVersionGuard.Outcome.APPLIED, result.outcome());
            assertEquals(1L, result.version());
            assertEquals(1L, guard.versionOf(KEY));
            assertEquals(1, guard.trackedKeyCount());
        }

        @Test
        void staleTokenIsRejectedAsStaleAndKeepsVersion() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);

            EditVersionGuard.Result result = guard.commit(KEY, 0L);

            assertEquals(EditVersionGuard.Outcome.STALE, result.outcome());
            assertEquals(1L, result.version());
            assertEquals(1L, guard.versionOf(KEY));
        }

        @Test
        void currentTokenIsAppliedAndAdvancesVersion() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);

            EditVersionGuard.Result result = guard.commit(KEY, 1L);

            assertEquals(EditVersionGuard.Outcome.APPLIED, result.outcome());
            assertEquals(2L, result.version());
            assertEquals(2L, guard.versionOf(KEY));
        }

        @Test
        void isCurrentMovesForwardAfterEachAppliedCommit() {
            EditVersionGuard<String> guard = freshGuard();
            assertTrue(guard.isCurrent(KEY, 0L));

            guard.commit(KEY, 0L);
            assertFalse(guard.isCurrent(KEY, 0L));
            assertTrue(guard.isCurrent(KEY, 1L));

            guard.commit(KEY, 1L);
            assertFalse(guard.isCurrent(KEY, 1L));
            assertTrue(guard.isCurrent(KEY, 2L));
        }

        @Test
        void unknownTokenIsStaleAndKeepsVersion() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);
            guard.commit(KEY, 1L);

            EditVersionGuard.Result result = guard.commit(KEY, 99L);

            assertEquals(EditVersionGuard.Outcome.STALE, result.outcome());
            assertEquals(2L, result.version());
            assertEquals(2L, guard.versionOf(KEY));
        }

        @Test
        void negativeTokenIsRejectedAndKeepsVersion() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);

            EditVersionGuard.Result result = guard.commit(KEY, -1L);

            assertEquals(EditVersionGuard.Outcome.REJECTED, result.outcome());
            assertEquals(1L, result.version());
            assertEquals(1L, guard.versionOf(KEY));
        }

        @Test
        void negativeTokenOnUnknownKeyIsRejectedWithVersionZero() {
            EditVersionGuard<String> guard = freshGuard();

            EditVersionGuard.Result result = guard.commit(KEY, -1L);

            assertEquals(EditVersionGuard.Outcome.REJECTED, result.outcome());
            assertEquals(0L, result.version());
            assertEquals(0, guard.trackedKeyCount());
        }

        @Test
        void negativeTokenIsNeverCurrent() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);

            assertFalse(guard.isCurrent(KEY, -1L));
            assertFalse(guard.isCurrent(KEY, Long.MIN_VALUE));
            assertFalse(freshGuard().isCurrent(KEY, -1L));
            assertTrue(guard.isCurrent(KEY, 1L));
        }
    }

    @Nested
    class NullKey {
        @Test
        void commitWithNullKeyIsRejectedAndTracksNothing() {
            EditVersionGuard<String> guard = freshGuard();

            EditVersionGuard.Result result = guard.commit(null, 0L);

            assertEquals(EditVersionGuard.Outcome.REJECTED, result.outcome());
            assertEquals(0L, result.version());
            assertEquals(0, guard.trackedKeyCount());
        }

        @Test
        void commitWithNullKeyDoesNotTouchExistingKeys() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);
            int before = guard.trackedKeyCount();

            EditVersionGuard.Result result = guard.commit(null, 0L);

            assertEquals(EditVersionGuard.Outcome.REJECTED, result.outcome());
            assertEquals(before, guard.trackedKeyCount());
            assertEquals(1L, guard.versionOf(KEY));
        }

        @Test
        void nullKeyReportsVersionZeroAndIsNeverCurrent() {
            EditVersionGuard<String> guard = freshGuard();

            assertEquals(0L, guard.versionOf(null));
            assertFalse(guard.isCurrent(null, 0L));
            assertFalse(guard.isCurrent(null, 1L));
        }

        @Test
        void forgetNullKeyIsNoOp() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);

            guard.forget(null);

            assertEquals(1, guard.trackedKeyCount());
            assertEquals(1L, guard.versionOf(KEY));
        }
    }

    @Nested
    class Forget {
        @Test
        void forgottenKeyStartsAgainFromZeroAndOldTokenIsStale() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);
            guard.commit(KEY, 1L);

            guard.forget(KEY);

            assertEquals(0L, guard.versionOf(KEY));
            assertEquals(0, guard.trackedKeyCount());

            EditVersionGuard.Result stale = guard.commit(KEY, 2L);
            assertEquals(EditVersionGuard.Outcome.STALE, stale.outcome());
            assertEquals(0L, stale.version());

            EditVersionGuard.Result created = guard.commit(KEY, 0L);
            assertEquals(EditVersionGuard.Outcome.APPLIED, created.outcome());
            assertEquals(1L, created.version());
        }

        @Test
        void forgetUnknownKeyIsNoOp() {
            EditVersionGuard<String> guard = freshGuard();

            guard.forget(KEY);

            assertEquals(0, guard.trackedKeyCount());
            assertEquals(0L, guard.versionOf(KEY));
        }
    }

    @Nested
    class MultipleKeys {
        @Test
        void differentKeysDoNotAffectEachOther() {
            EditVersionGuard<String> guard = freshGuard();

            assertEquals(EditVersionGuard.Outcome.APPLIED, guard.commit("a", 0L).outcome());
            assertEquals(EditVersionGuard.Outcome.APPLIED, guard.commit("b", 0L).outcome());
            assertEquals(EditVersionGuard.Outcome.APPLIED, guard.commit("a", 1L).outcome());

            assertEquals(2L, guard.versionOf("a"));
            assertEquals(1L, guard.versionOf("b"));
            assertEquals(EditVersionGuard.Outcome.STALE, guard.commit("b", 2L).outcome());
            assertEquals(EditVersionGuard.Outcome.APPLIED, guard.commit("b", 1L).outcome());
        }

        @Test
        void trackedKeyCountCountsDistinctKeysOnly() {
            EditVersionGuard<String> guard = freshGuard();
            assertEquals(0, guard.trackedKeyCount());

            guard.commit("a", 0L);
            guard.commit("a", 1L);
            guard.commit("a", 2L);
            assertEquals(1, guard.trackedKeyCount());

            guard.commit("b", 0L);
            guard.commit("c", 0L);
            assertEquals(3, guard.trackedKeyCount());

            guard.commit("a", 3L);
            assertEquals(3, guard.trackedKeyCount());

            guard.forget("b");
            assertEquals(2, guard.trackedKeyCount());
        }

        @Test
        void nullAndNonNullKeysCanShareAGuard() {
            EditVersionGuard<String> guard = freshGuard();
            guard.commit(KEY, 0L);

            assertEquals(EditVersionGuard.Outcome.REJECTED, guard.commit(null, 1L).outcome());
            assertEquals(1L, guard.versionOf(KEY));
        }
    }

    @Nested
    class Saturation {
        @Test
        void nextVersionIncrementsOrdinaryValues() {
            assertEquals(1L, EditVersionGuard.nextVersion(0L));
            assertEquals(6L, EditVersionGuard.nextVersion(5L));
        }

        @Test
        void nextVersionSaturatesAtMaxValue() {
            assertEquals(Long.MAX_VALUE, EditVersionGuard.nextVersion(Long.MAX_VALUE));
            assertEquals(Long.MAX_VALUE, EditVersionGuard.nextVersion(Long.MAX_VALUE - 1L));
        }
    }

    @Nested
    class Sequences {
        @Test
        void hundredCommitsReachVersionOneHundredAndStaleInsertDoesNotChangeIt() {
            EditVersionGuard<String> guard = freshGuard();
            long token = 0L;
            int staleSeen = 0;

            for (int i = 0; i < 100; i++) {
                if (i == 50) {
                    EditVersionGuard.Result stale = guard.commit(KEY, 0L);
                    assertEquals(EditVersionGuard.Outcome.STALE, stale.outcome());
                    assertEquals(50L, stale.version());
                    assertEquals(50L, guard.versionOf(KEY));
                    staleSeen++;
                }
                EditVersionGuard.Result result = guard.commit(KEY, token);
                assertEquals(EditVersionGuard.Outcome.APPLIED, result.outcome());
                assertEquals(token + 1L, result.version());
                token = result.version();
            }

            assertEquals(1, staleSeen);
            assertEquals(100L, token);
            assertEquals(100L, guard.versionOf(KEY));
            assertTrue(guard.isCurrent(KEY, 100L));
        }

        @Test
        void twoClientsEditingConcurrentlyLastWriterDoesNotOverwrite() {
            EditVersionGuard<String> guard = freshGuard();
            long tokenA = guard.versionOf(KEY);
            long tokenB = guard.versionOf(KEY);
            assertEquals(0L, tokenA);
            assertEquals(0L, tokenB);

            EditVersionGuard.Result a = guard.commit(KEY, tokenA);
            assertEquals(EditVersionGuard.Outcome.APPLIED, a.outcome());
            assertEquals(1L, a.version());

            EditVersionGuard.Result b = guard.commit(KEY, tokenB);
            assertEquals(EditVersionGuard.Outcome.STALE, b.outcome());
            assertEquals(1L, b.version());

            assertFalse(guard.isCurrent(KEY, tokenB));
            assertTrue(guard.isCurrent(KEY, a.version()));
            assertEquals(1L, guard.versionOf(KEY));
            assertEquals(1, guard.trackedKeyCount());
        }
    }
}
