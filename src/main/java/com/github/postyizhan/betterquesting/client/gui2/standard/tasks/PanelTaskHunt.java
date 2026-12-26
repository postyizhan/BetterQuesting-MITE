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
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.NbtEditorHelpers;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityListAccessor;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;

/**
 * Hunt task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskHunt} (lines 19-61).
 */
public class PanelTaskHunt extends CanvasMinimum {
    private final TaskHunt task;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelTaskHunt(IGuiRect rect, TaskHunt task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        Entity target = createPreviewEntity(task.idName, task.ignoreNBT ? null : task.targetTags);
        Integer prog = task.getUsersProgress(viewContext.viewerId());
        int progress = prog == null ? 0 : prog;
        String tnm = safeEntityName(target, task.idName);

        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, 0, 0, width, 12, 0),
            QuestTranslation.translate("bq_standard.gui.kill", tnm) + " " + progress + "/" + task.required
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));

        if (target != null) {
            this.addPanel(new PanelEntityPreview(new GuiTransform(GuiAlign.TOP_LEFT, 0, 16, width, 64, 0), target)
                .setRotationDriven(
                    new ValueFuncIO<>(() -> 15F),
                    new ValueFuncIO<>(() -> (float) (Minecraft.getSystemTime() % 30000L / 30000D * 360D))));
        }
        recalcSizes();
    }

    static String safeEntityName(@Nullable Entity target, @Nullable String fallbackId) {
        if (target != null) {
            try {
                String name = target.getTranslatedEntityName();
                if (name != null && !name.isEmpty()) return name;
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        return fallbackId == null ? "?" : fallbackId;
    }

    @Nullable
    static Entity createPreviewEntity(@Nullable String entityId, @Nullable NBTTagCompound tags) {
        if (entityId == null || entityId.isEmpty()) return null;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.theWorld == null) return null;
            if (!EntityListAccessor.bq$getStringToClassMapping().containsKey(entityId)) return null;
            Entity entity = EntityList.createEntityByName(entityId, mc.theWorld);
            if (entity != null && tags != null) {
                NBTTagCompound previewTags = mc.theWorld.isRemote
                    ? NbtEditorHelpers.copyWithoutEntityUuid(tags)
                    : (NBTTagCompound) tags.copy();
                entity.readFromNBT(previewTags);
            }
            return entity;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }
}
