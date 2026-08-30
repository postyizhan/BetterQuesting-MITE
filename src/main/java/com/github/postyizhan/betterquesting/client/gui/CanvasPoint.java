package com.github.postyizhan.betterquesting.client.gui;

/** A finite point used by the client-only canvas coordinate seam. */
public record CanvasPoint(double x, double y) {
    public CanvasPoint {
        CanvasScrollTransform.requireCoordinate(x, "x");
        CanvasScrollTransform.requireCoordinate(y, "y");
    }

    public CanvasPoint translated(double dx, double dy) {
        CanvasScrollTransform.requireCoordinate(dx, "dx");
        CanvasScrollTransform.requireCoordinate(dy, "dy");
        double translatedX = x + dx;
        double translatedY = y + dy;
        CanvasScrollTransform.requireCoordinate(translatedX, "translated x");
        CanvasScrollTransform.requireCoordinate(translatedY, "translated y");
        return new CanvasPoint(translatedX, translatedY);
    }
}
