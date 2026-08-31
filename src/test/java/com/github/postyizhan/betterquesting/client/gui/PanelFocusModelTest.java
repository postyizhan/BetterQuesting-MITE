package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelFocusModelTest {
    private static final CanvasRect VIEWPORT = new CanvasRect(0, 0, 100, 80);

    @Test
    void snapshotsOrderedFocusableIdsAndDetachesInputCollection() {
        PanelLayoutSnapshot layout = layout();
        List<String> input = new ArrayList<>(List.of("gamma", "alpha", "missing"));
        input.add(null);
        input.add("gamma");

        PanelFocusModel model = new PanelFocusModel(layout, input);
        input.clear();

        assertEquals(List.of("gamma", "alpha"), model.focusableNodeIds());
        assertEquals(Optional.empty(), model.focusedNodeId());
        assertThrows(UnsupportedOperationException.class,
            () -> model.focusableNodeIds().clear());
    }

    @Test
    void focusAndBlurAreExplicitImmutableTransitions() {
        PanelFocusModel unfocused = new PanelFocusModel(layout(), List.of("alpha", "beta", "gamma"));
        PanelFocusModel focused = unfocused.focus("beta");

        assertEquals(Optional.empty(), unfocused.focusedNodeId());
        assertEquals(Optional.of("beta"), focused.focusedNodeId());
        assertEquals(1, focused.focusedIndex());
        assertSame(unfocused, unfocused.focus(null));
        assertSame(unfocused, unfocused.focus("not-a-node"));
        assertSame(focused, focused.focus("not-a-node"));

        PanelFocusModel blurred = focused.blur();
        assertEquals(Optional.empty(), blurred.focusedNodeId());
        assertEquals(Optional.of("beta"), focused.focusedNodeId());
        assertSame(unfocused, unfocused.blur());
    }

    @Test
    void nextAndPreviousNavigationWrapDeterministically() {
        PanelFocusModel model = new PanelFocusModel(layout(), List.of("alpha", "beta", "gamma"));

        PanelFocusModel first = model.next();
        PanelFocusModel second = first.next();
        PanelFocusModel wrappedNext = second.next();
        PanelFocusModel last = model.previous();
        PanelFocusModel wrappedPrevious = last.previous();

        assertEquals(Optional.of("alpha"), first.focusedNodeId());
        assertEquals(Optional.of("beta"), second.focusedNodeId());
        assertEquals(Optional.of("gamma"), wrappedNext.focusedNodeId());
        assertEquals(Optional.of("gamma"), last.focusedNodeId());
        assertEquals(Optional.of("beta"), wrappedPrevious.focusedNodeId());
    }

    @Test
    void invalidAndOutOfRangeIndexesFailClosed() {
        PanelFocusModel model = new PanelFocusModel(layout(), List.of("alpha", "beta", "gamma"));

        assertSame(model, model.focus(-1));
        assertSame(model, model.focus(3));
        assertEquals(-1, model.focusedIndex());
        assertSame(model, model.navigateFrom(null, 1));
        assertSame(model, model.navigateFrom("not-a-node", -1));
        assertEquals(Optional.empty(), model.nodeIdAt(-1));
        assertEquals(Optional.empty(), model.nodeIdAt(3));
    }

    @Test
    void hitFocusUsesPanelInputHitRouteAndFailsClosed() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(VIEWPORT)
            .addChild("back", new CanvasRect(10, 10, 30, 30))
            .addChild("front", new CanvasRect(20, 20, 30, 30))
            .build();
        PanelFocusModel model = new PanelFocusModel(layout, List.of("back", "front"));

        assertEquals(Optional.of("front"), model.focusAt(new PanelInputEvent(25.0, 25.0))
            .focusedNodeId());
        assertEquals(Optional.of("front"), model.focusAt(25.0, 25.0).focusedNodeId());
        assertSame(model, model.focusAt((PanelInputEvent) null));
        assertSame(model, model.focusAt(Double.NaN, 25.0));
        assertSame(model, model.focusAt(25.0, Double.POSITIVE_INFINITY));
        assertSame(model, model.focusAt(-1.0, -1.0));

        PanelFocusModel backOnly = new PanelFocusModel(layout, List.of("back"));
        assertSame(backOnly, backOnly.focusAt(25.0, 25.0));
        assertEquals(Optional.of("back"), backOnly.focusAt(15.0, 15.0).focusedNodeId());
    }

    @Test
    void emptyFocusableSetNavigatesAndHitsWithoutCreatingFocus() {
        PanelFocusModel model = new PanelFocusModel(layout(), List.of());

        assertSame(model, model.next());
        assertSame(model, model.previous());
        assertSame(model, model.focusAt(1.0, 1.0));
        assertEquals(Optional.empty(), model.focusedNodeId());
    }

    private static PanelLayoutSnapshot layout() {
        return PanelLayoutSnapshot.builder(VIEWPORT)
            .addChild("alpha", new CanvasRect(0, 0, 10, 10))
            .addChild("beta", new CanvasRect(20, 0, 10, 10))
            .addChild("gamma", new CanvasRect(40, 0, 10, 10))
            .build();
    }
}
