package com.github.postyizhan.betterquesting.client.gui;

public record CanvasRect(int x, int y, int width, int height) {
    public static final int MAX_COORDINATE = 16_384;
    public static final int MAX_DIMENSION = 16_384;

    public CanvasRect {
        validateCoordinate(x, "x");
        validateCoordinate(y, "y");
        if (width < 0 || width > MAX_DIMENSION) {
            throw new IllegalArgumentException("width outside canvas bounds: " + width);
        }
        if (height < 0 || height > MAX_DIMENSION) {
            throw new IllegalArgumentException("height outside canvas bounds: " + height);
        }
        if ((long) x + width > MAX_COORDINATE || (long) y + height > MAX_COORDINATE) {
            throw new IllegalArgumentException("rectangle extends outside canvas bounds");
        }
    }

    static void validateCoordinate(int coordinate, String name) {
        if (coordinate < -MAX_COORDINATE || coordinate > MAX_COORDINATE) {
            throw new IllegalArgumentException(name + " outside canvas bounds: " + coordinate);
        }
    }
}
