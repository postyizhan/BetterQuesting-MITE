package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Fits a whole quest line and lets its regular viewport move over that fixed projection. */
final class QuestLineOverview {
    static final String EMPTY = "betterquesting.gui.quest_line.empty";
    private static final int MAX_MARKER_SIZE = 6;

    private final QuestLineLayout layout;
    private final CanvasRect bounds;
    private final double scale;
    private final double originX;
    private final double originY;
    private final Map<UUID, CanvasRect> markers = new LinkedHashMap<>();
    private final List<CanvasRectCommand> connections;
    private final Set<UUID> selected;
    private final CanvasModel label;
    private QuestLineViewport view;
    private Pointer pointer;

    QuestLineOverview(QuestLineLayout layout, CanvasRect bounds, QuestLineViewport view, Set<UUID> selected,
                      String title, String emptyMessage) {
        this.layout = layout;
        this.bounds = bounds;
        this.view = view;
        this.selected = Set.copyOf(selected);
        BQTheme theme = layout.theme();
        var content = layout.contentBounds();
        if (content.width() == 0 || bounds.width() == 0 || bounds.height() == 0) {
            scale = 1;
            originX = bounds.x();
            originY = bounds.y();
        } else {
            int insetX = Math.min(theme.padding(), (bounds.width() - 1) / 2);
            int insetY = Math.min(theme.padding(), (bounds.height() - 1) / 2);
            scale = Math.min((bounds.width() - 2 * insetX) / content.width(),
                (bounds.height() - 2 * insetY) / content.height());
            originX = bounds.x() + (bounds.width() - scale * content.width()) / 2 - scale * content.x();
            originY = bounds.y() + (bounds.height() - scale * content.height()) / 2 - scale * content.y();
            int side = Math.max(1, Math.min(MAX_MARKER_SIZE,
                (int) (scale * Math.min(theme.nodeWidth(), theme.nodeHeight()))));
            layout.contentNodes().forEach((id, node) -> markers.put(id,
                new CanvasRect(markerStart(node.centerX(), originX, bounds.x(), bounds.width(), side),
                    markerStart(node.centerY(), originY, bounds.y(), bounds.height(), side), side, side)));
        }
        connections = connections();
        label = label(layout.contentNodes().isEmpty() ? emptyMessage : title, layout.contentNodes().isEmpty());
    }

    private int markerStart(double center, double origin, int start, int extent, int side) {
        int pixel = (int) Math.round(origin + center * scale - side / 2.0);
        return Math.max(start, Math.min(start + extent - side, pixel));
    }

    private List<CanvasRectCommand> connections() {
        List<CanvasRectCommand> fills = new ArrayList<>();
        Map<UUID, Integer> horizontalEnds = new HashMap<>();
        int color = layout.theme().borderColor();
        // Each elbow turns at the destination's x. Its horizontal leg shares a start
        // with all other outgoing legs, and its vertical leg shares an end with all incoming legs.
        // Draw the union of those legs with at most two fills per node, even for a dense graph.
        markers.forEach((id, node) -> {
            int x = centerX(node);
            int y = centerY(node);
            int top = y;
            int bottom = y;
            for (UUID parent : layout.requirementsOf(id)) {
                CanvasRect from = markers.get(parent);
                if (centerX(from) < x) horizontalEnds.merge(parent, x, Math::max);
                int fromY = centerY(from);
                top = Math.min(top, fromY);
                bottom = Math.max(bottom, fromY);
            }
            if (bottom > top) fills.add(new CanvasRectCommand(new CanvasRect(x, top, 1, bottom - top + 1), color));
        });
        markers.forEach((id, node) -> {
            Integer end = horizontalEnds.get(id);
            if (end != null) {
                int x = centerX(node);
                fills.add(new CanvasRectCommand(new CanvasRect(x, centerY(node), end - x + 1, 1), color));
            }
        });
        return List.copyOf(fills);
    }

