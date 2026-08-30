package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

/**
 * Pure, bounded transform and scrolling state for a canvas.
 *
 * <p>The viewport origin is in screen coordinates. Local coordinates are relative to that
 * viewport, while content coordinates are in the unscaled canvas space. Every operation returns
 * a new value; no rendering, input, or mutable GUI tree is involved.</p>
 */
public final class CanvasScrollTransform {
    /** Maximum width or height accepted for either side of the transform. */
    public static final int MAX_DIMENSION = CanvasRect.MAX_DIMENSION;
    /** Maximum magnitude for a coordinate or scroll input before it is considered overflowing. */
    public static final double MAX_COORDINATE = 1_000_000_000.0;
    /** Scale limits keep viewport-to-content arithmetic bounded and deterministic. */
    public static final double MIN_SCALE = MAX_DIMENSION / MAX_COORDINATE;
    public static final double MAX_SCALE = MAX_COORDINATE / MAX_DIMENSION;

    private final CanvasRect viewport;
    private final int contentWidth;
    private final int contentHeight;
    private final double scale;
    private final double scrollX;
    private final double scrollY;
    private final Snapshot snapshot;

    public CanvasScrollTransform(CanvasRect viewport, int contentWidth, int contentHeight) {
        this(viewport, contentWidth, contentHeight, 1.0, 0.0, 0.0);
    }

    public CanvasScrollTransform(CanvasRect viewport, int contentWidth, int contentHeight, double scale) {
        this(viewport, contentWidth, contentHeight, scale, 0.0, 0.0);
    }

    public CanvasScrollTransform(
        CanvasRect viewport,
        int contentWidth,
        int contentHeight,
        double scale,
        double scrollX,
        double scrollY
    ) {
        this.viewport = validateViewport(viewport);
        validateDimension(contentWidth, "contentWidth");
        validateDimension(contentHeight, "contentHeight");
        this.contentWidth = contentWidth;
        this.contentHeight = contentHeight;
        this.scale = validateScale(scale);
        validateTransformRange(this.viewport, contentWidth, contentHeight, this.scale);
        this.scrollX = clampScroll(scrollX, maxScroll(contentWidth, this.viewport.width(), this.scale), "scrollX");
        this.scrollY = clampScroll(scrollY, maxScroll(contentHeight, this.viewport.height(), this.scale), "scrollY");
        this.snapshot = new Snapshot(
            this.viewport, this.contentWidth, this.contentHeight, this.scale, this.scrollX, this.scrollY);
    }

    public static CanvasScrollTransform of(CanvasRect viewport, int contentWidth, int contentHeight) {
        return new CanvasScrollTransform(viewport, contentWidth, contentHeight);
    }

    public static CanvasScrollTransform of(
        CanvasRect viewport, int contentWidth, int contentHeight, double scale
    ) {
        return new CanvasScrollTransform(viewport, contentWidth, contentHeight, scale);
    }

    public static CanvasScrollTransform of(
        CanvasRect viewport,
        int contentWidth,
        int contentHeight,
        double scale,
        double scrollX,
        double scrollY
    ) {
        return new CanvasScrollTransform(viewport, contentWidth, contentHeight, scale, scrollX, scrollY);
    }

    public CanvasRect viewport() {
        return viewport;
    }

    public int contentWidth() {
        return contentWidth;
    }

    public int contentHeight() {
        return contentHeight;
    }

    public double scale() {
        return scale;
    }

    public double scrollX() {
        return scrollX;
    }

    public double scrollY() {
        return scrollY;
    }

    public double maxScrollX() {
        return maxScroll(contentWidth, viewport.width(), scale);
    }

    public double maxScrollY() {
        return maxScroll(contentHeight, viewport.height(), scale);
    }

    public Snapshot snapshot() {
        return snapshot;
    }

    public CanvasRect contentBounds() {
        return new CanvasRect(0, 0, contentWidth, contentHeight);
    }

    public CanvasScrollTransform withScroll(double nextScrollX, double nextScrollY) {
        return new CanvasScrollTransform(viewport, contentWidth, contentHeight, scale, nextScrollX, nextScrollY);
    }

    public CanvasScrollTransform scrollTo(double nextScrollX, double nextScrollY) {
        return withScroll(nextScrollX, nextScrollY);
    }

    public CanvasScrollTransform withScrollX(double nextScrollX) {
        return withScroll(nextScrollX, scrollY);
    }

    public CanvasScrollTransform withScrollY(double nextScrollY) {
        return withScroll(scrollX, nextScrollY);
    }

    public CanvasScrollTransform scrollBy(double deltaX, double deltaY) {
        requireCoordinate(deltaX, "deltaX");
        requireCoordinate(deltaY, "deltaY");
        return withScroll(checkedAdd(scrollX, deltaX, "scrollX"), checkedAdd(scrollY, deltaY, "scrollY"));
    }

