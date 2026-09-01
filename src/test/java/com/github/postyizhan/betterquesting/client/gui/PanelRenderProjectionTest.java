package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.PanelRenderProjection.Entry;
import com.github.postyizhan.betterquesting.client.gui.PanelRenderProjection.VisualState;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelRenderProjectionTest {
    private static final CanvasRect BOUNDS = new CanvasRect(0, 0, 100, 80);
    private static final CanvasTextCommand ROOT = new CanvasTextCommand(1, 1, "root", 1);
    private static final CanvasTextCommand DETAILS = new CanvasTextCommand(2, 2, "details", 2);
    private static final CanvasTextCommand OTHER = new CanvasTextCommand(2, 3, "other", 3);
    private static final CanvasTextCommand EDGE = new CanvasTextCommand(90, 5, "edge", 4);

    @Test
    void projectsRootThenChildrenInPaintOrderMatchingClippedComposition() {
        PanelInteractionState state = state();
        PanelLayoutSnapshot layout = state.focusModel().layout();

        PanelRenderProjection projection = PanelRenderProjection.of(state);

        assertEquals(Optional.of(BOUNDS), projection.clip());
        assertEquals(List.of(ROOT, DETAILS, EDGE, OTHER), projection.commands());
        assertEquals(
            CanvasCommandComposition.composeAndClip(layout, BOUNDS).commands(),
            projection.commands());
        assertEquals(List.of(ROOT), projection.rootCommands());
        assertEquals(List.of("details", "other"), ids(projection.entries()));
        assertEquals(projection.commands(), flattened(projection));
        assertEquals(projection.commands(), projection.model().commands());
        assertEquals(projection.commands(), projection.composition().commands());
        assertEquals(4, projection.size());
        assertFalse(projection.isEmpty());
        assertEquals(Optional.of("home"), projection.panelId());
    }
    @Test
    void clipsEachChildThroughItsOwnTransformWithoutReorderingCommands() {
        PanelRenderProjection projection = PanelRenderProjection.of(state());

        assertEquals(List.of(DETAILS, EDGE), projection.entry("details").orElseThrow().commands());
        assertEquals(List.of(OTHER), projection.entry("other").orElseThrow().commands());
        assertEquals(1, count(projection.commands(), EDGE));

        PanelRenderProjection narrow = PanelRenderProjection.of(state(), new CanvasRect(0, 0, 2, 2));

        assertEquals(Optional.of(new CanvasRect(0, 0, 2, 2)), narrow.clip());
        assertEquals(List.of(ROOT), narrow.commands());
        assertEquals(List.of(ROOT), narrow.rootCommands());
        assertEquals(List.of("details", "other"), ids(narrow.entries()));
        assertEquals(List.of(), narrow.entry("details").orElseThrow().commands());
        assertEquals(List.of(), narrow.entry("other").orElseThrow().commands());
        assertFalse(narrow.isEmpty());
    }

    @Test
    void marksFocusAndActivationVisualStateForEveryChild() {
        PanelInteractionState focused = state().requestFocus("details");
        PanelInteractionState activated = focused.requestActivation();

        PanelRenderProjection idle = PanelRenderProjection.of(state());
        assertEquals(Optional.empty(), idle.focusedNodeId());
        assertEquals(Optional.empty(), idle.activatedNodeId());
        assertEquals(VisualState.IDLE, idle.visualState("details"));
        assertEquals(VisualState.IDLE, idle.visualState("other"));

        PanelRenderProjection focusedProjection = PanelRenderProjection.of(focused);
        assertEquals(Optional.of("details"), focusedProjection.focusedNodeId());
        assertEquals(Optional.empty(), focusedProjection.activatedNodeId());
        assertEquals(VisualState.FOCUSED, focusedProjection.visualState("details"));
        assertEquals(VisualState.IDLE, focusedProjection.visualState("other"));

        PanelRenderProjection activatedProjection = PanelRenderProjection.of(activated);
        assertEquals(Optional.of("details"), activatedProjection.activatedNodeId());
        assertEquals(
            VisualState.FOCUSED_ACTIVATED, activatedProjection.visualState("details"));
        assertEquals(VisualState.IDLE, activatedProjection.visualState("other"));
        assertEquals(
            List.of(VisualState.FOCUSED_ACTIVATED, VisualState.IDLE),
            activatedProjection.entries().stream().map(Entry::visualState).toList());
        assertTrue(activatedProjection.entry("details").orElseThrow().isFocused());
        assertTrue(activatedProjection.entry("details").orElseThrow().isActivated());
        assertFalse(activatedProjection.entry("other").orElseThrow().isFocused());
        assertFalse(activatedProjection.entry("other").orElseThrow().isActivated());

        assertEquals(VisualState.IDLE, activatedProjection.visualState("missing"));
        assertEquals(VisualState.IDLE, activatedProjection.visualState(null));
        assertEquals(Optional.empty(), activatedProjection.entry("missing"));
        assertEquals(Optional.empty(), activatedProjection.entry(null));
        assertEquals(
            VisualState.ACTIVATED,
            new Entry("x", BOUNDS, VisualState.ACTIVATED, List.of()).visualState());
    }
    @Test
    void failsClosedForNullStaleAndInvalidInputsInsteadOfThrowing() {
        PanelInteractionState state = state();
        PanelLayoutSnapshot stale = PanelLayoutSnapshot.builder(BOUNDS)
            .addChild("details", new CanvasRect(0, 0, 20, 20))
            .build();

        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(null));
        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(null, BOUNDS));
        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(state, null));
        assertSame(
            PanelRenderProjection.empty(),
            PanelRenderProjection.of(state, new CanvasRect(0, 0, 0, 80)));
        assertSame(
            PanelRenderProjection.empty(),
            PanelRenderProjection.of(state, new CanvasRect(0, 0, 100, 0)));
        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(state, stale, BOUNDS));
        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(state, null, BOUNDS));
        assertSame(
            PanelRenderProjection.empty(),
            PanelRenderProjection.of(state, state.focusModel().layout(), null));

        PanelRenderProjection empty = PanelRenderProjection.empty();
        assertEquals(Optional.empty(), empty.clip());
        assertEquals(List.of(), empty.commands());
        assertEquals(List.of(), empty.rootCommands());
        assertEquals(List.of(), empty.entries());
        assertEquals(Optional.empty(), empty.panelId());
        assertEquals(Optional.empty(), empty.focusedNodeId());
        assertEquals(Optional.empty(), empty.activatedNodeId());
        assertEquals(VisualState.IDLE, empty.visualState("details"));
        assertSame(CanvasCommandComposition.empty(), empty.composition());
        assertSame(CanvasModel.empty(), empty.model());
        assertEquals(0, empty.size());
        assertTrue(empty.isEmpty());
    }

    @Test
    void failsClosedWhenClippedCommandsWouldOverflowTheCompositionBound() {
        CanvasModel bulk = bulk();
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(BOUNDS)
            .canvas(bulk)
            .addChild("details", new CanvasRect(0, 0, 20, 20), bulk)
            .build();
        PanelInteractionState state = new PanelInteractionState(
            new PanelFocusModel(layout, List.of("details")), history());

        assertThrows(
            IllegalArgumentException.class,
            () -> CanvasCommandComposition.composeAndClip(layout, BOUNDS));
        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(state));
        assertSame(PanelRenderProjection.empty(), PanelRenderProjection.of(state, BOUNDS));
    }
    @Test
    void isADeterministicImmutableValueThatDetachesCallerCollections() {
        PanelRenderProjection left = PanelRenderProjection.of(state());
        PanelRenderProjection right = PanelRenderProjection.of(state());

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left.toString(), right.toString());
        assertNotEquals(left, PanelRenderProjection.of(state().requestFocus("details")));
        assertNotEquals(left, PanelRenderProjection.of(state(), new CanvasRect(0, 0, 2, 2)));

        assertThrows(UnsupportedOperationException.class, () -> left.commands().clear());
        assertThrows(UnsupportedOperationException.class, () -> left.rootCommands().clear());
        assertThrows(UnsupportedOperationException.class, () -> left.entries().clear());
        assertThrows(
            UnsupportedOperationException.class,
            () -> left.entries().get(0).commands().clear());

        List<CanvasCommand> mutable = new ArrayList<>(List.of(ROOT));
        Entry entry = new Entry("details", BOUNDS, VisualState.FOCUSED, mutable);
        mutable.clear();
        assertEquals(List.of(ROOT), entry.commands());
        assertThrows(UnsupportedOperationException.class, () -> entry.commands().clear());
        assertThrows(NullPointerException.class, () -> new Entry(null, BOUNDS, VisualState.IDLE, List.of()));
        assertThrows(NullPointerException.class, () -> new Entry("x", null, VisualState.IDLE, List.of()));
        assertThrows(NullPointerException.class, () -> new Entry("x", BOUNDS, null, List.of()));
        assertThrows(NullPointerException.class, () -> new Entry("x", BOUNDS, VisualState.IDLE, null));

        assertTrue(Modifier.isFinal(PanelRenderProjection.class.getModifiers()));
        for (Field field : PanelRenderProjection.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
                assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
            }
        }
    }

    private static PanelInteractionState state() {
        return new PanelInteractionState(new PanelFocusModel(layout(), List.of("details")), history());
    }

    private static PanelLayoutSnapshot layout() {
        return PanelLayoutSnapshot.builder(BOUNDS)
            .canvas(CanvasModel.of(List.of(ROOT)))
            .addChild("details", new CanvasRect(0, 0, 20, 20), CanvasModel.of(List.of(DETAILS, EDGE)))
            .addChild("other", new CanvasRect(20, 0, 20, 20), CanvasModel.of(List.of(OTHER, EDGE)))
            .build();
    }

    private static PanelHistorySnapshotAdapter history() {
        return PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push("home"));
    }

    private static CanvasModel bulk() {
        List<CanvasCommand> commands = new ArrayList<>();
        for (int index = 0; index < 200; index++) {
            commands.add(new CanvasTextCommand(index % 100, index / 100, "x", 0));
        }
        return CanvasModel.of(commands);
    }

    private static List<String> ids(List<Entry> entries) {
        return entries.stream().map(Entry::nodeId).toList();
    }

    private static List<CanvasCommand> flattened(PanelRenderProjection projection) {
        List<CanvasCommand> commands = new ArrayList<>(projection.rootCommands());
        for (Entry entry : projection.entries()) {
            commands.addAll(entry.commands());
        }
        return commands;
    }

    private static long count(List<CanvasCommand> commands, CanvasCommand command) {
        return commands.stream().filter(command::equals).count();
    }
}
