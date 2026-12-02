package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TickThrottleTest {
    @Nested
    class ShouldRun {
        @Test
        void runsOnMultiplesOfTheInterval() {
            assertTrue(TickThrottle.shouldRun(0, 20));
            assertTrue(TickThrottle.shouldRun(20, 20));
            assertTrue(TickThrottle.shouldRun(40, 20));
        }

        @Test
        void doesNotRunBetweenTriggerPoints() {
            assertFalse(TickThrottle.shouldRun(1, 20));
            assertFalse(TickThrottle.shouldRun(19, 20));
            assertFalse(TickThrottle.shouldRun(21, 20));
        }

        @Test
        void nonPositiveIntervalIsDisabled() {
            assertFalse(TickThrottle.shouldRun(0, 0));
            assertFalse(TickThrottle.shouldRun(20, 0));
            assertFalse(TickThrottle.shouldRun(0, -5));
            assertFalse(TickThrottle.shouldRun(20, -5));
        }

        @Test
        void runsOnEveryTickWhenIntervalIsOne() {
            assertTrue(TickThrottle.shouldRun(0, 1));
            assertTrue(TickThrottle.shouldRun(1, 1));
            assertTrue(TickThrottle.shouldRun(19, 1));
            assertTrue(TickThrottle.shouldRun(20, 1));
        }

        @Test
        void negativeTickNeverRuns() {
            assertFalse(TickThrottle.shouldRun(-20, 20));
            assertFalse(TickThrottle.shouldRun(-1, 20));
        }

        @Test
        void longMaxValueIsNotAMultipleOfTwenty() {
            assertEquals(7L, Long.MAX_VALUE % 20);
            assertFalse(TickThrottle.shouldRun(Long.MAX_VALUE, 20));
        }
    }

    @Nested
    class TicksUntilNext {
        @Test
        void tickOnTriggerPointIsZero() {
            assertEquals(0L, TickThrottle.ticksUntilNext(0, 20));
            assertEquals(0L, TickThrottle.ticksUntilNext(20, 20));
        }

        @Test
        void countsDownToTheNextTriggerPoint() {
            assertEquals(19L, TickThrottle.ticksUntilNext(1, 20));
            assertEquals(1L, TickThrottle.ticksUntilNext(19, 20));
        }

        @Test
        void intervalOfOneIsAlwaysZero() {
            assertEquals(0L, TickThrottle.ticksUntilNext(0, 1));
            assertEquals(0L, TickThrottle.ticksUntilNext(1, 1));
            assertEquals(0L, TickThrottle.ticksUntilNext(19, 1));
            assertEquals(0L, TickThrottle.ticksUntilNext(20, 1));
        }

        @Test
        void nonPositiveIntervalHasNoNextTrigger() {
            assertEquals(-1L, TickThrottle.ticksUntilNext(0, 0));
            assertEquals(-1L, TickThrottle.ticksUntilNext(7, -5));
            assertEquals(-1L, TickThrottle.ticksUntilNext(-3, 0));
        }

        @Test
        void negativeTickIsTreatedAsZero() {
            assertEquals(0L, TickThrottle.ticksUntilNext(-3, 20));
            assertEquals(TickThrottle.ticksUntilNext(0, 20), TickThrottle.ticksUntilNext(-1, 20));
        }

        @Test
        void longMaxValueCountsDownFromItsRemainder() {
            assertEquals(7L, Long.MAX_VALUE % 20);
            assertEquals(13L, TickThrottle.ticksUntilNext(Long.MAX_VALUE, 20));
        }
    }
}
