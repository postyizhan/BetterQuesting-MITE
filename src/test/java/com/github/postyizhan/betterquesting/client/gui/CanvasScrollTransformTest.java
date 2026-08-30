package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CanvasScrollTransformTest {
    @Test
    void validatesPositiveBoundedDimensionsAndFiniteScale() {
        CanvasRect viewport = new CanvasRect(10, 20, 100, 80);

        assertThrows(NullPointerException.class,
            () -> new CanvasScrollTransform(null, 100, 100));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, 0, 100));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, -1, 100));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, CanvasScrollTransform.MAX_DIMENSION + 1, 100));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(new CanvasRect(0, 0, 0, 10), 100, 100));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, 100, 100, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, 100, 100, Double.NaN));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, 100, 100, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasScrollTransform(viewport, 100, 100, CanvasScrollTransform.MAX_SCALE + 1.0));
    }

    @Test
    void clampsOffsetsToContentBoundsAndKeepsSnapshotImmutable() {
        CanvasScrollTransform model = new CanvasScrollTransform(
            new CanvasRect(10, 20, 100, 80), 500, 400, 2.0, -10.0, 10_000.0);

        assertEquals(0.0, model.scrollX());
        assertEquals(360.0, model.maxScrollY());
        assertEquals(360.0, model.scrollY());

        CanvasScrollTransform moved = model.withScroll(150.0, 120.0);
        assertNotSame(model, moved);
        assertEquals(moved, new CanvasScrollTransform(
            new CanvasRect(10, 20, 100, 80), 500, 400, 2.0, 150.0, 120.0));
        assertEquals(150.0, moved.scrollX());
        assertEquals(120.0, moved.scrollY());
        assertEquals(0.0, model.scrollX());

        CanvasScrollTransform.Snapshot snapshot = moved.snapshot();
        assertSame(snapshot, moved.snapshot());
        assertEquals(moved.viewport(), snapshot.viewport());
        assertEquals(moved.contentWidth(), snapshot.contentWidth());
        assertEquals(moved.scrollY(), snapshot.scrollY());
        assertEquals(new CanvasPoint(4.0, 6.0), snapshot.contentToLocal(152.0, 123.0));
    }

    @Test
    void convertsCoordinatesRelativeToViewportAndTestsContentHits() {
        CanvasScrollTransform model = new CanvasScrollTransform(
            new CanvasRect(10, 20, 100, 80), 500, 400, 2.0, 30.0, 40.0);

        CanvasPoint content = model.localToContent(4.0, 6.0);
        assertEquals(new CanvasPoint(32.0, 43.0), content);
        assertEquals(new CanvasPoint(4.0, 6.0), model.contentToLocal(content.x(), content.y()));
        assertEquals(new CanvasPoint(32.0, 43.0), model.screenToContent(14.0, 26.0));
        assertEquals(new CanvasPoint(14.0, 26.0), model.contentToScreen(32.0, 43.0));

        CanvasRect target = new CanvasRect(32, 43, 20, 20);
        assertTrue(model.hitTest(target, 4.0, 6.0));
        assertTrue(model.hitTestScreen(target, 14.0, 26.0));
        assertFalse(model.hitTest(target, 0.0, 0.0));
        assertFalse(model.hitTestScreen(target, 10.0, 20.0));
        assertFalse(model.hitTest(target, 100.0, 6.0));
        assertFalse(model.hitTest(new CanvasRect(490, 390, 10, 10), 4.0, 6.0));
    }

    @Test
    void rejectsNonFiniteOrOverflowingCoordinatesAndScrollDeltas() {
        CanvasScrollTransform model = new CanvasScrollTransform(
            new CanvasRect(0, 0, 100, 100), 500, 500, 1.0);

        assertThrows(IllegalArgumentException.class,
            () -> model.localToContent(Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> model.contentToLocal(Double.POSITIVE_INFINITY, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> model.localToContent(Double.MAX_VALUE, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> model.scrollBy(Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> model.scrollBy(Double.MAX_VALUE, 0.0));
        assertThrows(NullPointerException.class,
            () -> model.hitTest(null, 0.0, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> model.hitTest(new CanvasRect(0, 0, 1, 1), Double.NaN, 0.0));
    }
}
