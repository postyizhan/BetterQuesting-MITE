package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasNineSliceCommand;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import java.util.ArrayList;
import java.util.List;

/**
 * Converts canvas geometry and colours into the arguments needed by the platform primitives.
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

    record TextureSlice(CanvasRect destination, CanvasRect source, boolean tiled) {}

    /** Maps the panel's outside edges to equally sized source texels, even when corners are cropped. */
    static List<TextureSlice> nineSlices(CanvasRect rect, int width, int height, int border, boolean tileCenter) {
        return nineSlices(rect, width, height, border, border, tileCenter);
    }

    static List<TextureSlice> nineSlices(
        CanvasRect rect, int width, int height, int sourceBorder, int destinationBorder, boolean tileCenter
    ) {
        int[] x = CanvasNineSliceCommand.destinationCuts(rect.x(), rect.width(), destinationBorder);
        int[] y = CanvasNineSliceCommand.destinationCuts(rect.y(), rect.height(), destinationBorder);
        int[] u = sourceCuts(x, width, sourceBorder, destinationBorder);
        int[] v = sourceCuts(y, height, sourceBorder, destinationBorder);
        List<TextureSlice> slices = new ArrayList<>(9);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                if (x[column] < x[column + 1] && y[row] < y[row + 1]) {
                    slices.add(new TextureSlice(slice(x, y, column, row), slice(u, v, column, row),
                        tileCenter && row == 1 && column == 1));
                }
            }
        }
        return slices;
    }

    private static int[] sourceCuts(int[] destination, int size, int sourceBorder, int destinationBorder) {
        int leading = destination[1] - destination[0];
        int trailing = destination[3] - destination[2];
        int sourceLeading = leading == destinationBorder ? sourceBorder : Math.min(sourceBorder, leading);
        int sourceTrailing = trailing == destinationBorder ? sourceBorder : Math.min(sourceBorder, trailing);
        return new int[] {0, sourceLeading, size - sourceTrailing, size};
    }

    private static CanvasRect slice(int[] x, int[] y, int column, int row) {
        return new CanvasRect(x[column], y[row], x[column + 1] - x[column], y[row + 1] - y[row]);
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
