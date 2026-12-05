package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout.ScreenRect;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestLineLayoutTest {
    private static final CanvasRect VIEWPORT = new CanvasRect(20, 30, 160, 120);
    private static final BQTheme THEME = BQTheme.DEFAULT;

    @Test
    void ordersColumnsByLongestPrerequisitePathAndRowsByUuid() {
        UUID join = id(1);
        UUID upper = id(10);
        UUID lower = id(20);
        UUID root = id(40);
        UUID otherRoot = id(50);
        Map<UUID, List<UUID>> graph = new LinkedHashMap<>();
        graph.put(lower, List.of(root));
        graph.put(otherRoot, List.of());
        graph.put(join, List.of(otherRoot, lower));
        graph.put(upper, List.of(root, id(99), root));
        graph.put(root, List.of());
        List<String> warnings = new ArrayList<>();

        QuestLineLayout layout = new QuestLineLayout(graph, THEME, warnings::add);
        Map<UUID, ScreenRect> nodes = layout.project(VIEWPORT, 1, 0, 0);

        assertEquals(List.of(join, upper, lower, root, otherRoot), new ArrayList<>(nodes.keySet()));
        assertEquals(new ScreenRect(26, 36, 24, 12), nodes.get(root));
        assertEquals(new ScreenRect(26, 56, 24, 12), nodes.get(otherRoot));
        assertEquals(new ScreenRect(66, 36, 24, 12), nodes.get(upper));
        assertEquals(new ScreenRect(66, 56, 24, 12), nodes.get(lower));
        assertEquals(new ScreenRect(106, 36, 24, 12), nodes.get(join));
        assertEquals(List.of(root), layout.requirementsOf(upper));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void groupsCyclesAndWarnsOnceAcrossProjections() {
        UUID tail = id(1);
        UUID first = id(2);
        UUID second = id(3);
        UUID self = id(4);
        UUID root = id(9);
        List<String> warnings = new ArrayList<>();
        QuestLineLayout layout = new QuestLineLayout(Map.of(
            tail, List.of(first), first, List.of(second), second, List.of(first, root),
            self, List.of(self), root, List.of()), THEME, warnings::add);

        Map<UUID, ScreenRect> nodes = layout.project(VIEWPORT, 1, 0, 0);
        assertEquals(new ScreenRect(26, 36, 24, 12), nodes.get(self));
        assertEquals(new ScreenRect(26, 56, 24, 12), nodes.get(root));
        assertEquals(new ScreenRect(66, 36, 24, 12), nodes.get(first));
        assertEquals(new ScreenRect(66, 56, 24, 12), nodes.get(second));
        assertEquals(new ScreenRect(106, 36, 24, 12), nodes.get(tail));
        assertEquals(new ScreenRect(114, 32, 48, 24), layout.project(VIEWPORT, 2, 2, -10).get(first));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("cycle"));
    }

    @Test
    void warnsForASelfDependencyOnItsOwn() {
        List<String> warnings = new ArrayList<>();
        UUID self = id(1);
        QuestLineLayout layout = new QuestLineLayout(Map.of(self, List.of(self)), THEME, warnings::add);

        assertEquals(Map.of(self, new ScreenRect(26, 36, 24, 12)), layout.project(VIEWPORT, 1, 0, 0));
        assertEquals(1, warnings.size());
    }

    @Test
    void usesTheThemeDimensionsForBothAxes() {
        BQTheme theme = new BQTheme(0, 0, 0, 0, 0, 0, 0, 4, 1, 16, 30, 18, 7, 3, null);
        QuestLineLayout layout = new QuestLineLayout(
            Map.of(id(1), List.of(), id(2), List.of(), id(3), List.of(id(2))), theme);

        assertEquals(Map.of(
            id(1), new ScreenRect(24, 34, 30, 18),
            id(2), new ScreenRect(24, 55, 30, 18),
            id(3), new ScreenRect(61, 34, 30, 18)), layout.project(VIEWPORT, 1, 0, 0));
    }

    @Test
    void projectsADeepGraphAndRetainsAllVisibleDrawCommandsWhenPanned() {
        Map<UUID, List<UUID>> chain = new HashMap<>();
        chain.put(id(0), List.of());
        for (int index = 1; index < 12_000; index++) {
            chain.put(id(index), List.of(id(index - 1)));
        }
        QuestLineLayout layout = new QuestLineLayout(chain, THEME);
        assertEquals(new ScreenRect(479_986, 36, 24, 12), layout.project(VIEWPORT, 1, 0, 0).get(id(11_999)));

        QuestLineCanvasModel model =
            QuestLineCanvasModel.of(layout, new CanvasRect(0, 0, 12_000, 24), 1, -468_000, 0, Set.of());

        assertEquals(600, model.commands().size());
        assertEquals(new CanvasRectCommand(new CanvasRect(0, 12, 6, 1), THEME.borderColor()),
            model.commands().get(0));
        assertEquals(new CanvasRectCommand(new CanvasRect(11_966, 6, 24, 12), THEME.disabledColor()),
            model.commands().get(599));
    }

    @Test
    void rejectsOutOfRangeZoomAndNonFinitePan() {
        QuestLineLayout layout = new QuestLineLayout(Map.of(), THEME);
        assertThrows(IllegalArgumentException.class, () -> layout.project(VIEWPORT, 0.49, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> layout.project(VIEWPORT, 2.01, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> layout.project(VIEWPORT, Double.NaN, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> layout.project(VIEWPORT, 1, 0, Double.POSITIVE_INFINITY));
    }

    private static UUID id(long low) {
        return new UUID(0, low);
    }
}
