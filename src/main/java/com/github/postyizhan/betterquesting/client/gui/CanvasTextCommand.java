package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

public record CanvasTextCommand(int x, int y, String text, int color, int fontSize) implements CanvasCommand {
    public static final int MAX_TEXT_LENGTH = 1_024;
    public static final int DEFAULT_FONT_SIZE = 9;

    public CanvasTextCommand(int x, int y, String text, int color) {
        this(x, y, text, color, DEFAULT_FONT_SIZE);
    }

    public CanvasTextCommand {
        CanvasRect.validateCoordinate(x, "x");
        CanvasRect.validateCoordinate(y, "y");
        Objects.requireNonNull(text, "text");
        if (text.isEmpty() || text.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("text length outside canvas bounds: " + text.length());
        }
        if (fontSize < 1 || fontSize > CanvasRect.MAX_DIMENSION) {
            throw new IllegalArgumentException("fontSize outside canvas bounds: " + fontSize);
        }
    }
}
