package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.lwjgl.input.Keyboard;

/**
 * Removes target quest(s) only from the current {@link IQuestLine}, leaving them in the database.
 */
public class ToolboxToolRemove implements IToolboxTool {
    private CanvasQuestLine gui;

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
    }

    @Override
    public void disableTool() {
    }

    @Override
    public void refresh(CanvasQuestLine gui) {
        this.gui = gui;
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        if (gui == null || click != 0 || !gui.getTransform().contains(mx, my)) {
            return false;
        }

        IQuestLine line = gui.getQuestLine();
        PanelButtonQuest btn = gui.getButtonAt(mx, my);
        if (line == null || btn == null) {
            return false;
        }

        if (!PanelToolController.selected.isEmpty()) {
            if (!PanelToolController.selected.contains(btn)) return false;
            removeButtons(line, PanelToolController.selected);
        } else {
            removeButtons(line, Collections.singletonList(btn));
        }
        return true;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        return false;
    }

    @Override
    public void drawCanvas(int mx, int my, float partialTick) {
    }

    @Override
    public void drawOverlay(int mx, int my, float partialTick) {
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return null;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        return false;
    }

    @Override
    public boolean onKeyPressed(char c, int key) {
        if (gui == null || PanelToolController.selected.isEmpty() || key != Keyboard.KEY_RETURN) {
            return false;
        }
        IQuestLine line = gui.getQuestLine();
        if (line == null) return false;
        removeButtons(line, PanelToolController.selected);
        return true;
    }

    private void removeButtons(IQuestLine line, List<PanelButtonQuest> buttons) {
        List<UUID> removedIds = new ArrayList<>(buttons.size());
        for (PanelButtonQuest b : buttons) {
            UUID id = b.getStoredValue().getKey();
            line.remove(id);
            removedIds.add(id);
        }
        gui.getViewContext().editChapter(gui.getQuestLineId(), line);
        PanelToolController.pruneSelection(removedIds);
    }

    @Override
    public boolean clampScrolling() {
        return true;
    }

    @Override
    public void onSelection(List<PanelButtonQuest> buttons) {
    }

    @Override
    public boolean useSelection() {
        return true;
    }
}
