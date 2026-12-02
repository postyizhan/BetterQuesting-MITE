package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class XpCurveTest {

    @Nested
    class BarCap {

        @Test
        void levelZeroNeedsSeven() {
            assertEquals(7L, XpCurve.barCap(0));
        }

        @Test
        void levelOneNeedsNine() {
            assertEquals(9L, XpCurve.barCap(1));
        }

        @Test
        void levelFifteenIsTheLastOfTheFirstSegment() {
            assertEquals(37L, XpCurve.barCap(15));
        }

        @Test
        void levelSixteenStartsTheSecondSegment() {
            assertEquals(42L, XpCurve.barCap(16));
        }

        @Test
        void levelThirtyIsTheLastOfTheSecondSegment() {
            assertEquals(112L, XpCurve.barCap(30));
        }

        @Test
        void levelThirtyOneStartsTheThirdSegment() {
            assertEquals(121L, XpCurve.barCap(31));
        }

        @Test
        void levelOneHundred() {
            assertEquals(742L, XpCurve.barCap(100));
        }

        @Test
        void negativeLevelIsTreatedAsZero() {
            assertEquals(7L, XpCurve.barCap(-1));
            assertEquals(7L, XpCurve.barCap(Integer.MIN_VALUE));
        }
    }

    @Nested
    class LevelXp {

        @Test
        void levelZeroNeedsNothing() {
            assertEquals(0L, XpCurve.levelXp(0));
        }

        @Test
        void levelOne() {
            assertEquals(7L, XpCurve.levelXp(1));
        }

        @Test
        void levelTwo() {
            assertEquals(16L, XpCurve.levelXp(2));
        }

        @Test
        void levelThree() {
            assertEquals(27L, XpCurve.levelXp(3));
        }

        @Test
        void levelSixteen() {
            assertEquals(352L, XpCurve.levelXp(16));
        }

        @Test
        void levelSeventeen() {
            assertEquals(394L, XpCurve.levelXp(17));
        }

        @Test
        void levelThirtyOne() {
            assertEquals(1507L, XpCurve.levelXp(31));
        }

        @Test
        void levelThirtyTwo() {
            assertEquals(1628L, XpCurve.levelXp(32));
        }

        @Test
        void negativeLevelNeedsNothing() {
            assertEquals(0L, XpCurve.levelXp(-1));
            assertEquals(0L, XpCurve.levelXp(Integer.MIN_VALUE));
        }

        @Test
        void lastExactLevelFitsInALong() {
            assertEquals(9223372031843981383L, XpCurve.levelXp(1431655783));
        }

        @Test
        void lastExactLevelWithOddNIsAlsoExact() {
            assertEquals(9223372018959079503L, XpCurve.levelXp(1431655782));
        }

        @Test
        void closedFormMatchesTermByTermSum() {
            for (int level = 0; level <= 4096; level++) {
                long total = 0L;
                for (int i = 0; i < level; i++) {
                    total += XpCurve.barCap(i);
                }
                assertEquals(total, XpCurve.levelXp(level), "level " + level);
            }
        }

        @Test
        void levelNeedingMoreThanIntMaxXp() {
            assertEquals(2147407943L, XpCurve.levelXp(21863));
            assertEquals(2147604552L, XpCurve.levelXp(21864));
        }

        @Test
        void differencesMatchBarCap() {
            for (int level = 1; level <= 64; level++) {
                assertEquals(XpCurve.barCap(level - 1), XpCurve.levelXp(level) - XpCurve.levelXp(level - 1));
            }
        }
    }

    @Nested
    class LevelForXp {

        @Test
        void zeroXpIsLevelZero() {
            assertEquals(0, XpCurve.levelForXp(0L));
        }

        @Test
        void sixXpIsStillLevelZero() {
            assertEquals(0, XpCurve.levelForXp(6L));
        }

        @Test
        void sevenXpReachesLevelOne() {
            assertEquals(1, XpCurve.levelForXp(7L));
        }

        @Test
        void fifteenXpIsStillLevelOne() {
            assertEquals(1, XpCurve.levelForXp(15L));
        }

        @Test
        void sixteenXpReachesLevelTwo() {
            assertEquals(2, XpCurve.levelForXp(16L));
        }

        @Test
        void threeHundredFiftyTwoXpReachesLevelSixteen() {
            assertEquals(16, XpCurve.levelForXp(352L));
        }

        @Test
        void oneBelowLevelThirtyOneIsLevelThirty() {
            assertEquals(30, XpCurve.levelForXp(1506L));
        }

        @Test
        void oneThousandFiveHundredSevenXpReachesLevelThirtyOne() {
            assertEquals(31, XpCurve.levelForXp(1507L));
        }

        @Test
        void negativeXpIsLevelZero() {
            assertEquals(0, XpCurve.levelForXp(-1L));
            assertEquals(0, XpCurve.levelForXp(Long.MIN_VALUE));
        }

        @Test
        void hugeXpWithinTheExactRange() {
            assertEquals(1431655783, XpCurve.levelForXp(9223372031843981383L));
        }

        @Test
        void xpBeyondTheExactRangeSaturates() {
            assertEquals(1431655783, XpCurve.levelForXp(9223372031843981384L));
            assertEquals(1431655783, XpCurve.levelForXp(Long.MAX_VALUE));
        }

        @Test
        void hugeXpIsAnsweredQuickly() {
            assertTimeoutPreemptively(java.time.Duration.ofSeconds(2), () -> {
                int level = XpCurve.levelForXp(Long.MAX_VALUE);
                assertEquals(1431655783, level);
                assertEquals(21863, XpCurve.levelForXp(Integer.MAX_VALUE));
            });
        }

        @Test
        void roundTripIsExactAtEveryLevelBoundary() {
            for (int level = 0; level <= 2000; level++) {
                assertEquals(level, XpCurve.levelForXp(XpCurve.levelXp(level)));
            }
        }

        @Test
        void sampledPointsSatisfyTheInverseDefinition() {
            for (long xp = 0; xp <= 2000; xp += 17) {
                int level = XpCurve.levelForXp(xp);
                assertTrue(XpCurve.levelXp(level) <= xp, "levelXp(" + level + ") <= " + xp);
                assertTrue(xp < XpCurve.levelXp(level + 1), xp + " < levelXp(" + (level + 1) + ")");
            }
        }

        @Test
        void sampledLargePointsSatisfyTheInverseDefinition() {
            long[] samples = {1507L, 1506L, 1395L, 100_000L, 1_000_000L, 1_000_000_000L, 1234567890123L};
            for (long xp : samples) {
                int level = XpCurve.levelForXp(xp);
                assertTrue(XpCurve.levelXp(level) <= xp, "levelXp(" + level + ") <= " + xp);
                assertTrue(xp < XpCurve.levelXp(level + 1), xp + " < levelXp(" + (level + 1) + ")");
            }
        }
    }
}
