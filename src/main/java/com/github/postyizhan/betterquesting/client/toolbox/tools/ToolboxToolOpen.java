package com.github.postyizhan.betterquesting.client.toolbox.tools;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.Minecraft;

/**
 * Opens the clicked quest in {@link GuiQuest}.
 */
public class ToolboxToolOpen implements IToolboxTool {
    private CanvasQuestLine gui;
    private Consumer<UUID> openHandler;

    @Override
    public void initTool(CanvasQuestLine gui) {
        this.gui = gui;
    }

    public void setOpenHandler(Consumer<UUID> openHandler) {
        this.openHandler = openHandler;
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

        PanelButtonQuest btn = gui.getButtonAt(mx, my);
        if (btn == null) {
            return false;
        }

        UUID qID = btn.getStoredValue().getKey();
        if (openHandler != null) {
            openHandler.accept(qID);
            return true;
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            GuiScreenCanvas.openScreen(new GuiQuest(mc.currentScreen, qID, gui.getViewContext()));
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
        return false;
    }
}
