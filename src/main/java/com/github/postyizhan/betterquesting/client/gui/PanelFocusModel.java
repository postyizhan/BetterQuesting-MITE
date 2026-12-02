package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable focus state for an ordered set of nodes in one panel layout.
 *
 * <p>The supplied order is the navigation order. Every transition returns a new value when the
 * focus changes, while malformed requests fail closed by returning this value unchanged. Mouse
 * focus is resolved through the panel's pure hit route; this class does not read live input or
 * invoke any rendering or platform API.</p>
 */
public final class PanelFocusModel {
    /** Focusable IDs are direct children of a layout, so this shares its bound. */
    public static final int MAX_FOCUSABLE_NODES = PanelLayoutSnapshot.MAX_CHILDREN;
    public static final int MAX_NODES = MAX_FOCUSABLE_NODES;

    private final PanelLayoutSnapshot layout;
    private final PanelInputHitRoute hitRoute;
    private final List<String> focusableNodeIds;
    private final Map<String, Integer> indexById;
    private final String focusedNodeId;

    /** Creates an initially blurred model using every layout child in layout order. */
    public PanelFocusModel(PanelLayoutSnapshot layout) {
        this(layout, new PanelInputHitRoute(layout), layout == null
            ? null
            : layout.children().stream().map(PanelLayoutSnapshot.Node::id).toList(), null);
    }

    /** Creates an initially blurred model using the caller's ordered focusable ID list. */
    public PanelFocusModel(PanelLayoutSnapshot layout, List<? extends String> focusableNodeIds) {
        this(layout, new PanelInputHitRoute(layout), focusableNodeIds, null);
    }

    /** Creates a model with an explicitly supplied pure hit route. */
    public PanelFocusModel(
        PanelLayoutSnapshot layout,
        PanelInputHitRoute hitRoute,
        List<? extends String> focusableNodeIds
    ) {
        this(layout, hitRoute, focusableNodeIds, null);
    }

    /** Convenience constructor when the route is the caller's primary layout value. */
    public PanelFocusModel(PanelInputHitRoute hitRoute, List<? extends String> focusableNodeIds) {
        this(requireRouteLayout(hitRoute), hitRoute, focusableNodeIds, null);
    }

    private PanelFocusModel(
        PanelLayoutSnapshot layout,
        PanelInputHitRoute hitRoute,
        List<? extends String> focusableNodeIds,
        String focusedNodeId
    ) {
        this.layout = Objects.requireNonNull(layout, "layout");
        this.hitRoute = Objects.requireNonNull(hitRoute, "hitRoute");
        if (!hitRoute.layout().equals(layout)) {
            throw new IllegalArgumentException("hitRoute must use an equivalent layout");
        }
        this.focusableNodeIds = sanitizeIds(layout, focusableNodeIds);
        this.indexById = index(this.focusableNodeIds);
        this.focusedNodeId = focusedNodeId == null || !indexById.containsKey(focusedNodeId)
            ? null
            : focusedNodeId;
    }

    public static PanelFocusModel of(PanelLayoutSnapshot layout) {
        return new PanelFocusModel(layout);
    }

    public static PanelFocusModel of(
        PanelLayoutSnapshot layout,
        List<? extends String> focusableNodeIds
    ) {
        return new PanelFocusModel(layout, focusableNodeIds);
    }

    public static PanelFocusModel of(
        PanelLayoutSnapshot layout,
        PanelInputHitRoute hitRoute,
        List<? extends String> focusableNodeIds
    ) {
        return new PanelFocusModel(layout, hitRoute, focusableNodeIds);
    }

    public static PanelFocusModel of(
        PanelInputHitRoute hitRoute,
        List<? extends String> focusableNodeIds
    ) {
        return new PanelFocusModel(hitRoute, focusableNodeIds);
    }

    public PanelLayoutSnapshot layout() {
        return layout;
    }

