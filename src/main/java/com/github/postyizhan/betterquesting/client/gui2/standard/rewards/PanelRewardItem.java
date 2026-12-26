package com.github.postyizhan.betterquesting.client.gui2.standard.rewards;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;

/**
 * Item reward panel ported from upstream
 * {@code bq_standard.client.gui.rewards.PanelRewardItem} (lines 15-49).
 */
public class PanelRewardItem extends CanvasMinimum {
    private final RewardItem reward;
    private final IGuiRect initialRect;

    public PanelRewardItem(IGuiRect rect, RewardItem reward) {
        super(rect);
        this.reward = reward;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int listWidth = initialRect.getWidth();
        for (int i = 0; i < reward.items.size(); i++) {
            ItemTypeSpec spec = reward.items.get(i);
            BigItemStack stack = ItemSpecResolver.resolveItem(spec);
            this.addPanel(new PanelItemSlot(new GuiRectangle(0, i * 18, 18, 18, 0), -1, stack, false, true));
            this.addPanel(new PanelTextBox(
                new GuiRectangle(22, i * 18 + 4, Math.max(0, listWidth - 22), 14, 0),
                Math.max(1, spec.amount) + " " + ItemSpecResolver.displayName(stack, spec.itemId)
            ).setColor(PresetColor.TEXT_MAIN.getColor()));
        }
        recalcSizes();
    }
}
