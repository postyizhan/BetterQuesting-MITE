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
    int nodeWidth,
    int nodeHeight,
    int columnGap,
    int rowGap,
    int controlNormal,
    int controlHover,
    int controlPressed,
    int slotSize,
    int slotGap,
    int selectionColor,
    CanvasNineSliceCommand.Texture panelTexture,
    boolean tileNineSliceCenter,
    int titleFontSize,
    CanvasNineSliceCommand.Texture defaultPanelTexture
) {
    public static final int SLOT_INSET = 2;
    public static final int DETAIL_SIDE_MIN_WIDTH = 280;
    private static final int DEFAULT_SLOT_SIZE = 20;
    private static final int DEFAULT_SLOT_GAP = 4;
    private static final int DEFAULT_CONTROL_NORMAL = 0xFF404040;
    private static final int DEFAULT_CONTROL_HOVER = 0xFF536982;
    private static final int DEFAULT_CONTROL_PRESSED = 0xFF354D6B;
    private static final int DEFAULT_SELECTION_COLOR = 0xFFE6B865;

    /** Emergency copy of the packaged default, used if the resource itself cannot be read. */
    public static final BQTheme DEFAULT = new BQTheme(
        CanvasPanelChrome.BACKGROUND_COLOR, CanvasPanelChrome.BORDER_COLOR,
        0xFF282828, QuestListCanvasModel.TITLE_COLOR, 0xFF1A1A1A, 0xFF779AC5, 0xFF686868,
        QuestListCanvasModel.PADDING, CanvasPanelChrome.BORDER_THICKNESS, 16, null);

    /** Creates a theme with the default quest-line dimensions. */
    public BQTheme(
        int panelBackground, int borderColor, int titleBackground, int titleText,
        int contentBackground, int accentColor, int disabledColor, int padding,
        int borderWidth, int titleHeight, ResourceKey nineSliceTexture
    ) {
        this(panelBackground, borderColor, titleBackground, titleText, contentBackground, accentColor,
            disabledColor, padding, borderWidth, titleHeight, 24, 12, 16, 8, nineSliceTexture);
    }

    /** Creates a theme with the default control colours. */
    public BQTheme(
        int panelBackground, int borderColor, int titleBackground, int titleText,
        int contentBackground, int accentColor, int disabledColor, int padding, int borderWidth,
        int titleHeight, int nodeWidth, int nodeHeight, int columnGap, int rowGap, ResourceKey nineSliceTexture
    ) {
        this(panelBackground, borderColor, titleBackground, titleText, contentBackground, accentColor,
            disabledColor, padding, borderWidth, titleHeight, nodeWidth, nodeHeight, columnGap, rowGap,
            DEFAULT_CONTROL_NORMAL, DEFAULT_CONTROL_HOVER, DEFAULT_CONTROL_PRESSED, nineSliceTexture);
    }

    /** Creates a theme with the default item slot geometry. */
    public BQTheme(
        int panelBackground, int borderColor, int titleBackground, int titleText,
        int contentBackground, int accentColor, int disabledColor, int padding, int borderWidth,
        int titleHeight, int nodeWidth, int nodeHeight, int columnGap, int rowGap,
        int controlNormal, int controlHover, int controlPressed, ResourceKey nineSliceTexture
    ) {
        this(panelBackground, borderColor, titleBackground, titleText, contentBackground, accentColor,
            disabledColor, padding, borderWidth, titleHeight, nodeWidth, nodeHeight, columnGap, rowGap,
            controlNormal, controlHover, controlPressed, DEFAULT_SLOT_SIZE, DEFAULT_SLOT_GAP, nineSliceTexture);
    }

    /** Creates a theme with the default outline colour for the selected quest. */
    public BQTheme(
        int panelBackground, int borderColor, int titleBackground, int titleText,
        int contentBackground, int accentColor, int disabledColor, int padding, int borderWidth, int titleHeight,
        int nodeWidth, int nodeHeight, int columnGap, int rowGap, int controlNormal, int controlHover, int controlPressed,
        int slotSize, int slotGap, ResourceKey nineSliceTexture
    ) {
        this(panelBackground, borderColor, titleBackground, titleText, contentBackground, accentColor, disabledColor,
            padding, borderWidth, titleHeight, nodeWidth, nodeHeight, columnGap, rowGap, controlNormal, controlHover,
            controlPressed, slotSize, slotGap, DEFAULT_SELECTION_COLOR, nineSliceTexture);
    }

    /** Creates a theme with a stretched nine-slice center. */
    public BQTheme(
        int panelBackground, int borderColor, int titleBackground, int titleText,
        int contentBackground, int accentColor, int disabledColor, int padding, int borderWidth, int titleHeight,
        int nodeWidth, int nodeHeight, int columnGap, int rowGap, int controlNormal, int controlHover, int controlPressed,
        int slotSize, int slotGap, int selectionColor, ResourceKey nineSliceTexture
    ) {
        this(panelBackground, borderColor, titleBackground, titleText, contentBackground, accentColor, disabledColor,
            padding, borderWidth, titleHeight, nodeWidth, nodeHeight, columnGap, rowGap, controlNormal, controlHover,
            controlPressed, slotSize, slotGap, selectionColor, nineSliceTexture, false);
    }

    public BQTheme(
        int panelBackground, int borderColor, int titleBackground, int titleText,
        int contentBackground, int accentColor, int disabledColor, int padding, int borderWidth, int titleHeight,
        int nodeWidth, int nodeHeight, int columnGap, int rowGap, int controlNormal, int controlHover, int controlPressed,
        int slotSize, int slotGap, int selectionColor, ResourceKey nineSliceTexture, boolean tileNineSliceCenter
    ) {
        this(panelBackground, borderColor, titleBackground, titleText, contentBackground, accentColor, disabledColor,
            padding, borderWidth, titleHeight, nodeWidth, nodeHeight, columnGap, rowGap, controlNormal, controlHover,
            controlPressed, slotSize, slotGap, selectionColor,
            nineSliceTexture == null ? null : new CanvasNineSliceCommand.Texture(nineSliceTexture, borderWidth),
            tileNineSliceCenter,
            CanvasTextCommand.DEFAULT_FONT_SIZE, null);
    }

    public ResourceKey nineSliceTexture() {
        return panelTexture == null ? null : panelTexture.key();
    }

    public BQTheme {
        checkDimension("padding", padding, 0);
        checkDimension("borderWidth", borderWidth, 1);
        checkDimension("titleHeight", titleHeight, 1);
        checkDimension("titleFontSize", titleFontSize, 1);
        // Two unscaled units still cover one pixel at the minimum quest-line zoom.
        checkDimension("nodeWidth", nodeWidth, 2);
        checkDimension("nodeHeight", nodeHeight, 2);
        checkDimension("columnGap", columnGap, 2);
        checkDimension("rowGap", rowGap, 0);
        checkDimension("slotSize", slotSize, 2 * SLOT_INSET + 1);
        checkDimension("slotGap", slotGap, 0);
    }

    private static void checkDimension(String name, int value, int minimum) {
        if (value < minimum || value > CanvasRect.MAX_DIMENSION) {
            throw new IllegalArgumentException(name + " is outside the canvas dimension range");
        }
    }
}
