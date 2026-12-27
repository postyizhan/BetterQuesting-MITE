package com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterNumber;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.ScoreOperation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import java.util.Collections;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import org.lwjgl.input.Keyboard;

/**
 * Scoreboard task editor ported from upstream
 * {@code bq_standard.client.gui.editors.tasks.GuiEditTaskScoreboard}.
 */
public class GuiEditTaskScoreboard extends GuiScreenCanvas implements IVolatileScreen {
    private final UUID questId;
    private final IQuest quest;
    private final TaskScoreboard task;
    private NBTTagCompound initialSnapshot;
    private final QuestViewContext viewContext;
    private PanelTextField<String> dispField;
    private PanelTextField<String> nameField;
    private PanelTextField<Integer> targetField;
    private PanelButtonStorage<ScoreOperation> operationButton;

    public GuiEditTaskScoreboard(GuiScreen parent, UUID questId, IQuest quest, TaskScoreboard task) {
        this(parent, questId, quest, task, QuestViewContext.live());
    }

    public GuiEditTaskScoreboard(GuiScreen parent, UUID questId, IQuest quest, TaskScoreboard task,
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
            QuestTranslation.translate("bq_standard.title.edit_scoreboard"))
            .setAlignment(1)
            .setColor(PresetColor.TEXT_HEADER.getColor()));

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -28, 50, 12, 0),
            QuestTranslation.translate("betterquesting.gui.name"))
            .setColor(PresetColor.TEXT_MAIN.getColor()));
        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -12, 50, 12, 0),
            "ID")
            .setColor(PresetColor.TEXT_MAIN.getColor()));

        dispField = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -50, -32, 150, 16, 0),
            task.scoreDisp == null ? "" : task.scoreDisp,
            FieldFilterString.INSTANCE);
        dispField.setCallback(value -> task.scoreDisp = value == null ? "" : value);
        cvBackground.addPanel(dispField);

        nameField = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -50, -16, 150, 16, 0),
            task.scoreName == null ? "" : task.scoreName,
            FieldFilterString.INSTANCE);
        nameField.setCallback(value -> task.scoreName = value == null ? "" : value);
        cvBackground.addPanel(nameField);

        ScoreOperation currentOp = task.operation == null ? ScoreOperation.MORE_OR_EQUAL : task.operation;
        operationButton = new PanelButtonStorage<>(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 0, 50, 16, 0),
            -1,
            currentOp.getText(),
            currentOp) {
            @Override
            public void onButtonClick() {
                cycleOperation();
            }
        };
        cvBackground.addPanel(operationButton);

        targetField = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -50, 0, 150, 16, 0),
            Integer.toString(task.target),
            FieldFilterNumber.INT);
        targetField.setCallback(value -> task.target = value == null ? 0 : value);
        cvBackground.addPanel(targetField);

        final GuiScreen screenRef = this;
        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 16, 200, 16, 0),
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
            QuestTranslation.translate("gui.back")) {
            @Override
            public void onButtonClick() {
                sendChanges();
                openScreen(parent);
            }
        });
    }

    public ScoreOperation cycleOperation() {
        ScoreOperation[] values = ScoreOperation.values();
        ScoreOperation current = task.operation == null ? ScoreOperation.MORE_OR_EQUAL : task.operation;
        ScoreOperation next = values[(current.ordinal() + 1) % values.length];
        task.operation = next;
        if (operationButton != null) {
            operationButton.setStoredValue(next);
            operationButton.setText(next.getText());
        }
        return next;
    }

    public PanelTextField<String> getDispField() {
        return dispField;
    }

    public PanelTextField<String> getNameField() {
        return nameField;
    }

    public PanelTextField<Integer> getTargetField() {
        return targetField;
    }

    public PanelButtonStorage<ScoreOperation> getOperationButton() {
        return operationButton;
    }

    public void sendChanges() {
        if (questId != null && quest != null) {
            viewContext.editQuests(Collections.singletonMap(questId, quest));
        }
        if (task != null) {
            initialSnapshot = (NBTTagCompound) task.writeToNBT(new NBTTagCompound()).copy();
        }
    }
}
