package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.Objects;

/** A nine-slice image with a solid border fallback. A null texture requests the fallback. */
public record CanvasNineSliceCommand(
    CanvasRect rectangle, ResourceKey texture, int borderWidth, int fallbackColor, boolean tileCenter
) implements CanvasCommand {
    public CanvasNineSliceCommand(CanvasRect rectangle, ResourceKey texture, int borderWidth, int fallbackColor) {
        this(rectangle, texture, borderWidth, fallbackColor, false);
    }

    public CanvasNineSliceCommand {
        Objects.requireNonNull(rectangle, "rectangle");
        if (borderWidth <= 0 || borderWidth > CanvasRect.MAX_DIMENSION) {
            throw new IllegalArgumentException("borderWidth outside canvas bounds: " + borderWidth);
        }
    }

    /**
     * The four cuts along one destination axis. On a narrow axis the two borders share the
     * available space. The leading border gets the extra pixel when the size is odd.
     */
    public static int[] destinationCuts(int origin, int size, int borderWidth) {
        int leading = Math.min(borderWidth, (size + 1) / 2);
        int trailing = Math.min(borderWidth, size - leading);
        return new int[] {origin, origin + leading, origin + size - trailing, origin + size};
    }
}
