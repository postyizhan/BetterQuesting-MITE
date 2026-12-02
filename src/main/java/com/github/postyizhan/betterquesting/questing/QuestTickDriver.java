package com.github.postyizhan.betterquesting.questing;

import java.util.Map;
import java.util.UUID;

/**
 * Applies one already-collected player snapshot to a group of quests: the pure part of the platform
 * tick hook. This class only iterates; where the quests come from (the {@code QuestDatabase}) and
 * the registration of the tick itself are not handled here and stay with the platform layer, which
 * is also responsible for the cadence (see {@link TickThrottle}) and for collecting the snapshot.
 * <p>
 * Each quest receives the same snapshot through {@link QuestInstance#applyPlayerTick}, so this
 * method must be called on the server thread like any other quest state mutation.
 * <p>
 * The return value counts quests, not tasks: a quest contributes {@code 1} when its own
 * {@code applyPlayerTick} reports a change, however many of its tasks changed. The caller may use
 * a non-zero result to decide marking the player dirty; a zero result means no quest changed.
 */
public final class QuestTickDriver {
    private QuestTickDriver() {
    }

    /**
     * Applies one player snapshot to every quest in {@code quests}.
     * <p>
     * {@code quests == null} and {@code player == null} both return {@code 0} without touching any
     * quest; {@code player == null} is not forwarded, because {@code QuestInstance.applyPlayerTick}
     * would apply nothing for it anyway. {@code null} elements of {@code quests} are skipped.
     * {@code scoreboardPoints} is passed through unchanged; {@code null} reaches the quests as
     * {@code null}, where it is treated as an empty map.
     *
     * @param quests the quests to apply the snapshot to; {@code null} applies nothing
     * @param player the player the snapshot belongs to; {@code null} applies nothing
     * @param dimension the player's current dimension id
     * @param x the player's current x coordinate
     * @param y the player's current y coordinate
     * @param z the player's current z coordinate
     * @param playerXp the player's cumulative XP
     * @param scoreboardPoints scoreboard points by normalised {@code scoreName}; {@code null} is an
     *        empty map
     * @return the number of quests that reported a change for {@code player}
     */
    public static int applyToAll(Iterable<? extends QuestInstance> quests,
                                 UUID player, int dimension, double x, double y, double z,
                                 long playerXp, Map<String, Integer> scoreboardPoints) {
        if (quests == null || player == null) return 0;

        int changed = 0;
        for (QuestInstance quest : quests) {
            if (quest == null) continue;
            if (quest.applyPlayerTick(player, dimension, x, y, z, playerXp, scoreboardPoints)) changed++;
        }
        return changed;
    }
}
