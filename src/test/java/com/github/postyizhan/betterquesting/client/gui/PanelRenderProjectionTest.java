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
    /**
     * {@link #OTHER} as it must be published: it lives in the {@code other} child, whose viewport
     * starts at screen x=20, so its content anchor (2,3) resolves to the draw coordinate (22,3).
     * {@link #ROOT}, {@link #DETAILS}, and {@link #EDGE} belong to panels whose viewport origin is
     * (0,0) at scale 1, so their content and draw coordinates coincide.
     */
    private static final CanvasTextCommand OTHER_ON_SCREEN = new CanvasTextCommand(22, 3, "other", 3);

    @Test
    void projectsRootThenChildrenInPaintOrderMatchingClippedComposition() {
        PanelInteractionState state = state();
        PanelLayoutSnapshot layout = state.focusModel().layout();

        PanelRenderProjection projection = PanelRenderProjection.of(state);

        assertEquals(Optional.of(BOUNDS), projection.clip());
        assertEquals(List.of(ROOT, DETAILS, EDGE, OTHER_ON_SCREEN), projection.commands());
        // The composition still owns which commands are selected and in what order; it publishes
        // them in content space, so only the labels — not the geometry — may be compared with it.
        assertEquals(
            CanvasCommandLabels.of(CanvasCommandComposition.composeAndClip(layout, BOUNDS).commands()),
            CanvasCommandLabels.of(projection.commands()));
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
        assertEquals(List.of(OTHER_ON_SCREEN), projection.entry("other").orElseThrow().commands());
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
    void publishesEveryCommandInResolvedScreenDrawCoordinates() {
        PanelRenderProjection projection = PanelRenderProjection.of(state());

        // "other" is a child whose viewport starts at screen x=20, so its content anchor (2,3) must
        // be published at (22,3). Publishing (2,3) would draw it over "details" instead.
        assertEquals(List.of(OTHER_ON_SCREEN), projection.entry("other").orElseThrow().commands());
        assertEquals(List.of(ROOT, DETAILS, EDGE, OTHER_ON_SCREEN), projection.commands());
        assertEquals(projection.commands(), flattened(projection));
        // Child bounds are already the screen-space viewport, so they are not translated again.
        assertEquals(
            new CanvasRect(20, 0, 20, 20), projection.entry("other").orElseThrow().bounds());
    }

    @Test
    void appliesScaleAndScrollFromEachPanelsOwnTransform() {
        CanvasRectCommand content = new CanvasRectCommand(new CanvasRect(10, 4, 6, 3), 7);
        CanvasScrollTransform scaled = CanvasScrollTransform.of(
            new CanvasRect(20, 0, 40, 40), 40, 40, 2.0, 5.0, 0.0);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(BOUNDS)
            .addChild("scaled", new CanvasRect(20, 0, 40, 40), CanvasModel.of(List.of(content)), scaled)
            .build();

        PanelRenderProjection projection = PanelRenderProjection.of(
            new PanelInteractionState(new PanelFocusModel(layout, List.of("scaled")), history()));

        // left=(10-5)*2+20=30, top=(4-0)*2+0=8, right=(16-5)*2+20=42, bottom=(7-0)*2+0=14.
        assertEquals(
            List.of(new CanvasRectCommand(new CanvasRect(30, 8, 12, 6), 7)), projection.commands());
    }

    @Test
    void clampsTranslatedGeometryThatLeavesTheBoundedDrawRangeIntoTheClip() {
        CanvasRectCommand background = new CanvasRectCommand(new CanvasRect(0, 0, 20, 20), 7);
        CanvasScrollTransform magnified = CanvasScrollTransform.of(
            new CanvasRect(0, 0, 20, 20), 20, 20, 1_000.0);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(BOUNDS)
            .addChild(
                "huge", new CanvasRect(0, 0, 20, 20), CanvasModel.of(List.of(background)), magnified)
            .build();
        PanelInteractionState state = new PanelInteractionState(
            new PanelFocusModel(layout, List.of("huge")), history());

        // The selection keeps it: 0..20000 does overlap the clip in unrounded arithmetic.
        assertEquals(
            List.of(background),
            CanvasCommandComposition.composeAndClip(layout, BOUNDS).commands());

        PanelRenderProjection projection = PanelRenderProjection.of(state);

        // 20 content units at scale 1000 is 20000 draw units, past CanvasRect's bound. Dropping the
        // command would erase a fill that covers the entire clip; clamping the edges into the clip
        // the renderer scissors to anyway keeps exactly the pixels the oversized fill would cover.
        CanvasRectCommand clamped = new CanvasRectCommand(BOUNDS, 7);
        assertEquals(List.of(clamped), projection.commands());
        assertEquals(List.of(clamped), projection.entry("huge").orElseThrow().commands());
        assertEquals(Optional.of(BOUNDS), projection.clip());
        assertFalse(projection.isEmpty());
    }

    @Test
    void clampsToTheClipsOwnOriginRatherThanTheGlobalCoordinateBound() {
        CanvasRect farBounds = new CanvasRect(16_000, 0, 384, 80);
        CanvasRect clip = new CanvasRect(16_000, 0, 200, 80);
        // A background fill authored around the content origin, 3000 content units wide, seen from a
        // viewport at screen x=16000: its right edge resolves to 18000, past CanvasRect's bound.
        CanvasRectCommand background =
            new CanvasRectCommand(new CanvasRect(-1_000, -1_000, 3_000, 3_000), 7);
        CanvasScrollTransform far = CanvasScrollTransform.of(farBounds, 1_000, 1_000, 1.0);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(farBounds, CanvasModel.empty(), far)
            .addChild("far", farBounds, CanvasModel.of(List.of(background)), far)
            .build();
        PanelInteractionState state = new PanelInteractionState(
            new PanelFocusModel(layout, List.of("far")), history());

        PanelRenderProjection projection = PanelRenderProjection.of(state, clip);

        // Each edge is clamped to the clip: 15000 -> 16000, -1000 -> 0, 18000 -> 16200, 2000 -> 80.
        // Clamping to +-CanvasRect.MAX_COORDINATE instead would publish a 384-wide fill reaching
        // 16384, which is 184 units past the right edge of the clip this projection reports.
        assertEquals(List.of(new CanvasRectCommand(clip, 7)), projection.commands());
        assertEquals(
            List.of(new CanvasRectCommand(clip, 7)),
            projection.entry("far").orElseThrow().commands());
        assertEquals(Optional.of(clip), projection.clip());
    }

    @Test
    void clampsRoundedRectangleEdgesThatWouldLeaveTheProjectionsOwnClip() {
        // At scale 1.2 every edge of this content rectangle rounds away from the clip: left and top
        // from -1.2 to -1, right from 100.8 to 101, bottom from 81.6 to 82.
        CanvasRectCommand overhang = new CanvasRectCommand(new CanvasRect(-1, -1, 85, 69), 7);
        CanvasScrollTransform zoomed = CanvasScrollTransform.of(BOUNDS, 200, 200, 1.2);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(BOUNDS)
            .addChild("zoomed", BOUNDS, CanvasModel.of(List.of(overhang)), zoomed)
            .build();

        PanelRenderProjection projection = PanelRenderProjection.of(
            new PanelInteractionState(new PanelFocusModel(layout, List.of("zoomed")), history()));

        // Publishing CanvasRect(-1,-1,102,83) would hand the renderer a fill one unit left of and
        // above the clip, one past its right edge and two past its bottom edge.
        assertEquals(List.of(new CanvasRectCommand(BOUNDS, 7)), projection.commands());
        assertEquals(Optional.of(BOUNDS), projection.clip());
    }

    @Test
    void publishesATextAnchorAtItsNearestDrawUnitEvenOnTheClipsHalfOpenEdge() {
        // (83,66) at scale 1.2 resolves to (99.6, 79.2), inside the half-open clip, so the
        // composition keeps it; its nearest draw unit is (100, 79) and x=100 is the first column
        // outside the clip. Rounding a text anchor is documented as tolerated to within half a draw
        // unit rather than dropped, because the renderer's clip scope already bounds glyph pixels.
        CanvasTextCommand edgeText = new CanvasTextCommand(83, 66, "edge", 4);
        CanvasScrollTransform zoomed = CanvasScrollTransform.of(BOUNDS, 200, 200, 1.2);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(BOUNDS)
            .addChild("zoomed", BOUNDS, CanvasModel.of(List.of(edgeText)), zoomed)
            .build();

        PanelRenderProjection projection = PanelRenderProjection.of(
            new PanelInteractionState(new PanelFocusModel(layout, List.of("zoomed")), history()));

        assertEquals(List.of(new CanvasTextCommand(100, 79, "edge", 4)), projection.commands());
        assertEquals(
            List.of(edgeText),
            CanvasCommandComposition.composeAndClip(layout, BOUNDS).commands());
    }

    @Test
    void excludesCommandsThatRoundAwayToNoDrawableArea() {
        CanvasRectCommand content = new CanvasRectCommand(new CanvasRect(0, 0, 20, 20), 7);
        CanvasScrollTransform shrunk = CanvasScrollTransform.of(
            new CanvasRect(0, 0, 20, 20), 20, 20, 0.01);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(BOUNDS)
            .addChild("tiny", new CanvasRect(0, 0, 20, 20), CanvasModel.of(List.of(content)), shrunk)
            .build();

        PanelRenderProjection projection = PanelRenderProjection.of(
            new PanelInteractionState(new PanelFocusModel(layout, List.of("tiny")), history()));

        // 20 content units at scale 0.01 is 0.2 draw units, which rounds to no area at all. The
        // draw seam is promised strictly positive extents, so nothing is published for it.
        assertEquals(List.of(), projection.commands());
        assertEquals(List.of(), projection.entry("tiny").orElseThrow().commands());
    }

    @Test
    void translatesThePanelsOwnCanvasWhenItsBoundsDoNotStartAtTheScreenOrigin() {
        CanvasRect offset = new CanvasRect(30, 20, 60, 40);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(offset)
            .canvas(CanvasModel.of(List.of(ROOT)))
            .addChild("details", new CanvasRect(35, 25, 20, 20), CanvasModel.of(List.of(DETAILS)))
            .build();

        PanelRenderProjection projection = PanelRenderProjection.of(
            new PanelInteractionState(new PanelFocusModel(layout, List.of("details")), history()));

        assertEquals(Optional.of(offset), projection.clip());
        assertEquals(List.of(new CanvasTextCommand(31, 21, "root", 1)), projection.rootCommands());
        assertEquals(
            List.of(new CanvasTextCommand(37, 27, "details", 2)),
            projection.entry("details").orElseThrow().commands());
        assertEquals(
            List.of(new CanvasTextCommand(31, 21, "root", 1),
                new CanvasTextCommand(37, 27, "details", 2)),
            projection.commands());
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
