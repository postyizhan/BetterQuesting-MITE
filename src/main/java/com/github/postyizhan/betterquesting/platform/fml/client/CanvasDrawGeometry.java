package com.github.postyizhan.betterquesting.platform.fml.client;

/**
 * The two pure decisions taken before a canvas primitive reaches the platform.
 *
 * <p>Both exist because MITE's drawing API does not say what the {@code CanvasDrawTarget} seam says.
 * {@code Gui.drawRect} takes two corner points where the seam carries extents, and
 * {@code FontRenderer} rewrites a nearly transparent colour into an opaque one where the seam expects
 * alpha to be honoured. Neither is arithmetic the caller can be trusted to redo per call site.</p>
 */
public final class CanvasDrawGeometry {
    /**
     * Alpha's top six bits, the mask {@code FontRenderer.renderString} tests before forcing
     * {@code argb |= 0xFF000000}. A colour that fails it would be painted fully opaque.
     */
    public static final int FONT_OPACITY_FORCING_MASK = 0xFC000000;

    private CanvasDrawGeometry() {
    }

    /** The two corner points {@code Gui.drawRect} expects, from a half-open origin-plus-extent box. */
    public record Corners(int left, int top, int right, int bottom) {
    }

    /**
     * Converts {@code [x, x+width) × [y, y+height)} into the corner pair {@code Gui.drawRect} takes.
     * Sums saturate rather than wrap, so an absurd extent cannot fold the far corner behind the near
     * one and paint an inverted rectangle.
     */
    public static Corners fillCorners(int x, int y, int width, int height) {
        return new Corners(x, y, saturatingSum(x, width), saturatingSum(y, height));
    }

    /**
     * True when {@code argb} may be handed to {@code FontRenderer} as-is.
     *
     * <p>Alpha 0-3 is rejected. {@code FontRenderer.renderString} would rewrite it to fully opaque,
     * while {@code Gui.drawRect} blends the very same colour to nothing, so honouring it would make
     * one seam operation contradict the other. Dropping the run costs at most 3/255 of intended
     * opacity; drawing it would be wrong by two orders of magnitude.</p>
     */
    public static boolean isTextVisible(int argb) {
        // The font's own mask is the threshold, so the boundary cannot drift away from the rewrite it
        // is guarding against.
        return (argb & FONT_OPACITY_FORCING_MASK) != 0;
    }

    private static int saturatingSum(int origin, int extent) {
        long sum = (long) origin + extent;
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, sum));
    }
}
