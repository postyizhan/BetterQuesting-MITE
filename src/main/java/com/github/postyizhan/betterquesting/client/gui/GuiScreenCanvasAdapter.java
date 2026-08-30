package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;
import net.minecraft.GuiScreen;

public class GuiScreenCanvasAdapter extends GuiScreen {
    private volatile CanvasModel model;
    private final CanvasAdapterListener listener;

    public GuiScreenCanvasAdapter(CanvasModel model) {
        this(model, CanvasAdapterListener.NO_OP);
    }

    public GuiScreenCanvasAdapter(CanvasModel model, CanvasAdapterListener listener) {
        this.model = Objects.requireNonNull(model, "model");
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    public final CanvasModel model() {
        return model;
    }

    public final void setModel(CanvasModel model) {
        this.model = Objects.requireNonNull(model, "model");
    }

    @Override
    public void initGui() {
        super.initGui();
        CanvasModel current = model;
        listener.onInit(current, width, height);
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        CanvasModel current = model;
        listener.onClose(current);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        CanvasModel current = model;
        listener.onUpdate(current);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        CanvasModel current = model;
        listener.onDraw(current, mouseX, mouseY, partialTicks);
    }

    @Override
    protected void keyTyped(char character, int keyCode) {
        CanvasModel current = model;
        if (!listener.onKeyTyped(current, character, keyCode)) {
            super.keyTyped(character, keyCode);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        CanvasModel current = model;
        if (!listener.onMouseClicked(current, mouseX, mouseY, button)) {
            super.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        CanvasModel current = model;
        if (!listener.onMouseReleased(current, mouseX, mouseY, button)) {
            super.mouseMovedOrUp(mouseX, mouseY, button);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        CanvasModel current = model;
        if (!listener.onMouseDragged(current, mouseX, mouseY, button, timeSinceLastClick)) {
            super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
