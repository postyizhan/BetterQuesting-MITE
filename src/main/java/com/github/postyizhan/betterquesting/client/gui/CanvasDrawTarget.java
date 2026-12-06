package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;

/**
 * Pure logical draw-primitive seam for the canvas stack.
 *
 * <p>The primitives are bounded rectangle fills, text runs, item icons and nine-slice images, plus a clip
 * scope. The seam uses integer coordinates, packed colours, and platform-neutral resource keys,
 * so this package keeps no dependency on the platform's
 * rendering classes. The single implementation that talks to real graphics belongs in the platform
 * layer; everything in {@code client/gui} stays testable without a game client.</p>
 *
 * <h2>Coordinate contract</h2>
 * <p>All coordinates are <em>already-resolved</em> draw coordinates in the platform's scaled GUI
 * space, y-down, origin at the top-left of the screen. {@link CanvasRenderAdapter} performs no
 * coordinate arithmetic: it dispatches exactly the geometry the supplied model carries. Values stay
 * within {@code ±}{@link CanvasRect#MAX_COORDINATE} because every command is built from
 * {@link CanvasRect} and {@link CanvasTextCommand}, which validate that range at construction.</p>
 *
 * <h2>Colour contract</h2>
 * <p>Colours are packed ARGB: alpha in bits 24-31, red 16-23, green 8-15, blue 0-7. This matches the
 * upstream colour value (see {@code GuiColorStatic}, which packs
 * {@code (a&255)<<24 | (r&255)<<16 | (g&255)<<8 | b&255}), so existing theme constants carry over
 * unchanged. Alpha is passed through rather than pre-multiplied or dropped; a fully transparent
 * colour is still dispatched, and how it blends is the implementation's decision.</p>
 *
 * <h2>Protocol</h2>
 * <p>An implementation may assume, and a caller must guarantee:</p>
 * <ul>
 *   <li>{@code width} and {@code height} are strictly positive for both fills and clips — a
 *       zero-area command is dropped before it reaches this interface;</li>
 *   <li>{@code text} is non-null and non-empty;</li>
 *   <li>{@link #beginClip} and {@link #endClip} are balanced, including when a primitive throws.</li>
 * </ul>
 * <p>Clip scopes are not nested by {@link CanvasRenderAdapter} — it opens at most one per draw —
 * but an implementation backed by a scissor stack may still receive nesting from other callers and
 * should restore the enclosing scope on {@link #endClip} rather than disabling clipping outright.</p>
 */
public interface CanvasDrawTarget {
    /**
     * Restricts subsequent primitives to this rectangle until the matching {@link #endClip}.
     *
     * <p>Text is clipped here rather than by the model: {@link CanvasCommandComposition} selects a
     * text command by its anchor point alone, because measuring a glyph run needs font metrics that
     * only the platform has. A run whose anchor is inside the clip can therefore still overflow it,
     * and this scope is what keeps it inside.</p>
     */
    void beginClip(int x, int y, int width, int height);

    /** Restores the clip state that was in effect before the matching {@link #beginClip}. */
    void endClip();

    /**
     * Fills the half-open rectangle {@code [x, x+width) × [y, y+height)} with a packed ARGB colour.
     */
    void fillRectangle(int x, int y, int width, int height, int argb);

    /**
     * Draws the image in nine slices using {@code border} source texels and scaled GUI units.
     * Returns false without painting when the texture is unavailable, so the renderer can paint
     * the command's fallback border. Active clip scopes also apply to this primitive.
     */
    default boolean drawNineSlice(CanvasRect rect, ResourceKey texture, int border, boolean tileCenter) {
        return drawNineSlice(rect, texture, border);
    }

    /** Draws a fallback image using its source border and the current theme's destination border. */
    default boolean drawNineSlice(
        CanvasRect rect, ResourceKey texture, int sourceBorder, int destinationBorder, boolean tileCenter
    ) {
        return drawNineSlice(rect, texture, destinationBorder, tileCenter);
    }

    default boolean drawNineSlice(CanvasRect rect, ResourceKey texture, int border) {
        return false;
    }

    /** Draws the item texture into the given bounds. A missing texture returns false without painting. */
    default boolean drawItemIcon(CanvasRect rect, ResourceKey texture) {
        return false;
    }

    /** Width in scaled GUI units. Drawing targets with font metrics override the unit-glyph default. */
    default int textWidth(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Width of a literal run, equal to the sum of its styled glyph advances. */
    default int textWidth(String text, TextStyle style) {
        return textWidth(text);
    }

    /** Line height in scaled GUI units. Drawing targets with font metrics override the unit-glyph default. */
    default int textHeight() {
        return 1;
    }

    /**
     * Draws one text run whose anchor {@code (x, y)} is the top-left of its glyph box, in a packed
     * ARGB colour. Line breaking, shadow, and glyph metrics are the implementation's concern; this
     * seam carries no formatting state.
     */
    void drawText(int x, int y, String text, int argb);

    /** Draws a text run with a specified font size in scaled GUI units. */
    default void drawText(int x, int y, String text, int argb, int fontSize) {
        drawText(x, y, text, argb);
    }

    /** Draws a literal run with an explicit glyph style and color. */
    default void drawText(int x, int y, String text, int argb, TextStyle style) {
        drawText(x, y, text, argb);
    }

    record TextStyle(boolean bold, boolean italic, boolean underline, boolean strikethrough) {
        public static final TextStyle PLAIN = new TextStyle(false, false, false, false);
    }
}
