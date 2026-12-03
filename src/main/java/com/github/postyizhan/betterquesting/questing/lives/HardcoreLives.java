package com.github.postyizhan.betterquesting.questing.lives;

/**
 * Pure decision logic for the BetterQuesting hardcore-lives rules, extracted
 * from the upstream {@code betterquesting.handlers.EventHandler}.
 *
 * <p>This class performs <em>no</em> side effects of any kind. It never kicks
 * players, never bans profiles, never deletes worlds and never sends chat
 * messages. It only computes what the caller <em>should</em> do; persisting
 * life counts (via the caller's {@code LifeDatabase}), applying bans/kicks and
 * deleting the single-player world remain the caller's responsibility.</p>
 *
 * <p>Upstream semantics represented here:</p>
 * <ul>
 *   <li>{@code onLivingDeath}: when hardcore mode is enabled and the dying
 *       entity is a player on the server side, one life is deducted. The
 *       upstream {@code LifeDatabase.setLives} clamps the stored value to
 *       {@code [0, max]}; the lower bound of that clamp is represented here by
 *       {@code Math.max(0, ...)} in {@link #onDeath(boolean, int)}, while the
 *       upper bound remains the caller's {@code LifeDatabase} concern.</li>
 *   <li>{@code onPlayerRespawn}: when hardcore mode is enabled, the player is
 *       a server player and has not conquered the end, the respawn outcome
 *       depends on the remaining life count. At zero lives the single-player
 *       world owner loses the world (world deletion plus kick); everybody
 *       else is banned and kicked. Otherwise a chat announcement is made.</li>
 * </ul>
 */
public final class HardcoreLives {

    /** Message shown when the player is on their final life. */
    public static final String MESSAGE_LAST_LIFE = "This is your last life!";

    /** Message shown when the player has more than one life left. */
    public static final String MESSAGE_REMAINING = "%d lives remaining!";

    /** Message shown when the player has run out of lives (kick text). */
    public static final String MESSAGE_GAME_OVER = "You have died. Game over, man, it's game over!";

    private HardcoreLives() {
        // utility class; no instances
    }

    /**
     * Result of processing a player death.
     *
     * @param livesChanged whether the life count actually decreased; when
     *                     {@code false} the caller need not persist anything
     * @param livesAfter   the life count after applying the death, clamped at
     *                     zero on the lower end
     */
    public record DeathOutcome(boolean livesChanged, int livesAfter) {
    }

    /**
     * The action the caller must take when a player respawns.
     */
    public enum RespawnAction {
        /** Hardcore rules do not apply; do nothing. */
        IGNORED,
        /** Send the "last life" chat message. */
        ANNOUNCE_LAST_LIFE,
        /** Send the "N lives remaining" chat message. */
        ANNOUNCE_REMAINING,
        /** Single-player owner: kick the player, then delete the world and stop the server. */
        DELETE_WORLD_AND_KICK,
        /** Ban the player's profile and kick them. */
        BAN_AND_KICK
    }

    /**
     * Applies the death-side hardcore rule.
     *
     * <p>When {@code hardcore} is {@code false} nothing is decremented and
     * the outcome reports {@code livesChanged == false} with the input count
     * unchanged. When {@code hardcore} is {@code true} one life is deducted,
     * floored at zero: a negative input behaves exactly like zero
     * ({@code livesChanged == false}, {@code livesAfter == 0}). The
     * {@code Math.max(0, ...)} here mirrors the lower bound of the upstream
     * {@code LifeDatabase.setLives} clamp to {@code [0, max]}; the upper
     * bound is the caller's {@code LifeDatabase} concern and is deliberately
     * not enforced here.</p>
     *
     * @param hardcore     whether the {@code QuestSettings.HARDCORE} flag is set
     * @param currentLives the player's current life count
     * @return the outcome describing whether the count changed and its new value
     */
    public static DeathOutcome onDeath(boolean hardcore, int currentLives) {
        if (!hardcore) {
            return new DeathOutcome(false, currentLives);
        }
        int livesAfter = Math.max(0, currentLives - 1);
        boolean changed = currentLives > 0;
        return new DeathOutcome(changed, livesAfter);
    }

