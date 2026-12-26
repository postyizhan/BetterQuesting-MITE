package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.platform.fml.client.StandardChannelClientWiring;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import java.text.DecimalFormat;
import net.minecraft.EnumChatFormatting;

/**
 * Scoreboard task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskScoreboard} (lines 18-62).
 */
public class PanelTaskScoreboard extends CanvasMinimum {
    private final TaskScoreboard task;
    private final IGuiRect initialRect;

    public PanelTaskScoreboard(IGuiRect rect, TaskScoreboard task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        Integer raw = task.scoreName == null ? null : StandardChannelClientWiring.scores().get(task.scoreName);
        int score = raw == null ? 0 : raw;
        float conversion = task.conversion == 0F ? 1F : task.conversion;
        String suffix = task.suffix == null ? "" : task.suffix;
        DecimalFormat df = new DecimalFormat("0.##");
        String value = df.format(score / conversion) + suffix;
        if (task.operation.checkValues(score, task.target)) {
            value = EnumChatFormatting.GREEN + value;
        } else {
            value = EnumChatFormatting.RED + value;
        }
        String txt2 = EnumChatFormatting.BOLD + value + " " + EnumChatFormatting.RESET
            + task.operation.getText() + " " + df.format(task.target / conversion) + suffix;

        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, width, 16, 0),
            task.scoreDisp == null ? "" : task.scoreDisp
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 16, width, 16, 0),
            txt2
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }
}
