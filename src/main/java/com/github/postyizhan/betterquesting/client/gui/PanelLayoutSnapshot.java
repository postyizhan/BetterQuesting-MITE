package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable client-side description of one panel and its direct children.
 *
 * <p>Children retain insertion order. Point containment is half-open on the right and bottom
 * edges, matching the canvas transform contract. Rectangle overlap requires positive area, so
 * rectangles that only touch at an edge do not overlap.</p>
 */
public final class PanelLayoutSnapshot {
    /** Maximum number of direct children in one layout snapshot. */
    public static final int MAX_CHILDREN = 256;
    /** Alias for callers that refer to layout entries as nodes. */
    public static final int MAX_NODES = MAX_CHILDREN;

    private final CanvasRect bounds;
    private final CanvasModel canvas;
    private final CanvasScrollTransform transform;
    private final PanelLayoutSnapshot parent;
    private final List<Node> children;
    private final Map<String, Node> childrenById;

    public PanelLayoutSnapshot(CanvasRect bounds, List<? extends Node> children) {
        this(bounds, CanvasModel.empty(), defaultTransform(bounds), null, children);
    }

    public PanelLayoutSnapshot(
        CanvasRect bounds,
        PanelLayoutSnapshot parent,
        List<? extends Node> children
    ) {
        this(bounds, CanvasModel.empty(), defaultTransform(bounds), parent, children);
    }

    public PanelLayoutSnapshot(
        CanvasRect bounds,
        List<? extends Node> children,
        PanelLayoutSnapshot parent
    ) {
        this(bounds, CanvasModel.empty(), defaultTransform(bounds), parent, children);
    }

    public PanelLayoutSnapshot(
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform,
        List<? extends Node> children
    ) {
        this(bounds, canvas, transform, null, children);
    }

    public PanelLayoutSnapshot(
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform,
        PanelLayoutSnapshot parent,
        List<? extends Node> children
    ) {
        this.bounds = validateBounds(bounds, "bounds");
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.transform = validateTransform(transform, this.bounds);
        this.parent = parent;

        Objects.requireNonNull(children, "children");
        if (children.size() > MAX_CHILDREN) {
            throw new IllegalArgumentException("too many panel children: " + children.size());
        }
        List<Node> ordered = new ArrayList<>(children.size());
        Map<String, Node> byId = new LinkedHashMap<>(children.size());
        for (Node child : children) {
            Objects.requireNonNull(child, "child");
            if (byId.put(child.id(), child) != null) {
                throw new IllegalArgumentException("duplicate panel child id: " + child.id());
            }
            ordered.add(child);
        }
        this.children = List.copyOf(ordered);
        this.childrenById = Collections.unmodifiableMap(new LinkedHashMap<>(byId));
    }

    public PanelLayoutSnapshot(
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform,
        List<? extends Node> children,
        PanelLayoutSnapshot parent
    ) {
        this(bounds, canvas, transform, parent, children);
    }

    public static PanelLayoutSnapshot of(CanvasRect bounds, List<? extends Node> children) {
        return new PanelLayoutSnapshot(bounds, children);
    }

    public static PanelLayoutSnapshot of(
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform,
        List<? extends Node> children
    ) {
        return new PanelLayoutSnapshot(bounds, canvas, transform, children);
    }

    public static PanelLayoutSnapshot of(
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform,
        PanelLayoutSnapshot parent,
        List<? extends Node> children
    ) {
        return new PanelLayoutSnapshot(bounds, canvas, transform, parent, children);
    }

    public static Builder builder(CanvasRect bounds) {
        return new Builder(bounds);
    }

    public static Builder builder(
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform
    ) {
        return new Builder(bounds).canvas(canvas).transform(transform);
    }

    public CanvasRect bounds() {
        return bounds;
    }

    public CanvasModel canvas() {
        return canvas;
    }

    /** Alias for callers that use model terminology for the panel's canvas commands. */
    public CanvasModel model() {
        return canvas;
    }

    public CanvasScrollTransform transform() {
        return transform;
    }

    /** Returns the direct parent, or {@code null} for a root layout snapshot. */
    public PanelLayoutSnapshot parent() {
        return parent;
    }

    public PanelLayoutSnapshot parentLayout() {
        return parent;
    }