    public PanelInputHitRoute hitRoute() {
        return hitRoute;
    }

    public PanelInputHitRoute route() {
        return hitRoute;
    }

    public List<String> focusableNodeIds() {
        return focusableNodeIds;
    }

    public List<String> focusableIds() {
        return focusableNodeIds;
    }

    public List<String> nodeIds() {
        return focusableNodeIds;
    }

    public int size() {
        return focusableNodeIds.size();
    }

    public boolean isEmpty() {
        return focusableNodeIds.isEmpty();
    }

    public Optional<String> focusedNodeId() {
        return Optional.ofNullable(focusedNodeId);
    }

    public Optional<String> focusedId() {
        return focusedNodeId();
    }

    public Optional<String> focus() {
        return focusedNodeId();
    }

    public Optional<PanelLayoutSnapshot.Node> focusedNode() {
        return focusedNodeId == null ? Optional.empty() : layout.child(focusedNodeId);
    }

    public boolean isFocused() {
        return focusedNodeId != null;
    }

    public boolean hasFocus() {
        return isFocused();
    }

    public boolean isFocused(String nodeId) {
        return nodeId != null && nodeId.equals(focusedNodeId);
    }

    /** Returns the focused index, or {@code -1} when blurred or the index is invalid. */
    public int focusedIndex() {
        return focusedNodeId == null ? -1 : indexById.getOrDefault(focusedNodeId, -1);
    }

    /** Returns an ID by navigation index, or empty for a null, negative, or out-of-range index. */
    public Optional<String> nodeIdAt(int index) {
        if (index < 0 || index >= focusableNodeIds.size()) {
            return Optional.empty();
        }
        return Optional.of(focusableNodeIds.get(index));
    }

    /** Focuses a valid focusable ID; malformed or unknown IDs leave this value unchanged. */
    public PanelFocusModel focus(String nodeId) {
        if (nodeId == null) {
            return this;
        }
        Integer index = indexById.get(nodeId);
        return index == null ? this : withFocused(nodeId);
    }

    /** Focuses a valid navigation index; malformed or out-of-range indexes fail closed. */
    public PanelFocusModel focus(int index) {
        return nodeIdAt(index).map(this::withFocused).orElse(this);
    }

    /** Clears focus explicitly. */
    public PanelFocusModel blur() {
        return focusedNodeId == null ? this : withFocused(null);
    }

    /** Moves to the next ID, wrapping to the first; an unfocused model starts at the first. */
    public PanelFocusModel next() {
        return navigate(1);
    }

    /** Moves to the previous ID, wrapping to the last; an unfocused model starts at the last. */
    public PanelFocusModel previous() {
        return navigate(-1);
    }

    public PanelFocusModel focusNext() {
        return next();
    }

    public PanelFocusModel focusPrevious() {
        return previous();
    }

    /** Navigates relative to a valid current ID. Invalid IDs or offsets fail closed. */
    public PanelFocusModel navigateFrom(String currentNodeId, int offset) {
        if (currentNodeId == null || !indexById.containsKey(currentNodeId)) {
            return this;
        }
        return navigateFromIndex(indexById.get(currentNodeId), offset);
    }

    public PanelFocusModel nextFrom(String currentNodeId) {
        return navigateFrom(currentNodeId, 1);
    }

    public PanelFocusModel previousFrom(String currentNodeId) {
        return navigateFrom(currentNodeId, -1);
    }

    /** Navigates relative to a valid index; invalid or out-of-range indexes fail closed. */
    public PanelFocusModel navigateFrom(int currentIndex, int offset) {
        if (currentIndex < 0 || currentIndex >= focusableNodeIds.size()) {
            return this;
        }
        return navigateFromIndex(currentIndex, offset);
    }

    public PanelFocusModel focusAt(PanelInputEvent event) {
        return event == null ? this : focusAt(event.mouseX(), event.mouseY());
    }

