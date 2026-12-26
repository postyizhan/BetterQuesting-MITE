package com.github.postyizhan.betterquesting.client.gui2.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestPanelRegistry.ChoiceSelectionCallback;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Choice reward panel ported from upstream
 * {@code bq_standard.client.gui.rewards.PanelRewardChoice} (lines 25-77).
 * Selection is stored locally on the client reward and forwarded to {@link ChoiceSelectionCallback}
 * so the claim request carries the chosen indices.
 */
public class PanelRewardChoice extends CanvasMinimum {
    private final int rewardId;
    private final RewardChoice reward;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;
    @Nullable
    private final ChoiceSelectionCallback onChoiceSelect;

    public PanelRewardChoice(
        IGuiRect rect,
        Map.Entry<UUID, IQuest> quest,
        int rewardId,
        RewardChoice reward,
        QuestViewContext viewContext,
        @Nullable ChoiceSelectionCallback onChoiceSelect
    ) {
        super(rect);
        this.initialRect = rect;
        this.rewardId = rewardId;
        this.reward = reward;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.onChoiceSelect = onChoiceSelect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        UUID viewer = viewContext.viewerId();
        int sel = reward.getSelection(viewer);
        BigItemStack selectedStack = (sel >= 0 && sel < reward.choices.size())
            ? ItemSpecResolver.resolveItem(reward.choices.get(sel))
            : null;

        PanelItemSlot previewSlot = new PanelItemSlot(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, 32, 32, 0),
            -1,
            selectedStack,
            false,
            true);
        this.addPanel(previewSlot);

        int listWidth = initialRect.getWidth();
        for (int i = 0; i < reward.choices.size(); i++) {
            final int choiceIdx = i;
            ItemTypeSpec spec = reward.choices.get(i);
            BigItemStack stack = ItemSpecResolver.resolveItem(spec);
            PanelItemSlot choiceSlot = new PanelItemSlot(
                new GuiRectangle(40, i * 18, 18, 18, 0),
                -1,
                stack,
                false,
                true);
            choiceSlot.setCallback(value -> {
                if (viewer != null) {
                    reward.setSelection(viewer, choiceIdx);
                }
                previewSlot.setStoredValue(stack);
                if (onChoiceSelect != null) {
                    onChoiceSelect.onSelect(rewardId, choiceIdx);
                }
            });
            this.addPanel(choiceSlot);

            this.addPanel(new PanelTextBox(
                new GuiRectangle(62, i * 18 + 4, Math.max(0, listWidth - 62), 14, 0),
                Math.max(1, spec.amount) + " " + ItemSpecResolver.displayName(stack, spec.itemId)
            ).setColor(PresetColor.TEXT_MAIN.getColor()));
        }
        recalcSizes();
    }
}
