package com.github.postyizhan.betterquesting.questing.lives;

import com.github.postyizhan.betterquesting.questing.lives.ExtraLifeRules.Action;
import com.github.postyizhan.betterquesting.questing.lives.ExtraLifeRules.Outcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks {@link ExtraLifeRules} to upstream
 * {@code betterquesting.items.ItemExtraLife.onItemRightClick}.
 */
class ExtraLifeRulesTest {

    @Test
    void nonFullHeartMetadataIsIgnored() {
        for (int meta : new int[] {1, 2, 5, -1, 32767}) {
            for (boolean hardcore : new boolean[] {true, false}) {
                Outcome outcome = ExtraLifeRules.use(meta, hardcore, false, 2, 5);
                assertEquals(Action.IGNORED, outcome.action(), "meta " + meta);
                assertEquals(2, outcome.livesAfter());
                assertFalse(outcome.consumeItem());
            }
        }
    }

    @Test
    void hardcoreOffDisablesTheItemAndNeverConsumesIt() {
        for (boolean creative : new boolean[] {true, false}) {
            for (int lives = 0; lives <= 5; lives++) {
                Outcome outcome = ExtraLifeRules.use(0, false, creative, lives, 5);
                assertEquals(Action.DISABLED, outcome.action());
                assertEquals(lives, outcome.livesAfter());
                assertFalse(outcome.consumeItem(), "hardcore off must not consume");
            }
        }
    }

    @Test
    void atMaxLivesReportsFullAndStillConsumesForNonCreative() {
        Outcome survival = ExtraLifeRules.use(0, true, false, 5, 5);
        Outcome above = ExtraLifeRules.use(0, true, false, 7, 5);
        assertEquals(Action.FULL_LIVES, above.action(), "above the maximum is still FULL_LIVES");
        assertEquals(7, above.livesAfter(), "an over-maximum count is not rewritten");
        assertEquals(Action.FULL_LIVES, survival.action());
        assertEquals(5, survival.livesAfter(), "not incremented past the maximum");
        assertTrue(survival.consumeItem(), "upstream shrinks before the maximum check");

        Outcome creative = ExtraLifeRules.use(0, true, true, 5, 5);
        assertEquals(Action.FULL_LIVES, creative.action());
        assertEquals(5, creative.livesAfter());
        assertFalse(creative.consumeItem(), "creative players keep the item");
    }

    @Test
    void oneBelowMaxAddsTheFinalLife() {
        Outcome outcome = ExtraLifeRules.use(0, true, false, 4, 5);
        assertEquals(Action.ADDED, outcome.action());
        assertEquals(5, outcome.livesAfter());
        assertTrue(outcome.consumeItem());
    }

    @Test
    void creativePlayerAddsALifeWithoutConsumingTheItem() {
        Outcome outcome = ExtraLifeRules.use(0, true, true, 1, 5);
        assertEquals(Action.ADDED, outcome.action());
        assertEquals(2, outcome.livesAfter());
        assertFalse(outcome.consumeItem());
    }

    @Test
    void zeroLivesAddsOne() {
        Outcome outcome = ExtraLifeRules.use(0, true, false, 0, 3);
        assertEquals(Action.ADDED, outcome.action());
        assertEquals(1, outcome.livesAfter());
        assertTrue(outcome.consumeItem());
    }

    @Test
    void negativeLivesAreNotClamped() {
        Outcome outcome = ExtraLifeRules.use(0, true, false, -2, 3);
        assertEquals(Action.ADDED, outcome.action());
        assertEquals(-1, outcome.livesAfter());
        assertTrue(outcome.consumeItem());
    }

    @Test
    void nonPositiveMaximumAlwaysReportsFullLives() {
        for (int maxLives : new int[] {0, -3}) {
            for (int lives : new int[] {0, 1, 10}) {
                Outcome outcome = ExtraLifeRules.use(0, true, false, lives, maxLives);
                assertEquals(Action.FULL_LIVES, outcome.action(), "max " + maxLives);
                assertEquals(lives, outcome.livesAfter());
                assertTrue(outcome.consumeItem(), "non-creative players always lose the heart in hardcore");
            }
        }
    }
}
