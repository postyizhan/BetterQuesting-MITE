package com.github.postyizhan.betterquesting.platform.fml.client;

/**
 * Converts a scaled-GUI-space rectangle into a GL scissor box, in pure arithmetic.
 *
 * <p>Three facts drive every line here. {@code glScissor} is not affected by {@code glScale} or
 * {@code glTranslate}, so the scale factor has to be applied by hand. Its origin is the bottom left
 * of the framebuffer while {@code CanvasDrawTarget} coordinates are y-down from the top left, so the
 * vertical axis has to be flipped. And its extents are device pixels, so they are multiplied rather
 * than left in GUI units.</p>
 *
 * <p>Nothing in this class touches GL or {@code Minecraft}: the caller passes in the scale factor and
 * framebuffer height it read from the platform.</p>
 */
public final class ScissorGeometry {
    private ScissorGeometry() {
    }

    /**
     * Maps the half-open GUI rectangle {@code [x, x+width) × [y, y+height)} onto device pixels with
     * the vertical axis flipped.
     *
     * @param scaleFactor      {@code ScaledResolution.getScaleFactor()}, at least 1
     * @param framebufferHeight {@code Minecraft.displayHeight}, non-negative
     */
    public static ScissorBox toDeviceScissor(
        int x,
        int y,
        int width,
        int height,
        int scaleFactor,
        int framebufferHeight
    ) {
        if (scaleFactor < 1) {
            throw new IllegalArgumentException("scale factor must be at least 1: " + scaleFactor);
        }
        if (framebufferHeight < 0) {
            throw new IllegalArgumentException(
                "framebuffer height must be non-negative: " + framebufferHeight);
        }
        long scale = scaleFactor;
        long deviceLeft = x * scale;
        long deviceRight = ((long) x + width) * scale;
        long deviceTop = y * scale;
        long deviceBottom = ((long) y + height) * scale;
        // The flip: GL measures up from the framebuffer floor, so the GUI rectangle's bottom edge is
        // what sets the scissor origin. Flipping against framebufferHeight rather than
        // scaledHeight * scaleFactor matters because ScaledResolution ceilings its scaled size, so the
        // product overshoots the real framebuffer by up to scaleFactor - 1 rows.
        return ScissorBox.of(
            deviceLeft, framebufferHeight - deviceBottom, deviceRight - deviceLeft,
            deviceBottom - deviceTop);
    }
}
