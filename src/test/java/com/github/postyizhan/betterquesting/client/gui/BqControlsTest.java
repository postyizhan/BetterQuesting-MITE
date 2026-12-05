package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BqControlsTest {
    private static final CanvasRect BOUNDS = new CanvasRect(14, 20, 20, 18);

    @Test
    void hitTestUsesHalfOpenScreenBounds() {
        BqControls controls = new BqControls(List.of(button("button", BOUNDS, true)));
        Optional<String> button = Optional.of("button");

        assertEquals(button, controls.hitTest(14, 29), "left edge (14,29)");
        assertEquals(button, controls.hitTest(24, 20), "top edge (24,20)");
        assertEquals(button, controls.hitTest(14, 20), "top-left corner (14,20)");
        assertEquals(button, controls.hitTest(33, 37), "last pixel (33,37)");
        assertEquals(Optional.empty(), controls.hitTest(13, 29), "before left edge (13,29)");
        assertEquals(Optional.empty(), controls.hitTest(24, 19), "before top edge (24,19)");
        assertEquals(Optional.empty(), controls.hitTest(34, 29), "right edge (34,29)");
        assertEquals(Optional.empty(), controls.hitTest(24, 38), "bottom edge (24,38)");
    }

    @Test
    void hitTestChoosesLastEnabledControlInPaintOrder() {
        BqButton back = button("back", BOUNDS, true);
        BqTab front = new BqTab("front", new CanvasRect(20, 25, 20, 18), "test.front", true, false);
        BqButton disabled = button("disabled", BOUNDS, false);
        BqControls controls = new BqControls(List.of(back, front, disabled));

        assertEquals(Optional.of("front"), controls.hitTest(24, 28));
        assertEquals(Optional.of("back"), controls.hitTest(15, 21));
        controls.move(24, 28);
        assertTrue(front.hovered());
        assertFalse(back.hovered());
        assertFalse(disabled.hovered());
    }

    @Test
    void heldButtonOnlyLooksPressedWhileStillUnderThePointer() {
        BqButton button = button("button", BOUNDS, true);
        BqButton other = button("other", new CanvasRect(34, 20, 20, 18), true);
        BqControls controls = new BqControls(List.of(button, other));

        assertTrue(controls.press(20, 22));
        assertTrue(button.pressed());

        controls.move(40, 22);
        assertFalse(button.hovered());
        assertFalse(button.pressed());
        assertTrue(other.hovered());
        assertFalse(other.pressed());

        controls.move(20, 22);
        assertTrue(button.pressed());
        assertEquals(Optional.of("button"), controls.release(20, 22));
        assertTrue(button.hovered());
        assertFalse(button.pressed());
    }

    @Test
    void zeroExtentControlsHaveNoHitArea() {
        BqControls controls = new BqControls(List.of(
            button("zeroWidth", new CanvasRect(14, 20, 0, 18), true),
            button("zeroHeight", new CanvasRect(22, 10, 20, 0), true)));

        assertEquals(Optional.empty(), controls.hitTest(14, 20));
        assertEquals(Optional.empty(), controls.hitTest(22, 10));
    }

    private static BqButton button(String id, CanvasRect bounds, boolean enabled) {
        return new BqButton(id, bounds, "test." + id, enabled);
    }
}
