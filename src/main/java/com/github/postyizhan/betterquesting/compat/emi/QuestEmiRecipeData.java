package com.github.postyizhan.betterquesting.compat.emi;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure, EMI-free extraction of spoiler-safe quest recipe data matching upstream
 * {@code bq_standard.integration.nei.QuestRecipeHandler} (4x4 input and output grids).
 *
 * <p>Stores defensive copies of {@link ItemTypeSpec} entries so extraction stays 100% decoupled
 * from EMI API classes, client-only GUI classes, live mutable quest state, and {@code Minecraft}
 * bootstrap state.</p>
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

    private record QuestSnapshot(
        UUID questId,
        String title,
        EnumQuestVisibility visibility,
        EnumLogic questLogic,
        boolean usesInstanceLogic,
        Set<UUID> requirements,
        List<InputEntry> inputs,
        List<OutputEntry> outputs
    ) {
    }

    public static List<QuestRecipeEntry> collect(QuestViewContext ctx) {
        if (ctx == null) {
            return List.of();
        }
        IQuestDatabase db = ctx.questDatabase();
        if (db == null) {
            return List.of();
        }
        // Phase 1: snapshot quest map references under QuestDatabase monitor only.
        IQuestDatabase refsDb = db instanceof QuestDatabase qd ? qd.copyForDefinitionEdit() : db;
        Map<UUID, IQuest> refs = new LinkedHashMap<>();
        for (Map.Entry<UUID, IQuest> entry : refsDb.entrySet()) {
            UUID questId = entry.getKey();
            IQuest quest = entry.getValue();
            if (questId != null && quest != null) {
                refs.put(questId, quest);
            }
        }
        if (refs.isEmpty()) {
            return List.of();
        }

        // Phase 2: pre-snapshot completion outside synchronized (quest) to avoid q -> qd lock nesting.
        UUID viewerId = ctx.viewerId();
        boolean canUserEdit = ctx.canUserEdit();
        boolean viewMode = BQ_Settings.viewMode;
        Map<UUID, Boolean> completeMap = new HashMap<>(refs.size() * 2);
        for (Map.Entry<UUID, IQuest> entry : refs.entrySet()) {
            completeMap.put(entry.getKey(), ctx.isQuestComplete(entry.getKey(), entry.getValue(), viewerId));
        }

        // Phase 3: snapshot each quest's properties/reqs/tasks/rewards under synchronized (quest) only.
        Map<UUID, QuestSnapshot> snapshots = new LinkedHashMap<>(refs.size() * 2);
        for (Map.Entry<UUID, IQuest> entry : refs.entrySet()) {
            UUID questId = entry.getKey();
            IQuest quest = entry.getValue();
            synchronized (quest) {
                EnumQuestVisibility vis = quest.getProperty(NativeProps.VISIBILITY);
                if (vis == null) {
                    vis = EnumQuestVisibility.NORMAL;
                }
                EnumLogic logic = quest.getProperty(NativeProps.LOGIC_QUEST);
                if (logic == null) {
                    logic = EnumLogic.AND;
                }
                Set<UUID> rawReqs = quest.getRequirements();
                Set<UUID> reqs = rawReqs == null || rawReqs.isEmpty() ? Set.of() : Set.copyOf(rawReqs);
                List<InputEntry> inputs = extractInputs(quest);
                List<OutputEntry> outputs = extractOutputs(quest);
                String title = (inputs.isEmpty() && outputs.isEmpty())
                    ? ""
                    : QuestTranslation.translateQuestName(questId, quest);
                snapshots.put(questId, new QuestSnapshot(
                    questId, title, vis, logic, quest instanceof QuestInstance, reqs, inputs, outputs));
            }
        }

        // Phase 4: filter visibility purely over the immutable snapshots with no locks held.
        List<QuestRecipeEntry> entries = new ArrayList<>();
        for (QuestSnapshot snap : snapshots.values()) {
            if (snap.inputs().isEmpty() && snap.outputs().isEmpty()) {
                continue;
            }
            if (!isSnapshotShown(snap, snapshots, completeMap, canUserEdit, viewMode, new HashSet<>())) {
                continue;
            }
            entries.add(new QuestRecipeEntry(snap.questId(), snap.title(), snap.inputs(), snap.outputs()));
        }
        return List.copyOf(entries);
    }

    private static boolean isSnapshotUnlocked(QuestSnapshot snap, Map<UUID, Boolean> completeMap) {
        Set<UUID> reqs = snap.requirements();
        if (reqs.isEmpty()) {
            return true;
        }
        if (!snap.usesInstanceLogic()) {
            for (UUID reqId : reqs) {
                if (!Boolean.TRUE.equals(completeMap.get(reqId))) {
                    return false;
                }
            }
            return true;
        }
        int completeCount = 0;
        for (UUID reqId : reqs) {
            if (Boolean.TRUE.equals(completeMap.get(reqId))) {
                completeCount++;
            }
        }
        return snap.questLogic().getResult(completeCount, reqs.size());
    }

    private static boolean isSnapshotShown(
        QuestSnapshot snap,
        Map<UUID, QuestSnapshot> snapshots,
        Map<UUID, Boolean> completeMap,
        boolean canUserEdit,
        boolean viewMode,
        Set<UUID> visiting
    ) {
        EnumQuestVisibility vis = snap.visibility();
        if (canUserEdit || vis == EnumQuestVisibility.ALWAYS) {
            return true;
        }
        if (vis == EnumQuestVisibility.HIDDEN) {
            return false;
        }
        boolean completed = Boolean.TRUE.equals(completeMap.get(snap.questId()));
        if (vis == EnumQuestVisibility.SECRET) {
            return completed || isSnapshotUnlocked(snap, completeMap);
        }
        if (viewMode) {
            return true;
        }
        boolean unlocked = isSnapshotUnlocked(snap, completeMap);
        if (vis == EnumQuestVisibility.UNLOCKED) {
            return completed || unlocked;
        }
        if (vis == EnumQuestVisibility.NORMAL) {
            if (completed || unlocked) {
                return true;
            }
            for (UUID reqId : snap.requirements()) {
                QuestSnapshot req = snapshots.get(reqId);
                if (req != null && !isSnapshotUnlocked(req, completeMap)) {
                    return false;
                }
            }
            return true;
        }
        if (vis == EnumQuestVisibility.COMPLETED) {
            return completed;
        }
        if (vis == EnumQuestVisibility.CHAIN) {
            if (snap.requirements().isEmpty()) {
                return true;
            }
            if (!visiting.add(snap.questId())) {
                return false;
            }
            try {
                for (UUID reqId : snap.requirements()) {
                    QuestSnapshot req = snapshots.get(reqId);
                    if (req != null && isSnapshotShown(req, snapshots, completeMap, false, false, visiting)) {
                        return true;
                    }
                }
                return false;
            } finally {
                visiting.remove(snap.questId());
            }
        }
        return true;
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
                target.add(new InputEntry(spec.copy(), optional));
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
                target.add(new OutputEntry(spec.copy(), choice));
            }
        }
    }
}
