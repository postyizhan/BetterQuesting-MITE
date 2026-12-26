package com.github.postyizhan.betterquesting.client.gui2.inventory;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiContainerCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.platform.fml.ContainerSubmitStation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.GuiScreen;

/**
 * Container-backed Submit Station screen ported from upstream
 * {@code betterquesting.client.gui2.inventory.GuiSubmitStation} (lines 42-351).
 */
public class GuiSubmitStation extends GuiContainerCanvas implements INeedsRefresh {
    private final ContainerSubmitStation station;
    private final SubmitStationViewContext context;

    private final List<Map.Entry<UUID, IQuest>> quests = new ArrayList<>();
    private final List<DBEntry<ITask>> tasks = new ArrayList<>();
    private int selQuest = 0;
    private int selTask = 0;

    private CanvasTextured bgCan;
    private PanelTextBox txtQstTitle;
    private PanelTextBox txtTskTitle;
    private PanelButton btnQstLeft;
    private PanelButton btnQstRight;
    private PanelButton btnTskLeft;
    private PanelButton btnTskRight;
    private PanelButton btnSet;
    private PanelButton btnRem;
    private CanvasEmpty taskPreviewContainer;
    private IGuiPanel taskPreviewPanel;

    public GuiSubmitStation(GuiScreen parent, ContainerSubmitStation station) {
        this(parent, station, SubmitStationViewContext.live());
    }

    public GuiSubmitStation(GuiScreen parent, ContainerSubmitStation station, SubmitStationViewContext context) {
        super(parent, station);
        this.station = station;
        this.context = context != null ? context : SubmitStationViewContext.live();
    }

    @Override
    public void refreshGui() {
        if (bgCan == null) return;
        filterQuests();
        refreshTaskPanel();
    }

