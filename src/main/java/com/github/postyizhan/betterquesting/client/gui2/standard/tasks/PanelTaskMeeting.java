package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.ValueFuncIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelEntityPreview;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import net.minecraft.Entity;
import net.minecraft.Minecraft;

/**
 * Meeting task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskMeeting} (lines 18-57).
 */
public class PanelTaskMeeting extends CanvasMinimum {
    private final TaskMeeting task;
    private final IGuiRect initialRect;

    public PanelTaskMeeting(IGuiRect rect, TaskMeeting task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        Entity target = PanelTaskHunt.createPreviewEntity(task.idName, task.ignoreNBT ? null : task.targetTags);
        String tnm = PanelTaskHunt.safeEntityName(target, task.idName);

        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, 0, 0, width, 16, 0),
            QuestTranslation.translate("bq_standard.gui.meet", tnm) + " x" + task.amount
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));

        if (target != null) {
            this.addPanel(new PanelEntityPreview(new GuiTransform(GuiAlign.TOP_LEFT, 0, 16, width, 64, 0), target)
                .setRotationDriven(
                    new ValueFuncIO<>(() -> 15F),
                    new ValueFuncIO<>(() -> (float) (Minecraft.getSystemTime() % 30000L / 30000D * 360D))));
        }
        recalcSizes();
    }
}
