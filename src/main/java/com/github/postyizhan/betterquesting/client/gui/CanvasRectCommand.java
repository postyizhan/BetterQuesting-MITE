package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

public record CanvasRectCommand(CanvasRect rectangle, int color) implements CanvasCommand {
    public CanvasRectCommand {
        Objects.requireNonNull(rectangle, "rectangle");
    }
}
