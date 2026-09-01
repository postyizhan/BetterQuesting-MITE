package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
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

class PanelInteractionControllerTest {
    private static final CanvasRect BOUNDS = new CanvasRect(0, 0, 100, 80);
    private static final CanvasRect SCREEN = new CanvasRect(0, 0, 100, 80);
    private static final CanvasRect NARROW = new CanvasRect(0, 0, 2, 2);
    private static final CanvasTextCommand ROOT = new CanvasTextCommand(1, 1, "root", 1);
    private static final CanvasTextCommand DETAILS = new CanvasTextCommand(2, 2, "details", 2);
    private static final CanvasTextCommand OTHER = new CanvasTextCommand(2, 3, "other", 3);
    private static final CanvasTextCommand DECOR = new CanvasTextCommand(5, 5, "decor", 4);
    private static final CanvasTextCommand EDGE = new CanvasTextCommand(90, 5, "edge", 5);
    /**
     * {@link #OTHER} and {@link #DECOR} as they must be published. Their panels' viewports start at
     * screen x=20 and x=40, so the projection resolves their content anchors to (22,3) and (45,5).
     * {@link #ROOT}, {@link #DETAILS}, and {@link #EDGE} sit in panels whose viewport origin is
     * (0,0) at scale 1, so their content and draw coordinates coincide.
     */
    private static final CanvasTextCommand OTHER_ON_SCREEN = new CanvasTextCommand(22, 3, "other", 3);
    private static final CanvasTextCommand DECOR_ON_SCREEN = new CanvasTextCommand(45, 5, "decor", 4);
    private static final CanvasModel MODEL = CanvasModel.empty();
    /**
     * One shared layout value: {@link CanvasModel} compares by identity, so fixtures that rebuild a
     * non-empty canvas would produce states that are structurally identical but never equal.
     */
    private static final PanelLayoutSnapshot LAYOUT = PanelLayoutSnapshot.builder(BOUNDS)
        .canvas(CanvasModel.of(List.of(ROOT)))
        .addChild("details", new CanvasRect(0, 0, 20, 20), CanvasModel.of(List.of(DETAILS, EDGE)))
        .addChild("other", new CanvasRect(20, 0, 20, 20), CanvasModel.of(List.of(OTHER, EDGE)))
        .addChild("decor", new CanvasRect(40, 0, 20, 20), CanvasModel.of(List.of(DECOR)))
        .build();

    @Test
    void initAttachesTheScreenClipAndPublishesTheProjectionWithoutDrawing() {
        PanelInteractionController controller = new PanelInteractionController(state());

        assertFalse(controller.isAttached());
        assertEquals(Optional.empty(), controller.clip());
        assertSame(PanelRenderProjection.empty(), controller.projection());
        assertSame(CanvasModel.empty(), controller.canvasModel());

        controller.onInit(MODEL, 100, 80);

        assertTrue(controller.isAttached());
        assertEquals(Optional.of(SCREEN), controller.clip());
        assertEquals(state(), controller.state());
        // The composition still decides which commands are published and in what order; it selects
        // them in content space, so only the labels — not the geometry — may be compared with it.
        assertEquals(
            CanvasCommandLabels.of(
                CanvasCommandComposition.composeAndClip(layout(), SCREEN).commands()),
            CanvasCommandLabels.of(controller.projection().commands()));
        assertEquals(
            List.of(ROOT, DETAILS, EDGE, OTHER_ON_SCREEN, DECOR_ON_SCREEN),
            controller.projection().commands());
        assertEquals(List.of(ROOT), controller.projection().rootCommands());
        assertEquals(List.of("details", "other", "decor"), ids(controller.projection()));
        assertEquals(Optional.of("home"), controller.projection().panelId());
        assertSame(controller.projection().model(), controller.canvasModel());
        assertSame(controller.projection(), controller.projection());
    }

    @Test
    void drawAndUpdateCallbacksOnlyReadTheAlreadyPublishedProjection() {
        PanelInteractionController controller = attached();
        PanelRenderProjection published = controller.projection();
        PanelInteractionState before = controller.state();

        controller.onDraw(MODEL, 5, 5, 0.5F);
        controller.onUpdate(MODEL);

        assertSame(published, controller.projection());
        assertSame(before, controller.state());
    }

    @Test
    void resizeReprojectsTheSameStateOntoTheNewScreenClipAndIsIdempotent() {
        PanelInteractionController controller = attached();
        assertTrue(controller.onMouseClicked(MODEL, 5, 5, 0));
        PanelRenderProjection before = controller.projection();

        controller.onInit(MODEL, 100, 80);
        assertSame(before, controller.projection());

        controller.onInit(MODEL, 2, 2);

        assertEquals(Optional.of(NARROW), controller.clip());
        assertEquals(
            CanvasCommandLabels.of(
                CanvasCommandComposition.composeAndClip(layout(), NARROW).commands()),
            CanvasCommandLabels.of(controller.projection().commands()));
        assertEquals(List.of(ROOT), controller.projection().commands());
        assertEquals(List.of("details", "other", "decor"), ids(controller.projection()));
        assertEquals(List.of(), controller.projection().entry("details").orElseThrow().commands());
        assertEquals(Optional.of("details"), controller.state().focusModel().focusedNodeId());
        assertEquals(Optional.of("details"), controller.projection().focusedNodeId());
        assertEquals(VisualState.FOCUSED_ACTIVATED, controller.projection().visualState("details"));
    }

