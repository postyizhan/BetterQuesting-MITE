package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.ValueFuncIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelEntityPreview;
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
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import net.minecraft.Entity;
import net.minecraft.Minecraft;

/**
 * Entity-interaction task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskInteractEntity} (lines 26-100).
 */
public class PanelTaskInteractEntity extends CanvasMinimum {
    private final TaskInteractEntity task;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelTaskInteractEntity(IGuiRect rect, TaskInteractEntity task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        this.addPanel(new PanelItemSlot(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 14, 32, 32, 0),
            -1,
            ItemSpecResolver.resolveItem(task.targetItem),
            false,
            true));
        this.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, 32, 22, 16, 16, 0),
            PresetIcon.ICON_RIGHT.getTexture()));

        Integer progVal = task.getUsersProgress(viewContext.viewerId());
        int prog = progVal == null ? 0 : progVal;
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, 32, 14, 0),
            prog + "/" + task.required
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));

        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 0, 50, 24, 24, 0), BQSTextures.HAND_LEFT.getTexture()));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 24, 50, 24, 24, 0), BQSTextures.HAND_RIGHT.getTexture()));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 0, 74, 24, 24, 0), BQSTextures.ATK_SYMB.getTexture()));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 24, 74, 24, 24, 0), BQSTextures.USE_SYMB.getTexture()));

        IGuiTexture txTick = new GuiTextureColored(PresetIcon.ICON_TICK.getTexture(), new GuiColorStatic(0xFF00FF00));
        IGuiTexture txCross = new GuiTextureColored(PresetIcon.ICON_CROSS.getTexture(), new GuiColorStatic(0xFFFF0000));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 16, 90, 8, 8, 0), task.onHit ? txTick : txCross));
        this.addPanel(new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 40, 90, 8, 8, 0), task.onInteract ? txTick : txCross));

        Entity target = PanelTaskHunt.createPreviewEntity(task.entityID, task.entityTags);
        if (target != null) {
            this.addPanel(new PanelEntityPreview(
                new GuiTransform(GuiAlign.TOP_LEFT, 48, 0, Math.max(0, initialRect.getWidth() - 48), 96, 0),
                target
            ).setRotationDriven(
                new ValueFuncIO<>(() -> 15F),
                new ValueFuncIO<>(() -> (float) (Minecraft.getSystemTime() % 30000L / 30000D * 360D))));
        } else if (task.entityID != null && !task.entityID.isEmpty()) {
            this.addPanel(new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_LEFT, 52, 22, Math.max(0, initialRect.getWidth() - 52), 16, 0),
                task.entityID
            ).setColor(PresetColor.TEXT_MAIN.getColor()));
        }
        recalcSizes();
    }
}
