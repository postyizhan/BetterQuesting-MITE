package com.github.postyizhan.betterquesting.client.gui2.standard;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;

/**
 * Client-side registry mapping task/reward factory IDs to specialized editor screens,
 * keeping domain {@link ITask} / {@link IReward} interfaces free of client imports
 * (mirroring {@link ClientQuestPanelRegistry}).
 *
 * <p>Returns {@code null} by default so {@code GuiTaskEditor} / {@code GuiRewardEditor} fall back
 * to the raw NBT editor; M5 registers specialized editors such as Hunt/Meeting/Scoreboard.</p>
 */
public final class ClientQuestEditorRegistry {
    @FunctionalInterface
    public interface TaskEditorFactory {
        @Nullable
        GuiScreen create(GuiScreen parent, UUID questId, IQuest quest, ITask task);
    }

    @FunctionalInterface
    public interface RewardEditorFactory {
        @Nullable
        GuiScreen create(GuiScreen parent, UUID questId, IQuest quest, IReward reward);
    }

    private static final Map<ResourceKey, TaskEditorFactory> TASK_EDITORS = new HashMap<>();
    private static final Map<ResourceKey, RewardEditorFactory> REWARD_EDITORS = new HashMap<>();

    private ClientQuestEditorRegistry() {
    }

    public static void registerTaskEditor(ResourceKey factoryId, TaskEditorFactory factory) {
        TASK_EDITORS.put(Objects.requireNonNull(factoryId, "factoryId"),
            Objects.requireNonNull(factory, "factory"));
    }

    public static void registerRewardEditor(ResourceKey factoryId, RewardEditorFactory factory) {
        REWARD_EDITORS.put(Objects.requireNonNull(factoryId, "factoryId"),
            Objects.requireNonNull(factory, "factory"));
    }

    @Nullable
    public static GuiScreen createTaskEditor(GuiScreen parent, UUID questId, IQuest quest, ITask task) {
        if (task == null || task.getFactoryID() == null) return null;
        TaskEditorFactory factory = TASK_EDITORS.get(task.getFactoryID());
        return factory == null ? null : factory.create(parent, questId, quest, task);
    }

    @Nullable
    public static GuiScreen createRewardEditor(GuiScreen parent, UUID questId, IQuest quest, IReward reward) {
        if (reward == null || reward.getFactoryID() == null) return null;
        RewardEditorFactory factory = REWARD_EDITORS.get(reward.getFactoryID());
        return factory == null ? null : factory.create(parent, questId, quest, reward);
    }
}