    @Test
    void primaryClickFocusesTheHitChildAndRecordsOnlyActivationIntent() {
        PanelInteractionController controller = attached();

        assertTrue(controller.onMouseClicked(MODEL, 5, 5, 0));

        assertEquals(Optional.of("details"), controller.state().focusModel().focusedNodeId());
        assertEquals(Optional.of("details"), controller.state().activationIntent().targetNodeId());
        assertTrue(controller.state().activationIntent().isMouse());
        assertEquals(
            PanelNavigationModel.of("home").switchTo("details"),
            controller.state().navigationModel());
        assertEquals(Optional.of("home"), controller.state().historySnapshot().currentPanel());
        assertEquals(Optional.of("details"), controller.projection().activatedNodeId());
        assertEquals(VisualState.FOCUSED_ACTIVATED, controller.projection().visualState("details"));
        assertEquals(VisualState.IDLE, controller.projection().visualState("other"));

        assertTrue(controller.onMouseClicked(MODEL, 25, 5, 0));
        assertEquals(Optional.of("other"), controller.state().focusModel().focusedNodeId());
        assertEquals(Optional.of("other"), controller.state().activationIntent().targetNodeId());
        assertEquals(Optional.of("home"), controller.state().historySnapshot().currentPanel());

        PanelInteractionState unchanged = controller.state();
        assertFalse(controller.onMouseClicked(MODEL, 50, 50, 0));
        assertFalse(controller.onMouseClicked(MODEL, 45, 5, 0));
        assertFalse(controller.onMouseClicked(MODEL, 5, 5, 1));
        assertSame(unchanged, controller.state());
    }

    @Test
    void keyboardFocusAndActivationMapOnlyMappedKeys() {
        PanelInteractionController controller = attached();

        assertTrue(controller.onKeyTyped(MODEL, '\t', PanelInteractionController.KEY_TAB));
        assertEquals(Optional.of("details"), controller.state().focusModel().focusedNodeId());
        assertTrue(controller.onKeyTyped(MODEL, '\t', PanelInteractionController.KEY_TAB));
        assertEquals(Optional.of("other"), controller.state().focusModel().focusedNodeId());
        assertTrue(controller.onKeyTyped(MODEL, '\0', PanelInteractionController.KEY_UP));
        assertEquals(Optional.of("details"), controller.state().focusModel().focusedNodeId());
        assertTrue(controller.onKeyTyped(MODEL, '\0', PanelInteractionController.KEY_DOWN));
        assertEquals(Optional.of("other"), controller.state().focusModel().focusedNodeId());

        assertTrue(controller.onKeyTyped(MODEL, '\r', PanelInteractionController.KEY_RETURN));
        assertEquals(Optional.of("other"), controller.state().activationIntent().targetNodeId());
        assertTrue(controller.state().activationIntent().isKeyboard());
        assertEquals(Optional.of("home"), controller.state().historySnapshot().currentPanel());

        PanelInteractionState unchanged = controller.state();
        assertFalse(controller.onKeyTyped(MODEL, '\u001B', PanelInteractionController.KEY_ESCAPE));
        assertFalse(controller.onKeyTyped(MODEL, '\b', PanelInteractionController.KEY_BACKSPACE));
        assertFalse(controller.onKeyTyped(MODEL, 'q', 42));
        assertSame(unchanged, controller.state());
    }