    /** Focuses the topmost hit node only when that node is in the focusable ID set. */
    public PanelFocusModel focusAt(double mouseX, double mouseY) {
        return hitRoute.targetId(mouseX, mouseY).map(this::focus).orElse(this);
    }

    public PanelFocusModel focusFrom(PanelInputEvent event) {
        return focusAt(event);
    }

    public PanelFocusModel focusFrom(double mouseX, double mouseY) {
        return focusAt(mouseX, mouseY);
    }

    public Optional<String> hitFocusableNodeId(PanelInputEvent event) {
        if (event == null) {
            return Optional.empty();
        }
        return hitFocusableNodeId(event.mouseX(), event.mouseY());
    }

    public Optional<String> hitFocusableNodeId(double mouseX, double mouseY) {
        return hitRoute.targetId(mouseX, mouseY).filter(indexById::containsKey);
    }

    /**
     * Rebinds this focus value to {@code nextLayout}. Scrolling only changes the coordinate
     * mapping, not a user intent, so the focusable list and the focused ID are kept as they are;
     * an unknown focused ID is dropped by the constructor's existing sanitize logic. A null or
     * equivalent layout returns this value unchanged.
     */
    public PanelFocusModel relayout(PanelLayoutSnapshot nextLayout) {
        if (nextLayout == null || nextLayout.equals(layout)) {
            return this;
        }
        return new PanelFocusModel(
            nextLayout, new PanelInputHitRoute(nextLayout), focusableNodeIds, focusedNodeId);
    }

    private PanelFocusModel navigate(int offset) {
        if (focusableNodeIds.isEmpty()) {
            return this;
        }
        if (focusedNodeId == null) {
            return offset < 0
                ? focus(focusableNodeIds.size() - 1)
                : focus(0);
        }
        return navigateFromIndex(focusedIndex(), offset);
    }

    private PanelFocusModel navigateFromIndex(int currentIndex, int offset) {
        if (offset == 0) {
            return focus(currentIndex);
        }
        int size = focusableNodeIds.size();
        if (size == 0) {
            return this;
        }
        long target = (long) currentIndex + offset;
        int wrapped = (int) Math.floorMod(target, (long) size);
        return focus(wrapped);
    }

    private PanelFocusModel withFocused(String nextFocusedNodeId) {
        if (Objects.equals(focusedNodeId, nextFocusedNodeId)) {
            return this;
        }
        return new PanelFocusModel(layout, hitRoute, focusableNodeIds, nextFocusedNodeId);
    }

    private static PanelLayoutSnapshot requireRouteLayout(PanelInputHitRoute hitRoute) {
        return Objects.requireNonNull(hitRoute, "hitRoute").layout();
    }

    private static List<String> sanitizeIds(
        PanelLayoutSnapshot layout,
        List<? extends String> requestedIds
    ) {
        if (requestedIds == null || requestedIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> valid = new LinkedHashSet<>();
        for (String id : requestedIds) {
            if (id == null || id.isBlank() || !layout.childrenById().containsKey(id)) {
                continue;
            }
            if (valid.size() == MAX_FOCUSABLE_NODES) {
                break;
            }
            valid.add(id);
        }
        return valid.isEmpty() ? List.of() : List.copyOf(new ArrayList<>(valid));
    }

    private static Map<String, Integer> index(List<String> ids) {
        Map<String, Integer> result = new HashMap<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            result.put(ids.get(i), i);
        }
        return Map.copyOf(result);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelFocusModel that)) {
            return false;
        }
        return layout.equals(that.layout)
            && focusableNodeIds.equals(that.focusableNodeIds)
            && Objects.equals(focusedNodeId, that.focusedNodeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(layout, focusableNodeIds, focusedNodeId);
    }

    @Override
    public String toString() {
        return "PanelFocusModel[focusableNodeIds=" + focusableNodeIds
            + ", focusedNodeId=" + focusedNodeId + "]";
    }
}
