package com.github.postyizhan.betterquesting.questing;

import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Iterates quest definitions for player tick dispatch. Live observers use the bounded task
 * traversal and supply connection baselines and eligibility. The whole-quest snapshot overload
 * retains the original value-only dispatch contract.
 */
public final class QuestTickDriver {
    private QuestTickDriver() {
    }

    public record TaskRef(UUID questId, QuestInstance quest, int index, ITask task) {}

    /** Takes one common definition snapshot for all player slices in a polling tick. */
    public static List<TaskRef> pollTasks(QuestDatabase quests) {
        List<TaskRef> result = new ArrayList<>();
        quests.orderedEntries().forEach(entry -> {
            if (!(entry.getValue() instanceof QuestInstance quest)) return;
            for (var task : quest.getTasks().getEntries()) {
                ITask value = task.getValue();
                if (value instanceof TaskLocation || value instanceof TaskMeeting
                    || value instanceof TaskXP || value instanceof TaskScoreboard) {
                    result.add(new TaskRef(entry.getKey(), quest, task.getID(), value));
                }
            }
        });
        return result;
    }

    /** Rotates through the poll tasks, returning the next cursor even when a tick runs out of budget. */
    public static int visitTasks(List<TaskRef> tasks, int cursor, int limit, Predicate<TaskRef> visit) {
        if (tasks.isEmpty()) return 0;
        int next = Math.floorMod(cursor, tasks.size());
        for (int remaining = Math.min(limit, tasks.size()); remaining > 0; remaining--) {
            if (!visit.test(tasks.get(next))) break;
            next = (next + 1) % tasks.size();
        }
        return next;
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