    public Optional<PanelLayoutSnapshot> parentOptional() {
        return Optional.ofNullable(parent);
    }

    public List<Node> children() {
        return children;
    }

    public List<Node> nodes() {
        return children;
    }

    public Map<String, Node> childrenById() {
        return childrenById;
    }

    public Optional<Node> child(String id) {
        validateId(id);
        return Optional.ofNullable(childrenById.get(id));
    }

    /** Returns direct children hit by a local viewport point in insertion order. */
    public List<Node> hitTest(double x, double y) {
        CanvasScrollTransform.requireCoordinate(x, "x");
        CanvasScrollTransform.requireCoordinate(y, "y");
        if (!transform.containsLocal(x, y)) {
            return List.of();
        }
        CanvasPoint content = transform.localToContent(x, y);
        return hitTestContent(content.x(), content.y());
    }

    /** Returns direct children hit by a point in the unscaled content coordinate space. */
    public List<Node> hitTestContent(double x, double y) {
        CanvasScrollTransform.requireCoordinate(x, "x");
        CanvasScrollTransform.requireCoordinate(y, "y");
        List<Node> hits = new ArrayList<>();
        for (Node child : children) {
            if (contains(child.bounds(), x, y)) {
                hits.add(child);
            }
        }
        return hits.isEmpty() ? List.of() : List.copyOf(hits);
    }

    /** Returns direct children hit by an absolute screen point. */
    public List<Node> hitTestScreen(double x, double y) {
        CanvasScrollTransform.requireCoordinate(x, "x");
        CanvasScrollTransform.requireCoordinate(y, "y");
        if (!transform.containsScreen(x, y)) {
            return List.of();
        }
        CanvasPoint content = transform.screenToContent(x, y);
        return hitTestContent(content.x(), content.y());
    }

    public List<Node> hitTest(CanvasPoint point) {
        Objects.requireNonNull(point, "point");
        return hitTest(point.x(), point.y());
    }

    /** Alias for hitTest that keeps the query vocabulary symmetrical with overlapping. */
    public List<Node> hit(double x, double y) {
        return hitTest(x, y);
    }

    public List<Node> hit(CanvasPoint point) {
        return hitTest(point);
    }

    /** Returns direct children with positive-area intersection with {@code query}. */
    public List<Node> overlapping(CanvasRect query) {
        Objects.requireNonNull(query, "query");
        if (query.width() == 0 || query.height() == 0) {
            return List.of();
        }
        List<Node> overlaps = new ArrayList<>();
        for (Node child : children) {
            if (overlaps(child.bounds(), query)) {
                overlaps.add(child);
            }
        }
        return overlaps.isEmpty() ? List.of() : List.copyOf(overlaps);
    }

    public List<Node> overlaps(CanvasRect query) {
        return overlapping(query);
    }

    public List<Node> overlap(CanvasRect query) {
        return overlapping(query);
    }

    public Builder toBuilder() {
        return new Builder(bounds, canvas, transform, parent, children);
    }

