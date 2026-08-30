package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PanelLayoutSnapshotTest {
    private static final CanvasRect ROOT_BOUNDS = new CanvasRect(0, 0, 100, 80);

    @Test
    void capturesOrderedChildrenAndDetachesMutableInputs() {
        PanelLayoutSnapshot.Node first = node("first", new CanvasRect(0, 0, 20, 20));
        PanelLayoutSnapshot.Node second = node("second", new CanvasRect(30, 0, 20, 20));
        List<PanelLayoutSnapshot.Node> input = new ArrayList<>(List.of(first, second));

        PanelLayoutSnapshot snapshot = new PanelLayoutSnapshot(
            ROOT_BOUNDS,
            CanvasModel.empty(),
            transform(ROOT_BOUNDS),
            input);
        input.clear();

        assertEquals(List.of(first, second), snapshot.children());
        assertEquals(List.of("first", "second"),
            snapshot.children().stream().map(PanelLayoutSnapshot.Node::id).toList());
        assertSame(first, snapshot.child("first").orElseThrow());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.children().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.childrenById().clear());
    }

    @Test
    void preservesParentAndImmutableCanvasValues() {
        PanelLayoutSnapshot parent = PanelLayoutSnapshot.builder(ROOT_BOUNDS).build();
        CanvasModel model = CanvasModel.of(List.of(new CanvasTextCommand(1, 2, "child", 0xFFFFFFFF)));
        CanvasRect childBounds = new CanvasRect(4, 5, 30, 20);
        CanvasScrollTransform transform = transform(childBounds);

        PanelLayoutSnapshot child = PanelLayoutSnapshot.builder(childBounds)
            .canvas(model)
            .transform(transform)
            .parent(parent)
            .addChild("leaf", new CanvasRect(5, 6, 4, 4))
            .build();

        assertSame(parent, child.parent());
        assertEquals(model, child.canvas());
        assertEquals(transform, child.transform());
        assertEquals(List.of("leaf"), child.children().stream()
            .map(PanelLayoutSnapshot.Node::id).toList());
    }

    @Test
    void rejectsNullBlankDuplicateAndInvalidChildren() {
        assertThrows(NullPointerException.class, () -> new PanelLayoutSnapshot(null, List.of()));
        assertThrows(NullPointerException.class,
            () -> PanelLayoutSnapshot.builder(ROOT_BOUNDS).addChild((PanelLayoutSnapshot.Node) null));
        assertThrows(NullPointerException.class,
            () -> PanelLayoutSnapshot.builder(ROOT_BOUNDS).addChild("x", null));
        assertThrows(IllegalArgumentException.class,
            () -> PanelLayoutSnapshot.builder(ROOT_BOUNDS).addChild(" ", new CanvasRect(0, 0, 1, 1)));
        assertThrows(IllegalArgumentException.class,
            () -> PanelLayoutSnapshot.builder(ROOT_BOUNDS).addChild("\t", new CanvasRect(0, 0, 1, 1)));
        assertThrows(IllegalArgumentException.class,
            () -> PanelLayoutSnapshot.builder(ROOT_BOUNDS)
                .addChild("same", new CanvasRect(0, 0, 1, 1))
                .addChild("same", new CanvasRect(2, 0, 1, 1)));
        assertThrows(IllegalArgumentException.class,
            () -> new PanelLayoutSnapshot.Node("zero", new CanvasRect(0, 0, 0, 1)));
        assertThrows(NullPointerException.class,
            () -> new PanelLayoutSnapshot.Node(null, new CanvasRect(0, 0, 1, 1)));
    }

    @Test
    void hitTestsUseHalfOpenEdgesAndReturnInsertionOrder() {
        PanelLayoutSnapshot snapshot = PanelLayoutSnapshot.builder(ROOT_BOUNDS)
            .addChild("back", new CanvasRect(10, 10, 20, 20))
            .addChild("front", new CanvasRect(20, 10, 20, 20))
            .build();

        assertEquals(List.of("back"), ids(snapshot.hitTest(10.0, 10.0)));
        assertEquals(List.of("back", "front"), ids(snapshot.hitTest(20.0, 15.0)));
        assertEquals(List.of(), snapshot.hitTest(40.0, 15.0));
        assertEquals(List.of(), snapshot.hitTest(10.0, 30.0));
        assertThrows(IllegalArgumentException.class,
            () -> snapshot.hitTest(Double.NaN, 0.0));
        assertThrows(UnsupportedOperationException.class,
            () -> snapshot.hitTest(20.0, 15.0).clear());
    }

    @Test
    void composesLocalAndScreenHitsThroughTheScrollTransform() {
        CanvasRect viewport = new CanvasRect(10, 20, 40, 40);
        CanvasScrollTransform transform = new CanvasScrollTransform(viewport, 100, 100, 2.0, 5.0, 7.0);
        PanelLayoutSnapshot snapshot = new PanelLayoutSnapshot(
            viewport,
            CanvasModel.empty(),
            transform,
            List.of(node("target", new CanvasRect(7, 9, 4, 4))));

        assertEquals(List.of("target"), ids(snapshot.hitTest(4.0, 4.0)));
        assertEquals(List.of("target"), ids(snapshot.hitTestScreen(14.0, 24.0)));
        assertEquals(List.of("target"), ids(snapshot.hitTestContent(7.0, 9.0)));
        assertEquals(List.of(), snapshot.hitTest(40.0, 4.0));
        assertEquals(List.of(), snapshot.hitTestScreen(10.0, 20.0));
    }

    @Test
    void overlapUsesPositiveAreaAndHalfOpenEdges() {
        PanelLayoutSnapshot snapshot = PanelLayoutSnapshot.builder(ROOT_BOUNDS)
            .addChild("a", new CanvasRect(10, 10, 20, 20))
            .addChild("b", new CanvasRect(40, 10, 20, 20))
            .build();

        assertEquals(List.of("a"), ids(snapshot.overlapping(new CanvasRect(20, 15, 20, 5))));
        assertEquals(List.of("a", "b"), ids(snapshot.overlapping(new CanvasRect(20, 15, 21, 5))));
        assertEquals(List.of(), snapshot.overlapping(new CanvasRect(30, 10, 10, 20)));
        assertEquals(List.of(), snapshot.overlapping(new CanvasRect(0, 0, 0, 10)));
        assertThrows(NullPointerException.class, () -> snapshot.overlapping(null));
        assertThrows(UnsupportedOperationException.class,
            () -> snapshot.overlapping(new CanvasRect(0, 0, 100, 80)).clear());
    }

    @Test
    void boundsAndTransformMustAgreeAndChildCountIsBounded() {
        CanvasRect different = new CanvasRect(0, 0, 50, 50);
        assertThrows(IllegalArgumentException.class,
            () -> new PanelLayoutSnapshot(ROOT_BOUNDS, CanvasModel.empty(), transform(different), List.of()));

        PanelLayoutSnapshot.Builder builder = PanelLayoutSnapshot.builder(ROOT_BOUNDS);
        for (int i = 0; i < PanelLayoutSnapshot.MAX_CHILDREN; i++) {
            builder.addChild("node-" + i, new CanvasRect(i, 0, 1, 1));
        }
        assertEquals(PanelLayoutSnapshot.MAX_CHILDREN, builder.build().children().size());
        assertThrows(IllegalArgumentException.class,
            () -> builder.addChild("overflow", new CanvasRect(0, 1, 1, 1)));
    }

    @Test
    void rejectsInvalidSnapshotQueriesAndIds() {
        PanelLayoutSnapshot snapshot = PanelLayoutSnapshot.builder(ROOT_BOUNDS)
            .addChild("ok", new CanvasRect(1, 1, 2, 2))
            .build();

        assertThrows(NullPointerException.class, () -> snapshot.child(null));
        assertThrows(IllegalArgumentException.class, () -> snapshot.child(""));
        assertThrows(IllegalArgumentException.class,
            () -> snapshot.overlapping(new CanvasRect(CanvasRect.MAX_COORDINATE, 0, 1, 1)));
        assertTrue(snapshot.child("missing").isEmpty());
        assertEquals(1, snapshot.hitTest(new CanvasPoint(1.5, 1.5)).size());
    }

    private static PanelLayoutSnapshot.Node node(String id, CanvasRect bounds) {
        return new PanelLayoutSnapshot.Node(id, bounds);
    }

    private static CanvasScrollTransform transform(CanvasRect bounds) {
        return new CanvasScrollTransform(bounds, bounds.width(), bounds.height());
    }

    private static List<String> ids(List<PanelLayoutSnapshot.Node> nodes) {
        return nodes.stream().map(PanelLayoutSnapshot.Node::id).toList();
    }
}
