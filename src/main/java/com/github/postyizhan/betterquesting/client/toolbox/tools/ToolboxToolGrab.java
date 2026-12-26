package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxTabMain;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Picks up and drags selected quest(s) snapped to the grid, with RMB cancel and LMB commit.
 */
public class ToolboxToolGrab implements IToolboxTool {
    private CanvasQuestLine gui;
    private final List<GrabEntry> grabList = new ArrayList<>();

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
        grabList.clear();
    }

    @Override
    public void disableTool() {
        restorePositions();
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
                    tmp.add(new GrabEntry(btn, grab.offX, grab.offY));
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
        updateDrag(mx, my);
    }

    @Override
    public void drawOverlay(int mx, int my, float partialTick) {
        ToolboxTabMain.INSTANCE.drawGrid(gui);
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        if (grabList.isEmpty()) return null;
        for (GrabEntry grab : grabList) {
            if (grab.offX == 0 && grab.offY == 0) {
                List<String> list = new ArrayList<>();
                list.add("X: " + grab.btn.rect.x);
                list.add("Y: " + grab.btn.rect.y);
                return list;
            }
        }
        return Collections.emptyList();
    }

    @Override
    public void onSelection(List<PanelButtonQuest> buttons) {
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        if (gui == null) return false;
        if (click == 1 && !grabList.isEmpty()) {
            restorePositions();
            grabList.clear();
            return true;
        }
        if (click != 0 || !gui.getTransform().contains(mx, my)) {
            return false;
        }

        if (!grabList.isEmpty()) {
            IQuestLine qLine = gui.getQuestLine();
            if (qLine == null) {
                grabList.clear();
                return false;
            }
            UUID lID = gui.getQuestLineId();
            for (GrabEntry grab : grabList) {
                IQuestLineEntry qle = qLine.get(grab.btn.getStoredValue().getKey());
                if (qle != null) {
                    qle.setPosition(grab.btn.rect.x, grab.btn.rect.y);
                }
            }
            gui.getViewContext().editChapter(lID, qLine);
            grabList.clear();
            return true;
        }

        PanelButtonQuest btnClicked = gui.getButtonAt(mx, my);
        if (btnClicked == null) {
            return false;
        }

        if (!PanelToolController.selected.isEmpty()) {
            if (!PanelToolController.selected.contains(btnClicked)) return false;
            for (PanelButtonQuest btn : PanelToolController.selected) {
                grabList.add(new GrabEntry(btn, btn.rect.x - btnClicked.rect.x, btn.rect.y - btnClicked.rect.y));
            }
        } else {
            grabList.add(new GrabEntry(btnClicked, 0, 0));
        }
        return true;
    }

    private void restorePositions() {
        if (gui == null || gui.getQuestLine() == null) return;
        IQuestLine qLine = gui.getQuestLine();
        for (GrabEntry grab : grabList) {
            IQuestLineEntry qle = qLine.get(grab.btn.getStoredValue().getKey());
            if (qle != null) {
                grab.btn.rect.x = qle.getPosX();
                grab.btn.rect.y = qle.getPosY();
            }
        }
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
