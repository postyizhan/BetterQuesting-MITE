package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.ValueFuncIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelHBarFill;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import com.github.postyizhan.betterquesting.standard.tasks.XpCurve;
import net.minecraft.EnumChatFormatting;

/**
 * XP task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskXP} (lines 22-60).
 */
public class PanelTaskXP extends CanvasMinimum {
    private final TaskXP task;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelTaskXP(IGuiRect rect, TaskXP task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();

        BigItemStack bottle = ItemSpecResolver.expBottleIcon();
        if (bottle != null) {
            this.addPanel(new PanelGeneric(
                new GuiTransform(GuiAlign.TOP_LEFT, Math.max(0, (width - 32) / 2), 0, 32, 32, 0),
                new ItemTexture(bottle)));
        }

        Long rawProgress = task.getUsersProgress(viewContext.viewerId());
        long xp = rawProgress == null ? 0L : rawProgress;
        long displayed = task.levels ? XpCurve.levelForXp(xp) : xp;
        float percent = task.amount <= 0 ? 1.0F : Math.max(0F, Math.min(1F, (float) ((double) displayed / (double) task.amount)));

        int barWidth = Math.min(128, width);
        PanelHBarFill fillBar = new PanelHBarFill(
            new GuiTransform(GuiAlign.TOP_LEFT, Math.max(0, (width - barWidth) / 2), 32, barWidth, 16, 0));
        fillBar.setFillColor(new GuiColorStatic(0xFF00FF00));
        fillBar.setFillDriver(new ValueFuncIO<>(() -> percent));
        this.addPanel(fillBar);

        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 36, width, 16, -1),
            EnumChatFormatting.BOLD + "" + displayed + "/" + task.amount + (task.levels ? "L" : "XP")
        ).setAlignment(1));
        recalcSizes();
    }
}
