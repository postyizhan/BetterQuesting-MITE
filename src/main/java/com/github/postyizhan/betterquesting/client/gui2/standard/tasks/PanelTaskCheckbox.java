package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.platform.fml.client.StandardChannelClientWiring;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import java.util.Map;
import java.util.UUID;

/**
 * Checkbox task panel ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskCheckbox} (lines 20-65).
 */
public class PanelTaskCheckbox extends CanvasMinimum {
    private final Map.Entry<UUID, IQuest> quest;
    private final int taskId;
    private final TaskCheckbox task;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelTaskCheckbox(
        IGuiRect rect,
        Map.Entry<UUID, IQuest> quest,
        int taskId,
        TaskCheckbox task,
        QuestViewContext viewContext
    ) {
        super(rect);
        this.quest = quest;
        this.taskId = taskId;
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        boolean isComplete = task.isComplete(viewContext.viewerId());
        final UUID questId = quest == null ? null : quest.getKey();
        boolean canClick = !isComplete;
        if (canClick && quest != null && quest.getValue() != null && !viewContext.isEditMode()) {
            IQuest q = quest.getValue();
            UUID viewer = viewContext.viewerId();
            EnumQuestVisibility visibility = q.getProperty(NativeProps.VISIBILITY);
            boolean visible = visibility != EnumQuestVisibility.HIDDEN && visibility != EnumQuestVisibility.COMPLETED;
            boolean accessible = viewContext.isUnlocked(q, viewer)
                || Boolean.TRUE.equals(q.getProperty(NativeProps.LOCKED_PROGRESS));
            boolean submittable = !viewContext.isQuestComplete(questId, q, viewer)
                || (q instanceof QuestInstance qi && qi.canSubmit(viewer));
            canClick = visible && accessible && submittable;
        }

        PanelButton btnCheck = new PanelButton(
            new GuiTransform(GuiAlign.TOP_LEFT, Math.max(0, (initialRect.getWidth() - 32) / 2), 0, 32, 32, 0),
            -1,
            ""
        ) {
            @Override
            public void onButtonClick() {
                if (questId != null && StandardChannelClientWiring.clickCheckbox(questId, taskId).isPresent()) {
                    setIcon(PresetIcon.ICON_TICK.getTexture(), new GuiColorStatic(0xFF00FF00), 4);
                    setActive(false);
                }
            }
        };
        btnCheck.setIcon(
            isComplete ? PresetIcon.ICON_TICK.getTexture() : PresetIcon.ICON_CROSS.getTexture(),
            new GuiColorStatic(isComplete ? 0xFF00FF00 : 0xFFFF0000),
            4);
        btnCheck.setActive(canClick);
        this.addPanel(btnCheck);
        recalcSizes();
    }
}
