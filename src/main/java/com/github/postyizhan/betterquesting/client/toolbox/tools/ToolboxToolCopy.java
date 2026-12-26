package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxTabMain;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Duplicates selected quest(s) with fresh UUIDs and remaps internal prerequisites while preserving
 * {@link IQuest.RequirementType}.
 */
public class ToolboxToolCopy implements IToolboxTool {
    private CanvasQuestLine gui;
    private final List<GrabEntry> grabList = new ArrayList<>();

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
        grabList.clear();
    }

    @Override
    public void disableTool() {
        grabList.clear();
    }

    @Override
    public void refresh(CanvasQuestLine gui) {
        this.gui = gui;
        if (grabList.isEmpty()) {
            return;
        }
        Collection<PanelButtonQuest> pool = PanelToolController.selected.isEmpty()
            ? gui.getQuestButtons()
            : PanelToolController.selected;
        List<GrabEntry> tmp = new ArrayList<>();
        for (GrabEntry grab : grabList) {
            UUID targetId = grab.btn.getStoredValue().getKey();
            for (PanelButtonQuest btn : pool) {
                if (btn.getStoredValue().getKey().equals(targetId)) {
                    GuiRectangle rect = new GuiRectangle(grab.btn.rect);
                    tmp.add(new GrabEntry(
                        new PanelButtonQuest(rect, -1, "", btn.getStoredValue(), gui.getViewContext()),
                        grab.offX, grab.offY));
                    break;
                }
            }
        }
        grabList.clear();
        grabList.addAll(tmp);
    }

    public void updateDrag(int canvasX, int canvasY) {
        if (grabList.isEmpty()) return;
        int snap = Math.max(1, ToolboxTabMain.INSTANCE.getSnapValue());
        int dx = ToolboxTabMain.snapFloor(canvasX, snap);
        int dy = ToolboxTabMain.snapFloor(canvasY, snap);
        for (GrabEntry grab : grabList) {
            grab.btn.rect.x = dx + grab.offX;
            grab.btn.rect.y = dy + grab.offY;
        }
    }

    @Override
    public void drawCanvas(int mx, int my, float partialTick) {
        if (grabList.isEmpty()) return;
        int snap = Math.max(1, ToolboxTabMain.INSTANCE.getSnapValue());
        int dx = ToolboxTabMain.snapFloor(mx, snap);
        int dy = ToolboxTabMain.snapFloor(my, snap);
        for (GrabEntry grab : grabList) {
            grab.btn.rect.x = dx + grab.offX;
            grab.btn.rect.y = dy + grab.offY;
            grab.btn.drawPanel(dx, dy, partialTick);
        }
    }

    @Override
    public void drawOverlay(int mx, int my, float partialTick) {
        if (!grabList.isEmpty()) {
            ToolboxTabMain.INSTANCE.drawGrid(gui);
        }
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return grabList.isEmpty() ? null : Collections.emptyList();
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        if (gui == null) return false;
        if (click == 1 && !grabList.isEmpty()) {
            grabList.clear();
            return true;
        }
        if (click != 0 || !gui.getTransform().contains(mx, my)) {
            return false;
        }

        if (grabList.isEmpty()) {
            PanelButtonQuest btnClicked = gui.getButtonAt(mx, my);
            if (btnClicked == null) return false;
            QuestViewContext ctx = gui.getViewContext();
            if (!PanelToolController.selected.isEmpty()) {
                if (!PanelToolController.selected.contains(btnClicked)) return false;
                for (PanelButtonQuest btn : PanelToolController.selected) {
                    GuiRectangle rect = new GuiRectangle(btn.rect);
                    grabList.add(new GrabEntry(
                        new PanelButtonQuest(rect, -1, "", btn.getStoredValue(), ctx),
                        rect.x - btnClicked.rect.x,
                        rect.y - btnClicked.rect.y));
                }
            } else {
                grabList.add(new GrabEntry(
                    new PanelButtonQuest(new GuiRectangle(btnClicked.rect), -1, "", btnClicked.getStoredValue(), ctx),
                    0, 0));
            }
            return true;
        }

        IQuestLine questLine = gui.getQuestLine();
        if (questLine == null) {
            grabList.clear();
            return false;
        }
        QuestViewContext ctx = gui.getViewContext();
        UUID questLineId = gui.getQuestLineId();

        List<UUID> newIDs = new ArrayList<>(generateNewIDs(ctx.questDatabase(), grabList.size()));
        Map<UUID, UUID> remappedIDs = new HashMap<>(grabList.size());
        for (int i = 0; i < grabList.size(); i++) {
            remappedIDs.put(grabList.get(i).btn.getStoredValue().getKey(), newIDs.get(i));
        }

        Map<UUID, IQuest> questsToCreate = new HashMap<>();
        for (int i = 0; i < grabList.size(); i++) {
            GrabEntry grab = grabList.get(i);
            IQuest quest = grab.btn.getStoredValue().getValue();
            UUID newQuestId = newIDs.get(i);

            questLine.put(newQuestId,
                new QuestLineEntry(grab.btn.rect.x, grab.btn.rect.y, grab.btn.rect.w, grab.btn.rect.h));

            Set<UUID> reqsCopy = new HashSet<>(quest.getRequirements());
            boolean hasReqsChanged = false;
            for (Map.Entry<UUID, UUID> entry : remappedIDs.entrySet()) {
                if (reqsCopy.remove(entry.getKey())) {
                    reqsCopy.add(entry.getValue());
                    hasReqsChanged = true;
                }
            }

            IQuest questCopy = new QuestInstance();
            questCopy.readFromNBT(quest.writeToNBT(new NBTTagCompound()));
            if (hasReqsChanged) {
                questCopy.setRequirements(reqsCopy);
                for (UUID oldId : quest.getRequirements()) {
                    UUID newId = remappedIDs.get(oldId);
                    if (newId != null) {
                        questCopy.setRequirementType(newId, quest.getRequirementType(oldId));
                    }
                }
            }
            questsToCreate.put(newQuestId, questCopy);
        }

        grabList.clear();
        ctx.createQuests(questsToCreate);
        ctx.editChapter(questLineId, questLine);
        return true;
    }

    private static Set<UUID> generateNewIDs(IQuestDatabase db, int count) {
        Set<UUID> newIds = new HashSet<>();
        while (newIds.size() < count) {
            UUID candidate = UUID.randomUUID();
            if (db == null || db.get(candidate) == null) {
                newIds.add(candidate);
            }
        }
        return newIds;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        return false;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        return false;
    }

    @Override
    public boolean onKeyPressed(char c, int keyCode) {
        return !grabList.isEmpty();
    }

    @Override
    public boolean clampScrolling() {
        return grabList.isEmpty();
    }

    @Override
    public void onSelection(List<PanelButtonQuest> buttons) {
    }

    @Override
    public boolean useSelection() {
        return grabList.isEmpty();
    }

    private static final class GrabEntry {
        private final PanelButtonQuest btn;
        private final int offX;
        private final int offY;

        private GrabEntry(PanelButtonQuest btn, int offX, int offY) {
            this.btn = btn;
            this.offX = offX;
            this.offY = offY;
        }
    }
}
