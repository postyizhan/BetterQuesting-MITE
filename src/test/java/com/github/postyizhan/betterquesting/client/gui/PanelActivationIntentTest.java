package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelActivationIntentTest {
    private static final CanvasRect VIEWPORT = new CanvasRect(0, 0, 100, 80);

    @Test
    void representsAStableNoTargetValue() {
        PanelActivationIntent none = PanelActivationIntent.none();

        assertEquals(PanelActivationIntent.Kind.NONE, none.kind());
        assertEquals(PanelActivationIntent.Source.NONE, none.source());
        assertEquals(Optional.empty(), none.targetNodeId());
        assertEquals(Optional.empty(), none.mouseEvent());
        assertFalse(none.hasTarget());
        assertFalse(none.hasMouseCoordinates());
        assertTrue(none.isNone());
        assertSame(none, PanelActivationIntent.none());
    }

    @Test
    void mouseActivationStoresOnlyTheValidatedValue() {
        PanelInputEvent event = new PanelInputEvent(25.5, 30.5);
        PanelActivationIntent intent = PanelActivationIntent.mouse("front", event);

        assertEquals(PanelActivationIntent.Kind.MOUSE, intent.kind());
        assertEquals(PanelActivationIntent.Source.MOUSE, intent.source());
        assertEquals(Optional.of("front"), intent.targetNodeId());
        assertEquals(Optional.of(event), intent.mouseEvent());
        assertEquals(25.5, intent.mouseX());
        assertEquals(30.5, intent.mouseY());
        assertTrue(intent.hasTarget());
        assertTrue(intent.hasMouseCoordinates());
        assertTrue(intent.isMouse());
    }

    @Test
    void routeAndFocusResolveDeterministicallyWithoutExecutingAnything() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(VIEWPORT)
            .addChild("back", new CanvasRect(10, 10, 30, 30))
            .addChild("front", new CanvasRect(20, 20, 30, 30))
            .build();
        PanelInputHitRoute route = new PanelInputHitRoute(layout);
        PanelInputEvent event = new PanelInputEvent(25.0, 25.0);

        PanelActivationIntent mouse = PanelActivationIntent.fromMouse(route, event);
        assertEquals(Optional.of("front"), mouse.targetNodeId());
        assertEquals(Optional.of(event), mouse.mouseEvent());

        PanelFocusModel backOnly = new PanelFocusModel(layout, List.of("back"));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.fromMouse(backOnly, event));
        assertEquals(Optional.of("back"),
            PanelActivationIntent.fromMouse(backOnly, 15.0, 15.0).targetNodeId());

        PanelFocusModel focused = new PanelFocusModel(layout, List.of("back", "front"))
            .focus("front");
        PanelActivationIntent keyboard = PanelActivationIntent.fromKeyboard(focused);
        assertEquals(PanelActivationIntent.Kind.KEYBOARD, keyboard.kind());
        assertEquals(Optional.of("front"), keyboard.targetNodeId());
        assertEquals(Optional.empty(), keyboard.mouseEvent());
        assertTrue(keyboard.isKeyboard());

        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.fromMouse((PanelInputHitRoute) null, event));
        assertEquals(PanelActivationIntent.none(), PanelActivationIntent.fromMouse(null, null));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.fromMouse(route, (PanelInputEvent) null));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.fromKeyboard(new PanelFocusModel(layout, List.of("front"))));
        assertEquals(PanelActivationIntent.none(), PanelActivationIntent.fromKeyboard(null));
    }

    @Test
    void invalidCoordinatesAndNodeIdsFailClosed() {
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.mouse("front", Double.NaN, 1.0));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.mouse("front", 1.0, Double.POSITIVE_INFINITY));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.mouse("front", CanvasScrollTransform.MAX_COORDINATE + 1.0, 1.0));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.mouse(null, 1.0, 1.0));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.mouse("   ", 1.0, 1.0));
        assertEquals(PanelActivationIntent.none(),
            PanelActivationIntent.mouse("front", (PanelInputEvent) null));
        assertEquals(PanelActivationIntent.none(), PanelActivationIntent.keyboard(null));
        assertEquals(PanelActivationIntent.none(), PanelActivationIntent.keyboard("\t\n"));
        assertEquals(PanelActivationIntent.none(),
            new PanelActivationIntent(null, "front", (PanelInputEvent) null));
        assertEquals(PanelActivationIntent.none(),
            new PanelActivationIntent(PanelActivationIntent.Kind.MOUSE, "front",
                Double.NaN, 1.0));
        assertEquals(PanelActivationIntent.none(),
            new PanelActivationIntent(PanelActivationIntent.Kind.KEYBOARD, "front",
                new PanelInputEvent(1.0, 1.0)));
    }

    @Test
    void valueIsImmutableAndHasDeterministicEquality() {
        PanelActivationIntent left = PanelActivationIntent.mouse("target", 4.0, 5.0);
        PanelActivationIntent right = PanelActivationIntent.mouse(
            "target", new PanelInputEvent(4.0, 5.0));

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left.toString(), right.toString());
        assertTrue(Modifier.isFinal(PanelActivationIntent.class.getModifiers()));
        for (Field field : PanelActivationIntent.class.getDeclaredFields()) {
            assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
            assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
        }
    }
}
