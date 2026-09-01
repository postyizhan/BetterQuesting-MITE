package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Locks the scaled-GUI-space to GL-scissor-space conversion.
 *
 * <p>{@code glScissor} is unaffected by {@code glScale}/{@code glTranslate} and its origin is the
 * <em>bottom</em> left of the framebuffer, while {@code CanvasDrawTarget} coordinates are y-down from
 * the top left of the scaled GUI. Every case below is a hand-computed device-pixel box, so a wrong
 * flip or a missing scale shows up as a concrete number rather than a plausible-looking rectangle.</p>
 */
class ScissorGeometryTest {
    @Test
    void convertsAScaledGuiRectangleIntoDevicePixelsMeasuredFromTheBottom() {
        // 1920x1080 at guiScale 2: the clip spans GUI rows [20, 70) => device rows [40, 140) from
        // the top, so its bottom edge sits 1080 - 140 = 940 device pixels above the framebuffer floor.
        ScissorBox box = ScissorGeometry.toDeviceScissor(10, 20, 100, 50, 2, 1080);

        assertEquals(new ScissorBox(20, 940, 200, 100), box);
    }

    @Test
    void aFullScreenClipCoversExactlyTheWholeFramebuffer() {
        ScissorBox box = ScissorGeometry.toDeviceScissor(0, 0, 640, 360, 3, 1080);

        assertEquals(new ScissorBox(0, 0, 1920, 1080), box);
    }

    /**
     * The flip is the part that silently looks fine when it is wrong, so top and bottom are asserted
     * against each other: a clip hugging the top of the screen must land high in GL space, and one
     * hugging the bottom must land at zero.
     */
    @Test
    void theTopOfTheGuiBecomesTheHighestScissorRowAndTheBottomBecomesZero() {
        ScissorBox top = ScissorGeometry.toDeviceScissor(0, 0, 320, 10, 1, 240);
        ScissorBox bottom = ScissorGeometry.toDeviceScissor(0, 230, 320, 10, 1, 240);

        assertEquals(230, top.y());
        assertEquals(0, bottom.y());
        assertTrue(top.y() > bottom.y());
    }

    /**
     * Deliberate deviation from upstream {@code RenderUtils.startScissor}, which computes
     * {@code (scaledHeight - (y + h)) * f}. {@code ScaledResolution} ceilings its scaled size, so
     * {@code scaledHeight * f} overshoots the real framebuffer by up to {@code f - 1} rows whenever
     * the display height is not a multiple of the scale factor. Flipping against the framebuffer
     * height itself is exact.
     */
    @Test
    void flipsAgainstTheFramebufferHeightRatherThanTheCeilingOfTheScaledHeight() {
        // displayHeight 1081, f=2 => scaledHeight = ceil(1081/2) = 541; upstream would yield
        // (541 - 10) * 2 = 1062, one row above the correct 1081 - 20 = 1061.
        ScissorBox box = ScissorGeometry.toDeviceScissor(0, 0, 320, 10, 2, 1081);

        assertEquals(1061, box.y());
        assertEquals(new ScissorBox(0, 1061, 640, 20), box);
    }

    @Test
    void aClipTallerThanTheFramebufferKeepsANegativeRowRatherThanMovingItsTopEdge() {
        // Off-screen rows are GL's business: only the extents must stay non-negative.
        ScissorBox box = ScissorGeometry.toDeviceScissor(0, 100, 320, 240, 1, 240);

        assertEquals(-100, box.y());
        assertEquals(240, box.height());
    }

    @Test
    void nonPositiveExtentsCollapseToAnEmptyBoxInsteadOfAGlError() {
        ScissorBox zero = ScissorGeometry.toDeviceScissor(10, 20, 0, 50, 2, 1080);
        ScissorBox negative = ScissorGeometry.toDeviceScissor(10, 20, -100, -50, 2, 1080);

        assertEquals(0, zero.width());
        assertTrue(zero.isEmpty());
        assertEquals(0, negative.width());
        assertEquals(0, negative.height());
        assertTrue(negative.isEmpty());
    }

    @Test
    void aMinimizedWindowIsConvertibleAndAnImpossibleScaleFactorIsRejected() {
        assertEquals(new ScissorBox(0, -20, 640, 20),
            ScissorGeometry.toDeviceScissor(0, 0, 320, 10, 2, 0));
        assertThrows(IllegalArgumentException.class,
            () -> ScissorGeometry.toDeviceScissor(0, 0, 320, 10, 0, 1080));
        assertThrows(IllegalArgumentException.class,
            () -> ScissorGeometry.toDeviceScissor(0, 0, 320, 10, -2, 1080));
        assertThrows(IllegalArgumentException.class,
            () -> ScissorGeometry.toDeviceScissor(0, 0, 320, 10, 2, -1));
    }

    @Test
    void deviceSpaceIsNotBoundedByTheCanvasCoordinateLimit() {
        // A 16384-unit clip at scale 4 is 65536 device pixels: CanvasRect could not carry this box.
        ScissorBox box = ScissorGeometry.toDeviceScissor(0, 0, 16_384, 16_384, 4, 1080);

        assertEquals(65_536, box.width());
        assertEquals(65_536, box.height());
    }

    @Test
    void extremeInputsSaturateInsteadOfWrappingIntoAPositiveBoxAtTheWrongPlace() {
        ScissorBox box = ScissorGeometry.toDeviceScissor(
            Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 4, 1080);

        assertEquals(Integer.MAX_VALUE, box.x());
        assertEquals(Integer.MIN_VALUE, box.y());
        assertEquals(Integer.MAX_VALUE, box.width());
    }

    @Test
    void intersectionKeepsTheOverlapAndCollapsesADisjointPairToZeroExtent() {
        ScissorBox parent = new ScissorBox(20, 940, 200, 100);

        assertEquals(new ScissorBox(100, 1000, 120, 40),
            parent.intersect(new ScissorBox(100, 1000, 500, 500)));
        ScissorBox disjoint = parent.intersect(new ScissorBox(500, 940, 100, 100));
        assertEquals(0, disjoint.width());
        assertTrue(disjoint.isEmpty());
    }

    @Test
    void aBoxWithANegativeExtentCannotExistBecauseGlWouldRejectIt() {
        assertThrows(IllegalArgumentException.class, () -> new ScissorBox(0, 0, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> new ScissorBox(0, 0, 10, -1));
    }
}
