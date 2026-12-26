package com.github.postyizhan.betterquesting.client.toolbox;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.toolbox.IToolTab;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;

/**
 * Primary designer toolbox tab holding snap settings and the 12 core quest editing tools.
 */
public class ToolboxTabMain implements IToolTab {
    public static final ToolboxTabMain INSTANCE = new ToolboxTabMain();

    private static final int[] SNAPS = new int[] { 1, 4, 6, 8, 12, 16, 24, 32 };
    private static final int DEFAULT_SNAP_INDEX = 4;

    private int dragSnap = DEFAULT_SNAP_INDEX;

    @Override
    public String getUnlocalisedName() {
        return "betterquesting.toolbox.tab.main";
    }

    @Override
    public IGuiPanel getTabGui(IGuiRect rect, CanvasQuestLine cvQuestLine, PanelToolController toolController) {
        return new PanelTabMain(rect, cvQuestLine, toolController);
    }

    public void toggleSnap() {
        dragSnap = (dragSnap + 1) % SNAPS.length;
    }

    public int getSnapValue() {
        return SNAPS[dragSnap % SNAPS.length];
    }

    public int getSnapIndex() {
        return dragSnap;
    }

    public void setSnapIndex(int index) {
        this.dragSnap = ((index % SNAPS.length) + SNAPS.length) % SNAPS.length;
    }

    public void resetSnap() {
        this.dragSnap = DEFAULT_SNAP_INDEX;
    }

    public static int snapFloor(int value, int snap) {
        int safe = Math.max(1, snap);
        int mod = ((value % safe) + safe) % safe;
        return value - mod;
    }

    public static int snapNearest(int value, int snap) {
        int safe = Math.max(1, snap);
        return snapFloor(value + safe / 2, safe);
    }

    public void drawGrid(CanvasQuestLine ui) {
        if (ui == null || getSnapValue() <= 1) return;

        float zs = ui.getZoom();
        int snap = getSnapValue();

        float offX = -ui.getScrollX();
        offX = ((offX % snap + snap) % snap) * zs;
        int midX = Math.floorDiv(-ui.getScrollX(), snap);

        float offY = -ui.getScrollY();
        offY = ((offY % snap + snap) % snap) * zs;
        int midY = Math.floorDiv(-ui.getScrollY(), snap);

        int x = ui.getTransform().getX();
        int y = ui.getTransform().getY();
        int width = ui.getTransform().getWidth();
        int height = ui.getTransform().getHeight();
        int divX = (int) Math.ceil((width - offX) / (zs * snap));
        int divY = (int) Math.ceil((height - offY) / (zs * snap));

        IGuiColor gMinor = PresetColor.GRID_MINOR.getColor();
        IGuiColor gMajor = PresetColor.GRID_MAJOR.getColor();
        IGuiLine lMinor = PresetLine.GRID_MINOR.getLine();
        IGuiLine lMajor = PresetLine.GRID_MAJOR.getLine();

        GuiRectangle p1 = new GuiRectangle(0, 0, 0, 0);
        GuiRectangle p2 = new GuiRectangle(0, 0, 0, 0);

        p1.y = y;
        p2.y = y + height;

        for (int i = 0; i < divX; i++) {
            int lx = x + (int) (i * snap * zs + offX);
            p1.x = lx;
            p2.x = lx;
            if (i == midX) {
                lMajor.drawLine(p1, p2, 2, gMajor, 1F);
            } else {
                lMinor.drawLine(p1, p2, 1, gMinor, 1F);
            }
        }

        p1.x = x;
        p2.x = x + width;

        for (int j = 0; j < divY; j++) {
            int ly = y + (int) (j * snap * zs + offY);
            p1.y = ly;
            p2.y = ly;
            if (j == midY) {
                lMajor.drawLine(p1, p2, 2, gMajor, 1F);
            } else {
                lMinor.drawLine(p1, p2, 1, gMinor, 1F);
            }
        }
    }
}
