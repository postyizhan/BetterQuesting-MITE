package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

/**
 * Immutable client-GUI interaction state composed from the panel focus, activation, navigation,
 * and history value models.
 *
 * <p>This class only coordinates values. It never reads live input, executes navigation, invokes
 * callbacks, or performs a domain action. Requests that are null, stale, malformed, or not
 * applicable return the existing value unchanged.</p>
 */
public final class PanelInteractionState {
    private final PanelFocusModel focusModel;
    private final PanelActivationIntent activationIntent;
    private final PanelNavigationModel navigationModel;
    private final PanelHistorySnapshotAdapter historySnapshot;

    /** Creates an idle state whose navigation current panel is taken from history. */
    public PanelInteractionState(
        PanelFocusModel focusModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        this(focusModel, PanelActivationIntent.none(), navigationFor(historySnapshot), historySnapshot);
    }

    /** Creates an idle state from navigation and its matching history snapshot. */
    public PanelInteractionState(
        PanelFocusModel focusModel,
        PanelNavigationModel navigationModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        this(focusModel, PanelActivationIntent.none(), navigationModel, historySnapshot);
    }

    /** Creates a state from all four immutable values after checking their consistency. */
    public PanelInteractionState(
        PanelFocusModel focusModel,
        PanelActivationIntent activationIntent,
        PanelNavigationModel navigationModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        this.focusModel = Objects.requireNonNull(focusModel, "focusModel");
        this.activationIntent = Objects.requireNonNull(activationIntent, "activationIntent");
        this.navigationModel = Objects.requireNonNull(navigationModel, "navigationModel");
        this.historySnapshot = Objects.requireNonNull(historySnapshot, "historySnapshot");
        validateConsistency();
    }

    public static PanelInteractionState of(
        PanelFocusModel focusModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        return new PanelInteractionState(focusModel, historySnapshot);
    }

    public static PanelInteractionState of(
        PanelFocusModel focusModel,
        PanelNavigationModel navigationModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        return new PanelInteractionState(focusModel, navigationModel, historySnapshot);
    }

    public static PanelInteractionState of(
        PanelFocusModel focusModel,
        PanelActivationIntent activationIntent,
        PanelNavigationModel navigationModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        return new PanelInteractionState(
            focusModel, activationIntent, navigationModel, historySnapshot);
    }

    public static PanelInteractionState initial(
        PanelFocusModel focusModel,
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        return of(focusModel, historySnapshot);
    }

    public PanelFocusModel focusModel() {
        return focusModel;
    }

    public PanelFocusModel focus() {
        return focusModel;
    }

    public PanelFocusModel focusState() {
        return focusModel;
    }

    public PanelFocusModel getFocusModel() {
        return focusModel;
    }

    public PanelActivationIntent activationIntent() {
        return activationIntent;
    }

    public PanelActivationIntent activation() {
        return activationIntent;
    }

    public PanelActivationIntent getActivationIntent() {
        return activationIntent;
    }

    public PanelNavigationModel navigationModel() {
        return navigationModel;
    }

    public PanelNavigationModel navigation() {
        return navigationModel;
    }

    public PanelNavigationModel getNavigationModel() {
        return navigationModel;
    }

    public PanelHistorySnapshotAdapter historySnapshot() {
        return historySnapshot;
    }

    public PanelHistorySnapshotAdapter history() {
        return historySnapshot;
    }

    public PanelHistorySnapshotAdapter getHistorySnapshot() {
        return historySnapshot;
    }

    /** Returns a new state after focusing a valid node ID. */
    public PanelInteractionState requestFocus(String nodeId) {
        return withFocus(focusModel.focus(nodeId));
    }

    /** Returns a new state after focusing a valid navigation index. */
    public PanelInteractionState requestFocus(int index) {
        return withFocus(focusModel.focus(index));
    }

    /** Resolves focus from a validated immutable input event. */
    public PanelInteractionState focusAt(PanelInputEvent event) {
        return withFocus(focusModel.focusAt(event));
    }

    /** Resolves focus from bounded finite coordinates. */
    public PanelInteractionState focusAt(double mouseX, double mouseY) {
        return withFocus(focusModel.focusAt(mouseX, mouseY));
    }

    public PanelInteractionState focusNext() {
        return withFocus(focusModel.next());
    }

    public PanelInteractionState focusPrevious() {
        return withFocus(focusModel.previous());
    }

    public PanelInteractionState blurFocus() {
        return withFocus(focusModel.blur());
    }

