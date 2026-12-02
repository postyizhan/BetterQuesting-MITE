package com.github.postyizhan.betterquesting.client.gui;

public interface CanvasAdapterListener {
    CanvasAdapterListener NO_OP = new CanvasAdapterListener() {
    };

    default void onInit(CanvasModel model, int width, int height) {
    }

    default void onClose(CanvasModel model) {
    }

    default void onUpdate(CanvasModel model) {
    }

    default void onDraw(CanvasModel model, int mouseX, int mouseY, float partialTicks) {
    }

    default boolean onKeyTyped(CanvasModel model, char character, int keyCode) {
        return false;
    }

    default boolean onMouseClicked(CanvasModel model, int mouseX, int mouseY, int button) {
        return false;
    }

    default boolean onMouseReleased(CanvasModel model, int mouseX, int mouseY, int button) {
        return false;
    }

    default boolean onMouseDragged(
        CanvasModel model, int mouseX, int mouseY, int button, long timeSinceLastClick
    ) {
        return false;
    }

    default boolean onScroll(CanvasModel model, double contentDeltaY) {
        return false;
    }
}
