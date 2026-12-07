package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import com.github.postyizhan.betterquesting.standard.tasks.XpCurve;
import java.util.List;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;

/** A detached objective row. A null progress value means the viewer's progress is unavailable. */
public record QuestObjective(int index, String name, boolean optional, Progress progress) {
    public record Progress(long current, long required, boolean complete, boolean submitted) {}

    public static List<QuestObjective> capture(IQuest quest, UUID viewer, IntPredicate hasProgress) {
        return quest.getTasks().getEntries().stream().filter(entry -> entry.getValue() != null).map(entry -> {
            ITask task = entry.getValue();
            Progress progress = viewer != null && hasProgress.test(entry.getID()) && !(task instanceof TaskPlaceholder)
                ? readProgress(task, viewer) : null;
            return new QuestObjective(entry.getID(), task.getUnlocalisedName(), task instanceof TaskOptionalRetrieval,
                progress);
        }).toList();
    }

    private static Progress readProgress(ITask task, UUID viewer) {
        boolean complete = task.isComplete(viewer);
        if (task instanceof TaskBlockBreak blocks) {
            return counts(blocks.getUsersProgress(viewer), i -> blocks.blockTypes.get(i).amount, false, complete, false);
        }
        if (task instanceof TaskCrafting crafting) {
            return counts(crafting.getUsersProgress(viewer), i -> crafting.requiredItems.get(i).amount,
                false, complete, false);
        }
        if (task instanceof TaskRetrieval retrieval) {
            int[] progress = retrieval.getUsersProgress(viewer);
            boolean satisfied = retrieval.isSatisfied(progress);
            if (retrieval instanceof TaskOptionalRetrieval optional) {
                // Quest completion can also flag ignored objectives. The check belongs to a fulfilled objective.
                complete = complete && !optional.isSkipped(viewer) && satisfied;
            }
            return counts(progress, i -> retrieval.requiredItems.get(i).amount, retrieval.requireOnlyOneItem,
                complete, retrieval.consume && satisfied);
        }
        if (task instanceof TaskXP xp) {
            long raw = Math.max(0, xp.getUsersProgress(viewer));
            long current = xp.levels ? XpCurve.levelForXp(raw) : raw;
            return ratio(current, xp.amount, complete, xp.consume && raw >= xp.requiredXp());
        }
        if (task instanceof TaskHunt hunt) {
            return ratio(hunt.getUsersProgress(viewer), hunt.required, complete, false);
        }
        if (task instanceof TaskInteractEntity interaction) {
            return ratio(interaction.getUsersProgress(viewer), interaction.required, complete, false);
        }
        if (task instanceof TaskInteractItem interaction) {
            return ratio(interaction.getUsersProgress(viewer), interaction.required, complete, false);
        }
        // These tasks only persist completion, including scoreboard comparisons and meeting checks.
        int required = task instanceof TaskMeeting meeting ? Math.max(0, meeting.amount) : 1;
        return new Progress(complete ? required : 0, required, complete, false);
    }

    private static Progress counts(int[] values, IntUnaryOperator amount, boolean any, boolean complete,
                                   boolean consumesSatisfiedProgress) {
        if (values.length == 0) return new Progress(complete ? 1 : 0, 1, complete, false);
        long current = 0;
        long required = 0;
        for (int i = 0; i < values.length; i++) {
            int demand = Math.max(0, amount.applyAsInt(i));
            int credited = Math.max(0, Math.min(values[i], demand));
            if (!any) {
                current += credited;
                required += demand;
            } else if (i == 0 || (long) credited * required > current * demand) {
                current = credited;
                required = demand;
            }
        }
        return ratio(current, required, complete, consumesSatisfiedProgress);
    }

    private static Progress ratio(long current, long required, boolean complete, boolean consumesSatisfiedProgress) {
        long demand = Math.max(0, required);
        long credited = Math.max(0, Math.min(current, demand));
        return new Progress(credited, demand, complete, complete && consumesSatisfiedProgress && credited > 0);
    }
}
