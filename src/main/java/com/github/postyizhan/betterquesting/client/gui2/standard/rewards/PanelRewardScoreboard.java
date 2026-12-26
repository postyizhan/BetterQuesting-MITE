package com.github.postyizhan.betterquesting.client.gui2.standard.rewards;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import net.minecraft.EnumChatFormatting;

/**
 * Scoreboard reward panel ported from upstream
 * {@code bq_standard.client.gui.rewards.PanelRewardScoreboard} (lines 14-47).
 */
public class PanelRewardScoreboard extends CanvasMinimum {
    private final RewardScoreboard reward;
    private final IGuiRect initialRect;

    public PanelRewardScoreboard(IGuiRect rect, RewardScoreboard reward) {
        super(rect);
        this.reward = reward;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, width, 12, 0),
            reward.score == null ? "" : reward.score
        ).setColor(PresetColor.TEXT_MAIN.getColor()));

        String txt2 = EnumChatFormatting.BOLD.toString();
        if (!reward.relative) {
            txt2 += "= " + reward.value;
        } else if (reward.value >= 0) {
            txt2 += EnumChatFormatting.GREEN + "+ " + Math.abs(reward.value);
        } else {
            txt2 += EnumChatFormatting.RED + "- " + Math.abs(reward.value);
        }
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 4, 12, Math.max(0, width - 4), 12, 0),
            txt2
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }
}
