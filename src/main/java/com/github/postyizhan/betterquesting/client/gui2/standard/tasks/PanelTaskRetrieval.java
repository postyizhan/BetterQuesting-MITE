package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import net.minecraft.EnumChatFormatting;

/**
 * Retrieval task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskRetrieval} (lines 15-64).
 */
public class PanelTaskRetrieval extends PanelTaskItemBase<TaskRetrieval> {
    private final int rowHeight;

    public PanelTaskRetrieval(IGuiRect rect, TaskRetrieval task, QuestViewContext viewContext) {
        super(rect, task, viewContext);
        this.rowHeight = task.requireOnlyOneItem ? 48 : 32;
    }

    @Override
    protected int getItemCount() {
        return task.requiredItems.size();
    }

    @Override
    protected BigItemStack getItemStack(int index) {
        return ItemSpecResolver.resolveItem(task.requiredItems.get(index));
    }

    @Override
    protected String getFallbackName(int index) {
        return task.requiredItems.get(index).itemId;
    }

    @Override
    protected int getRequiredAmount(int index) {
        return task.requiredItems.get(index).amount;
    }

    @Override
    protected String getOreDict(int index) {
        ItemTypeSpec spec = task.requiredItems.get(index);
        return spec.hasOreDict() ? spec.oreDict : null;
    }

    @Override
    protected GuiRectangle createItemSlotRect(int i) {
        return new GuiRectangle(0, i * rowHeight + 16, 28, 28, 0);
    }

    @Override
    protected GuiRectangle createTextBoxRect(int i, int width) {
        return new GuiRectangle(32, i * rowHeight + 16, Math.max(0, width - 32), 28, 0);
    }

    @Override
    protected void initPanelExtras(int listW) {
        String sCon = (task.consume ? EnumChatFormatting.RED : EnumChatFormatting.GREEN)
            + QuestTranslation.translate(task.consume ? "gui.yes" : "gui.no");
        String header = QuestTranslation.translate("bq_standard.btn.consume", sCon);
        if (task instanceof TaskOptionalRetrieval opt && opt.isSkipped(viewContext.viewerId())) {
            header += " " + EnumChatFormatting.YELLOW + "[SKIPPED]";
        }
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, 0, 0, listW, 16, 0),
            header
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
    }

    @Override
    protected void itemExtraInfo(int i) {
        if (!task.requireOnlyOneItem || task.requiredItems.size() - i <= 1) return;
        PanelTextBox orText = new PanelTextBox(new GuiRectangle(0, i * 48 + 50, 28, 18, 0), "OR");
        orText.setColor(PresetColor.TEXT_HIGHLIGHT.getColor());
        orText.setAlignment(1);
        this.addPanel(orText);
    }
}
