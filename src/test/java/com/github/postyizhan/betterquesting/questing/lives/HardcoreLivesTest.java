package com.github.postyizhan.betterquesting.questing.lives;

import com.github.postyizhan.betterquesting.questing.lives.HardcoreLives.DeathOutcome;
import com.github.postyizhan.betterquesting.questing.lives.HardcoreLives.RespawnAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link HardcoreLives}, locking in the upstream
 * hardcore-lives rules of {@code betterquesting.handlers.EventHandler}.
 */
class HardcoreLivesTest {

    // ------------------------------------------------------------------
    // onDeath
    // ------------------------------------------------------------------

    @Test
    void onDeathNonHardcoreNeverChangesLives() {
        int[] inputs = {-5, -1, 0, 1, 3, 10};
        for (int lives : inputs) {
            DeathOutcome outcome = HardcoreLives.onDeath(false, lives);
            assertFalse(outcome.livesChanged(),
                    "non-hardcore must not report a change for lives=" + lives);
            assertEquals(lives, outcome.livesAfter(),
                    "non-hardcore must leave the count untouched for lives=" + lives);
        }
    }

    @Test
    void onDeathNonHardcoreZeroIsUnchanged() {
        DeathOutcome outcome = HardcoreLives.onDeath(false, 0);
        assertFalse(outcome.livesChanged());
        assertEquals(0, outcome.livesAfter());
    }

    @Test
    void onDeathNonHardcoreNegativeIsUnchanged() {
        DeathOutcome outcome = HardcoreLives.onDeath(false, -7);
        assertFalse(outcome.livesChanged());
        assertEquals(-7, outcome.livesAfter());
    }

    @Test
    void onDeathHardcoreDecrementsThreeToTwo() {
        DeathOutcome outcome = HardcoreLives.onDeath(true, 3);
        assertTrue(outcome.livesChanged());
        assertEquals(2, outcome.livesAfter());
    }

    @Test
    void onDeathHardcoreDecrementsOneToZero() {
        DeathOutcome outcome = HardcoreLives.onDeath(true, 1);
        assertTrue(outcome.livesChanged());
        assertEquals(0, outcome.livesAfter());
    }

    @Test
    void onDeathHardcoreClampsAtZero() {
        DeathOutcome outcome = HardcoreLives.onDeath(true, 0);
        assertFalse(outcome.livesChanged());
        assertEquals(0, outcome.livesAfter());
    }

    @Test
    void onDeathHardcoreNegativeBehavesLikeZero() {
        DeathOutcome outcome = HardcoreLives.onDeath(true, -5);
        assertFalse(outcome.livesChanged());
        assertEquals(0, outcome.livesAfter());
    }

    // ------------------------------------------------------------------
    // onRespawn matrix
    // ------------------------------------------------------------------

    @Test
    void onRespawnNonHardcoreIsIgnoredForEveryLivesValue() {
        int[] livesValues = {-3, 0, 1, 2, 7, 100};
        for (int lives : livesValues) {
            for (boolean conqueredEnd : new boolean[] {false, true}) {
                for (boolean singlePlayer : new boolean[] {false, true}) {
                    for (boolean serverOwner : new boolean[] {false, true}) {
                        assertEquals(RespawnAction.IGNORED,
                                HardcoreLives.onRespawn(false, conqueredEnd, lives, singlePlayer, serverOwner),
                                "non-hardcore must be IGNORED for lives=" + lives
                                        + ", conqueredEnd=" + conqueredEnd
                                        + ", singlePlayer=" + singlePlayer
                                        + ", serverOwner=" + serverOwner);
                    }
                }
            }
        }
    }

    @Test
    void onRespawnConqueredEndIsIgnoredEvenWithZeroLives() {
        for (int lives : new int[] {-1, 0, 1, 5}) {
            for (boolean singlePlayer : new boolean[] {false, true}) {
                for (boolean serverOwner : new boolean[] {false, true}) {
                    assertEquals(RespawnAction.IGNORED,
                            HardcoreLives.onRespawn(true, true, lives, singlePlayer, serverOwner),
                            "conqueredEnd must be IGNORED for lives=" + lives
                                    + ", singlePlayer=" + singlePlayer
                                    + ", serverOwner=" + serverOwner);
                }
            }
        }
    }

