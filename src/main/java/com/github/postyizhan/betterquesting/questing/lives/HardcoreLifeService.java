package com.github.postyizhan.betterquesting.questing.lives;

import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * Bridges the hardcore life rules ({@link HardcoreLives}) with an {@link ILifeDatabase}.
 *
 * <p>This class mirrors the two relevant sections of the upstream
 * {@code betterquesting.handlers.EventHandler}:</p>
 * <ul>
 *   <li>{@code onLivingDeath}: when the {@code HARDCORE} property is enabled, the player's life
 *       count is read from the database, decremented by the rule, and written back. The upstream
 *       code <em>always</em> writes, even when the current count is already {@code 0} (writing
 *       {@code -1}, which the database clamps back to {@code 0}). This behavior is preserved
 *       because a write creates the database record if it does not exist yet. When hardcore is
 *       disabled, the database is not touched at all.</li>
 *   <li>{@code onPlayerRespawn}: when hardcore is enabled and the end has not been conquered,
 *       the life count is read and translated into a {@link RespawnPlan} (kick, ban, delete the
 *       world, or a chat announcement). When hardcore is disabled or the end has been conquered,
 *       the database is not touched at all (the upstream early {@code return}).</li>
 * </ul>
 *
 * <p>This class only performs the {@code read database -> apply rule -> write database / return
 * plan} sequence. The actual side effects &mdash; kicking or banning the player, deleting the
 * world, or sending chat messages &mdash; are the responsibility of the caller.</p>
 */
public final class HardcoreLifeService {

    private HardcoreLifeService() {
        // utility class
    }

    /**
     * Applies a single death to the given player.
     *
     * <p>When {@code hardcore == false}, the database is never touched (no reads, no writes) and
     * {@link OptionalInt#empty()} is returned, matching the upstream early return in
     * {@code onLivingDeath}. When {@code hardcore == true}, the current life count is read,
     * {@link HardcoreLives#onDeath(boolean, int)} is applied, and the result is <em>always</em>
     * written back via {@link ILifeDatabase#setLives(UUID, int)} &mdash; even if the resulting
     * count is {@code 0} &mdash; mirroring the upstream unconditional write that lets the
     * database clamp negative values while ensuring the record exists.</p>
     *
     * @param lives    the life database
     * @param playerId the questing UUID of the player
     * @param hardcore whether the hardcore rule is enabled
     * @return {@link OptionalInt#empty()} when hardcore is disabled, otherwise the lower-clamped life
     *         count after the death
     * @throws NullPointerException if {@code lives} or {@code playerId} is {@code null}
     */
    public static OptionalInt applyDeath(ILifeDatabase lives, UUID playerId, boolean hardcore) {
        Objects.requireNonNull(lives, "lives");
        Objects.requireNonNull(playerId, "playerId");

        if (!hardcore) {
            return OptionalInt.empty();
        }

        int currentLives = lives.getLives(playerId);
        HardcoreLives.DeathOutcome outcome = HardcoreLives.onDeath(true, currentLives);
        lives.setLives(playerId, outcome.livesAfter());
        return OptionalInt.of(outcome.livesAfter());
    }

    /**
     * Plans the respawn handling for the given player.
     *
     * <p>When {@code hardcore == false} or {@code conqueredEnd == true}, the database is never
     * touched (no reads, no writes) and {@link Optional#empty()} is returned, matching the
     * upstream early return in {@code onPlayerRespawn}. Otherwise the current life count is read
     * and {@link HardcoreLives#onRespawn(boolean, boolean, int, boolean, boolean)} decides the
     * action; the result is wrapped in a {@link RespawnPlan} carrying the verbatim upstream
     * message and the life count.</p>
     *
     * @param lives        the life database
     * @param playerId     the questing UUID of the player
     * @param hardcore     whether the hardcore rule is enabled
     * @param conqueredEnd whether the end has been conquered
     * @param singlePlayer whether the game is running a singleplayer world
     * @param serverOwner  whether the respawning player owns the server/world
     * @return {@link Optional#empty()} when the respawn is ignored, otherwise the respawn plan
     * @throws NullPointerException if {@code lives} or {@code playerId} is {@code null}
     */
    public static Optional<RespawnPlan> planRespawn(ILifeDatabase lives, UUID playerId,
                                                    boolean hardcore, boolean conqueredEnd,
                                                    boolean singlePlayer, boolean serverOwner) {
        Objects.requireNonNull(lives, "lives");
        Objects.requireNonNull(playerId, "playerId");

        if (!hardcore || conqueredEnd) {
            return Optional.empty();
        }

        int currentLives = lives.getLives(playerId);
        HardcoreLives.RespawnAction action =
                HardcoreLives.onRespawn(true, false, currentLives, singlePlayer, serverOwner);
        String message = HardcoreLives.respawnMessage(action, currentLives);
        return Optional.of(new RespawnPlan(action, message, currentLives));
    }

    /**
     * A respawn plan: the caller uses it to kick, ban, delete the world, or send a chat message.
     *
     * @param action  the action decided by {@link HardcoreLives.RespawnAction}
     * @param message the verbatim upstream chat message
     * @param lives   the life count observed when the plan was created
     */
    public record RespawnPlan(HardcoreLives.RespawnAction action, String message, int lives) {

        /**
         * Whether the player's connection must be closed.
         *
         * @return {@code true} for {@code DELETE_WORLD_AND_KICK} and {@code BAN_AND_KICK}
         */
        public boolean kicksPlayer() {
            return action == HardcoreLives.RespawnAction.DELETE_WORLD_AND_KICK
                    || action == HardcoreLives.RespawnAction.BAN_AND_KICK;
        }

        /**
         * Whether the player must be banned.
         *
         * @return {@code true} only for {@code BAN_AND_KICK}
         */
        public boolean bansPlayer() {
            return action == HardcoreLives.RespawnAction.BAN_AND_KICK;
        }

        /**
         * Whether the world must be deleted and the game shut down.
         *
         * @return {@code true} only for {@code DELETE_WORLD_AND_KICK}
         */
        public boolean deletesWorld() {
            return action == HardcoreLives.RespawnAction.DELETE_WORLD_AND_KICK;
        }
    }
}