    @Test
    void backKeyAdvancesOnlyTheMatchingHistorySnapshot() {
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout(), List.of("details", "other")),
                PanelHistorySnapshotAdapter.from(
                    PanelHistoryModel.of(4).push("home").push("details"))));
        controller.onInit(MODEL, 100, 80);

        assertTrue(controller.onKeyTyped(MODEL, '\b', PanelInteractionController.KEY_BACKSPACE));

        assertEquals(Optional.of("home"), controller.state().historySnapshot().currentPanel());
        assertEquals(PanelNavigationModel.of("home"), controller.state().navigationModel());
        assertEquals(PanelActivationIntent.none(), controller.state().activationIntent());
        assertEquals(Optional.of("home"), controller.projection().panelId());
        assertFalse(controller.onKeyTyped(MODEL, '\b', PanelInteractionController.KEY_BACKSPACE));
    }

    @Test
    void closeDetachesAndReturnsToAnIdlePublishedProjection() {
        PanelInteractionController controller = attached();
        assertTrue(controller.onMouseClicked(MODEL, 5, 5, 0));

        controller.onClose(MODEL);

        assertFalse(controller.isAttached());
        assertEquals(Optional.empty(), controller.clip());
        assertSame(PanelRenderProjection.empty(), controller.projection());
        assertSame(CanvasModel.empty(), controller.canvasModel());
        assertEquals(PanelActivationIntent.none(), controller.state().activationIntent());
        assertEquals(Optional.empty(), controller.state().focusModel().focusedNodeId());
        assertEquals(PanelNavigationModel.of("home"), controller.state().navigationModel());
        assertEquals(Optional.of("home"), controller.state().historySnapshot().currentPanel());

        PanelInteractionState idle = controller.state();
        assertFalse(controller.onMouseClicked(MODEL, 5, 5, 0));
        assertFalse(controller.onKeyTyped(MODEL, '\t', PanelInteractionController.KEY_TAB));
        assertSame(idle, controller.state());
        assertSame(PanelRenderProjection.empty(), controller.projection());

        controller.onInit(MODEL, 100, 80);
        assertTrue(controller.isAttached());
        assertEquals(
            List.of(ROOT, DETAILS, EDGE, OTHER_ON_SCREEN, DECOR_ON_SCREEN),
            controller.projection().commands());
    }

    @Test
    void nullStaleAndInvalidInputFailClosedInsteadOfThrowingFromACallback() {
        PanelInteractionController controller = new PanelInteractionController(state());

        assertFalse(assertDoesNotThrow(() -> controller.onMouseClicked(MODEL, 5, 5, 0)));
        assertFalse(assertDoesNotThrow(
            () -> controller.onKeyTyped(MODEL, '\t', PanelInteractionController.KEY_TAB)));
        assertSame(PanelRenderProjection.empty(), controller.projection());

        assertDoesNotThrow(() -> controller.onInit(null, 100, 80));
        assertDoesNotThrow(() -> controller.onInit(MODEL, 0, 80));
        assertDoesNotThrow(() -> controller.onInit(MODEL, 100, 0));
        assertDoesNotThrow(() -> controller.onInit(MODEL, -1, 80));
        assertDoesNotThrow(() -> controller.onInit(MODEL, 100_000, 80));
        assertFalse(controller.isAttached());
        assertSame(PanelRenderProjection.empty(), controller.projection());

        controller.onInit(MODEL, 100, 80);
        PanelInteractionState attachedState = controller.state();
        assertFalse(assertDoesNotThrow(() -> controller.onMouseClicked(null, 5, 5, 0)));
        assertFalse(assertDoesNotThrow(
            () -> controller.onKeyTyped(null, '\t', PanelInteractionController.KEY_TAB)));
        assertFalse(controller.onMouseClicked(MODEL, Integer.MAX_VALUE, 5, 0));
        assertFalse(controller.onMouseClicked(MODEL, 5, Integer.MIN_VALUE, 0));
        assertSame(attachedState, controller.state());
        assertTrue(controller.isAttached());

        assertDoesNotThrow(() -> controller.onClose(null));
        assertFalse(controller.isAttached());
        assertThrows(NullPointerException.class, () -> new PanelInteractionController(null));
    }

    @Test
    void ownsExactlyOneMutableCurrentStateHolderAndIsWiredAsAdapterListener() {
        PanelInteractionController left = attached();
        PanelInteractionController right = attached();

        assertTrue(CanvasAdapterListener.class.isAssignableFrom(PanelInteractionController.class));
        assertEquals(left.state(), right.state());
        assertEquals(left.projection(), right.projection());
        assertNotSame(left.projection(), right.projection());
        assertThrows(
            UnsupportedOperationException.class, () -> left.projection().commands().clear());

        assertTrue(Modifier.isFinal(PanelInteractionController.class.getModifiers()));
        List<Field> mutable = new ArrayList<>();
        for (Field field : PanelInteractionController.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
            if (!Modifier.isFinal(field.getModifiers())) {
                mutable.add(field);
            }
        }
        assertEquals(1, mutable.size());
        assertTrue(Modifier.isVolatile(mutable.get(0).getModifiers()), mutable.get(0).getName());
    }

    private static PanelInteractionController attached() {
        PanelInteractionController controller = new PanelInteractionController(state());
        controller.onInit(MODEL, 100, 80);
        return controller;
    }

    private static PanelInteractionState state() {
        return new PanelInteractionState(
            new PanelFocusModel(layout(), List.of("details", "other")), history());
    }

    private static PanelLayoutSnapshot layout() {
        return LAYOUT;
    }

    private static PanelHistorySnapshotAdapter history() {
        return PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push("home"));
    }

    private static List<String> ids(PanelRenderProjection projection) {
        return projection.entries().stream().map(Entry::nodeId).toList();
    }
}
