package com.github.postyizhan.betterquesting.client.gui;

import java.util.Optional;

/**
 * Immutable mouse input value in absolute screen coordinates.
 *
 * <p>The route seam intentionally models only mouse position. Button, key, and platform input
 * state belong to the eventual adapter and are not needed to choose a panel target.</p>
 */
public record PanelInputEvent(double mouseX, double mouseY) {
    /** Maximum absolute coordinate accepted by the client GUI value seam. */
    public static final double MAX_MOUSE_COORDINATE = CanvasScrollTransform.MAX_COORDINATE;

    public PanelInputEvent {
        requireMouseCoordinate(mouseX, "mouseX");
        requireMouseCoordinate(mouseY, "mouseY");
    }

    public static PanelInputEvent mouse(double mouseX, double mouseY) {
        return new PanelInputEvent(mouseX, mouseY);
    }

    /** Aliases for callers that use generic point terminology. */
    public double x() {
        return mouseX;
    }

    public double y() {
        return mouseY;
    }

    /** Creates an event only for valid coordinates; malformed input is represented by empty. */
    public static Optional<PanelInputEvent> tryMouse(double mouseX, double mouseY) {
        if (!isValidMouseCoordinate(mouseX) || !isValidMouseCoordinate(mouseY)) {
            return Optional.empty();
        }
        return Optional.of(new PanelInputEvent(mouseX, mouseY));
    }

    static boolean isValidMouseCoordinate(double coordinate) {
        return Double.isFinite(coordinate) && Math.abs(coordinate) <= MAX_MOUSE_COORDINATE;
    }

    private static void requireMouseCoordinate(double coordinate, String name) {
        if (!isValidMouseCoordinate(coordinate)) {
            throw new IllegalArgumentException(
                name + " outside finite mouse coordinate bounds: " + coordinate);
        }
    }
}