    /** Accepts only a focus value for the same layout and ordered focusable set. */
    public PanelInteractionState requestFocus(PanelFocusModel requestedFocus) {
        if (requestedFocus == null
            || !focusModel.layout().equals(requestedFocus.layout())
            || !focusModel.focusableNodeIds().equals(requestedFocus.focusableNodeIds())) {
            return this;
        }
        return withFocus(requestedFocus);
    }

    public PanelInteractionState focus(String nodeId) {
        return requestFocus(nodeId);
    }

    public PanelInteractionState focus(int index) {
        return requestFocus(index);
    }

    /** Resolves and records a keyboard activation from the current focus value. */
    public PanelInteractionState requestActivation() {
        return requestActivation(PanelActivationIntent.fromKeyboard(focusModel));
    }

    /** Records a validated activation and derives its corresponding panel switch request. */
    public PanelInteractionState requestActivation(PanelActivationIntent requestedActivation) {
        if (!isValidActivation(requestedActivation)) {
            return this;
        }
        String target = requestedActivation.targetNodeId().orElse(null);
        PanelNavigationModel nextNavigation = navigationModel.switchTo(target);
        if (nextNavigation == navigationModel) {
            return this;
        }
        return new PanelInteractionState(focusModel, requestedActivation, nextNavigation, historySnapshot);
    }

    public PanelInteractionState activate(PanelActivationIntent requestedActivation) {
        return requestActivation(requestedActivation);
    }

    public PanelInteractionState transitionActivation(PanelActivationIntent requestedActivation) {
        return requestActivation(requestedActivation);
    }

    public PanelInteractionState apply(PanelActivationIntent requestedActivation) {
        return requestActivation(requestedActivation);
    }

    /** Applies an actionable navigation request to the immutable history snapshot. */
    public PanelInteractionState requestNavigation(PanelNavigationModel requestedNavigation) {
        if (requestedNavigation == null
            || !sameCurrentPanel(requestedNavigation)
            || requestedNavigation.intent() == PanelNavigationModel.Intent.NONE) {
            return this;
        }
        PanelHistorySnapshotAdapter nextHistory = historySnapshot.apply(requestedNavigation);
        if (nextHistory == historySnapshot) {
            return this;
        }
        return new PanelInteractionState(
            focusModel,
            PanelActivationIntent.none(),
            navigationFor(nextHistory),
            nextHistory);
    }

    /** Applies the currently recorded navigation request, if it is still actionable. */
    public PanelInteractionState requestNavigation() {
        return requestNavigation(navigationModel);
    }

    public PanelInteractionState applyNavigation(PanelNavigationModel requestedNavigation) {
        return requestNavigation(requestedNavigation);
    }

    public PanelInteractionState transition(PanelNavigationModel requestedNavigation) {
        return requestNavigation(requestedNavigation);
    }

    public PanelInteractionState navigate(PanelNavigationModel requestedNavigation) {
        return requestNavigation(requestedNavigation);
    }

    /** Records a matching navigation intent without advancing history. */
    public PanelInteractionState recordNavigation(PanelNavigationModel requestedNavigation) {
        if (requestedNavigation == null
            || !sameCurrentPanel(requestedNavigation)
            || !isConsistentWithActivation(requestedNavigation)) {
            return this;
        }
        if (requestedNavigation.equals(navigationModel)) {
            return this;
        }
        return new PanelInteractionState(
            focusModel, activationIntent, requestedNavigation, historySnapshot);
    }

    public PanelInteractionState clearActivation() {
        return activationIntent.isNone()
            ? this
            : new PanelInteractionState(
                focusModel, PanelActivationIntent.none(), navigationModel, historySnapshot);
    }

    /**
     * Scrolls the panel's content along the Y axis by {@code contentDeltaY} content units. A
     * non-finite or zero delta returns this value unchanged, and so does a delta that leaves the
     * transform where it already was (a scroll boundary clamps the transform to the same value).
     * Activation, navigation, and history are carried over untouched. Any
     * {@link IllegalArgumentException} fails closed to this value: an input path must never throw.
     */
    public PanelInteractionState scrollContentBy(double contentDeltaY) {
        if (!Double.isFinite(contentDeltaY) || contentDeltaY == 0.0) {
            return this;
        }
        try {
            PanelLayoutSnapshot layout = focusModel.layout();
            CanvasScrollTransform next = layout.transform().scrollBy(0.0, contentDeltaY);
            if (next.equals(layout.transform())) {
                return this;
            }
            return new PanelInteractionState(
                focusModel.relayout(layout.withTransform(next)),
                activationIntent,
                navigationModel,
                historySnapshot);
        } catch (IllegalArgumentException rejectedScroll) {
            return this;
        }
    }

