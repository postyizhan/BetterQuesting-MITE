package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;

/** Immutable canvas colours (ARGB) and dimensions (scaled GUI units). */
public record BQTheme(
    int panelBackground,
    int borderColor,
    int titleBackground,
    int titleText,
    int contentBackground,
    int accentColor,
    int disabledColor,
    int padding,
    int borderWidth,
    int titleHeight,
    ResourceKey nineSliceTexture
) {
    /** Emergency copy of the packaged default, used if the resource itself cannot be read. */
    public static final BQTheme DEFAULT = new BQTheme(
        CanvasPanelChrome.BACKGROUND_COLOR, CanvasPanelChrome.BORDER_COLOR,
        0xFF282828, QuestListCanvasModel.TITLE_COLOR, 0xFF1A1A1A, 0xFF779AC5, 0xFF686868,
        QuestListCanvasModel.PADDING, CanvasPanelChrome.BORDER_THICKNESS, 16, null);

    public BQTheme {
        checkDimension("padding", padding, 0);
        checkDimension("borderWidth", borderWidth, 1);
        checkDimension("titleHeight", titleHeight, 1);
    }

    private static void checkDimension(String name, int value, int minimum) {
        if (value < minimum || value > CanvasRect.MAX_DIMENSION) {
            throw new IllegalArgumentException(name + " is outside the canvas dimension range");
        }
    }
}
