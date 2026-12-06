package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Screen-space fills for a quest line. Every command is clipped to the content viewport. */
public final class QuestLineCanvasModel {
    private final List<CanvasRectCommand> commands;

    private QuestLineCanvasModel(List<CanvasRectCommand> commands) {
        this.commands = List.copyOf(commands);
    }

    public static QuestLineCanvasModel of(
        QuestLineLayout layout, CanvasRect viewport, double zoom, double panX, double panY, Set<UUID> completed
    ) {
        return of(layout, viewport, zoom, layout.project(viewport, zoom, panX, panY), completed);
    }

    static QuestLineCanvasModel of(QuestLineLayout layout, CanvasRect viewport, double zoom,
                                  Map<UUID, QuestLineLayout.ScreenRect> nodes, Set<UUID> completed) {
        return of(layout, viewport, zoom, nodes, completed, null);
    }

    static QuestLineCanvasModel of(QuestLineLayout layout, CanvasRect viewport, double zoom,
                                  Map<UUID, QuestLineLayout.ScreenRect> nodes, Set<UUID> completed, Set<UUID> matches) {
        Objects.requireNonNull(completed, "completed");
        BQTheme theme = layout.theme();
        List<CanvasRectCommand> commands = new ArrayList<>();
        double stroke = Math.max(1.0, zoom); // One content unit, with one draw unit as the visible minimum.
        nodes.forEach((id, node) -> {
            for (UUID requirement : layout.requirementsOf(id)) {
                addConnection(commands, viewport, nodes.get(requirement), node, stroke, theme.borderColor());
            }
        });
        int disabled = theme.disabledColor();
        int dimmed = (disabled & 0x00FFFFFF) | ((disabled >>> 24) / 2 << 24);
        nodes.forEach((id, node) -> {
            boolean matching = matches == null || matches.contains(id);
            int color = !matching ? dimmed : completed.contains(id) ? theme.accentColor() : disabled;
            addFill(commands, viewport, node.x(), node.y(), node.right(), node.bottom(), color);
            if (matches != null && matching) addOutline(commands, node, viewport, theme.titleText());
        });
        return new QuestLineCanvasModel(commands);
    }

    static CanvasModel selectionOutline(QuestLineLayout.ScreenRect node, CanvasRect viewport, BQTheme theme) {
        return outline(node, viewport, theme.selectionColor());
    }

    static CanvasModel outline(QuestLineLayout.ScreenRect node, CanvasRect viewport, int color) {
        List<CanvasRectCommand> outline = new ArrayList<>(4);
        addOutline(outline, node, viewport, color);
        return CanvasModel.of(outline);
    }

    private static void addOutline(List<CanvasRectCommand> outline, QuestLineLayout.ScreenRect node,
                                   CanvasRect viewport, int color) {
        double left = node.x();
        double top = node.y();
        double right = node.right();
        double bottom = node.bottom();
        addFill(outline, viewport, left, top, right, top + 1, color);
        addFill(outline, viewport, left, bottom - 1, right, bottom, color);
        addFill(outline, viewport, left, top + 1, left + 1, bottom - 1, color);
        addFill(outline, viewport, right - 1, top + 1, right, bottom - 1, color);
    }

    public List<CanvasRectCommand> commands() {
        return commands;
    }

    static CanvasModel connectionPreview(QuestLineLayout.ScreenRect from, int x, int y,
                                        CanvasRect viewport, BQTheme theme) {
        List<CanvasRectCommand> fills = new ArrayList<>(3);
        double startX = from.right() - 1;
        double startY = from.centerY();
        double bendX = Math.floor((startX + x) / 2);
        int color = theme.selectionColor();
        addFill(fills, viewport, Math.min(startX, bendX), startY, Math.max(startX, bendX) + 1, startY + 1, color);
        addFill(fills, viewport, bendX, Math.min(startY, y), bendX + 1, Math.max(startY, y) + 1, color);
        addFill(fills, viewport, Math.min(bendX, x), y, Math.max(bendX, x) + 1, y + 1, color);
        return CanvasModel.of(fills);
    }

    private static void addConnection(
        List<CanvasRectCommand> commands, CanvasRect viewport,
        QuestLineLayout.ScreenRect from, QuestLineLayout.ScreenRect to, double stroke, int color
    ) {
        double startY = from.centerY() - stroke / 2;
        double endY = to.centerY() - stroke / 2;
        // The vertical leg runs just outside the destination box. For a same-column edge
        // (including a cycle) it runs along the right side of the column.
        double right = from.x() == to.x() ? to.right() + stroke : to.x();
        double bendX = right - stroke;
        addFill(commands, viewport, from.right(), startY, right, startY + stroke, color);
        if (endY < startY) {
            addFill(commands, viewport, bendX, endY, right, startY, color);
        } else {
            addFill(commands, viewport, bendX, startY + stroke, right, endY + stroke, color);
        }
    }

    private static void addFill(
        List<CanvasRectCommand> commands, CanvasRect viewport,
        double left, double top, double right, double bottom, int color
    ) {
        CanvasRect rectangle = CanvasRect.clip(viewport, left, top, right, bottom);
        if (rectangle != null) {
            commands.add(new CanvasRectCommand(rectangle, color));
        }
    }
}
