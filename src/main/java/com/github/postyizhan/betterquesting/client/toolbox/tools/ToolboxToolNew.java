package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxTabMain;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Places a new 24x24 quest snapped to the current toolbox grid.
 */
public class ToolboxToolNew implements IToolboxTool {
    private CanvasQuestLine gui;
    private PanelButtonQuest nQuest;

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
        this.nQuest = new PanelButtonQuest(new GuiRectangle(0, 0, 24, 24), -1, "", null, gui.getViewContext());
    }

    @Override
    public void refresh(CanvasQuestLine gui) {
        this.gui = gui;
    }

    @Override
    public void drawCanvas(int mx, int my, float partialTick) {
        if (nQuest == null) {
            return;
        }
        int snap = ToolboxTabMain.INSTANCE.getSnapValue();
        nQuest.rect.x = ToolboxTabMain.snapFloor(mx, snap);
        nQuest.rect.y = ToolboxTabMain.snapFloor(my, snap);
        nQuest.drawPanel(mx, my, partialTick);
    }

    @Override
    public void drawOverlay(int mx, int my, float partialTick) {
        ToolboxTabMain.INSTANCE.drawGrid(gui);
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return Collections.emptyList();
    }

    @Override
    public void disableTool() {
        this.nQuest = null;
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        if (gui == null || nQuest == null || click != 0 || !gui.getTransform().contains(mx, my)) {
            return false;
        }

        IQuestLine qLine = gui.getQuestLine();
        if (qLine == null) {
            return false;
        }

        QuestViewContext ctx = gui.getViewContext();
        UUID qID = generateUniqueId(ctx.questDatabase());
        UUID lID = gui.getQuestLineId();

        IQuestLineEntry qe = qLine.get(qID);
        if (qe == null) {
            qe = new QuestLineEntry(nQuest.rect.x, nQuest.rect.y, 24, 24);
            qLine.put(qID, qe);
        } else {
            qe.setPosition(nQuest.rect.x, nQuest.rect.y);
            qe.setSize(24, 24);
        }

        IQuest template = new QuestInstance();
        ctx.createQuests(Collections.singletonMap(qID, template));
        ctx.editChapter(lID, qLine);
        return true;
    }

    public void updatePreviewPosition(int canvasX, int canvasY) {
        if (nQuest == null) {
            return;
        }
        int snap = ToolboxTabMain.INSTANCE.getSnapValue();
        nQuest.rect.x = ToolboxTabMain.snapFloor(canvasX, snap);
        nQuest.rect.y = ToolboxTabMain.snapFloor(canvasY, snap);
    }

    public GuiRectangle getPreviewRect() {
        return nQuest == null ? null : nQuest.rect;
    }

    private static UUID generateUniqueId(IQuestDatabase db) {
        UUID candidate = UUID.randomUUID();
        while (db != null && db.get(candidate) != null) {
            candidate = UUID.randomUUID();
        }
        return candidate;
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
        return false;
    }

    @Override
    public boolean clampScrolling() {
        return false;
    }

    @Override
    public void onSelection(List<PanelButtonQuest> buttons) {
    }

    @Override
    public boolean useSelection() {
        return false;
    }
}
