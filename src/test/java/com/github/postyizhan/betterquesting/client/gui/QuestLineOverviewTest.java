package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestLineOverviewTest {
    private static final BQTheme THEME = BQTheme.DEFAULT;
    private static final CanvasRect MAP = new CanvasRect(20, 40, 344, 192);
    private static final CanvasRect EDITOR = new CanvasRect(20, 40, 160, 192);

    @Test
    void dragMovesTheEditorInBothAxesAtItsCurrentZoom() {
        var layout = denseLayout(20, 10);
        var central = layout.contentNodes().get(id(10, 4));
        var view = new QuestLineViewport(EDITOR, 1.25, 0, 0).centerOn(central);
        var overview = new QuestLineOverview(layout, MAP, view, Set.of(), "", "Empty");
        assertTrue(overview.press(100, 90));
        overview.move(110, 96);
        assertNull(overview.release(110, 96));

        // The 20 columns occupy 784 content units and set the fit scale.
        double inverseScale = 784.0 / (MAP.width() - 2 * THEME.padding());
        var visible = overview.viewFor(null).visibleContent();
        assertEquals(central.centerX() + 10 * inverseScale, visible.centerX(), 1e-9);
        assertEquals(central.centerY() + 6 * inverseScale, visible.centerY(), 1e-9);
        assertEquals(1.25, overview.viewFor(null).zoom());
    }

    @Test
    void wheelKeepsTheEditorCenterAndClampsAtBothZoomLimits() {
        var layout = denseLayout(20, 12);
        var central = layout.contentNodes().get(id(10, 5));
        var view = new QuestLineViewport(EDITOR).centerOn(central);
        var overview = new QuestLineOverview(layout, MAP, view, Set.of(), "", "Empty");
        assertFalse(overview.scroll(MAP.x() - 1, MAP.y(), -1));
        assertEquals(view, overview.viewFor(null));
        for (int i = 0; i < 8; i++) assertTrue(overview.scroll(100, 90, -1));
        assertEquals(QuestLineLayout.MAX_ZOOM, overview.viewFor(null).zoom());
        for (int i = 0; i < 8; i++) assertTrue(overview.scroll(100, 90, 1));
        assertEquals(QuestLineLayout.MIN_ZOOM, overview.viewFor(null).zoom());
        var visible = overview.viewFor(null).visibleContent();
        assertEquals(central.centerX(), visible.centerX(), 1e-9);
        assertEquals(central.centerY(), visible.centerY(), 1e-9);
    }

    @Test
    void onePixelCanvasKeepsMarkersSquareAndHitsTheSelectedMarkerOnTop() {
        var root = id(0, 0);
        var dependent = id(1, 0);
        var layout = new QuestLineLayout(Map.of(root, List.of(), dependent, List.of(root)), THEME);
        var target = new RecordingCanvasDrawTarget();
        var overview = new QuestLineOverview(layout, new CanvasRect(3, 4, 1, 1),
            new QuestLineViewport(EDITOR), Set.of(root), "", "Empty");
        overview.draw(new CanvasRenderAdapter(target), Set.of(root));

        assertEquals("fill:3,4,1,1,#FF779AC5", target.events().get(target.events().size() - 1));
        assertFalse(overview.press(4, 4));
        assertTrue(overview.press(3, 4));
        assertEquals(root, overview.release(3, 4));
    }

    @Test
    void denseTwoHundredNodeFrameStaysWithinTheCommandBudgetWithEveryNodeSelected() {
        int nodes = 200;
        int edges = 19_000;
        var layout = denseLayout(20, 10);
        Set<UUID> selected = layout.contentNodes().keySet();
        assertEquals(nodes, selected.size());
        assertEquals(edges, selected.stream().mapToInt(id -> layout.requirementsOf(id).size()).sum());
        var view = new QuestLineViewport(EDITOR);
        long fitStart = System.nanoTime();
        var overview = new QuestLineOverview(layout, MAP, view, selected, "Selected quest", "Empty");
        long fitNanos = System.nanoTime() - fitStart;
        var target = new CountingTarget();
        var renderer = new CanvasRenderAdapter(target);
        Set<UUID> completed = Set.of(id(0, 0));
        for (int i = 0; i < 400; i++) overview.draw(renderer, completed);
        long[] frameNanos = new long[1_000];
        for (int i = 0; i < frameNanos.length; i++) {
            target.reset();
            long start = System.nanoTime();
            overview.draw(renderer, completed);
            frameNanos[i] = System.nanoTime() - start;
        }
        Arrays.sort(frameNanos);

        assertEquals(nodes, target.markers);
        assertEquals(nodes, target.outlines);
        assertTrue(target.lines > nodes, "Exercise both horizontal and vertical segments");
        assertTrue(target.lines <= 2 * nodes);
        assertEquals(1, target.texts);
        int commands = target.fills + target.texts;
        // At most two line fills, one marker and one selection rim per node.
        // Four viewport border strips and one task name make the strict threshold 806.
        assertTrue(commands < 806, "Overview issued " + commands + " draw commands");
        System.out.printf(java.util.Locale.ROOT,
            "%d nodes, %d edges, %d commands (%d fills, %d texts), fit %.3f ms, "
                + "frame p50 %.3f ms, p95 %.3f ms (%d headless frames)%n",
            nodes, edges, commands, target.fills, target.texts, fitNanos / 1e6,
            frameNanos[frameNanos.length / 2] / 1e6, frameNanos[949] / 1e6, frameNanos.length);
    }

    private static QuestLineLayout denseLayout(int columns, int rows) {
        Map<UUID, List<UUID>> requirements = new LinkedHashMap<>();
        List<UUID> parents = new ArrayList<>();
        for (int column = 0; column < columns; column++) {
            List<UUID> prerequisites = List.copyOf(parents);
            for (int row = 0; row < rows; row++) {
                UUID id = id(column, row);
                requirements.put(id, prerequisites);
                parents.add(id);
            }
        }
        return new QuestLineLayout(requirements, THEME, List.copyOf(requirements.keySet()));
    }

    private static UUID id(int column, int row) {
        return new UUID(column + 1, row + 1);
    }

    private static final class CountingTarget implements CanvasDrawTarget {
        private int fills;
        private int markers;
        private int outlines;
        private int lines;
        private int texts;

        void reset() {
            fills = markers = outlines = lines = texts = 0;
        }

        @Override public void beginClip(int x, int y, int width, int height) {}

        @Override public void endClip() {}

        @Override public void fillRectangle(int x, int y, int width, int height, int color) {
            fills++;
            if (color == THEME.accentColor() || color == THEME.disabledColor()) markers++;
            if (color == THEME.selectionColor()) outlines++;
            if (color == THEME.borderColor()) lines++;
        }

        @Override public void drawText(int x, int y, String text, int color) {
            texts++;
        }
    }
}