    /**
     * Applies the respawn-side hardcore rule.
     *
     * <p>Decision table:</p>
     * <ul>
     *   <li>{@code hardcore == false} &rarr; {@link RespawnAction#IGNORED}.</li>
     *   <li>{@code hardcore == true && conqueredEnd == true} &rarr;
     *       {@link RespawnAction#IGNORED} (upstream
     *       {@code !playerConqueredTheEnd} guard).</li>
     *   <li>{@code hardcore == true && lives <= 0} &rarr;
     *       {@link RespawnAction#DELETE_WORLD_AND_KICK} when
     *       {@code singlePlayer && serverOwner} (the single-player owner loses
     *       the world), otherwise {@link RespawnAction#BAN_AND_KICK} (anybody
     *       else is banned).</li>
     *   <li>{@code hardcore == true && lives == 1} &rarr;
     *       {@link RespawnAction#ANNOUNCE_LAST_LIFE}.</li>
     *   <li>{@code hardcore == true && lives > 1} &rarr;
     *       {@link RespawnAction#ANNOUNCE_REMAINING}.</li>
     * </ul>
     *
     * <p>This method never kicks, bans or deletes anything; those side
     * effects are the caller's. The exact upstream texts are documented on
     * {@link #respawnMessage(RespawnAction, int)}: the ban reason is
     * {@code "Death in Hardcore"} and the ban source ({@code bannedBy}) is
     * {@code "(You just lost the game)"}.</p>
     *
     * @param hardcore    whether the {@code QuestSettings.HARDCORE} flag is set
     * @param conqueredEnd whether the respawning player has conquered the end
     * @param lives       the player's remaining life count
     * @param singlePlayer whether the server is a single-player server
     * @param serverOwner whether the respawning player is the server owner
     * @return the action the caller must perform
     */
    public static RespawnAction onRespawn(boolean hardcore, boolean conqueredEnd, int lives,
                                          boolean singlePlayer, boolean serverOwner) {
        if (!hardcore || conqueredEnd) {
            return RespawnAction.IGNORED;
        }
        if (lives <= 0) {
            return singlePlayer && serverOwner
                    ? RespawnAction.DELETE_WORLD_AND_KICK
                    : RespawnAction.BAN_AND_KICK;
        }
        if (lives == 1) {
            return RespawnAction.ANNOUNCE_LAST_LIFE;
        }
        return RespawnAction.ANNOUNCE_REMAINING;
    }

    /**
     * Returns the exact text associated with a respawn action.
     *
     * <p>Upstream texts, reproduced verbatim (including the apostrophe in
     * {@code it's}):</p>
     * <ul>
     *   <li>{@link RespawnAction#ANNOUNCE_LAST_LIFE} &rarr;
     *       {@code "This is your last life!"}.</li>
     *   <li>{@link RespawnAction#ANNOUNCE_REMAINING} &rarr;
     *       {@code lives + " lives remaining!"} using the passed {@code lives}
     *       value; the caller passes the same number it passed to
     *       {@link #onRespawn(boolean, boolean, int, boolean, boolean)}.
     *       There is deliberately no pluralisation, matching upstream.</li>
     *   <li>{@link RespawnAction#DELETE_WORLD_AND_KICK} and
     *       {@link RespawnAction#BAN_AND_KICK} &rarr;
     *       {@code "You have died. Game over, man, it's game over!"} (the kick
     *       text; the ban itself uses the reason {@code "Death in Hardcore"}
     *       with {@code bannedBy = "(You just lost the game)"}, both the
     *       caller's concern: upstream also returns early when the server is
     *       {@code null}).</li>
     *   <li>{@link RespawnAction#IGNORED} &rarr; {@code ""} (empty string,
     *       meaning "send no chat message").</li>
     * </ul>
     *
     * @param action the action returned by
     *               {@link #onRespawn(boolean, boolean, int, boolean, boolean)}
     * @param lives  the life count to embed in the remaining-lives message
     * @return the exact message text, or the empty string for
     *         {@link RespawnAction#IGNORED}
     * @throws NullPointerException if {@code action} is {@code null}
     */
    public static String respawnMessage(RespawnAction action, int lives) {
        return switch (action) {
            case ANNOUNCE_LAST_LIFE -> MESSAGE_LAST_LIFE;
            case ANNOUNCE_REMAINING -> String.format(MESSAGE_REMAINING, lives);
            case DELETE_WORLD_AND_KICK, BAN_AND_KICK -> MESSAGE_GAME_OVER;
            case IGNORED -> "";
        };
    }
}