    public CanvasScrollTransform withScale(double nextScale) {
        return new CanvasScrollTransform(viewport, contentWidth, contentHeight, nextScale, scrollX, scrollY);
    }

    /** Converts a point relative to the viewport's top-left into content coordinates. */
    public CanvasPoint localToContent(double localX, double localY) {
        requireCoordinate(localX, "localX");
        requireCoordinate(localY, "localY");
        return new CanvasPoint(
            checkedCoordinate(scrollX + localX / scale, "content x"),
            checkedCoordinate(scrollY + localY / scale, "content y"));
    }

    public CanvasPoint localToContent(CanvasPoint local) {
        Objects.requireNonNull(local, "local");
        return localToContent(local.x(), local.y());
    }

    /** Converts an absolute screen point into content coordinates. */
    public CanvasPoint screenToContent(double screenX, double screenY) {
        requireCoordinate(screenX, "screenX");
        requireCoordinate(screenY, "screenY");
        return localToContent(
            checkedCoordinate(screenX - viewport.x(), "localX"),
            checkedCoordinate(screenY - viewport.y(), "localY"));
    }

    /** Converts a content point into coordinates relative to the viewport's top-left. */
    public CanvasPoint contentToLocal(double contentX, double contentY) {
        requireCoordinate(contentX, "contentX");
        requireCoordinate(contentY, "contentY");
        return new CanvasPoint(
            checkedCoordinate((contentX - scrollX) * scale, "local x"),
            checkedCoordinate((contentY - scrollY) * scale, "local y"));
    }

    public CanvasPoint contentToLocal(CanvasPoint content) {
        Objects.requireNonNull(content, "content");
        return contentToLocal(content.x(), content.y());
    }

    /** Converts a content point into absolute screen coordinates. */
    public CanvasPoint contentToScreen(double contentX, double contentY) {
        CanvasPoint local = contentToLocal(contentX, contentY);
        return new CanvasPoint(
            checkedCoordinate(local.x() + viewport.x(), "screen x"),
            checkedCoordinate(local.y() + viewport.y(), "screen y"));
    }

    public boolean containsLocal(double localX, double localY) {
        requireCoordinate(localX, "localX");
        requireCoordinate(localY, "localY");
        return localX >= 0.0 && localX < viewport.width()
            && localY >= 0.0 && localY < viewport.height();
    }

    public boolean containsScreen(double screenX, double screenY) {
        requireCoordinate(screenX, "screenX");
        requireCoordinate(screenY, "screenY");
        return screenX >= viewport.x() && screenX < (long) viewport.x() + viewport.width()
            && screenY >= viewport.y() && screenY < (long) viewport.y() + viewport.height();
    }

    /** Returns true only when the local point is in the viewport and the transformed point is in the target. */
    public boolean hitTest(CanvasRect contentRect, double localX, double localY) {
        Objects.requireNonNull(contentRect, "contentRect");
        if (!containsLocal(localX, localY)) {
            return false;
        }
        CanvasPoint content = localToContent(localX, localY);
        return content.x() >= contentRect.x()
            && content.x() < (long) contentRect.x() + contentRect.width()
            && content.y() >= contentRect.y()
            && content.y() < (long) contentRect.y() + contentRect.height();
    }

    public boolean hitTest(CanvasRect contentRect, CanvasPoint local) {
        Objects.requireNonNull(local, "local");
        return hitTest(contentRect, local.x(), local.y());
    }

