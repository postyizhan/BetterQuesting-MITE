package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.lwjgl.input.Keyboard;

/**
 * Toggles {@link NativeProps#MAIN} frame style across target quest(s) using the first quest's
 * negated value.
 */
public class ToolboxToolFrame implements IToolboxTool {
    private CanvasQuestLine gui;

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
    }

    @Override
    public void refresh(CanvasQuestLine gui) {
        this.gui = gui;
    }

    @Override
    public void disableTool() {
    }

    @Override
    public void drawCanvas(int mx, int my, float partialTick) {
    }

    @Override
    public void drawOverlay(int mx, int my, float partialTick) {
    }

    @Override
    public void onSelection(List<PanelButtonQuest> buttons) {
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        if (gui == null || click != 0 || !gui.getTransform().contains(mx, my)) return false;

        PanelButtonQuest btn = gui.getButtonAt(mx, my);
        if (btn == null) return false;
        if (!PanelToolController.selected.isEmpty() && !PanelToolController.selected.contains(btn)) return false;

        List<PanelButtonQuest> btnList = PanelToolController.selected.isEmpty()
            ? Collections.singletonList(btn)
            : PanelToolController.selected;
        changeFrame(btnList);
        return true;
    }

    private void changeFrame(List<PanelButtonQuest> btnList) {
        boolean state = !Boolean.TRUE.equals(
            btnList.get(0).getStoredValue().getValue().getProperty(NativeProps.MAIN));

        Map<UUID, IQuest> questsToEdit = new HashMap<>();
        for (PanelButtonQuest btn : btnList) {
            IQuest quest = btn.getStoredValue().getValue();
            quest.setProperty(NativeProps.MAIN, state);
            questsToEdit.put(btn.getStoredValue().getKey(), quest);
        }
        gui.getViewContext().editQuests(questsToEdit);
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
        if (gui == null || PanelToolController.selected.isEmpty() || key != Keyboard.KEY_RETURN) return false;
        changeFrame(PanelToolController.selected);
        return true;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return null;
    }

    @Override
    public boolean clampScrolling() {
        return true;
    }

    @Override
    public boolean useSelection() {
        return true;
    }
}
