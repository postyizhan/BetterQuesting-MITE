package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable panel-navigation value for the client GUI.
 *
 * <p>The current panel is deliberately kept separate from the requested navigation intent. A
 * transition records a bounded back, forward, or switch request; it never changes the current
 * panel, opens a screen, or invokes a callback. An adapter may consume the value later. Invalid
 * requests fail closed by returning the existing value unchanged.</p>
 */
public final class PanelNavigationModel {
    /** Maximum UTF-16 code-unit length accepted for a panel identifier. */
    public static final int MAX_PANEL_ID_LENGTH = 128;
    /** Alias used by callers that call panel identifiers simply IDs. */
    public static final int MAX_ID_LENGTH = MAX_PANEL_ID_LENGTH;

    /** The finite navigation operations represented by this value. */
    public enum Intent {
        NONE,
        BACK,
        FORWARD,
        SWITCH
    }

    /** Alias for callers that describe the finite operation as a kind. */
    public enum Kind {
        NONE,
        BACK,
        FORWARD,
        SWITCH
    }

    /** Alias for callers that describe the finite operation as a type. */
    public enum Type {
        NONE,
        BACK,
        FORWARD,
        SWITCH
    }

    private static final PanelNavigationModel EMPTY =
        new PanelNavigationModel(null, Intent.NONE, null);

    private final String currentPanelId;
    private final Intent intent;
    private final String targetPanelId;

    /** Creates an idle value; an invalid current ID produces an empty value. */
    public PanelNavigationModel(String currentPanelId) {
        this(isValidPanelId(currentPanelId) ? currentPanelId : null, Intent.NONE, null);
    }

    private PanelNavigationModel(String currentPanelId, Intent intent, String targetPanelId) {
        this.currentPanelId = currentPanelId;
        this.intent = Objects.requireNonNull(intent, "intent");
        this.targetPanelId = targetPanelId;
    }

    /** Returns the canonical value with no current panel or pending intent. */
    public static PanelNavigationModel empty() {
        return EMPTY;
    }

    /** Creates an idle value, failing closed to {@link #empty()} for an invalid ID. */
    public static PanelNavigationModel of(String currentPanelId) {
        return isValidPanelId(currentPanelId)
            ? new PanelNavigationModel(currentPanelId)
            : EMPTY;
    }

    /** Creates a value only when the current panel ID is valid. */
    public static Optional<PanelNavigationModel> tryOf(String currentPanelId) {
        return isValidPanelId(currentPanelId)
            ? Optional.of(new PanelNavigationModel(currentPanelId))
            : Optional.empty();
    }

    public static PanelNavigationModel none() {
        return empty();
    }

    public static PanelNavigationModel initial(String currentPanelId) {
        return of(currentPanelId);
    }

    public String currentPanelId() {
        return currentPanelId;
    }

    public String currentId() {
        return currentPanelId;
    }

    public String getCurrentPanelId() {
        return currentPanelId;
    }

    public Optional<String> currentPanel() {
        return Optional.ofNullable(currentPanelId);
    }

    public Optional<String> current() {
        return currentPanel();
    }

    public boolean hasCurrentPanel() {
        return currentPanelId != null;
    }

    public boolean isEmpty() {
        return currentPanelId == null;
    }

    public Intent intent() {
        return intent;
    }

    public Intent navigationIntent() {
        return intent;
    }

    public Kind kind() {
        return Kind.valueOf(intent.name());
    }

    public Type type() {
        return Type.valueOf(intent.name());
    }

    public Optional<String> targetPanelId() {
        return Optional.ofNullable(targetPanelId);
    }

    public Optional<String> targetId() {
        return targetPanelId();
    }

    public Optional<String> switchTarget() {
        return targetPanelId();
    }

    public boolean hasNavigationIntent() {
        return intent != Intent.NONE;
    }

    public boolean hasIntent() {
        return hasNavigationIntent();
    }

    public boolean isIdle() {
        return intent == Intent.NONE;
    }

    public boolean isNone() {
        return isIdle();
    }

    public boolean isBack() {
        return intent == Intent.BACK;
    }

    public boolean isForward() {
        return intent == Intent.FORWARD;
    }

    public boolean isSwitch() {
        return intent == Intent.SWITCH;
    }

