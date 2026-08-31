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

class PanelNavigationModelTest {
    @Test
    void startsIdleAndKeepsTheCurrentPanelAcrossRecordedRequests() {
        PanelNavigationModel model = PanelNavigationModel.of("home");

        assertEquals("home", model.currentPanelId());
        assertEquals(Optional.of("home"), model.currentPanel());
        assertEquals(PanelNavigationModel.Intent.NONE, model.intent());
        assertEquals(Optional.empty(), model.targetPanelId());
        assertTrue(model.isIdle());
        assertFalse(model.hasNavigationIntent());

        PanelNavigationModel back = model.back();
        PanelNavigationModel forward = model.forward();
        PanelNavigationModel switched = model.switchTo("details");

        assertEquals("home", back.currentPanelId());
        assertEquals(PanelNavigationModel.Intent.BACK, back.intent());
        assertEquals("home", forward.currentPanelId());
        assertEquals(PanelNavigationModel.Intent.FORWARD, forward.intent());
        assertEquals("home", switched.currentPanelId());
        assertEquals(PanelNavigationModel.Intent.SWITCH, switched.intent());
        assertEquals(Optional.of("details"), switched.targetPanelId());
        assertEquals(PanelNavigationModel.Intent.NONE, model.intent());
        assertSame(model, model.clearIntent());
    }

    @Test
    void transitionsAreDeterministicAndIdempotent() {
        PanelNavigationModel model = PanelNavigationModel.of("home");

        PanelNavigationModel back = model.back();
        PanelNavigationModel forward = model.forward();
        assertSame(back, back.back());
        assertSame(forward, forward.forward());
        PanelNavigationModel switched = model.switchTo("details");
        assertSame(switched, switched.switchTo("details"));
        assertSame(model, model.switchTo("home"));
        assertEquals(model, back.clearIntent());
        assertEquals(model, forward.clearIntent());
    }

    @Test
    void activationIntentAndFocusResolveToARecordedPanelSwitch() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(new CanvasRect(0, 0, 100, 80))
            .addChild("details", new CanvasRect(0, 0, 20, 20))
            .build();
        PanelFocusModel focus = new PanelFocusModel(layout, List.of("details")).focus("details");
        PanelActivationIntent keyboard = PanelActivationIntent.fromKeyboard(focus);
        PanelActivationIntent mouse = PanelActivationIntent.mouse("details", 5.0, 6.0);
        PanelNavigationModel model = PanelNavigationModel.of("home");

        assertEquals(PanelNavigationModel.Intent.SWITCH, model.transition(keyboard).intent());
        assertEquals(Optional.of("details"), model.transition(keyboard).targetPanelId());
        assertEquals(model.transition(keyboard), model.transition(mouse));
        assertEquals(model.transition(keyboard), model.transition(focus));
        assertEquals(PanelNavigationModel.Intent.NONE, model.intent());
    }

    @Test
    void malformedIdsAndRequestsFailClosedWithoutChangingTheValue() {
        PanelNavigationModel model = PanelNavigationModel.of("home");
        String overlong = "x".repeat(PanelNavigationModel.MAX_PANEL_ID_LENGTH + 1);

        assertSame(model, model.switchTo(null));
        assertSame(model, model.switchTo(""));
        assertSame(model, model.switchTo(" \t\n"));
        assertSame(model, model.switchTo(overlong));
        assertSame(model, model.transition((PanelActivationIntent) null));
        assertSame(model, model.transition(PanelActivationIntent.none()));
        assertSame(model, model.transition(PanelNavigationModel.Intent.SWITCH));
        assertSame(model, model.transition((PanelFocusModel) null));
        assertSame(PanelNavigationModel.empty(), PanelNavigationModel.of(null));
        assertSame(PanelNavigationModel.empty(), PanelNavigationModel.of("\t"));
        assertFalse(PanelNavigationModel.isValidPanelId(overlong));
    }

    @Test
    void valueIsImmutableAndHasStableEquality() {
        PanelNavigationModel left = PanelNavigationModel.of("home").switchTo("details");
        PanelNavigationModel right = PanelNavigationModel.of("home").switchTo("details");

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left.toString(), right.toString());
        assertTrue(Modifier.isFinal(PanelNavigationModel.class.getModifiers()));
        for (Field field : PanelNavigationModel.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
                assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
            }
        }
    }
}
