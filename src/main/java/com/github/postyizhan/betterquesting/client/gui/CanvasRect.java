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

    /** Tests a screen point against the same half-open bounds as a rectangle fill. */
    public boolean contains(int px, int py) {
        return px >= x && px < x + width && py >= y && py < y + height;
    }

    /** Clips transformed edges before rounding to the bounded draw grid. */
    static CanvasRect clip(CanvasRect viewport, double left, double top, double right, double bottom) {
        left = Math.max(left, viewport.x());
        top = Math.max(top, viewport.y());
        right = Math.min(right, viewport.x() + viewport.width());
        bottom = Math.min(bottom, viewport.y() + viewport.height());
        if (!(right > left && bottom > top)) {
            return null;
        }
        int x = (int) Math.round(left);
        int y = (int) Math.round(top);
        int width = (int) Math.round(right) - x;
        int height = (int) Math.round(bottom) - y;
        return width > 0 && height > 0 ? new CanvasRect(x, y, width, height) : null;
    }

    static void validateCoordinate(int coordinate, String name) {
        if (coordinate < -MAX_COORDINATE || coordinate > MAX_COORDINATE) {
            throw new IllegalArgumentException(name + " outside canvas bounds: " + coordinate);
        }
    }
}
