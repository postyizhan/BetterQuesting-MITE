package com.github.postyizhan.betterquesting.client.gui2.standard;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardChoice;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardCommand;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardItem;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardLootGroup;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardQuestCompletion;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardScoreboard;
import com.github.postyizhan.betterquesting.client.gui2.standard.rewards.PanelRewardXP;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskBlockBreak;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskCheckbox;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskCrafting;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskHunt;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskInteractEntity;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskInteractItem;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskLocation;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskMeeting;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskRetrieval;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskScoreboard;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskXP;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.NBTTagCompound;

/**
 * Client-side panel factory registry mapping common {@link ITask} / {@link IReward} instances to
 * their {@code api2} GUI panels, keeping domain interfaces 100% free of client/LWJGL imports.
 */
public final class ClientQuestPanelRegistry {
    @FunctionalInterface
    public interface ChoiceSelectionCallback {
        void onSelect(int rewardId, int choiceIndex);
    }

    private ClientQuestPanelRegistry() {
    }

    @Nullable
    public static IGuiPanel createTaskPanel(
        IGuiRect rect,
        Map.Entry<UUID, IQuest> quest,
        int taskId,
        ITask task,
        QuestViewContext ctx
    ) {
        if (task == null) return null;
        if (task instanceof TaskRetrieval retrieval) {
            return new PanelTaskRetrieval(rect, retrieval, ctx);
        }
        if (task instanceof TaskCrafting crafting) {
            return new PanelTaskCrafting(rect, crafting, ctx);
        }
        if (task instanceof TaskBlockBreak blockBreak) {
            return new PanelTaskBlockBreak(rect, blockBreak, ctx);
        }
        if (task instanceof TaskCheckbox checkbox) {
            return new PanelTaskCheckbox(rect, quest, taskId, checkbox, ctx);
        }
        if (task instanceof TaskHunt hunt) {
            return new PanelTaskHunt(rect, hunt, ctx);
        }
        if (task instanceof TaskMeeting meeting) {
            return new PanelTaskMeeting(rect, meeting, ctx);
        }
        if (task instanceof TaskInteractEntity interactEntity) {
            return new PanelTaskInteractEntity(rect, interactEntity, ctx);
        }
        if (task instanceof TaskInteractItem interactItem) {
            return new PanelTaskInteractItem(rect, interactItem, ctx);
        }
        if (task instanceof TaskLocation location) {
            return new PanelTaskLocation(rect, location, ctx);
        }
        if (task instanceof TaskScoreboard scoreboard) {
            return new PanelTaskScoreboard(rect, scoreboard, ctx);
        }
        if (task instanceof TaskXP xp) {
            return new PanelTaskXP(rect, xp, ctx);
        }
        if (task instanceof TaskPlaceholder placeholder) {
            return placeholderPanel(rect, placeholder.getTaskConfigData());
        }
        return null;
    }

    @Nullable
    public static IGuiPanel createRewardPanel(
        IGuiRect rect,
        Map.Entry<UUID, IQuest> quest,
        int rewardId,
        IReward reward,
        QuestViewContext ctx,
        @Nullable ChoiceSelectionCallback onChoiceSelect
    ) {
        if (reward == null) return null;
        if (reward instanceof RewardItem item) {
            return new PanelRewardItem(rect, item);
        }
        if (reward instanceof RewardChoice choice) {
            return new PanelRewardChoice(rect, quest, rewardId, choice, ctx, onChoiceSelect);
        }
        if (reward instanceof RewardCommand command) {
            return new PanelRewardCommand(rect, command);
        }
        if (reward instanceof RewardQuestCompletion completion) {
            return new PanelRewardQuestCompletion(rect, completion, ctx);
        }
        if (reward instanceof RewardScoreboard scoreboard) {
            return new PanelRewardScoreboard(rect, scoreboard);
        }
        if (reward instanceof RewardXP xp) {
            return new PanelRewardXP(rect, xp);
        }
        if (reward instanceof RewardLootGroup lootGroup) {
            return new PanelRewardLootGroup(rect, lootGroup);
        }
        if (reward instanceof RewardPlaceholder placeholder) {
            return placeholderPanel(rect, placeholder.getRewardConfigData());
        }
        return null;
    }

    @Nullable
    private static IGuiPanel placeholderPanel(IGuiRect rect, @Nullable NBTTagCompound config) {
        if (config == null || NbtCompat.getTagId(config, "orig_id") != 8) {
            return null;
        }
        String origId = config.getString("orig_id");
        if (origId == null || origId.isEmpty()) {
            return null;
        }
        CanvasMinimum panel = new CanvasMinimum(rect) {
            @Override
            public void initPanel() {
                super.initPanel();
                addPanel(new PanelTextBox(
                    new GuiRectangle(0, 0, Math.max(0, rect.getWidth()), 14, 0),
                    "[Placeholder] " + origId
                ).setColor(PresetColor.TEXT_AUX_0.getColor()));
                recalcSizes();
            }
        };
        return panel;
    }
}
