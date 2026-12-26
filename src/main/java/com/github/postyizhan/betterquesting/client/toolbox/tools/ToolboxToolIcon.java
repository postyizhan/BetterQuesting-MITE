package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.IScene;
import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import org.lwjgl.input.Keyboard;

/**
 * Opens {@link PresetGUIs#EDIT_ITEM} (if registered) to update {@link NativeProps#ICON} across
 * all target quests, otherwise shows a graceful {@link PopMessage}.
 */
public class ToolboxToolIcon implements IToolboxTool {
    private CanvasQuestLine gui;
    private boolean lastUnavailableShown;

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
        this.lastUnavailableShown = false;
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
        if (gui == null || click != 0 || !gui.getTransform().contains(mx, my)) return false;

        PanelButtonQuest btn = gui.getButtonAt(mx, my);
        if (btn == null) return false;
        if (!PanelToolController.selected.isEmpty() && !PanelToolController.selected.contains(btn)) return false;

        List<PanelButtonQuest> btnList = PanelToolController.selected.isEmpty()
            ? Collections.singletonList(btn)
            : PanelToolController.selected;
        changeIcon(btnList, btn.getStoredValue().getValue().getProperty(NativeProps.ICON));
        return true;
    }

    private void changeIcon(List<PanelButtonQuest> list, BigItemStack refItem) {
        List<Map.Entry<UUID, IQuest>> targets = new ArrayList<>(list.size());
        for (PanelButtonQuest b : list) {
            Map.Entry<UUID, IQuest> entry = b.getStoredValue();
            targets.add(new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), entry.getValue()));
        }

        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen parent = mc == null ? null : mc.currentScreen;
        GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
            PresetGUIs.EDIT_ITEM,
            new GArgsCallback<>(parent, refItem, value -> {
                Map<UUID, IQuest> questsToEdit = new HashMap<>();
                for (Map.Entry<UUID, IQuest> target : targets) {
                    IQuest quest = target.getValue();
                    quest.setProperty(NativeProps.ICON, value);
                    questsToEdit.put(target.getKey(), quest);
                }
                if (!questsToEdit.isEmpty()) {
                    gui.getViewContext().editQuests(questsToEdit);
                }
            }));

        if (editor != null) {
            lastUnavailableShown = false;
            GuiScreenCanvas.openScreen(editor);
            return;
        }

        lastUnavailableShown = true;
        IScene scene = SceneController.getActiveScene();
        if (scene != null) {
            scene.openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
        }
    }

    public boolean wasUnavailableShown() {
        return lastUnavailableShown;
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
        changeIcon(
            PanelToolController.selected,
            PanelToolController.selected.get(0).getStoredValue().getValue().getProperty(NativeProps.ICON));
        return true;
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