    private CanvasModel label(String text, boolean empty) {
        if (text.isEmpty() || bounds.width() == 0 || bounds.height() == 0) return CanvasModel.empty();
        int padding = layout.theme().padding();
        int x = bounds.x() + Math.min(padding, bounds.width() - 1);
        int y = bounds.y() + (empty ? Math.min(padding, bounds.height() - 1)
            : Math.max(0, bounds.height() - QuestListCanvasModel.LINE_HEIGHT));
        return CanvasModel.builder().addText(x, y, QuestListCanvasModel.line(text), layout.theme().titleText()).build();
    }

    void draw(CanvasRenderAdapter renderer, Set<UUID> completed) {
        if (!markers.isEmpty()) {
            BQTheme theme = layout.theme();
            var window = view.visibleContent();
            var frame = new QuestLineLayout.ScreenRect(originX + scale * window.x(), originY + scale * window.y(),
                scale * window.width(), scale * window.height());
            renderer.draw(QuestLineCanvasModel.outline(frame, bounds, theme.controlHover()));
            CanvasDrawTarget target = renderer.target();
            for (var command : connections) fill(target, command.rectangle(), command.color());
            for (UUID id : selected) {
                CanvasRect marker = markers.get(id);
                if (marker != null) {
                    var rim = CanvasRect.clip(bounds, marker.x() - 1, marker.y() - 1,
                        marker.x() + marker.width() + 1, marker.y() + marker.height() + 1);
                    fill(target, rim, theme.selectionColor());
                }
            }
            markers.forEach((id, marker) -> {
                if (!selected.contains(id)) fillNode(target, marker, completed.contains(id), theme);
            });
            markers.forEach((id, marker) -> {
                if (selected.contains(id)) fillNode(target, marker, completed.contains(id), theme);
            });
        }
        renderer.draw(label, bounds);
    }

    private static void fillNode(CanvasDrawTarget target, CanvasRect marker, boolean completed, BQTheme theme) {
        fill(target, marker, completed ? theme.accentColor() : theme.disabledColor());
    }

    private static void fill(CanvasDrawTarget target, CanvasRect box, int color) {
        target.fillRectangle(box.x(), box.y(), box.width(), box.height(), color);
    }

    boolean press(int x, int y) {
        if (!bounds.contains(x, y)) return false;
        UUID hit = null;
        for (var entry : markers.entrySet()) {
            if (entry.getValue().contains(x, y)
                && (hit == null || !selected.contains(hit) || selected.contains(entry.getKey()))) {
                hit = entry.getKey();
            }
        }
        pointer = new Pointer(x, y, hit, false);
        return true;
    }

    boolean captured() {
        return pointer != null;
    }

    void move(int x, int y) {
        if (pointer == null || (x == pointer.x() && y == pointer.y())) return;
        double ratio = view.zoom() / scale;
        view = view.pan((pointer.x() - x) * ratio, (pointer.y() - y) * ratio).clampTo(layout);
        pointer = new Pointer(x, y, pointer.id(), true);
    }

    UUID release(int x, int y) {
        if (pointer == null) return null;
        move(x, y);
        UUID id = pointer.dragged() ? null : pointer.id();
        resetPointer();
        return id;
    }

    void resetPointer() {
        pointer = null;
    }

    boolean scroll(int x, int y, int delta) {
        if (!bounds.contains(x, y)) return false;
        view = view.zoomByWheel(delta).clampTo(layout);
        return true;
    }

    QuestLineViewport viewFor(UUID id) {
        return id == null ? view : view.centerOn(layout.contentNodes().get(id));
    }

    private static int centerX(CanvasRect box) {
        return box.x() + box.width() / 2;
    }

    private static int centerY(CanvasRect box) {
        return box.y() + box.height() / 2;
    }

    private record Pointer(int x, int y, UUID id, boolean dragged) {}
}
