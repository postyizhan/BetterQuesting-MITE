package com.github.postyizhan.betterquesting.client.gui;

import java.util.Map;
import java.util.UUID;

/** Pan in screen units and zoom for the regular quest-line canvas. */
record QuestLineViewport(CanvasRect bounds, double zoom, double panX, double panY) {
    private static final double ZOOM_STEP = 1.25;

    QuestLineViewport(CanvasRect bounds) {
        this(bounds, 1, 0, 0);
    }

    Map<UUID, QuestLineLayout.ScreenRect> project(QuestLineLayout layout) {
        return layout.project(bounds, zoom, panX, panY);
    }

    QuestLineViewport pan(double dx, double dy) {
        return new QuestLineViewport(bounds, zoom, panX + dx, panY + dy);
    }

    QuestLineViewport centerOn(QuestLineLayout.ScreenRect node) {
        return new QuestLineViewport(bounds, zoom,
            bounds.width() / 2.0 - zoom * node.centerX(), bounds.height() / 2.0 - zoom * node.centerY());
    }

    QuestLineViewport zoomByWheel(int delta) {
        if (delta == 0) return this;
        double next = delta < 0 ? zoom * ZOOM_STEP : zoom / ZOOM_STEP;
        next = Math.max(QuestLineLayout.MIN_ZOOM, Math.min(QuestLineLayout.MAX_ZOOM, next));
        if (next == zoom) return this;
        var visible = visibleContent();
        return new QuestLineViewport(bounds, next, 0, 0).centerOn(visible);
    }

    QuestLineLayout.ScreenRect visibleContent() {
        return new QuestLineLayout.ScreenRect(-panX / zoom, -panY / zoom, bounds.width() / zoom, bounds.height() / zoom);
    }

    QuestLineViewport clampTo(QuestLineLayout layout) {
        if (layout.contentNodes().isEmpty()) return new QuestLineViewport(bounds, zoom, 0, 0);
        var content = layout.contentBounds();
        var theme = layout.theme();
        return new QuestLineViewport(bounds, zoom,
            clampPan(panX, bounds.width(), content.x(), content.right(), theme.nodeWidth() / 2.0, theme.padding()),
            clampPan(panY, bounds.height(), content.y(), content.bottom(), theme.nodeHeight() / 2.0, theme.padding()));
    }

    private double clampPan(double pan, int viewportSize, double start, double end, double halfNode, int padding) {
        // Keep the original scroll range and also let either edge node reach the viewport center.
        double min = Math.min(viewportSize - zoom * (end + padding), viewportSize / 2.0 - zoom * (end - halfNode));
        double max = viewportSize / 2.0 - zoom * (start + halfNode);
        return Math.max(Math.min(0, min), Math.min(Math.max(0, max), pan));
    }
}
