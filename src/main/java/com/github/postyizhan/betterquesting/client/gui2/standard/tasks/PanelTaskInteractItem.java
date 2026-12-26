package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.GuiTextureColored;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.client.gui2.standard.BQSTextures;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;

/**
 * Item/block interaction task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskInteractItem} (lines 22-101).
 */
public class PanelTaskInteractItem extends CanvasMinimum {
    private final TaskInteractItem task;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelTaskInteractItem(IGuiRect rect, TaskInteractItem task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int centerWidth = initialRect.getWidth() / 2;

        this.addPanel(new PanelItemSlot(
            new GuiTransform(GuiAlign.TOP_LEFT, centerWidth - 48, 0, 32, 32, 0),
            -1,
            ItemSpecResolver.resolveItem(task.targetItem),
            false,
            true));
        this.addPanel(new PanelItemSlot(
            new GuiTransform(GuiAlign.TOP_LEFT, centerWidth + 16, 0, 32, 32, 0),
            -1,
            ItemSpecResolver.resolveBlock(task.targetBlock),
            false,
            true));

        this.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, centerWidth - 8, 0, 16, 16, 0),
            PresetIcon.ICON_RIGHT.getTexture()));

        Integer progVal = task.getUsersProgress(viewContext.viewerId());
        int prog = progVal == null ? 0 : progVal;
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, centerWidth - 16, 18, 32, 14, 0),
            prog + "/" + task.required
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));

        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, centerWidth - 48, 40, 24, 24, 0), BQSTextures.HAND_LEFT.getTexture()));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, centerWidth - 24, 40, 24, 24, 0), BQSTextures.HAND_RIGHT.getTexture()));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, centerWidth, 40, 24, 24, 0), BQSTextures.ATK_SYMB.getTexture()));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, centerWidth + 24, 40, 24, 24, 0), BQSTextures.USE_SYMB.getTexture()));

        IGuiTexture txTick = new GuiTextureColored(PresetIcon.ICON_TICK.getTexture(), new GuiColorStatic(0xFF00FF00));
        IGuiTexture txCross = new GuiTextureColored(PresetIcon.ICON_CROSS.getTexture(), new GuiColorStatic(0xFFFF0000));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, centerWidth + 16, 56, 8, 8, 0), task.onHit ? txTick : txCross));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, centerWidth + 40, 56, 8, 8, 0), task.onInteract ? txTick : txCross));
        recalcSizes();
    }
}
