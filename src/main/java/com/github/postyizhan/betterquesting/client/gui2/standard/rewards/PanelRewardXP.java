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
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import net.minecraft.EnumChatFormatting;

/**
 * XP reward panel ported from upstream
 * {@code bq_standard.client.gui.rewards.PanelRewardXP} (lines 19-58).
 */
public class PanelRewardXP extends CanvasMinimum {
    private final RewardXP reward;
    private final IGuiRect initialRect;

    public PanelRewardXP(IGuiRect rect, RewardXP reward) {
        super(rect);
        this.reward = reward;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        BigItemStack bottle = ItemSpecResolver.expBottleIcon();
        if (bottle != null) {
            this.addPanel(new PanelGeneric(
                new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, 32, 32, 0),
                new ItemTexture(bottle)));
        }
        String txt2 = (reward.amount >= 0 ? EnumChatFormatting.GREEN + "+" : EnumChatFormatting.RED + "-")
            + Math.abs(reward.amount) + (reward.levels ? "L" : "XP");
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 36, 2, Math.max(0, width - 36), 16, 0),
            QuestTranslation.translate("bq_standard.gui.experience")
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 40, 16, Math.max(0, width - 40), 16, 0),
            txt2
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }
}
