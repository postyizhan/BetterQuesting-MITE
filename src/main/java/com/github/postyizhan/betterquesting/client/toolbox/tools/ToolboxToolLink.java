package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/**
 * Links source quest(s) as prerequisites of a target quest, or toggles off existing links in both
 * directions.
 */
public class ToolboxToolLink implements IToolboxTool {
    private CanvasQuestLine gui;
    private final List<PanelButtonQuest> linking = new ArrayList<>();
    private final GuiRectangle mouseRect = new GuiRectangle(0, 0, 0, 0);

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
        linking.clear();
    }

    @Override
    public void disableTool() {
        linking.clear();
    }

    @Override
    public void refresh(CanvasQuestLine gui) {
        this.gui = gui;
        if (linking.isEmpty()) {
            return;
        }
        List<PanelButtonQuest> tmp = new ArrayList<>();
        for (PanelButtonQuest b1 : linking) {
            UUID id = b1.getStoredValue().getKey();
            for (PanelButtonQuest b2 : gui.getQuestButtons()) {
                if (id.equals(b2.getStoredValue().getKey())) {
                    tmp.add(b2);
                }
            }
        }
        linking.clear();
        linking.addAll(tmp);
    }

    @Override
    public void drawCanvas(int mx, int my, float partialTick) {
        if (linking.isEmpty()) return;
        mouseRect.x = mx;
        mouseRect.y = my;
        for (PanelButtonQuest btn : linking) {
            PresetLine.QUEST_COMPLETE.getLine().drawLine(
                btn.rect, mouseRect, 2, PresetColor.QUEST_LINE_COMPLETE.getColor(), partialTick);
        }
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
        if (gui == null) return false;
        if (click == 1 && !linking.isEmpty()) {
            linking.clear();
            return true;
        }
        if (click != 0 || !gui.getTransform().contains(mx, my)) {
            return false;
        }

        if (linking.isEmpty()) {
            PanelButtonQuest btn = gui.getButtonAt(mx, my);
            if (btn == null) return false;
            if (!PanelToolController.selected.isEmpty()) {
                if (!PanelToolController.selected.contains(btn)) return false;
                linking.addAll(PanelToolController.selected);
                return true;
            }
            linking.add(btn);
            return true;
        }

        PanelButtonQuest b2 = gui.getButtonAt(mx, my);
        if (b2 == null) return false;
        linking.remove(b2);

        if (linking.isEmpty()) {
            return false;
        }

        UUID id2 = b2.getStoredValue().getKey();
        IQuest q2 = b2.getStoredValue().getValue();
        boolean mod2 = false;
        HashMap<UUID, IQuest> questsToEdit = new HashMap<>();

        for (PanelButtonQuest b1 : linking) {
            UUID id1 = b1.getStoredValue().getKey();
            IQuest q1 = b1.getStoredValue().getValue();
            boolean mod1 = false;

            if (!q2.getRequirements().contains(id1) && !q1.getRequirements().contains(id2)) {
                mod2 = q2.getRequirements().add(id1) || mod2;
            } else {
                if (q2.getRequirements().remove(id1)) {
                    q2.setRequirementType(id1, IQuest.RequirementType.NORMAL);
                    mod2 = true;
                }
                if (q1.getRequirements().remove(id2)) {
                    q1.setRequirementType(id2, IQuest.RequirementType.NORMAL);
                    mod1 = true;
                }
            }

            if (mod1) {
                questsToEdit.put(id1, q1);
            }
        }

        if (mod2) {
            questsToEdit.put(id2, q2);
        }
        if (!questsToEdit.isEmpty()) {
            gui.getViewContext().editQuests(questsToEdit);
        }

        linking.clear();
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
    public boolean onKeyPressed(char c, int keyCode) {
        return false;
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
        return linking.isEmpty();
    }
}
