package com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterNumber;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.ValueFuncIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelEntityPreview;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.NbtEditorHelpers;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityListAccessor;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import java.util.Collections;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.EntityZombie;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;
import org.lwjgl.input.Keyboard;

/**
 * Hunt task editor ported from upstream {@code bq_standard.client.gui.editors.tasks.GuiEditTaskHunt}.
 */
public class GuiEditTaskHunt extends GuiScreenCanvas implements IVolatileScreen {
    private final UUID questId;
    private final IQuest quest;
    private final TaskHunt task;
    private NBTTagCompound initialSnapshot;
    private final QuestViewContext viewContext;
    private PanelTextField<Integer> amountField;

    public GuiEditTaskHunt(GuiScreen parent, UUID questId, IQuest quest, TaskHunt task) {
        this(parent, questId, quest, task, QuestViewContext.live());
    }

    public GuiEditTaskHunt(GuiScreen parent, UUID questId, IQuest quest, TaskHunt task,
        @Nullable QuestViewContext viewContext) {
        super(parent);
        this.questId = questId;
        this.quest = quest;
        this.task = task;
        this.initialSnapshot = task != null ? (NBTTagCompound) task.writeToNBT(new NBTTagCompound()).copy() : null;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.setVolatile(true);
    }

    @Override
    protected void onConfirmedDiscard() {
        if (task != null && initialSnapshot != null) {
            task.readFromNBT((NBTTagCompound) initialSnapshot.copy());
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }

        CanvasTextured cvBackground = new CanvasTextured(new GuiTransform(), PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(16, 16, 16, -32), 0),
            QuestTranslation.translate("bq_standard.title.edit_hunt"))
            .setAlignment(1)
            .setColor(PresetColor.TEXT_HEADER.getColor()));

        final Entity target = createPreviewEntity(task.idName, task.ignoreNBT ? null : task.targetTags);
        this.addPanel(new PanelEntityPreview(
            new GuiTransform(GuiAlign.HALF_TOP, new GuiPadding(16, 32, 16, 0), 0),
            target)
            .setRotationDriven(
                new ValueFuncIO<>(() -> 15F),
                new ValueFuncIO<>(() -> (float) (Minecraft.getSystemTime() % 30000L / 30000D * 360D))));

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 4, 96, 12, 0),
            QuestTranslation.translate("bq_standard.gui.amount"))
            .setAlignment(2)
            .setColor(PresetColor.TEXT_MAIN.getColor()));

        amountField = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, 0, 0, 100, 16, 0),
            Integer.toString(Math.max(1, task.required)),
            FieldFilterNumber.INT);
        amountField.setCallback(value -> {
            int raw = value == null ? 1 : value;
            int clamped = Math.max(1, raw);
            if (clamped != raw) {
                amountField.setText(Integer.toString(clamped));
            }
            task.required = clamped;
        });
        cvBackground.addPanel(amountField);

        final GuiScreen screenRef = this;
        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 16, 200, 16, 0),
            -1,
            QuestTranslation.translate("bq_standard.btn.select_mob")) {
            @Override
            public void onButtonClick() {
                GuiScreen picker = ThemeRegistry.INSTANCE.getGui(
                    PresetGUIs.EDIT_ENTITY,
                    new GArgsCallback<>(screenRef, target, value -> {
                        Minecraft client = mc != null ? mc : Minecraft.getMinecraft();
                        Entity tmp = value != null
                            ? value
                            : (client != null && client.theWorld != null ? new EntityZombie(client.theWorld) : null);
                        if (tmp != null) {
                            String res = EntityList.getEntityString(tmp);
                            task.idName = res != null ? res : TaskHunt.DEFAULT_ID_NAME;
                            task.targetTags = new NBTTagCompound();
                            NbtEditorHelpers.entityToNbt(tmp, task.targetTags);
                        } else {
                            task.idName = TaskHunt.DEFAULT_ID_NAME;
                            task.targetTags = new NBTTagCompound();
                        }
                        sendChanges();
                    }));
                if (picker != null) {
                    openScreen(picker);
                }
            }
        });

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 32, 200, 16, 0),
            -1,
            QuestTranslation.translate("betterquesting.btn.advanced")) {
            @Override
            public void onButtonClick() {
                GuiScreen nbtEditor = ThemeRegistry.INSTANCE.getGui(
                    PresetGUIs.EDIT_NBT,
                    new GArgsNBT<>(
                        screenRef,
                        task.writeToNBT(new NBTTagCompound()),
                        value -> {
                            if (value instanceof NBTTagCompound compound) {
                                task.readFromNBT(compound);
                                sendChanges();
                            }
                        },
                        null));
                if (nbtEditor != null) {
                    openScreen(nbtEditor);
                }
            }
        });

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            -1,
            QuestTranslation.translate("gui.done")) {
            @Override
            public void onButtonClick() {
                sendChanges();
                openScreen(parent);
            }
        });
    }

    public PanelTextField<Integer> getAmountField() {
        return amountField;
    }

    public void sendChanges() {
        if (questId != null && quest != null) {
            viewContext.editQuests(Collections.singletonMap(questId, quest));
        }
        if (task != null) {
            initialSnapshot = (NBTTagCompound) task.writeToNBT(new NBTTagCompound()).copy();
        }
    }

    @Nullable
    static Entity createPreviewEntity(@Nullable String entityId, @Nullable NBTTagCompound tags) {
        if (entityId == null || entityId.isEmpty()) {
            return null;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.theWorld == null) {
                return null;
            }
            if (!EntityListAccessor.bq$getStringToClassMapping().containsKey(entityId)) {
                return null;
            }
            Entity entity = EntityList.createEntityByName(entityId, mc.theWorld);
            if (entity != null && tags != null) {
                NBTTagCompound previewTags = mc.theWorld.isRemote
                    ? NbtEditorHelpers.copyWithoutEntityUuid(tags)
                    : (NBTTagCompound) tags.copy();
                entity.readFromNBT(previewTags);
            }
            return entity;
        } catch (RuntimeException | LinkageError | AssertionError ignored) {
            return null;
        }
    }
}