    /**
     * Returns an equivalent layout whose transform is {@code nextTransform}. Children, parent,
     * canvas, and bounds are carried over unchanged; the new transform's viewport must still equal
     * {@link #bounds()}, which the {@link Builder} validates.
     */
    public PanelLayoutSnapshot withTransform(CanvasScrollTransform nextTransform) {
        return toBuilder().transform(nextTransform).build();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelLayoutSnapshot that)) {
            return false;
        }
        return bounds.equals(that.bounds)
            && canvas.equals(that.canvas)
            && transform.equals(that.transform)
            && Objects.equals(parent, that.parent)
            && children.equals(that.children);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bounds, canvas, transform, parent, children);
    }

    private static CanvasRect validateBounds(CanvasRect bounds, String name) {
        Objects.requireNonNull(bounds, name);
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            throw new IllegalArgumentException(name + " dimensions must be positive");
        }
        return bounds;
    }

    private static CanvasScrollTransform validateTransform(
        CanvasScrollTransform transform, CanvasRect bounds
    ) {
        Objects.requireNonNull(transform, "transform");
        if (!bounds.equals(transform.viewport())) {
            throw new IllegalArgumentException("transform viewport must equal layout bounds");
        }
        return transform;
    }

    private static CanvasScrollTransform defaultTransform(CanvasRect bounds) {
        CanvasRect validated = validateBounds(bounds, "bounds");
        return new CanvasScrollTransform(validated, validated.width(), validated.height());
    }

    private static void validateId(String id) {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("panel child id must not be blank");
        }
    }

    private static boolean contains(CanvasRect rectangle, double x, double y) {
        return x >= rectangle.x()
            && x < (long) rectangle.x() + rectangle.width()
            && y >= rectangle.y()
            && y < (long) rectangle.y() + rectangle.height();
    }

    private static boolean overlaps(CanvasRect left, CanvasRect right) {
        return (long) left.x() + left.width() > right.x()
            && (long) right.x() + right.width() > left.x()
            && (long) left.y() + left.height() > right.y()
            && (long) right.y() + right.height() > left.y();
    }

    /** Immutable panel entry with its own canvas and coordinate transform. */
    public record Node(
        String id,
        CanvasRect bounds,
        CanvasModel canvas,
        CanvasScrollTransform transform
    ) {
        public Node {
            validateId(id);
            validateBounds(bounds, "bounds");
            Objects.requireNonNull(canvas, "canvas");
            validateTransform(transform, bounds);
        }

        public Node(String id, CanvasRect bounds) {
            this(id, bounds, CanvasModel.empty(), defaultTransform(bounds));
        }

        public Node(String id, CanvasRect bounds, CanvasModel canvas) {
            this(id, bounds, canvas, defaultTransform(bounds));
        }

        public Node(String id, CanvasRect bounds, CanvasScrollTransform transform) {
            this(id, bounds, CanvasModel.empty(), transform);
        }

        public CanvasModel model() {
            return canvas;
        }
    }

    public static final class Builder {
        private final CanvasRect bounds;
        private CanvasModel canvas;
        private CanvasScrollTransform transform;
        private PanelLayoutSnapshot parent;
        private final List<Node> children;
        private final Map<String, Node> childrenById;

        public Builder(CanvasRect bounds) {
            this(bounds, CanvasModel.empty(), defaultTransform(bounds), null, List.of());
        }

        private Builder(
            CanvasRect bounds,
            CanvasModel canvas,
            CanvasScrollTransform transform,
            PanelLayoutSnapshot parent,
            List<? extends Node> children
        ) {
            this.bounds = validateBounds(bounds, "bounds");
            this.canvas = Objects.requireNonNull(canvas, "canvas");
            this.transform = validateTransform(transform, this.bounds);
            this.parent = parent;
            this.children = new ArrayList<>();
            this.childrenById = new LinkedHashMap<>();
            for (Node child : children) {
                addChild(child);
            }
        }

        public Builder canvas(CanvasModel canvas) {
            this.canvas = Objects.requireNonNull(canvas, "canvas");
            return this;
        }

        public Builder model(CanvasModel model) {
            return canvas(model);
        }

        public Builder transform(CanvasScrollTransform transform) {
            this.transform = validateTransform(transform, bounds);
            return this;
        }

        public Builder parent(PanelLayoutSnapshot parent) {
            this.parent = parent;
            return this;
        }

        public Builder addChild(Node child) {
            Objects.requireNonNull(child, "child");
            if (childrenById.containsKey(child.id())) {
                throw new IllegalArgumentException("duplicate panel child id: " + child.id());
            }
            if (children.size() == MAX_CHILDREN) {
                throw new IllegalArgumentException("too many panel children: " + (MAX_CHILDREN + 1));
            }
            children.add(child);
            childrenById.put(child.id(), child);
            return this;
        }

        public Builder add(Node child) {
            return addChild(child);
        }

        public Builder addChild(String id, CanvasRect bounds) {
            return addChild(new Node(id, bounds));
        }

        public Builder addChild(String id, CanvasRect bounds, CanvasModel canvas) {
            return addChild(new Node(id, bounds, canvas));
        }

        public Builder addChild(
            String id,
            CanvasRect bounds,
            CanvasModel canvas,
            CanvasScrollTransform transform
        ) {
            return addChild(new Node(id, bounds, canvas, transform));
        }

        public Builder addChild(String id, CanvasRect bounds, CanvasScrollTransform transform) {
            return addChild(new Node(id, bounds, transform));
        }

        public PanelLayoutSnapshot build() {
            return new PanelLayoutSnapshot(bounds, canvas, transform, parent, children);
        }
    }
}
