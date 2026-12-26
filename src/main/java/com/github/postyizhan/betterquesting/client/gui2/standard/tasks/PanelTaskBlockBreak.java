package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;

/**
 * Block-break task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskBlockBreak} (lines 8-37).
 */
public class PanelTaskBlockBreak extends PanelTaskItemBase<TaskBlockBreak> {
    public PanelTaskBlockBreak(IGuiRect rect, TaskBlockBreak task, QuestViewContext viewContext) {
        super(rect, task, viewContext);
    }

    @Override
    protected int getItemCount() {
        return task.blockTypes.size();
    }

    @Override
    protected BigItemStack getItemStack(int index) {
        return ItemSpecResolver.resolveBlock(task.blockTypes.get(index));
    }

    @Override
    protected String getFallbackName(int index) {
        return task.blockTypes.get(index).blockId;
    }

    @Override
    protected int getRequiredAmount(int index) {
        return task.blockTypes.get(index).amount;
    }

    @Override
    protected String getOreDict(int index) {
        BlockTypeSpec spec = task.blockTypes.get(index);
        return spec.oreDict != null && !spec.oreDict.isEmpty() ? spec.oreDict : null;
    }

    @Override
    protected GuiRectangle createItemSlotRect(int i) {
        return new GuiRectangle(0, i * 36, 36, 36, 0);
    }

    @Override
    protected GuiRectangle createTextBoxRect(int i, int width) {
        return new GuiRectangle(40, i * 36, Math.max(0, width - 40), 36, 0);
    }

    @Override
    protected void initPanelExtras(int listW) {
    }
}