    /**
     * Replaces the root panel's canvas with {@code canvas} and re-derives the root transform so
     * its content height covers {@code contentHeight}. The viewport (bounds, width, scale) is kept,
     * because this is a content change, not a resize. Focus, activation, navigation, and history
     * are carried over untouched.
     *
     * <p><strong>Scroll resets to the top.</strong> The new transform starts at scroll
     * {@code (0, 0)}: a replaced canvas changes which content is visible, so a scroll offset kept
     * from the previous canvas would point at an unrelated row. When the new content is shorter
     * than the viewport, the {@link CanvasScrollTransform} constructor clamps the scroll bound to
     * {@code 0} on its own; no scroll arithmetic is done here.</p>
     *
     * <p>Fails closed to {@code this} for a {@code null} canvas, a {@code contentHeight} that is
     * not positive, and any {@link IllegalArgumentException} raised by an oversized dimension or
     * an unusable transform: an input path must never throw. Passing the <em>same</em>
     * {@code canvas} instance that the layout already holds, with a transform whose content height
     * already equals the requested height at scroll {@code 0}, returns {@code this} unchanged, so a
     * no-op replacement never churns the published projection. {@link CanvasModel} has no value
     * equality, so an equal-looking but different instance is treated as a replacement.</p>
     */
    public PanelInteractionState withContent(CanvasModel canvas, int contentHeight) {
        if (canvas == null || contentHeight <= 0) {
            return this;
        }
        try {
            PanelLayoutSnapshot layout = focusModel.layout();
            CanvasScrollTransform current = layout.transform();
            CanvasRect viewport = layout.bounds();
            int nextContentHeight = Math.max(viewport.height(), contentHeight);
            if (layout.canvas() == canvas
                && current.contentHeight() == nextContentHeight
                && current.scrollY() == 0.0) {
                return this;
            }
            CanvasScrollTransform next = new CanvasScrollTransform(
                viewport, viewport.width(), nextContentHeight, current.scale());
            PanelLayoutSnapshot nextLayout = layout.toBuilder()
                .canvas(canvas)
                .transform(next)
                .build();
            return new PanelInteractionState(
                focusModel.relayout(nextLayout),
                activationIntent,
                navigationModel,
                historySnapshot);
        } catch (IllegalArgumentException rejectedContent) {
            return this;
        }
    }

    private PanelInteractionState withFocus(PanelFocusModel nextFocus) {
        if (nextFocus == focusModel) {
            return this;
        }
        return new PanelInteractionState(
            nextFocus, activationIntent, navigationModel, historySnapshot);
    }

    private boolean sameCurrentPanel(PanelNavigationModel requestedNavigation) {
        return Objects.equals(
            historySnapshot.currentPanel().orElse(null), requestedNavigation.currentPanelId());
    }

    private boolean isValidActivation(PanelActivationIntent requestedActivation) {
        if (requestedActivation == null || requestedActivation.isNone()
            || !requestedActivation.hasTarget()) {
            return false;
        }
        String target = requestedActivation.targetNodeId().orElse(null);
        return focusModel.layout().childrenById().containsKey(target)
            && PanelNavigationModel.isValidPanelId(target)
            && navigationModel.hasCurrentPanel();
    }

    private boolean isConsistentWithActivation(PanelNavigationModel requestedNavigation) {
        return activationIntent.isNone()
            || (requestedNavigation.isSwitch()
                && activationIntent.targetNodeId().equals(requestedNavigation.targetPanelId()));
    }

    private void validateConsistency() {
        if (!sameCurrentPanel(navigationModel)) {
            throw new IllegalArgumentException("navigation and history current panels must match");
        }
        if (!activationIntent.isNone()) {
            if (!isValidActivation(activationIntent)
                || !isConsistentWithActivation(navigationModel)) {
                throw new IllegalArgumentException("activation and navigation targets must match");
            }
        }
    }

    private static PanelNavigationModel navigationFor(
        PanelHistorySnapshotAdapter historySnapshot
    ) {
        Objects.requireNonNull(historySnapshot, "historySnapshot");
        return historySnapshot.currentPanel()
            .map(PanelNavigationModel::of)
            .orElseGet(PanelNavigationModel::empty);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelInteractionState that)) {
            return false;
        }
        return focusModel.equals(that.focusModel)
            && activationIntent.equals(that.activationIntent)
            && navigationModel.equals(that.navigationModel)
            && historySnapshot.equals(that.historySnapshot);
    }

    @Override
    public int hashCode() {
        return Objects.hash(focusModel, activationIntent, navigationModel, historySnapshot);
    }

    @Override
    public String toString() {
        return "PanelInteractionState[focusModel=" + focusModel
            + ",activationIntent=" + activationIntent
            + ",navigationModel=" + navigationModel
            + ",historySnapshot=" + historySnapshot + "]";
    }
}
