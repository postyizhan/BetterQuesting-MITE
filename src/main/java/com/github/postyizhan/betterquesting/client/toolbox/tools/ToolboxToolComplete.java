package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.lwjgl.input.Keyboard;

/**
 * Marks target quest(s) as complete for the editor player via server-authoritative request.
 */
public class ToolboxToolComplete implements IToolboxTool {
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
    public boolean onMouseClick(int mx, int my, int click) {
        if (gui == null || click != 0 || !gui.getTransform().contains(mx, my)) {
            return false;
        }
        PanelButtonQuest btn = gui.getButtonAt(mx, my);
        if (btn == null) return false;
        if (!PanelToolController.selected.isEmpty() && !PanelToolController.selected.contains(btn)) return false;

        List<PanelButtonQuest> btnList = PanelToolController.selected.isEmpty()
            ? Collections.singletonList(btn)
            : PanelToolController.selected;
        completeButtons(btnList);
        return true;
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
        if (gui == null || PanelToolController.selected.isEmpty() || key != Keyboard.KEY_RETURN) {
            return false;
        }
        completeButtons(PanelToolController.selected);
        return true;
    }

    private void completeButtons(List<PanelButtonQuest> btnList) {
        List<UUID> questIDs = new ArrayList<>(btnList.size());
        for (PanelButtonQuest btn : btnList) {
            questIDs.add(btn.getStoredValue().getKey());
        }
        gui.getViewContext().completeQuests(questIDs, true);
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
