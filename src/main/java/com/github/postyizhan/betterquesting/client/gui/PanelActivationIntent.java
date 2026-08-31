package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable description of a panel activation request.
 *
 * <p>This value records intent only. It does not dispatch handlers, mutate focus, or perform a
 * domain operation. Mouse intent is resolved through a pure {@link PanelInputHitRoute}; keyboard
 * intent is resolved from the already immutable {@link PanelFocusModel}. Invalid input produces
 * {@link #none()} so an adapter can safely ignore it.</p>
 */
public final class PanelActivationIntent {
    /** The three states represent no target, a mouse target, or a keyboard target. */
    public enum Kind {
        NONE,
        MOUSE,
        KEYBOARD
    }

    /** Alias for callers that describe the origin as a source. */
    public enum Source {
        NONE,
        MOUSE,
        KEYBOARD
    }

    /** Alias for callers that describe the state as a type. */
    public enum Type {
        NONE,
        MOUSE,
        KEYBOARD
    }

    private static final PanelActivationIntent NONE =
        new PanelActivationIntent(Kind.NONE, null, null, true);

    private final Kind kind;
    private final String targetNodeId;
    private final PanelInputEvent mouseEvent;

    /** Creates the canonical no-target value. */
    public PanelActivationIntent() {
        this(Kind.NONE, null, null, true);
    }

    /**
     * Creates a value from already separated fields. Malformed combinations become no-target.
     * Prefer the named factories when the source is known.
     */
    public PanelActivationIntent(Kind kind, String targetNodeId, PanelInputEvent mouseEvent) {
        this(kind, targetNodeId, mouseEvent, false);
    }

    /** Creates a mouse-coordinate value, or no-target when any field is malformed. */
    public PanelActivationIntent(
        Kind kind, String targetNodeId, double mouseX, double mouseY
    ) {
        this(kind, targetNodeId, validMouseEvent(mouseX, mouseY), false);
    }

    private PanelActivationIntent(
        Kind requestedKind,
        String requestedTargetNodeId,
        PanelInputEvent requestedMouseEvent,
        boolean trusted
    ) {
        Kind nextKind = requestedKind;
        String nextTargetNodeId = requestedTargetNodeId;
        PanelInputEvent nextMouseEvent = requestedMouseEvent;
        if (!trusted && !isValidCombination(nextKind, nextTargetNodeId, nextMouseEvent)) {
            nextKind = Kind.NONE;
            nextTargetNodeId = null;
            nextMouseEvent = null;
        } else if (nextKind == Kind.NONE) {
            nextTargetNodeId = null;
            nextMouseEvent = null;
        }
        this.kind = nextKind;
        this.targetNodeId = nextTargetNodeId;
        this.mouseEvent = nextMouseEvent;
    }

    /** Returns the canonical no-target value. */
    public static PanelActivationIntent none() {
        return NONE;
    }

    public static PanelActivationIntent empty() {
        return none();
    }

    public static PanelActivationIntent noTarget() {
        return none();
    }

    /** Creates mouse intent only when the ID and event are valid. */
    public static PanelActivationIntent mouse(String targetNodeId, PanelInputEvent event) {
        if (!isValidNodeId(targetNodeId) || event == null) {
            return NONE;
        }
        return new PanelActivationIntent(Kind.MOUSE, targetNodeId, event, true);
    }

    /** Creates mouse intent only when the ID and coordinates are valid. */
    public static PanelActivationIntent mouse(
        String targetNodeId, double mouseX, double mouseY
    ) {
        if (!isValidNodeId(targetNodeId)) {
            return NONE;
        }
        PanelInputEvent event = validMouseEvent(mouseX, mouseY);
        return event == null ? NONE : mouse(targetNodeId, event);
    }

    public static PanelActivationIntent forMouse(String targetNodeId, PanelInputEvent event) {
        return mouse(targetNodeId, event);
    }

    public static PanelActivationIntent forMouse(
        String targetNodeId, double mouseX, double mouseY
    ) {
        return mouse(targetNodeId, mouseX, mouseY);
    }

    public static Optional<PanelActivationIntent> tryMouse(
        String targetNodeId, PanelInputEvent event
    ) {
        PanelActivationIntent intent = mouse(targetNodeId, event);
        return intent.isNone() ? Optional.empty() : Optional.of(intent);
    }

    public static Optional<PanelActivationIntent> tryMouse(
        String targetNodeId, double mouseX, double mouseY
    ) {
        PanelActivationIntent intent = mouse(targetNodeId, mouseX, mouseY);
        return intent.isNone() ? Optional.empty() : Optional.of(intent);
    }

    /** Resolves a mouse event from a route/focus source, or treats a string source as its ID. */
    public static PanelActivationIntent mouse(Object source, PanelInputEvent event) {
        if (source instanceof String targetNodeId) {
            return mouse(targetNodeId, event);
        }
        return fromMouse(source, event);
    }

    /** Resolves bounded raw coordinates from a route/focus source, or a string ID. */
    public static PanelActivationIntent mouse(
        Object source, double mouseX, double mouseY
    ) {
        if (source instanceof String targetNodeId) {
            return mouse(targetNodeId, mouseX, mouseY);
        }
        return fromMouse(source, mouseX, mouseY);
    }

    /** Creates keyboard intent for a stable node ID, without modelling a platform key API. */
    public static PanelActivationIntent keyboard(String targetNodeId) {
        return isValidNodeId(targetNodeId)
            ? new PanelActivationIntent(Kind.KEYBOARD, targetNodeId, null, true)
            : NONE;
    }

    public static PanelActivationIntent forKeyboard(String targetNodeId) {
        return keyboard(targetNodeId);
    }

    public static Optional<PanelActivationIntent> tryKeyboard(String targetNodeId) {
        PanelActivationIntent intent = keyboard(targetNodeId);
        return intent.isNone() ? Optional.empty() : Optional.of(intent);
    }

    /** Resolves keyboard intent from a focus model; unsupported sources fail closed. */
    public static PanelActivationIntent keyboard(Object source) {
        return source instanceof PanelFocusModel focus ? fromKeyboard(focus) : NONE;
    }

    /**
     * Resolves a mouse event from either a {@link PanelInputHitRoute} or a
     * {@link PanelFocusModel}. Other and null sources fail closed. Keeping this dispatcher broad
     * also makes {@code fromMouse(null, null)} an unambiguous no-target query.
     */
    public static PanelActivationIntent fromMouse(Object source, PanelInputEvent event) {
        if (source instanceof PanelInputHitRoute route) {
            return fromRouteMouse(route, event);
        }
        if (source instanceof PanelFocusModel focus) {
            return fromFocusMouse(focus, event);
        }
        return NONE;
    }

    /** Resolves bounded raw mouse coordinates from either supported pure source. */
    public static PanelActivationIntent fromMouse(
        Object source, double mouseX, double mouseY
    ) {
        PanelInputEvent event = validMouseEvent(mouseX, mouseY);
        return event == null ? NONE : fromMouse(source, event);
    }

    public static PanelActivationIntent fromRoute(
        PanelInputHitRoute route, PanelInputEvent event
    ) {
        return fromRouteMouse(route, event);
    }

    public static PanelActivationIntent fromRoute(
        PanelInputHitRoute route, double mouseX, double mouseY
    ) {
        PanelInputEvent event = validMouseEvent(mouseX, mouseY);
        return event == null ? NONE : fromRouteMouse(route, event);
    }

    public static PanelActivationIntent fromFocus(
        PanelFocusModel focus, PanelInputEvent event
    ) {
        return fromFocusMouse(focus, event);
    }

    public static PanelActivationIntent fromFocus(
        PanelFocusModel focus, double mouseX, double mouseY
    ) {
        PanelInputEvent event = validMouseEvent(mouseX, mouseY);
        return event == null ? NONE : fromFocusMouse(focus, event);
    }

    /** Resolves the currently focused node, or no-target when focus is absent or invalid. */
    public static PanelActivationIntent fromKeyboard(PanelFocusModel focus) {
        if (focus == null) {
            return NONE;
        }
        return focus.focusedNodeId().map(PanelActivationIntent::keyboard).orElse(NONE);
    }

    public static PanelActivationIntent fromFocus(PanelFocusModel focus) {
        return fromKeyboard(focus);
    }

    private static PanelActivationIntent fromRouteMouse(
        PanelInputHitRoute route, PanelInputEvent event
    ) {
        if (route == null || event == null) {
            return NONE;
        }
        return route.targetId(event).map(id -> mouse(id, event)).orElse(NONE);
    }

    private static PanelActivationIntent fromFocusMouse(
        PanelFocusModel focus, PanelInputEvent event
    ) {
        if (focus == null || event == null) {
            return NONE;
        }
        return focus.hitFocusableNodeId(event)
            .map(id -> mouse(id, event))
            .orElse(NONE);
    }

    public Kind kind() {
        return kind;
    }

    public Source source() {
        return Source.valueOf(kind.name());
    }

    public Type type() {
        return Type.valueOf(kind.name());
    }

    public Type activationType() {
        return type();
    }

    public Optional<String> targetNodeId() {
        return Optional.ofNullable(targetNodeId);
    }

    public Optional<String> targetId() {
        return targetNodeId();
    }

    public Optional<String> target() {
        return targetNodeId();
    }

    public Optional<String> nodeId() {
        return targetNodeId();
    }

    public Optional<PanelInputEvent> mouseEvent() {
        return Optional.ofNullable(mouseEvent);
    }

    public Optional<PanelInputEvent> event() {
        return mouseEvent();
    }

    public Optional<PanelInputEvent> inputEvent() {
        return mouseEvent();
    }

    /** Returns zero for states without mouse coordinates. Use {@link #hasMouseCoordinates()} first. */
    public double mouseX() {
        return mouseEvent == null ? 0.0 : mouseEvent.mouseX();
    }

    /** Returns zero for states without mouse coordinates. Use {@link #hasMouseCoordinates()} first. */
    public double mouseY() {
        return mouseEvent == null ? 0.0 : mouseEvent.mouseY();
    }

    public boolean hasTarget() {
        return targetNodeId != null;
    }

    public boolean isTargeted() {
        return hasTarget();
    }

    public boolean hasMouseCoordinates() {
        return mouseEvent != null;
    }

    public boolean isNone() {
        return kind == Kind.NONE;
    }

    public boolean isMouse() {
        return kind == Kind.MOUSE;
    }

    public boolean isKeyboard() {
        return kind == Kind.KEYBOARD;
    }

    public boolean isNoTarget() {
        return isNone();
    }

    public boolean isMouseActivation() {
        return isMouse();
    }

    public boolean isKeyboardActivation() {
        return isKeyboard();
    }

    private static PanelInputEvent validMouseEvent(double mouseX, double mouseY) {
        return PanelInputEvent.tryMouse(mouseX, mouseY).orElse(null);
    }

    private static boolean isValidCombination(
        Kind requestedKind, String requestedTargetNodeId, PanelInputEvent requestedMouseEvent
    ) {
        if (requestedKind == null || requestedKind == Kind.NONE
            || !isValidNodeId(requestedTargetNodeId)) {
            return false;
        }
        return requestedKind == Kind.MOUSE
            ? requestedMouseEvent != null
            : requestedMouseEvent == null;
    }

    private static boolean isValidNodeId(String nodeId) {
        return nodeId != null && !nodeId.isBlank();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelActivationIntent that)) {
            return false;
        }
        return kind == that.kind
            && Objects.equals(targetNodeId, that.targetNodeId)
            && Objects.equals(mouseEvent, that.mouseEvent);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, targetNodeId, mouseEvent);
    }

    @Override
    public String toString() {
        if (isNone()) {
            return "PanelActivationIntent[kind=NONE]";
        }
        if (isKeyboard()) {
            return "PanelActivationIntent[kind=KEYBOARD,targetNodeId=" + targetNodeId + "]";
        }
        return "PanelActivationIntent[kind=MOUSE,targetNodeId=" + targetNodeId
            + ",mouseX=" + mouseX() + ",mouseY=" + mouseY() + "]";
    }
}
