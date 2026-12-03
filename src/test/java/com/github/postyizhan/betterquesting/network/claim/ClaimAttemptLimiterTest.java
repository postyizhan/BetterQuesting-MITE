package com.github.postyizhan.betterquesting.network.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaimAttemptLimiterTest {
    private static final UUID PLAYER_ONE = new UUID(0L, 1L);
    private static final UUID PLAYER_TWO = new UUID(0L, 2L);
    private static final UUID PLAYER_THREE = new UUID(0L, 3L);
    private static final UUID PLAYER_FOUR = new UUID(0L, 4L);
    private static final UUID QUEST_ONE = new UUID(1L, 1L);
    private static final UUID QUEST_TWO = new UUID(1L, 2L);
    private static final UUID QUEST_THREE = new UUID(1L, 3L);

    @Test
    void samePlayerAndQuestIsRejectedWithinWindow() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 9L));
        assertEquals(1, limiter.trackedPlayers());
    }

    @Test
    void duplicateRejectionDoesNotChangeRecordedWindowStart() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 5L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 10L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 14L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 19L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 20L));
        assertEquals(1, limiter.trackedPlayers());
    }

    @Test
    void attemptsPerWindowAreCappedPerPlayer() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 2);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_TWO, 1L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_THREE, 2L));
        assertTrue(limiter.allow(PLAYER_TWO, QUEST_THREE, 2L));
        assertEquals(2, limiter.trackedPlayers());
    }

    @Test
    void capResetsWhenPlayerWindowExpires() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 1);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_TWO, 9L));
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_TWO, 10L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_THREE, 10L));
        assertEquals(1, limiter.trackedPlayers());
    }

    @Test
    void expiredWindowAllowsSameQuestAgain() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 9L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 10L));
        assertEquals(1, limiter.trackedPlayers());
    }

    @Test
    void windowSlidesWithLastAllowedTick() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_TWO, 6L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 9L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 10L));
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_TWO, 15L));
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_TWO, 16L));
    }

    @Test
    void invalidArgumentsAreRejectedWithoutBookkeeping() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertFalse(limiter.allow(null, QUEST_ONE, 1L));
        assertFalse(limiter.allow(PLAYER_ONE, null, 1L));
        assertFalse(limiter.allow(null, null, 1L));
        assertFalse(limiter.allow(PLAYER_TWO, QUEST_TWO, -1L));
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_TWO, QUEST_TWO, 1L));
        assertEquals(2, limiter.trackedPlayers());
    }

    @Test
    void emptyLimiterRejectsInvalidArguments() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, 10, 4);

        assertFalse(limiter.allow(null, null, -1L));
        assertEquals(0, limiter.trackedPlayers());
    }

    @Test
    void playerLimitFailsClosedUntilAWindowExpires() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(1, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertEquals(1, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_TWO, QUEST_ONE, 9L));
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_TWO, 9L));
        assertFalse(limiter.allow(PLAYER_TWO, QUEST_ONE, 18L));
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_TWO, QUEST_ONE, 19L));
        assertEquals(1, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 28L));
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 29L));
        assertEquals(1, limiter.trackedPlayers());
    }

    @Test
    void playerLimitSweepsOnlyExpiredPlayers() {
        ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(2, 10, 4);

        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 0L));
        assertTrue(limiter.allow(PLAYER_TWO, QUEST_ONE, 5L));
        assertEquals(2, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_THREE, QUEST_ONE, 9L));
        assertEquals(2, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_TWO, 9L));
        assertEquals(2, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_THREE, QUEST_ONE, 14L));
        assertEquals(2, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_THREE, QUEST_ONE, 15L));
        assertEquals(2, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_TWO, QUEST_ONE, 15L));
        assertEquals(2, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_TWO, QUEST_ONE, 19L));
        assertEquals(2, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_ONE, QUEST_ONE, 24L));
        assertEquals(2, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 25L));
        assertEquals(2, limiter.trackedPlayers());
        assertFalse(limiter.allow(PLAYER_FOUR, QUEST_ONE, 28L));
        assertEquals(2, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_FOUR, QUEST_ONE, 29L));
        assertEquals(2, limiter.trackedPlayers());
        assertTrue(limiter.allow(PLAYER_ONE, QUEST_ONE, 35L));
        assertEquals(2, limiter.trackedPlayers());
    }

    @Test
    void constructorRejectsNonPositiveLimits() {
        assertThrows(IllegalArgumentException.class, () -> new ClaimAttemptLimiter(0, 10, 4));
        assertThrows(IllegalArgumentException.class, () -> new ClaimAttemptLimiter(-1, 10, 4));
        assertThrows(IllegalArgumentException.class, () -> new ClaimAttemptLimiter(4, 0, 4));
        assertThrows(IllegalArgumentException.class, () -> new ClaimAttemptLimiter(4, -10, 4));
        assertThrows(IllegalArgumentException.class, () -> new ClaimAttemptLimiter(4, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> new ClaimAttemptLimiter(4, 10, -4));
    }
}
