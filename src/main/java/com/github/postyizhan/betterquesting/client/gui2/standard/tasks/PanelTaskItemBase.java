package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.EnumChatFormatting;

/**
 * Shared base panel for item/block progress tasks, ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskItemBase} (lines 20-147).
 */
public abstract class PanelTaskItemBase<T extends TaskProgressableBase<int[]>> extends CanvasMinimum {
    protected final T task;
    protected final IGuiRect initialRect;
    protected final QuestViewContext viewContext;

    private final PanelItemSlot[] itemSlots;
    private final PanelTextBox[] textBoxes;
    private final BigItemStack[] stackCache;
    private final String[] oreDictName;
    private int[] progress;
    private boolean isComplete;

    public PanelTaskItemBase(IGuiRect rect, T task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        int count = getItemCount();
        this.itemSlots = new PanelItemSlot[count];
        this.textBoxes = new PanelTextBox[count];
        this.stackCache = new BigItemStack[count];
        this.oreDictName = new String[count];
    }

    protected abstract int getItemCount();

    @Nullable
    protected abstract BigItemStack getItemStack(int index);

    protected abstract String getFallbackName(int index);

    protected abstract int getRequiredAmount(int index);

    @Nullable
    protected abstract String getOreDict(int index);

    protected abstract GuiRectangle createItemSlotRect(int i);

    protected abstract GuiRectangle createTextBoxRect(int i, int width);

    protected abstract void initPanelExtras(int listW);

    protected void itemExtraInfo(int i) {
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int listW = initialRect.getWidth();
        UUID uuid = viewContext.viewerId();
        progress = task.getUsersProgress(uuid);
        isComplete = task.isComplete(uuid);
        initPanelExtras(listW);

        for (int i = 0; i < getItemCount(); i++) {
            BigItemStack stack = getItemStack(i);
            oreDictName[i] = getOreDict(i);

            PanelItemSlot slot = new PanelItemSlot(createItemSlotRect(i), -1, stack, false, true);
            this.addPanel(slot);
            itemSlots[i] = slot;
            stackCache[i] = stack;

            PanelTextBox textBox = new PanelTextBox(createTextBoxRect(i, listW), getRequiredItemText(i));
            textBox.setColor(PresetColor.TEXT_MAIN.getColor());
            this.addPanel(textBox);
            textBoxes[i] = textBox;

            itemExtraInfo(i);
        }

        recalcSizes();
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        for (int i = 0; i < getItemCount(); i++) {
            if (itemSlots[i] == null || textBoxes[i] == null) continue;
            BigItemStack stack = itemSlots[i].getStoredValue();
            if (stack != stackCache[i]) {
                stackCache[i] = stack;
                textBoxes[i].setText(getRequiredItemText(i));
            }
        }
        super.drawPanel(mx, my, partialTick);
    }

    protected String getRequiredItemText(int index) {
        StringBuilder sb = new StringBuilder();
        BigItemStack stack = itemSlots[index] == null ? null : itemSlots[index].getStoredValue();
        sb.append(ItemSpecResolver.displayName(stack, getFallbackName(index)));
        if (oreDictName[index] != null && !oreDictName[index].isEmpty()) {
            sb.append(" (").append(oreDictName[index]).append(')');
        }
        int required = Math.max(0, getRequiredAmount(index));
        int current = (progress != null && index < progress.length) ? progress[index] : 0;
        sb.append('\n').append(current).append('/').append(required).append('\n');
        if (isComplete || current >= required) {
            sb.append(EnumChatFormatting.GREEN)
                .append(QuestTranslation.translate("betterquesting.tooltip.complete"));
        } else {
            sb.append(EnumChatFormatting.RED)
                .append(QuestTranslation.translate("betterquesting.tooltip.incomplete"));
        }
        return sb.toString();
    }
}
