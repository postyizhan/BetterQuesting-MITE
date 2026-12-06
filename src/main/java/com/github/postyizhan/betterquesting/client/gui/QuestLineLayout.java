package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.apache.logging.log4j.LogManager;

/** Immutable quest graph arranged by dependency depth and line order within each column. */
public final class QuestLineLayout {
    public static final double MIN_ZOOM = 0.5;
    public static final double MAX_ZOOM = 2.0;

    private final BQTheme theme;
    private final Map<UUID, List<UUID>> requirements;
    private final Map<UUID, ScreenRect> contentNodes;
    private final ScreenRect contentBounds;

    /** Each key is a quest in the line. Only dependencies between keys participate in layout. */
    public QuestLineLayout(Map<UUID, ? extends Collection<UUID>> graph, BQTheme theme) {
        this(graph, theme, LogManager.getLogger(QuestLineLayout.class)::warn);
    }

    QuestLineLayout(Map<UUID, ? extends Collection<UUID>> graph, BQTheme theme, Consumer<String> warn) {
        this(graph, theme, graph.keySet().stream().sorted().toList(), warn);
    }

    QuestLineLayout(Map<UUID, ? extends Collection<UUID>> graph, BQTheme theme, List<UUID> order) {
        this(graph, theme, order, LogManager.getLogger(QuestLineLayout.class)::warn);
    }

    private QuestLineLayout(Map<UUID, ? extends Collection<UUID>> graph, BQTheme theme, List<UUID> order,
                            Consumer<String> warn) {
        this.theme = Objects.requireNonNull(theme, "theme");
        requirements = new LinkedHashMap<>();
        Map<UUID, List<UUID>> dependents = new LinkedHashMap<>();
        for (UUID id : order) {
            requirements.put(id, graph.get(id).stream().filter(graph::containsKey).distinct().sorted().toList());
            dependents.put(id, new ArrayList<>());
        }
        requirements.forEach((id, deps) -> deps.forEach(dep -> dependents.get(dep).add(id)));

        Map<UUID, Integer> columns = assignColumns(dependents, warn);
        Map<UUID, ScreenRect> nodes = new LinkedHashMap<>();
        int[] nextRow = new int[columns.size()];
        double columnPitch = theme.nodeWidth() + theme.columnGap();
        double rowPitch = theme.nodeHeight() + theme.rowGap();
        int padding = theme.padding();
        double right = padding;
        double bottom = padding;
        for (UUID id : requirements.keySet()) {
            int column = columns.get(id);
            double x = padding + column * columnPitch;
            double y = padding + nextRow[column]++ * rowPitch;
            ScreenRect node = new ScreenRect(x, y, theme.nodeWidth(), theme.nodeHeight());
            nodes.put(id, node);
            right = Math.max(right, node.right());
            bottom = Math.max(bottom, node.bottom());
        }
        contentNodes = Collections.unmodifiableMap(nodes);
        contentBounds = new ScreenRect(padding, padding, right - padding, bottom - padding);
    }

    public BQTheme theme() {
        return theme;
    }

    List<UUID> requirementsOf(UUID id) {
        return requirements.get(id);
    }

    Map<UUID, ScreenRect> contentNodes() {
        return contentNodes;
    }

    ScreenRect contentBounds() {
        return contentBounds;
    }

    /**
     * Returns every node's unclipped screen rectangle in line order, including offscreen nodes.
     * Screen position is viewport origin + signed pan in screen units + zoom times content position.
     */
    public Map<UUID, ScreenRect> project(CanvasRect viewport, double zoom, double panX, double panY) {
        Objects.requireNonNull(viewport, "viewport");
        if (!(zoom >= MIN_ZOOM && zoom <= MAX_ZOOM)) {
            throw new IllegalArgumentException("quest-line zoom must be between " + MIN_ZOOM + " and " + MAX_ZOOM);
        }
        if (!Double.isFinite(panX) || !Double.isFinite(panY)) {
            throw new IllegalArgumentException("quest-line pan must be finite");
        }

        Map<UUID, ScreenRect> nodes = new LinkedHashMap<>();
        double originX = viewport.x() + panX;
        double originY = viewport.y() + panY;
        double width = zoom * theme.nodeWidth();
        double height = zoom * theme.nodeHeight();
        contentNodes.forEach((id, position) -> {
            double x = originX + zoom * position.x();
            double y = originY + zoom * position.y();
            nodes.put(id, new ScreenRect(x, y, width, height));
        });
        return Collections.unmodifiableMap(nodes);
    }

    private Map<UUID, Integer> assignColumns(Map<UUID, List<UUID>> dependents, Consumer<String> warn) {
        List<UUID> finished = finishOrder(dependents);
        Map<UUID, Integer> columns = new HashMap<>();
        List<UUID> component = new ArrayList<>();
        boolean hasCycle = false;
        final int visiting = -1;
        // Kosaraju's reverse traversal visits prerequisite components first. Any unassigned
        // prerequisite reached in this pass is in the current strongly connected component.
        for (int index = finished.size() - 1; index >= 0; index--) {
            UUID root = finished.get(index);
            if (columns.putIfAbsent(root, visiting) != null) {
                continue;
            }
            component.clear();
            component.add(root);
            int column = 0;
            for (int memberIndex = 0; memberIndex < component.size(); memberIndex++) {
                UUID member = component.get(memberIndex);
                for (UUID prerequisite : requirements.get(member)) {
                    Integer knownColumn = columns.putIfAbsent(prerequisite, visiting);
                    if (knownColumn == null) {
                        component.add(prerequisite);
                    } else if (knownColumn != visiting) {
                        column = Math.max(column, knownColumn + 1);
                    }
                }
            }
            for (UUID member : component) {
                columns.put(member, column);
            }
            hasCycle |= component.size() > 1 || requirements.get(root).contains(root);
        }
        if (hasCycle) {
            warn.accept("Quest-line dependencies contain a cycle. Each cycle shares a column.");
        }
        return columns;
    }

    private static List<UUID> finishOrder(Map<UUID, List<UUID>> dependents) {
        Set<UUID> visited = new HashSet<>();
        List<UUID> finished = new ArrayList<>(dependents.size());
        Deque<Visit> stack = new ArrayDeque<>();
        for (UUID id : dependents.keySet()) {
            if (!visited.add(id)) {
                continue;
            }
            stack.push(new Visit(id, dependents.get(id).iterator()));
            while (!stack.isEmpty()) {
                Visit visit = stack.peek();
                if (visit.children().hasNext()) {
                    UUID child = visit.children().next();
                    if (visited.add(child)) {
                        stack.push(new Visit(child, dependents.get(child).iterator()));
                    }
                } else {
                    finished.add(stack.pop().id());
                }
            }
        }
        return finished;
    }

    private record Visit(UUID id, Iterator<UUID> children) {}

    /** Fractional screen coordinates also represent nodes beyond the canvas draw-coordinate limit. */
    public record ScreenRect(double x, double y, double width, double height) {
        double right() {
            return x + width;
        }

        double bottom() {
            return y + height;
        }

        double centerX() {
            return x + width / 2;
        }

        double centerY() {
            return y + height / 2;
        }
    }
}
