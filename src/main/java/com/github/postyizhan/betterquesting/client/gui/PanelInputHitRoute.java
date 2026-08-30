package com.github.postyizhan.betterquesting.client.gui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure deterministic hit routing for one immutable panel layout snapshot.
 *
 * <p>Mouse coordinates are absolute screen coordinates. A snapshot's children are its paint
 * order: when several children contain the point, the child inserted last is the topmost target
 * and receives the route. The snapshot's half-open containment rules therefore also define the
 * route boundaries.</p>
 *
 * <p>This type has no connection to Minecraft, rendering, resources, permissions, or live input.
 * Invalid raw coordinates and null query values fail closed as an empty route.</p>
 */
public final class PanelInputHitRoute {
    private final PanelLayoutSnapshot layout;

    public PanelInputHitRoute(PanelLayoutSnapshot layout) {
        this.layout = Objects.requireNonNull(layout, "layout");
    }

    public PanelLayoutSnapshot layout() {
        return layout;
    }

    /** Returns the topmost node hit by a mouse event, or empty when no route is valid. */
    public Optional<PanelLayoutSnapshot.Node> target(PanelInputEvent event) {
        if (event == null) {
            return Optional.empty();
        }
        return target(event.mouseX(), event.mouseY());
    }

    /** Returns the topmost node hit by raw screen coordinates, failing closed when invalid. */
    public Optional<PanelLayoutSnapshot.Node> target(double mouseX, double mouseY) {
        if (!PanelInputEvent.isValidMouseCoordinate(mouseX)
            || !PanelInputEvent.isValidMouseCoordinate(mouseY)) {
            return Optional.empty();
        }
        try {
            List<PanelLayoutSnapshot.Node> hits = layout.hitTestScreen(mouseX, mouseY);
            return hits.isEmpty()
                ? Optional.empty()
                : Optional.of(hits.get(hits.size() - 1));
        } catch (IllegalArgumentException invalidCoordinate) {
            return Optional.empty();
        }
    }

    public Optional<String> targetId(PanelInputEvent event) {
        return target(event).map(PanelLayoutSnapshot.Node::id);
    }

    public Optional<String> targetId(double mouseX, double mouseY) {
        return target(mouseX, mouseY).map(PanelLayoutSnapshot.Node::id);
    }

    /** Static convenience for callers that keep the immutable snapshot as their state value. */
    public static Optional<PanelLayoutSnapshot.Node> route(
        PanelLayoutSnapshot layout, PanelInputEvent event
    ) {
        if (layout == null) {
            return Optional.empty();
        }
        return new PanelInputHitRoute(layout).target(event);
    }

    public static Optional<PanelLayoutSnapshot.Node> route(
        PanelLayoutSnapshot layout, double mouseX, double mouseY
    ) {
        if (layout == null) {
            return Optional.empty();
        }
        return new PanelInputHitRoute(layout).target(mouseX, mouseY);
    }

    public static Optional<String> routeId(
        PanelLayoutSnapshot layout, PanelInputEvent event
    ) {
        return route(layout, event).map(PanelLayoutSnapshot.Node::id);
    }

    public static Optional<String> routeId(
        PanelLayoutSnapshot layout, double mouseX, double mouseY
    ) {
        return route(layout, mouseX, mouseY).map(PanelLayoutSnapshot.Node::id);
    }
}