    @Override
    public void initPanel() {
        super.initPanel();

        bgCan = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(bgCan);

        bgCan.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.submit_station")
        ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor()));

        bgCan.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.done")
        ).setClickAction(b -> {
            if (this.mc != null && this.mc.thePlayer != null) {
                this.mc.thePlayer.closeScreen();
            }
        }));

        // Left half: slot framing and dynamic repositioning matching upstream GuiSubmitStation.java:214-245
        int invX = Math.max(16, (this.xSize - 32) / 4 + 16 - 81);
        int invY = Math.max(32, (this.ySize - 32) / 2 + 16 - 49);
        layoutInventorySlots(invX, invY);

        // Right half: quest/task selectors, Setup/Reset controls, and task preview panel
        btnQstLeft = new PanelButton(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 0F), 8, 32, 16, 16, 0),
            1,
            "");
        btnQstLeft.setIcon(PresetIcon.ICON_LEFT.getTexture());
        btnQstLeft.setClickAction(b -> {
            if (!quests.isEmpty()) {
                selQuest = Math.floorMod(selQuest - 1, quests.size());
                selTask = 0;
                refreshTaskPanel();
            }
        });
        bgCan.addPanel(btnQstLeft);

        btnQstRight = new PanelButton(
            new GuiTransform(new GuiAnchor(1F, 0F, 1F, 0F), -32, 32, 16, 16, 0),
            2,
            "");
        btnQstRight.setIcon(PresetIcon.ICON_RIGHT.getTexture());
        btnQstRight.setClickAction(b -> {
            if (!quests.isEmpty()) {
                selQuest = Math.floorMod(selQuest + 1, quests.size());
                selTask = 0;
                refreshTaskPanel();
            }
        });
        bgCan.addPanel(btnQstRight);

        txtQstTitle = new PanelTextBox(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(28, 36, 36, -48), 0),
            ""
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor());
        bgCan.addPanel(txtQstTitle);

        btnTskLeft = new PanelButton(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 0F), 8, 48, 16, 16, 0),
            3,
            "");
        btnTskLeft.setIcon(PresetIcon.ICON_LEFT.getTexture());
        btnTskLeft.setClickAction(b -> {
            if (!tasks.isEmpty()) {
                selTask = Math.floorMod(selTask - 1, tasks.size());
                refreshTaskPanel();
            }
        });
        bgCan.addPanel(btnTskLeft);

        btnTskRight = new PanelButton(
            new GuiTransform(new GuiAnchor(1F, 0F, 1F, 0F), -32, 48, 16, 16, 0),
            4,
            "");
        btnTskRight.setIcon(PresetIcon.ICON_RIGHT.getTexture());
        btnTskRight.setClickAction(b -> {
            if (!tasks.isEmpty()) {
                selTask = Math.floorMod(selTask + 1, tasks.size());
                refreshTaskPanel();
            }
        });
        bgCan.addPanel(btnTskRight);

        txtTskTitle = new PanelTextBox(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(28, 52, 36, -64), 0),
            ""
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor());
        bgCan.addPanel(txtTskTitle);

        btnSet = new PanelButton(
            new GuiTransform(new GuiAnchor(0.75F, 0F, 0.75F, 0F), -16, 64, 16, 16, 0),
            5,
            "");
        btnSet.setIcon(PresetIcon.ICON_TICK.getTexture(), new GuiColorStatic(0xFF00FF00), 0);
        btnSet.setClickAction(b -> submitSetup());
        bgCan.addPanel(btnSet);

        btnRem = new PanelButton(
            new GuiTransform(new GuiAnchor(0.75F, 0F, 0.75F, 0F), 0, 64, 16, 16, 0),
            6,
            "");
        btnRem.setIcon(PresetIcon.ICON_CROSS.getTexture(), new GuiColorStatic(0xFFFF0000), 0);
        btnRem.setClickAction(b -> submitReset());
        bgCan.addPanel(btnRem);

        taskPreviewContainer = new CanvasEmpty(
            new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 88, 16, 24), 0));
        bgCan.addPanel(taskPreviewContainer);

        filterQuests();
        refreshTaskPanel();
    }

    private void layoutInventorySlots(int invX, int invY) {
        station.moveSubmitSlot(invX + 55, invY + 1);
        station.moveReturnSlot(invX + 91, invY + 1);
        station.moveInventorySlots(invX + 1, invY + 23);

        bgCan.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, invX + 54, invY, 18, 18, 0),
            PresetTexture.ITEM_FRAME.getTexture()));
        bgCan.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, invX + 72, invY + 1, 16, 16, 0),
            PresetIcon.ICON_RIGHT.getTexture()));
        bgCan.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, invX + 90, invY, 18, 18, 0),
            PresetTexture.ITEM_FRAME.getTexture()));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                bgCan.addPanel(new PanelGeneric(
                    new GuiTransform(GuiAlign.TOP_LEFT, invX + col * 18, invY + 22 + row * 18, 18, 18, 0),
                    PresetTexture.ITEM_FRAME.getTexture()));
            }
        }
        for (int col = 0; col < 9; col++) {
            bgCan.addPanel(new PanelGeneric(
                new GuiTransform(GuiAlign.TOP_LEFT, invX + col * 18, invY + 80, 18, 18, 0),
                PresetTexture.ITEM_FRAME.getTexture()));
        }
    }

    private void filterQuests() {
        UUID prevQuestId = (!quests.isEmpty() && selQuest >= 0 && selQuest < quests.size())
            ? quests.get(selQuest).getKey() : null;
        quests.clear();

        QuestViewContext qctx = context.questContext();
        IQuestDatabase db = qctx.questDatabase();
        UUID viewer = qctx.viewerId();

        for (Map.Entry<UUID, IQuest> entry : db.entrySet()) {
            IQuest quest = entry.getValue();
            if (quest == null || !hasRetrievalTask(quest)) continue;
            if (viewer != null && !qctx.isUnlocked(quest, viewer)) continue;
            if (viewer != null && qctx.isQuestComplete(entry.getKey(), quest, viewer)) continue;
            quests.add(entry);
        }

        if (prevQuestId != null) {
            for (int i = 0; i < quests.size(); i++) {
                if (prevQuestId.equals(quests.get(i).getKey())) {
                    selQuest = i;
                    return;
                }
            }
        }
        selQuest = Math.max(0, Math.min(selQuest, Math.max(0, quests.size() - 1)));
    }

    public static boolean hasRetrievalTask(IQuest quest) {
        for (DBEntry<ITask> entry : quest.getTasks().getEntries()) {
            if (entry.getValue() instanceof TaskRetrieval) {
                return true;
            }
        }
        return false;
    }

    private void refreshTaskPanel() {
        if (taskPreviewContainer != null) {
            taskPreviewContainer.resetCanvas();
            taskPreviewPanel = null;
        }
        tasks.clear();

        boolean bound = station.isBound() && station.questId() != null && station.taskId() >= 0;
        Map.Entry<UUID, IQuest> curQuestEntry = null;
        DBEntry<ITask> curTaskEntry = null;

        if (bound) {
            IQuestDatabase db = context.questContext().questDatabase();
            IQuest boundQuest = db.get(station.questId());
            if (boundQuest != null) {
                curQuestEntry = new AbstractMap.SimpleImmutableEntry<>(station.questId(), boundQuest);
                ITask boundTask = boundQuest.getTasks().getValue(station.taskId());
                if (boundTask != null) {
                    curTaskEntry = new DBEntry<>(station.taskId(), boundTask);
                    tasks.add(curTaskEntry);
                }
            }
            if (btnQstLeft != null) btnQstLeft.setActive(false);
            if (btnQstRight != null) btnQstRight.setActive(false);
            if (btnTskLeft != null) btnTskLeft.setActive(false);
            if (btnTskRight != null) btnTskRight.setActive(false);
            if (btnSet != null) btnSet.setActive(false);
            if (btnRem != null) btnRem.setActive(true);
        } else {
            if (!quests.isEmpty()) {
                selQuest = Math.max(0, Math.min(selQuest, quests.size() - 1));
                curQuestEntry = quests.get(selQuest);
                for (DBEntry<ITask> entry : curQuestEntry.getValue().getTasks().getEntries()) {
                    if (entry.getValue() instanceof TaskRetrieval) {
                        tasks.add(entry);
                    }
                }
                if (!tasks.isEmpty()) {
                    selTask = Math.max(0, Math.min(selTask, tasks.size() - 1));
                    curTaskEntry = tasks.get(selTask);
                }
            }
            boolean multiQuest = quests.size() > 1;
            boolean multiTask = tasks.size() > 1;
            if (btnQstLeft != null) btnQstLeft.setActive(multiQuest);
            if (btnQstRight != null) btnQstRight.setActive(multiQuest);
            if (btnTskLeft != null) btnTskLeft.setActive(multiTask);
            if (btnTskRight != null) btnTskRight.setActive(multiTask);
            if (btnSet != null) {
                btnSet.setActive(curQuestEntry != null && curTaskEntry != null
                    && curTaskEntry.getValue() instanceof TaskRetrieval);
            }
            if (btnRem != null) btnRem.setActive(false);
        }

        if (txtQstTitle != null) {
            if (curQuestEntry != null) {
                txtQstTitle.setText(QuestTranslation.translate(
                    curQuestEntry.getValue().getProperty(NativeProps.NAME)));
            } else if (bound) {
                txtQstTitle.setText(station.questId().toString());
            } else {
                txtQstTitle.setText(QuestTranslation.translate("betterquesting.submit_station.unbound"));
            }
        }
        if (txtTskTitle != null) {
            if (curTaskEntry != null) {
                txtTskTitle.setText(QuestTranslation.translate(curTaskEntry.getValue().getUnlocalisedName()));
            } else {
                txtTskTitle.setText("");
            }
        }

        if (taskPreviewContainer != null && curQuestEntry != null && curTaskEntry != null) {
            IGuiPanel panel = context.createTaskPanel(
                new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
                curQuestEntry,
                curTaskEntry.getID(),
                curTaskEntry.getValue());
            if (panel != null) {
                taskPreviewPanel = panel;
                taskPreviewContainer.addPanel(panel);
            }
        }
    }

    private void submitSetup() {
        if (station.isBound() || quests.isEmpty() || tasks.isEmpty()) return;
        Map.Entry<UUID, IQuest> questEntry = quests.get(selQuest);
        DBEntry<ITask> taskEntry = tasks.get(selTask);
        if (!(taskEntry.getValue() instanceof TaskRetrieval)) return;
        context.sendSetup(station.stationX(), station.stationY(), station.stationZ(),
            questEntry.getKey(), taskEntry.getID());
    }

    private void submitReset() {
        if (!station.isBound()) return;
        context.sendReset(station.stationX(), station.stationY(), station.stationZ());
    }

    public PanelButton getQuestLeftButton() {
        return btnQstLeft;
    }

    public PanelButton getQuestRightButton() {
        return btnQstRight;
    }

    public PanelButton getTaskLeftButton() {
        return btnTskLeft;
    }

    public PanelButton getTaskRightButton() {
        return btnTskRight;
    }

    public PanelButton getSetupButton() {
        return btnSet;
    }

    public PanelButton getResetButton() {
        return btnRem;
    }

    public PanelTextBox getQuestTitleBox() {
        return txtQstTitle;
    }

    public PanelTextBox getTaskTitleBox() {
        return txtTskTitle;
    }

    public IGuiPanel getTaskPreviewPanel() {
        return taskPreviewPanel;
    }

    public List<Map.Entry<UUID, IQuest>> getFilteredQuests() {
        return List.copyOf(quests);
    }
}
