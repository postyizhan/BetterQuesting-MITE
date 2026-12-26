package com.github.postyizhan.betterquesting.compat.emi;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pure, EMI-free extraction of spoiler-safe quest recipe data matching upstream
 * {@code bq_standard.integration.nei.QuestRecipeHandler} (4x4 input and output grids).
 *
 * <p>Stores raw {@link ItemTypeSpec} entries so extraction stays 100% decoupled from
 * EMI API classes, client-only GUI classes, and {@code Minecraft} bootstrap state.</p>
 */
public final class QuestEmiRecipeData {
    public static final int GRID_X_COUNT = 4;
    public static final int GRID_Y_COUNT = 4;
    public static final int MAX_SLOTS = GRID_X_COUNT * GRID_Y_COUNT;

    private QuestEmiRecipeData() {
    }

    public record InputEntry(ItemTypeSpec spec, boolean optional) {
    }

    public record OutputEntry(ItemTypeSpec spec, boolean choice) {
    }

    public record QuestRecipeEntry(
        UUID questId,
        String title,
        List<InputEntry> inputs,
        List<OutputEntry> outputs
    ) {
        public QuestRecipeEntry {
            inputs = inputs == null ? List.of() : List.copyOf(inputs);
            outputs = outputs == null ? List.of() : List.copyOf(outputs);
            title = title == null ? "" : title;
        }
    }

    public static List<QuestRecipeEntry> collect(QuestViewContext ctx) {
        if (ctx == null) {
            return List.of();
        }
        IQuestDatabase db = ctx.questDatabase();
        if (db == null) {
            return List.of();
        }
        // Snapshot before iteration so EMI's background ReloadWorker cannot hit CME during DB sync.
        IQuestDatabase snapshot = db instanceof QuestDatabase qd ? qd.copyForDefinitionEdit() : db;
        List<Map.Entry<UUID, IQuest>> rawEntries = new ArrayList<>(snapshot.entrySet());
        UUID viewerId = ctx.viewerId();
        List<QuestRecipeEntry> entries = new ArrayList<>();
        for (Map.Entry<UUID, IQuest> entry : rawEntries) {
            UUID questId = entry.getKey();
            IQuest quest = entry.getValue();
            if (questId == null || quest == null) {
                continue;
            }
            if (!ctx.isQuestShown(questId, quest, viewerId)) {
                continue;
            }
            List<InputEntry> inputs = extractInputs(quest);
            List<OutputEntry> outputs = extractOutputs(quest);
            if (inputs.isEmpty() && outputs.isEmpty()) {
                continue;
            }
            String title = QuestTranslation.translateQuestName(questId, quest);
            entries.add(new QuestRecipeEntry(questId, title, inputs, outputs));
        }
        return List.copyOf(entries);
    }

    private static List<InputEntry> extractInputs(IQuest quest) {
        List<InputEntry> inputs = new ArrayList<>();
        if (quest.getTasks() == null) {
            return inputs;
        }
        for (DBEntry<ITask> dbEntry : quest.getTasks().getEntries()) {
            if (inputs.size() >= MAX_SLOTS) {
                break;
            }
            ITask task = dbEntry.getValue();
            if (task instanceof TaskRetrieval retrieval) {
                boolean optional = task instanceof TaskOptionalRetrieval;
                appendSpecs(inputs, retrieval.requiredItems, optional);
            } else if (task instanceof TaskCrafting crafting) {
                appendSpecs(inputs, crafting.requiredItems, false);
            }
        }
        return inputs;
    }

    private static void appendSpecs(List<InputEntry> target, List<ItemTypeSpec> specs, boolean optional) {
        if (specs == null) {
            return;
        }
        for (ItemTypeSpec spec : specs) {
            if (target.size() >= MAX_SLOTS) {
                break;
            }
            if (spec != null) {
                target.add(new InputEntry(spec, optional));
            }
        }
    }

    private static List<OutputEntry> extractOutputs(IQuest quest) {
        List<OutputEntry> outputs = new ArrayList<>();
        if (quest.getRewards() == null) {
            return outputs;
        }
        for (DBEntry<IReward> dbEntry : quest.getRewards().getEntries()) {
            if (outputs.size() >= MAX_SLOTS) {
                break;
            }
            IReward reward = dbEntry.getValue();
            if (reward instanceof RewardItem itemReward) {
                appendOutputSpecs(outputs, itemReward.items, false);
            } else if (reward instanceof RewardChoice choiceReward) {
                appendOutputSpecs(outputs, choiceReward.choices, true);
            }
        }
        return outputs;
    }

    private static void appendOutputSpecs(List<OutputEntry> target, List<ItemTypeSpec> specs, boolean choice) {
        if (specs == null) {
            return;
        }
        for (ItemTypeSpec spec : specs) {
            if (target.size() >= MAX_SLOTS) {
                break;
            }
            if (spec != null) {
                target.add(new OutputEntry(spec, choice));
            }
        }
    }
}
