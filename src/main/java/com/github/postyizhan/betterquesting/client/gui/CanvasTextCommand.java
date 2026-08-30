package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

public record CanvasTextCommand(int x, int y, String text, int color) implements CanvasCommand {
    public static final int MAX_TEXT_LENGTH = 1_024;

    public CanvasTextCommand {
        CanvasRect.validateCoordinate(x, "x");
        CanvasRect.validateCoordinate(y, "y");
        Objects.requireNonNull(text, "text");
        if (text.isEmpty() || text.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("text length outside canvas bounds: " + text.length());
        }
    }
}