    /** Records a back request without executing it. */
    public PanelNavigationModel back() {
        return transition(Intent.BACK);
    }

    public PanelNavigationModel navigateBack() {
        return back();
    }

    public PanelNavigationModel requestBack() {
        return back();
    }

    /** Records a forward request without executing it. */
    public PanelNavigationModel forward() {
        return transition(Intent.FORWARD);
    }

    public PanelNavigationModel navigateForward() {
        return forward();
    }

    public PanelNavigationModel requestForward() {
        return forward();
    }

    /** Records a bounded switch request without changing the current panel. */
    public PanelNavigationModel switchTo(String targetPanelId) {
        if (!hasCurrentPanel() || !isValidPanelId(targetPanelId)
            || currentPanelId.equals(targetPanelId)) {
            return this;
        }
        return withIntent(Intent.SWITCH, targetPanelId);
    }

    public PanelNavigationModel switchPanel(String targetPanelId) {
        return switchTo(targetPanelId);
    }

    public PanelNavigationModel requestSwitch(String targetPanelId) {
        return switchTo(targetPanelId);
    }

    public PanelNavigationModel clearIntent() {
        return intent == Intent.NONE ? this : withIntent(Intent.NONE, null);
    }

    public PanelNavigationModel idle() {
        return clearIntent();
    }

    /** Records a finite operation; a switch operation must carry a valid target ID. */
    public PanelNavigationModel transition(Intent requestedIntent) {
        if (requestedIntent == null) {
            return this;
        }
        return switch (requestedIntent) {
            case NONE -> clearIntent();
            case BACK -> hasCurrentPanel() ? withIntent(Intent.BACK, null) : this;
            case FORWARD -> hasCurrentPanel() ? withIntent(Intent.FORWARD, null) : this;
            case SWITCH -> this;
        };
    }

    /** Records a finite operation with its optional switch target. */
    public PanelNavigationModel transition(Intent requestedIntent, String targetPanelId) {
        if (requestedIntent == null) {
            return this;
        }
        return switch (requestedIntent) {
            case NONE -> targetPanelId == null ? clearIntent() : this;
            case BACK -> targetPanelId == null ? transition(Intent.BACK) : this;
            case FORWARD -> targetPanelId == null ? transition(Intent.FORWARD) : this;
            case SWITCH -> switchTo(targetPanelId);
        };
    }

    /** Converts a pure activation value into a recorded panel switch request. */
    public PanelNavigationModel transition(PanelActivationIntent activation) {
        if (activation == null || activation.isNone() || !activation.hasTarget()) {
            return this;
        }
        return switchTo(activation.targetNodeId().orElse(null));
    }

    /** Resolves keyboard activation from an immutable focus value, then records its target. */
    public PanelNavigationModel transition(PanelFocusModel focus) {
        return focus == null ? this : transition(PanelActivationIntent.fromKeyboard(focus));
    }

    public PanelNavigationModel apply(PanelActivationIntent activation) {
        return transition(activation);
    }

    public PanelNavigationModel apply(PanelFocusModel focus) {
        return transition(focus);
    }

    public PanelNavigationModel request(PanelActivationIntent activation) {
        return transition(activation);
    }

    /** Validates panel IDs without normalizing or mutating them. */
    public static boolean isValidPanelId(String panelId) {
        if (panelId == null || panelId.isBlank() || panelId.length() > MAX_PANEL_ID_LENGTH) {
            return false;
        }
        for (int index = 0; index < panelId.length(); index++) {
            if (Character.isISOControl(panelId.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private PanelNavigationModel withIntent(Intent nextIntent, String nextTargetPanelId) {
        if (nextIntent == intent && Objects.equals(nextTargetPanelId, targetPanelId)) {
            return this;
        }
        return new PanelNavigationModel(currentPanelId, nextIntent, nextTargetPanelId);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelNavigationModel that)) {
            return false;
        }
        return Objects.equals(currentPanelId, that.currentPanelId)
            && intent == that.intent
            && Objects.equals(targetPanelId, that.targetPanelId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(currentPanelId, intent, targetPanelId);
    }

    @Override
    public String toString() {
        return "PanelNavigationModel[currentPanelId=" + currentPanelId
            + ",intent=" + intent + ",targetPanelId=" + targetPanelId + "]";
    }
}