    public boolean hitTestScreen(CanvasRect contentRect, double screenX, double screenY) {
        Objects.requireNonNull(contentRect, "contentRect");
        if (!containsScreen(screenX, screenY)) {
            return false;
        }
        CanvasPoint content = screenToContent(screenX, screenY);
        return content.x() >= contentRect.x()
            && content.x() < (long) contentRect.x() + contentRect.width()
            && content.y() >= contentRect.y()
            && content.y() < (long) contentRect.y() + contentRect.height();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CanvasScrollTransform that)) {
            return false;
        }
        return contentWidth == that.contentWidth
            && contentHeight == that.contentHeight
            && Double.compare(scale, that.scale) == 0
            && Double.compare(scrollX, that.scrollX) == 0
            && Double.compare(scrollY, that.scrollY) == 0
            && viewport.equals(that.viewport);
    }

    @Override
    public int hashCode() {
        return Objects.hash(viewport, contentWidth, contentHeight, scale, scrollX, scrollY);
    }

    private static CanvasRect validateViewport(CanvasRect viewport) {
        Objects.requireNonNull(viewport, "viewport");
        if (viewport.width() <= 0 || viewport.height() <= 0) {
            throw new IllegalArgumentException("viewport dimensions must be positive");
        }
        if (viewport.width() > MAX_DIMENSION || viewport.height() > MAX_DIMENSION) {
            throw new IllegalArgumentException("viewport dimensions exceed maximum");
        }
        return viewport;
    }

    private static void validateDimension(int dimension, String name) {
        if (dimension <= 0 || dimension > MAX_DIMENSION) {
            throw new IllegalArgumentException(name + " must be positive and at most " + MAX_DIMENSION);
        }
    }

    private static double validateScale(double scale) {
        if (!Double.isFinite(scale) || scale < MIN_SCALE || scale > MAX_SCALE) {
            throw new IllegalArgumentException("scale outside finite bounds: " + scale);
        }
        return scale;
    }

    private static void validateTransformRange(
        CanvasRect viewport, int contentWidth, int contentHeight, double scale
    ) {
        double visibleWidth = viewport.width() / scale;
        double visibleHeight = viewport.height() / scale;
        double scaledWidth = contentWidth * scale;
        double scaledHeight = contentHeight * scale;
        if (!Double.isFinite(visibleWidth) || !Double.isFinite(visibleHeight)
            || !Double.isFinite(scaledWidth) || !Double.isFinite(scaledHeight)
            || visibleWidth > MAX_COORDINATE || visibleHeight > MAX_COORDINATE
            || scaledWidth > MAX_COORDINATE || scaledHeight > MAX_COORDINATE) {
            throw new IllegalArgumentException("scale arithmetic exceeds coordinate bounds");
        }
    }

    private static double maxScroll(int contentDimension, int viewportDimension, double scale) {
        double visible = viewportDimension / scale;
        double max = contentDimension - visible;
        if (!Double.isFinite(max)) {
            throw new IllegalArgumentException("scroll bound overflow");
        }
        return Math.max(0.0, max);
    }

    private static double clampScroll(double value, double maximum, String name) {
        requireCoordinate(value, name);
        return Math.max(0.0, Math.min(maximum, value));
    }

    private static double checkedAdd(double left, double right, String name) {
        double result = left + right;
        if (!Double.isFinite(result) || Math.abs(result) > MAX_COORDINATE) {
            throw new IllegalArgumentException(name + " arithmetic overflow");
        }
        return result;
    }

    static double checkedCoordinate(double value, String name) {
        requireCoordinate(value, name);
        return value;
    }

    static void requireCoordinate(double value, String name) {
        if (!Double.isFinite(value) || Math.abs(value) > MAX_COORDINATE) {
            throw new IllegalArgumentException(name + " outside finite coordinate bounds: " + value);
        }
    }

    /** Immutable publication value for rendering or event adapters. */
    public record Snapshot(
        CanvasRect viewport,
        int contentWidth,
        int contentHeight,
        double scale,
        double scrollX,
        double scrollY
    ) {
        public Snapshot {
            validateViewport(viewport);
            validateDimension(contentWidth, "contentWidth");
            validateDimension(contentHeight, "contentHeight");
            validateScale(scale);
            validateTransformRange(viewport, contentWidth, contentHeight, scale);
            double maxX = maxScroll(contentWidth, viewport.width(), scale);
            double maxY = maxScroll(contentHeight, viewport.height(), scale);
            if (scrollX < 0.0 || scrollX > maxX || scrollY < 0.0 || scrollY > maxY) {
                throw new IllegalArgumentException("snapshot scroll outside bounds");
            }
            requireCoordinate(scrollX, "scrollX");
            requireCoordinate(scrollY, "scrollY");
        }

        public double maxScrollX() {
            return maxScroll(contentWidth, viewport.width(), scale);
        }

        public double maxScrollY() {
            return maxScroll(contentHeight, viewport.height(), scale);
        }

        public CanvasPoint localToContent(double localX, double localY) {
            requireCoordinate(localX, "localX");
            requireCoordinate(localY, "localY");
            return new CanvasPoint(
                checkedCoordinate(scrollX + localX / scale, "content x"),
                checkedCoordinate(scrollY + localY / scale, "content y"));
        }

        public CanvasPoint contentToLocal(double contentX, double contentY) {
            requireCoordinate(contentX, "contentX");
            requireCoordinate(contentY, "contentY");
            return new CanvasPoint(
                checkedCoordinate((contentX - scrollX) * scale, "local x"),
                checkedCoordinate((contentY - scrollY) * scale, "local y"));
        }

        public boolean containsLocal(double localX, double localY) {
            requireCoordinate(localX, "localX");
            requireCoordinate(localY, "localY");
            return localX >= 0.0 && localX < viewport.width()
                && localY >= 0.0 && localY < viewport.height();
        }

        public boolean hitTest(CanvasRect contentRect, double localX, double localY) {
            Objects.requireNonNull(contentRect, "contentRect");
            if (!containsLocal(localX, localY)) {
                return false;
            }
            CanvasPoint content = localToContent(localX, localY);
            return content.x() >= contentRect.x()
                && content.x() < (long) contentRect.x() + contentRect.width()
                && content.y() >= contentRect.y()
                && content.y() < (long) contentRect.y() + contentRect.height();
        }
    }
}
