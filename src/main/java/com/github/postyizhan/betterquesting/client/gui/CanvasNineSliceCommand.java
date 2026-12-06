package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.Objects;

/** A nine-slice image with an optional default image and a solid border fallback. */
public record CanvasNineSliceCommand(
    CanvasRect rectangle, Texture panelTexture, int borderWidth, int fallbackColor, boolean tileCenter,
    Texture defaultTexture
) implements CanvasCommand {
    /** The default image's own source border, in texels. */
    public record Texture(ResourceKey key, int borderWidth) {
        public Texture {
            Objects.requireNonNull(key, "key");
            checkBorder(borderWidth);
        }
    }

    public CanvasNineSliceCommand(CanvasRect rectangle, ResourceKey texture, int borderWidth, int fallbackColor) {
        this(rectangle, texture, borderWidth, fallbackColor, false);
    }

    public CanvasNineSliceCommand(
        CanvasRect rectangle, ResourceKey texture, int borderWidth, int fallbackColor, boolean tileCenter
    ) {
        this(rectangle, texture == null ? null : new Texture(texture, borderWidth),
            borderWidth, fallbackColor, tileCenter, null);
    }

    public CanvasNineSliceCommand {
        Objects.requireNonNull(rectangle, "rectangle");
        checkBorder(borderWidth);
    }

    public ResourceKey texture() {
        return panelTexture == null ? null : panelTexture.key();
    }

    private static void checkBorder(int borderWidth) {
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
