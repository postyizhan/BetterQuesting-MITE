package com.github.postyizhan.betterquesting.client.gui2.standard.rewards;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;

/**
 * Command reward panel ported from upstream
 * {@code bq_standard.client.gui.rewards.PanelRewardCommand} (lines 18-45).
 */
public class PanelRewardCommand extends CanvasMinimum {
    private final RewardCommand reward;
    private final IGuiRect initialRect;

    public PanelRewardCommand(IGuiRect rect, RewardCommand reward) {
        super(rect);
        this.reward = reward;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        BigItemStack cmdBlock = ItemSpecResolver.commandBlockIcon();
        if (cmdBlock != null) {
            this.addPanel(new PanelGeneric(
                new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, 32, 32, 0),
                new ItemTexture(cmdBlock)));
        }
        String txt = QuestTranslation.translate("advMode.command") + "\n"
            + (reward.hideCmd ? "[HIDDEN]" : (reward.command == null ? "" : reward.command));
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 40, 0, Math.max(0, width - 40), 32, 0),
            txt
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }
}