    @Test
    void onRespawnZeroLivesSinglePlayerOwnerDeletesWorld() {
        assertEquals(RespawnAction.DELETE_WORLD_AND_KICK,
                HardcoreLives.onRespawn(true, false, 0, true, true));
        assertEquals(RespawnAction.DELETE_WORLD_AND_KICK,
                HardcoreLives.onRespawn(true, false, -2, true, true),
                "negative lives must be treated like zero");
    }

    @Test
    void onRespawnZeroLivesEveryoneElseIsBanned() {
        // single-player non-owner
        assertEquals(RespawnAction.BAN_AND_KICK,
                HardcoreLives.onRespawn(true, false, 0, true, false));
        // multi-player owner
        assertEquals(RespawnAction.BAN_AND_KICK,
                HardcoreLives.onRespawn(true, false, 0, false, true));
        // multi-player non-owner
        assertEquals(RespawnAction.BAN_AND_KICK,
                HardcoreLives.onRespawn(true, false, 0, false, false));
        // same for negative lives
        assertEquals(RespawnAction.BAN_AND_KICK,
                HardcoreLives.onRespawn(true, false, -1, true, false));
        assertEquals(RespawnAction.BAN_AND_KICK,
                HardcoreLives.onRespawn(true, false, -1, false, true));
        assertEquals(RespawnAction.BAN_AND_KICK,
                HardcoreLives.onRespawn(true, false, -1, false, false));
    }

    @Test
    void onRespawnOneLifeAnnouncesLastLife() {
        for (boolean singlePlayer : new boolean[] {false, true}) {
            for (boolean serverOwner : new boolean[] {false, true}) {
                assertEquals(RespawnAction.ANNOUNCE_LAST_LIFE,
                        HardcoreLives.onRespawn(true, false, 1, singlePlayer, serverOwner));
            }
        }
    }

    @Test
    void onRespawnMultipleLivesAnnouncesRemaining() {
        for (boolean singlePlayer : new boolean[] {false, true}) {
            for (boolean serverOwner : new boolean[] {false, true}) {
                assertEquals(RespawnAction.ANNOUNCE_REMAINING,
                        HardcoreLives.onRespawn(true, false, 2, singlePlayer, serverOwner));
                assertEquals(RespawnAction.ANNOUNCE_REMAINING,
                        HardcoreLives.onRespawn(true, false, 7, singlePlayer, serverOwner));
            }
        }
    }

    // ------------------------------------------------------------------
    // respawnMessage
    // ------------------------------------------------------------------

    @Test
    void respawnMessageLastLifeIsExact() {
        assertEquals("This is your last life!",
                HardcoreLives.respawnMessage(RespawnAction.ANNOUNCE_LAST_LIFE, 1));
    }

    @Test
    void respawnMessageRemainingIsExact() {
        assertEquals("7 lives remaining!",
                HardcoreLives.respawnMessage(RespawnAction.ANNOUNCE_REMAINING, 7));
    }

    @Test
    void respawnMessageRemainingHasNoPluralisation() {
        // Upstream has no pluralisation; lock that in even for lives == 1.
        assertEquals("1 lives remaining!",
                HardcoreLives.respawnMessage(RespawnAction.ANNOUNCE_REMAINING, 1));
    }

    @Test
    void respawnMessageGameOverIsExactForBothTerminalActions() {
        assertEquals("You have died. Game over, man, it's game over!",
                HardcoreLives.respawnMessage(RespawnAction.DELETE_WORLD_AND_KICK, 0));
        assertEquals("You have died. Game over, man, it's game over!",
                HardcoreLives.respawnMessage(RespawnAction.BAN_AND_KICK, 0));
    }

    @Test
    void respawnMessageIgnoredIsEmptyString() {
        assertEquals("", HardcoreLives.respawnMessage(RespawnAction.IGNORED, 0));
        assertEquals("", HardcoreLives.respawnMessage(RespawnAction.IGNORED, 5));
    }

    @Test
    void respawnMessageRemainingFormatsTwoThroughTen() {
        for (int lives = 2; lives <= 10; lives++) {
            assertEquals(lives + " lives remaining!",
                    HardcoreLives.respawnMessage(RespawnAction.ANNOUNCE_REMAINING, lives),
                    "message mismatch for lives=" + lives);
        }
    }

    @Test
    void respawnMessageRejectsNullAction() {
        assertThrows(NullPointerException.class, () -> HardcoreLives.respawnMessage(null, 3));
    }
}
