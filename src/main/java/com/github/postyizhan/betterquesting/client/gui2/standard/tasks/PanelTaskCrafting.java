package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.GuiTextureColored;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;

/**
 * Crafting task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskCrafting} (lines 16-61).
 */
public class PanelTaskCrafting extends PanelTaskItemBase<TaskCrafting> {
    public PanelTaskCrafting(IGuiRect rect, TaskCrafting task, QuestViewContext viewContext) {
        super(rect, task, viewContext);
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
        return new GuiRectangle(0, i * 28 + 24, 28, 28, 0);
    }

    @Override
    protected GuiRectangle createTextBoxRect(int i, int width) {
        return new GuiRectangle(36, i * 28 + 24, Math.max(0, width - 36), 28, 0);
    }

    @Override
    protected void initPanelExtras(int listW) {
        IGuiTexture txTick = new GuiTextureColored(PresetIcon.ICON_TICK.getTexture(), new GuiColorStatic(0xFF00FF00));
        IGuiTexture txCross = new GuiTextureColored(PresetIcon.ICON_CROSS.getTexture(), new GuiColorStatic(0xFFFF0000));

        BigItemStack bench = ItemSpecResolver.workbenchIcon();
        if (bench != null) {
            this.addPanel(new PanelGeneric(new GuiRectangle(0, 0, 16, 16, 0), new ItemTexture(bench)));
        }
        this.addPanel(new PanelGeneric(new GuiRectangle(10, 10, 6, 6, 0), task.allowCraft ? txTick : txCross));

        BigItemStack furnace = ItemSpecResolver.furnaceIcon();
        if (furnace != null) {
            this.addPanel(new PanelGeneric(new GuiRectangle(24, 0, 16, 16, 0), new ItemTexture(furnace)));
        }
        this.addPanel(new PanelGeneric(new GuiRectangle(34, 10, 6, 6, 0), task.allowSmelt ? txTick : txCross));

        BigItemStack anvil = ItemSpecResolver.anvilIcon();
        if (anvil != null) {
            this.addPanel(new PanelGeneric(new GuiRectangle(48, 0, 16, 16, 0), new ItemTexture(anvil)));
        }
        this.addPanel(new PanelGeneric(new GuiRectangle(58, 10, 6, 6, 0), task.allowAnvil ? txTick : txCross));
    }
}
