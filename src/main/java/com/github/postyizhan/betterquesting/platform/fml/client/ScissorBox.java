package com.github.postyizhan.betterquesting.platform.fml.client;

/**
 * A GL scissor rectangle in <em>device pixels</em>, y-up from the bottom of the framebuffer.
 *
 * <p>Deliberately not a {@code CanvasRect}: that type caps coordinates at 16384, while a device-pixel
 * box is the GUI rectangle multiplied by the scale factor and can exceed the cap on a high-density
 * display (a full 16384-unit canvas at scale 4 is 65536 pixels wide).</p>
 *
 * <p>The extents are non-negative by construction because {@code glScissor} raises
 * {@code GL_INVALID_VALUE} for a negative width or height. The position is left unconstrained: a box
 * partly or wholly off-screen is legal and simply clips everything away.</p>
 */
public record ScissorBox(int x, int y, int width, int height) {
    public ScissorBox {
        if (width < 0 || height < 0) {
            throw new IllegalArgumentException(
                "scissor extents must be non-negative: " + width + "x" + height);
        }
    }

    /**
     * Builds a box from arithmetic that may have run outside {@code int} range, saturating each
     * component rather than wrapping, and clamping the extents to zero.
     */
    public static ScissorBox of(long x, long y, long width, long height) {
        return new ScissorBox(
            saturate(x), saturate(y), saturate(Math.max(0L, width)), saturate(Math.max(0L, height)));
    }

    /** True when this box admits no pixels, so nothing inside the scope can be drawn. */
    public boolean isEmpty() {
        return width == 0 || height == 0;
    }

    /**
     * Returns the overlap of this box and {@code other}, empty when they are disjoint. Edges are
     * half-open, and the extents are clamped at zero so a disjoint pair never yields a negative one.
     */
    public ScissorBox intersect(ScissorBox other) {
        long left = Math.max(x, other.x);
        long bottom = Math.max(y, other.y);
        // Long arithmetic throughout: both operands may already sit at a saturated extreme.
        long right = Math.min((long) x + width, (long) other.x + other.width);
        long top = Math.min((long) y + height, (long) other.y + other.height);
        return ScissorBox.of(left, bottom, right - left, top - bottom);
    }

    private static int saturate(long value) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }
}
