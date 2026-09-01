package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Locks the two pure decisions {@code MiteCanvasDrawTarget} makes before it touches the platform:
 * how an extent-shaped fill becomes {@code Gui.drawRect}'s two corner points, and whether a text
 * colour may be handed to {@code FontRenderer} at all.
 */
class CanvasDrawGeometryTest {
    @Test
    void fillCornersTurnExtentsIntoTheHalfOpenFarCorner() {
        CanvasDrawGeometry.Corners corners = CanvasDrawGeometry.fillCorners(10, 20, 100, 50);

        assertEquals(10, corners.left());
        assertEquals(20, corners.top());
        // Gui.drawRect takes two corner points, so the far corner is origin + extent, not the extent.
        assertEquals(110, corners.right());
        assertEquals(70, corners.bottom());
    }

    @Test
    void fillCornersKeepANegativeOriginAndStayOrdered() {
        CanvasDrawGeometry.Corners corners = CanvasDrawGeometry.fillCorners(-30, -40, 10, 20);

        assertEquals(-30, corners.left());
        assertEquals(-40, corners.top());
        assertEquals(-20, corners.right());
        assertEquals(-20, corners.bottom());
        assertTrue(corners.right() > corners.left());
        assertTrue(corners.bottom() > corners.top());
    }

    @Test
    void fillCornersSaturateInsteadOfWrappingPastIntegerRange() {
        CanvasDrawGeometry.Corners corners =
            CanvasDrawGeometry.fillCorners(Integer.MAX_VALUE - 1, Integer.MAX_VALUE - 1, 100, 100);

        assertEquals(Integer.MAX_VALUE, corners.right());
        assertEquals(Integer.MAX_VALUE, corners.bottom());
    }

    /**
     * {@code FontRenderer.renderString} rewrites {@code argb |= 0xFF000000} when
     * {@code (argb & 0xFC000000) == 0}, so alpha 0-3 would be painted fully opaque while
     * {@code Gui.drawRect} blends the same alpha to nothing. The decision is to drop the run.
     */
    @Test
    void textAlphaBelowFourIsNotDrawnBecauseTheFontWouldForceItOpaque() {
        assertFalse(CanvasDrawGeometry.isTextVisible(0x00FFFFFF));
        assertFalse(CanvasDrawGeometry.isTextVisible(0x01FFFFFF));
        assertFalse(CanvasDrawGeometry.isTextVisible(0x03FFFFFF));
        assertFalse(CanvasDrawGeometry.isTextVisible(0x00000000));
    }

    @Test
    void textAlphaOfFourAndAboveIsPassedThroughUnchanged() {
        assertTrue(CanvasDrawGeometry.isTextVisible(0x04FFFFFF));
        assertTrue(CanvasDrawGeometry.isTextVisible(0x40FFFFFF));
        assertTrue(CanvasDrawGeometry.isTextVisible(0xFF000000));
        assertTrue(CanvasDrawGeometry.isTextVisible(0xFFFFFFFF));
    }

    /**
     * The threshold is the font's own mask, not a rounded-off guess: only alpha's top six bits are
     * tested, so the boundary sits exactly between 3 and 4 and no other colour channel moves it.
     */
    @Test
    void onlyAlphaDecidesTextVisibilityAndTheBoundarySitsBetweenThreeAndFour() {
        for (int alpha = 0; alpha <= 255; alpha++) {
            int argb = alpha << 24 | 0x00ABCDEF;
            assertEquals(alpha >= 4, CanvasDrawGeometry.isTextVisible(argb), "alpha=" + alpha);
        }
    }
}
