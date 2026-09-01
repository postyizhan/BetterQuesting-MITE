package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelInteractionStateTest {
    @Test
    void aggregatesImmutableValuesWithAConsistentCurrentPanel() {
        PanelFocusModel focus = focus("details");
        PanelHistorySnapshotAdapter history = history("home");
        PanelInteractionState state = PanelInteractionState.of(focus, history);

        assertSame(focus, state.focusModel());
        assertEquals(PanelActivationIntent.none(), state.activationIntent());
        assertEquals(PanelNavigationModel.of("home"), state.navigationModel());
        assertSame(history, state.historySnapshot());
        assertEquals(state.navigationModel().currentPanel(), state.historySnapshot().currentPanel());
    }

    @Test
    void focusRequestsArePureAndRejectNullOrStaleModels() {
        PanelFocusModel focus = focus("details");
        PanelInteractionState state = PanelInteractionState.of(focus, history("home"));

        PanelInteractionState focused = state.requestFocus("details");
        assertEquals(Optional.of("details"), focused.focusModel().focusedNodeId());
        assertEquals(Optional.empty(), state.focusModel().focusedNodeId());
        assertSame(state, state.requestFocus((String) null));
        assertSame(state, state.requestFocus(new PanelFocusModel(layout(), List.of("other"))));
    }

    @Test
    void activationRequestsRecordOnlyValidatedTargetsAndDeriveNavigation() {
        PanelInteractionState state = PanelInteractionState.of(focus("details"), history("home"));
        PanelActivationIntent activation = PanelActivationIntent.keyboard("details");

        PanelInteractionState next = state.requestActivation(activation);
        assertEquals(activation, next.activationIntent());
        assertEquals(PanelNavigationModel.of("home").switchTo("details"), next.navigationModel());
        assertEquals(Optional.of("home"), next.historySnapshot().currentPanel());
        assertSame(state, state.requestActivation(null));
        assertSame(state, state.requestActivation(PanelActivationIntent.none()));
        assertSame(state, state.requestActivation(PanelActivationIntent.keyboard("unknown")));
    }

    @Test
    void navigationRequestsRejectStaleValuesAndCommitPureHistoryTransitions() {
        PanelInteractionState state = PanelInteractionState.of(focus("details"), history("home"))
            .requestActivation(PanelActivationIntent.keyboard("details"));

        PanelInteractionState committed = state.requestNavigation();
        assertEquals(Optional.of("details"), committed.historySnapshot().currentPanel());
        assertEquals(PanelNavigationModel.of("details"), committed.navigationModel());
        assertEquals(PanelActivationIntent.none(), committed.activationIntent());
        assertSame(state, state.requestNavigation(null));
        assertSame(state, state.requestNavigation(PanelNavigationModel.of("stale").back()));
        assertSame(state, state.requestNavigation(PanelNavigationModel.of("home").back()));
    }

    @Test
    void backRequestsAdvanceOnlyTheMatchingImmutableHistorySnapshot() {
        PanelInteractionState state = PanelInteractionState.of(
            focus("details"),
            PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push("home").push("details")));

        PanelInteractionState previous = state.requestNavigation(state.navigationModel().back());

        assertEquals(Optional.of("home"), previous.historySnapshot().currentPanel());
        assertEquals(PanelNavigationModel.of("home"), previous.navigationModel());
        assertEquals(Optional.of("details"), state.historySnapshot().currentPanel());
        assertSame(state, state.recordNavigation(PanelNavigationModel.of("stale").back()));
    }

    @Test
    void inconsistentConstructionAndPendingNavigationAreRejected() {
        PanelFocusModel focus = focus("details");
        PanelHistorySnapshotAdapter history = history("home");
        PanelInteractionState activated = PanelInteractionState.of(focus, history)
            .requestActivation(PanelActivationIntent.keyboard("details"));

        assertThrows(IllegalArgumentException.class, () -> new PanelInteractionState(
            focus, PanelNavigationModel.of("stale"), history));
        assertThrows(IllegalArgumentException.class, () -> new PanelInteractionState(
            focus,
            PanelActivationIntent.keyboard("details"),
            PanelNavigationModel.of("home").back(),
            history));
        assertSame(activated, activated.recordNavigation(PanelNavigationModel.of("home").back()));
    }

    @Test
    void aggregateIsAStableImmutableValue() {
        PanelInteractionState left = PanelInteractionState.of(focus("details"), history("home"));
        PanelInteractionState right = PanelInteractionState.of(focus("details"), history("home"));

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left.toString(), right.toString());
        assertTrue(Modifier.isFinal(PanelInteractionState.class.getModifiers()));
        for (Field field : PanelInteractionState.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
                assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
            }
        }
    }

    private static PanelFocusModel focus(String id) {
        return new PanelFocusModel(layout(), List.of(id));
    }

    private static PanelLayoutSnapshot layout() {
        return PanelLayoutSnapshot.builder(new CanvasRect(0, 0, 100, 80))
            .addChild("details", new CanvasRect(0, 0, 20, 20))
            .addChild("other", new CanvasRect(20, 0, 20, 20))
            .build();
    }

    private static PanelHistorySnapshotAdapter history(String current) {
        return PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push(current));
    }
}
