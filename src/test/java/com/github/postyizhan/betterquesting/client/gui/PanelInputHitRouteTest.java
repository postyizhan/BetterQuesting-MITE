package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelInputHitRouteTest {
    private static final CanvasRect VIEWPORT = new CanvasRect(10, 20, 80, 60);

    @Test
    void routesToTheLastInsertedHitAsTheTopmostTarget() {
        PanelLayoutSnapshot layout = new PanelLayoutSnapshot(
            VIEWPORT,
            List.of(
                new PanelLayoutSnapshot.Node("back", new CanvasRect(5, 5, 30, 30)),
                new PanelLayoutSnapshot.Node("front", new CanvasRect(15, 15, 30, 30))));
        PanelInputHitRoute route = new PanelInputHitRoute(layout);

        assertEquals(Optional.of("front"), route.targetId(new PanelInputEvent(30.0, 40.0)));
        assertEquals(Optional.of("front"), route.targetId(new PanelInputEvent(30.0, 40.0)));
        assertEquals(List.of("back", "front"), ids(layout.hitTestScreen(30.0, 40.0)));
    }

    @Test
    void routesScreenCoordinatesThroughTheSnapshotTransformAndUsesHalfOpenEdges() {
        CanvasRect viewport = new CanvasRect(10, 20, 40, 40);
        CanvasScrollTransform transform = new CanvasScrollTransform(viewport, 100, 100, 2.0, 5.0, 7.0);
        PanelLayoutSnapshot layout = new PanelLayoutSnapshot(
            viewport,
            CanvasModel.empty(),
            transform,
            List.of(new PanelLayoutSnapshot.Node("target", new CanvasRect(7, 9, 4, 4))));
        PanelInputHitRoute route = new PanelInputHitRoute(layout);

        assertEquals(Optional.of("target"), route.targetId(new PanelInputEvent(14.0, 24.0)));
        assertEquals(Optional.empty(), route.targetId(new PanelInputEvent(10.0, 20.0)));
        assertEquals(Optional.empty(), route.targetId(new PanelInputEvent(14.0, 32.0)));
    }

    @Test
    void eventCoordinatesAreFiniteAndBounded() {
        assertThrows(IllegalArgumentException.class, () -> new PanelInputEvent(Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> new PanelInputEvent(Double.POSITIVE_INFINITY, 0.0));
        assertThrows(IllegalArgumentException.class,
            () -> new PanelInputEvent(CanvasScrollTransform.MAX_COORDINATE + 1.0, 0.0));
        assertEquals(1.0, new PanelInputEvent(1.0, 2.0).mouseX());
        assertEquals(2.0, new PanelInputEvent(1.0, 2.0).mouseY());
    }

    @Test
    void invalidOrNullRoutingInputsFailClosed() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(new CanvasRect(0, 0, 50, 50))
            .addChild("target", new CanvasRect(0, 0, 20, 20))
            .build();

        assertEquals(Optional.empty(), PanelInputHitRoute.route(null, new PanelInputEvent(1.0, 1.0)));
        assertEquals(Optional.empty(), PanelInputHitRoute.route(layout, null));
        assertEquals(Optional.empty(), PanelInputHitRoute.route(layout, Double.NaN, 1.0));
        assertEquals(Optional.empty(), PanelInputHitRoute.route(layout, 1.0, Double.POSITIVE_INFINITY));
        assertEquals(Optional.empty(),
            PanelInputHitRoute.route(layout, CanvasScrollTransform.MAX_COORDINATE + 1.0, 1.0));
        assertFalse(PanelInputHitRoute.route(layout, -1.0, -1.0).isPresent());
    }

    @Test
    void routeResultExposesTheImmutableNodeWithoutMutatingLayout() {
        PanelLayoutSnapshot.Node target = new PanelLayoutSnapshot.Node(
            "target", new CanvasRect(1, 1, 2, 2));
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.of(
            new CanvasRect(0, 0, 10, 10), List.of(target));

        assertEquals(Optional.of(target), new PanelInputHitRoute(layout)
            .target(new PanelInputEvent(1.5, 1.5)));
        assertEquals(List.of(target), layout.children());
    }

    private static List<String> ids(List<PanelLayoutSnapshot.Node> nodes) {
        return nodes.stream().map(PanelLayoutSnapshot.Node::id).toList();
    }
}
