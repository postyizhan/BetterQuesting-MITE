package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.BoxLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxTabMain;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.lwjgl.input.Keyboard;

/**
 * Scales selected quest(s) relative to the group bounding box, or around each quest's own center
 * while Shift is held.
 */
public class ToolboxToolScale implements IToolboxTool {
    private CanvasQuestLine gui;
    private final List<GrabEntry> grabList = new ArrayList<>();
    private final GuiRectangle scaleBounds = new GuiRectangle(0, 0, 0, 0);
    private final IGuiLine selLine = new BoxLine();
    private final IGuiColor selCol = new GuiColorPulse(0xFFFFFFFF, 0xFF000000, 2F, 0F);
    private BooleanSupplier shiftDownSupplier = () ->
        PanelToolController.isLwjglKeyDown(Keyboard.KEY_LSHIFT)
            || PanelToolController.isLwjglKeyDown(Keyboard.KEY_RSHIFT);

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
        grabList.clear();
    }

    public void setShiftDownSupplier(BooleanSupplier shiftDownSupplier) {
        this.shiftDownSupplier = shiftDownSupplier != null
            ? shiftDownSupplier
            : () -> PanelToolController.isLwjglKeyDown(Keyboard.KEY_LSHIFT)
                || PanelToolController.isLwjglKeyDown(Keyboard.KEY_RSHIFT);
    }

    @Override
    public void disableTool() {
        restoreBounds();
        grabList.clear();
    }

    @Override
    public void refresh(CanvasQuestLine gui) {
        this.gui = gui;
        if (grabList.isEmpty()) return;

        Collection<PanelButtonQuest> pool = PanelToolController.selected.isEmpty()
            ? gui.getQuestButtons()
            : PanelToolController.selected;
        List<GrabEntry> tmp = new ArrayList<>();
        for (GrabEntry grab : grabList) {
            UUID targetId = grab.btn.getStoredValue().getKey();
            for (PanelButtonQuest btn : pool) {
                if (btn.getStoredValue().getKey().equals(targetId)) {
                    tmp.add(new GrabEntry(btn, grab.ax, grab.ay, grab.aw, grab.ah));
                    break;
                }
            }
        }
        grabList.clear();
        grabList.addAll(tmp);
    }

    public void updateScale(int canvasX, int canvasY) {
        if (grabList.isEmpty()) return;
        int snap = Math.max(1, ToolboxTabMain.INSTANCE.getSnapValue());
        int dx = ToolboxTabMain.snapNearest(canvasX, snap);
        int dy = ToolboxTabMain.snapNearest(canvasY, snap);

        scaleBounds.w = dx - scaleBounds.x;
        scaleBounds.h = dy - scaleBounds.y;

        boolean shift = shiftDownSupplier.getAsBoolean();
        for (GrabEntry grab : grabList) {
            grab.btn.rect.w = Math.max(1, Math.round(scaleBounds.w * grab.aw));
            grab.btn.rect.h = Math.max(1, Math.round(scaleBounds.h * grab.ah));
            if (shift) {
                grab.btn.rect.x = grab.sx - grab.btn.rect.w / 2;
                grab.btn.rect.y = grab.sy - grab.btn.rect.h / 2;
            } else {
                grab.btn.rect.x = scaleBounds.x + Math.round(scaleBounds.w * grab.ax);
                grab.btn.rect.y = scaleBounds.y + Math.round(scaleBounds.h * grab.ay);
            }
        }
    }

    @Override
    public void drawCanvas(int mx, int my, float partialTick) {
        if (grabList.isEmpty()) return;
        updateScale(mx, my);
        if (grabList.size() > 1 && !shiftDownSupplier.getAsBoolean()) {
            selLine.drawLine(scaleBounds, scaleBounds, 2, selCol, partialTick);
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
            restoreBounds();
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
                    qle.setSize(grab.btn.rect.w, grab.btn.rect.h);
                }
            }
            gui.getViewContext().editChapter(lID, qLine);
            grabList.clear();
            return true;
        }

        PanelButtonQuest btnClicked = gui.getButtonAt(mx, my);
        if (btnClicked == null) return false;

        if (!PanelToolController.selected.isEmpty()) {
            if (!PanelToolController.selected.contains(btnClicked)) return false;

            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (PanelButtonQuest btn : PanelToolController.selected) {
                minX = Math.min(minX, btn.rect.x);
                minY = Math.min(minY, btn.rect.y);
                maxX = Math.max(maxX, btn.rect.x + btn.rect.w);
                maxY = Math.max(maxY, btn.rect.y + btn.rect.h);
            }
            scaleBounds.x = minX;
            scaleBounds.y = minY;
            scaleBounds.w = Math.max(1, maxX - minX);
            scaleBounds.h = Math.max(1, maxY - minY);

            for (PanelButtonQuest btn : PanelToolController.selected) {
                float ax = (btn.rect.x - scaleBounds.x) / (float) scaleBounds.w;
                float ay = (btn.rect.y - scaleBounds.y) / (float) scaleBounds.h;
                float aw = btn.rect.w / (float) scaleBounds.w;
                float ah = btn.rect.h / (float) scaleBounds.h;
                grabList.add(new GrabEntry(btn, ax, ay, aw, ah));
            }
        } else {
            scaleBounds.x = btnClicked.rect.x;
            scaleBounds.y = btnClicked.rect.y;
            scaleBounds.w = Math.max(1, btnClicked.rect.w);
            scaleBounds.h = Math.max(1, btnClicked.rect.h);
            grabList.add(new GrabEntry(btnClicked, 0F, 0F, 1F, 1F));
        }
        return true;
    }

    private void restoreBounds() {
        if (gui == null || gui.getQuestLine() == null) return;
        IQuestLine qLine = gui.getQuestLine();
        for (GrabEntry grab : grabList) {
            IQuestLineEntry qle = qLine.get(grab.btn.getStoredValue().getKey());
            if (qle != null) {
                grab.btn.rect.x = qle.getPosX();
                grab.btn.rect.y = qle.getPosY();
                grab.btn.rect.w = qle.getSizeX();
                grab.btn.rect.h = qle.getSizeY();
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
    public boolean onKeyPressed(char c, int key) {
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
        private final float ax;
        private final float ay;
        private final float aw;
        private final float ah;
        private final int sx;
        private final int sy;

        private GrabEntry(PanelButtonQuest btn, float ax, float ay, float aw, float ah) {
            this.btn = btn;
            this.ax = ax;
            this.ay = ay;
            this.aw = aw;
            this.ah = ah;
            this.sx = btn.rect.x + btn.rect.w / 2;
            this.sy = btn.rect.y + btn.rect.h / 2;
        }
    }
}
