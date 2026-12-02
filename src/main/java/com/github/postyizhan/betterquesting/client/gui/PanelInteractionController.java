package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;
import java.util.Optional;

/**
 * Pure client-GUI controller that maps {@link CanvasAdapterListener} callbacks onto immutable
 * {@link PanelInteractionState} transitions and publishes the matching
 * {@link PanelRenderProjection}.
 *
 * <p><strong>Mutability:</strong> this controller keeps a <em>single clearly-owned mutable
 * current-state holder</em> — the one {@code volatile Snapshot} field — rather than being fully
 * immutable. A listener is driven by callbacks whose signatures return {@code void} or
 * {@code boolean}, so a fully immutable controller could not carry focus, activation, or the screen
 * clip from one callback to the next; the host would have to own that cell instead. Bundling state,
 * clip, and the derived projection into one immutable {@code Snapshot} keeps every reader
 * self-consistent: a reader never observes a projection derived from a different state than the one
 * it reads. The writer is the client main thread that runs the screen callbacks, matching
 * {@link GuiScreenCanvasAdapter}'s own volatile model field.</p>
 *
 * <p>This controller never draws. It never touches GL, LWJGL, a font renderer, a real screen,
 * resources, network, quest caches, or permissions. A renderer reads {@link #projection()} inside
 * its own draw callback; {@code onDraw} and {@code onUpdate} stay inherited no-ops so drawing
 * cannot change interaction state.</p>
 *
 * <p>Command order and clipping are not re-implemented here: the published projection is derived by
 * {@link PanelRenderProjection}, which emits the panel canvas first and then each direct child in
 * paint order, each filtered through its own content-to-screen transform against the screen clip.
 * </p>
 *
 * <p>Every callback fails closed instead of throwing: a null model, an unusable screen size, an
 * event that arrives before {@code onInit} or after {@code onClose}, a non-primary button,
 * out-of-bound coordinates, a non-focusable target, an unmapped key, and a zero or non-finite
 * scroll delta all leave the current state untouched and report the event as unconsumed, so the
 * adapter falls back to its superclass.</p>
 */
public final class PanelInteractionController implements CanvasAdapterListener {
    /**
     * Key codes mirror the platform scan codes the screen callback already receives. They are
     * declared here as plain ints so this seam keeps no LWJGL dependency.
     */
    public static final int KEY_ESCAPE = 1;
    public static final int KEY_BACKSPACE = 14;
    public static final int KEY_TAB = 15;
    public static final int KEY_RETURN = 28;
    public static final int KEY_UP = 200;
    public static final int KEY_DOWN = 208;
    /** Only the primary mouse button resolves focus and activation. */
    public static final int PRIMARY_BUTTON = 0;

    /** The single owned mutable cell. Immutable value in, immutable value out. */
    private volatile Snapshot snapshot;

    public PanelInteractionController(PanelInteractionState initialState) {
        this.snapshot = Snapshot.detached(Objects.requireNonNull(initialState, "initialState"));
    }

    /** Returns the current immutable interaction state. */
    public PanelInteractionState state() {
        return snapshot.state();
    }

    /** Returns the published projection; empty until a usable screen size is known. */
    public PanelRenderProjection projection() {
        return snapshot.projection();
    }

    /** Returns the immutable model a renderer should draw, empty while detached. */
    public CanvasModel canvasModel() {
        return snapshot.projection().model();
    }

    /** Returns the screen-space clip currently projected against. */
    public Optional<CanvasRect> clip() {
        return Optional.ofNullable(snapshot.clip());
    }

    /** Returns true once a usable screen size has been published. */
    public boolean isAttached() {
        return snapshot.clip() != null;
    }

    /**
     * Handles both first open and resize: the screen size becomes the projection clip. Focus,
     * activation, and history survive a resize because a viewport change is not a user intent.
     * An unchanged clip is a no-op, so re-initialization does not churn the published projection.
     */
    @Override
    public void onInit(CanvasModel model, int width, int height) {
        if (model == null) {
            return;
        }
        CanvasRect nextClip = screenClip(width, height);
        if (nextClip == null || nextClip.equals(snapshot.clip())) {
            return;
        }
        snapshot = Snapshot.attached(snapshot.state(), nextClip);
    }

    /**
     * Detaches unconditionally and returns to an idle state, so nothing is published after close
     * and a stale activation cannot be committed later. History is kept: it belongs to the caller
     * that supplied the state, not to this screen.
     */
    @Override
    public void onClose(CanvasModel model) {
        snapshot = Snapshot.detached(idle(snapshot.state()));
    }

    /**
     * Resolves focus from the panel's pure hit route, then records the matching activation intent.
     * Committing the resulting panel switch to history stays the caller's decision.
     */
    @Override
    public boolean onMouseClicked(CanvasModel model, int mouseX, int mouseY, int button) {
        if (model == null || button != PRIMARY_BUTTON) {
            return false;
        }
        PanelInputEvent event = PanelInputEvent.tryMouse(mouseX, mouseY).orElse(null);
        if (event == null) {
            return false;
        }
        PanelInteractionState focused = snapshot.state().focusAt(event);
        return publish(focused.requestActivation(
            PanelActivationIntent.fromMouse(focused.focusModel(), event)));
    }

    /** Maps only the navigation, activation, and back keys; every other key is left unconsumed. */
    @Override
    public boolean onKeyTyped(CanvasModel model, char character, int keyCode) {
        if (model == null) {
            return false;
        }
        PanelInteractionState current = snapshot.state();
        return switch (keyCode) {
            case KEY_TAB, KEY_DOWN -> publish(current.focusNext());
            case KEY_UP -> publish(current.focusPrevious());
            case KEY_RETURN -> publish(current.requestActivation());
            case KEY_BACKSPACE -> publish(current.requestNavigation(
                current.navigationModel().back()));
            default -> false;
        };
    }

    /**
     * Scrolls the published content by {@code contentDeltaY} content units. A null model or a zero
     * or non-finite delta is not a scroll; a delta that does not change the transform (short
     * content, or already at a boundary) is published as no change and reported unconsumed.
     */
    @Override
    public boolean onScroll(CanvasModel model, double contentDeltaY) {
        if (model == null || !Double.isFinite(contentDeltaY) || contentDeltaY == 0.0) {
            return false;
        }
        return publish(snapshot.state().scrollContentBy(contentDeltaY));
    }

    /**
     * Replaces the panel canvas with {@code canvas}, sized to {@code contentHeight} content units,
     * without changing the viewport. This is the single entry point for a content swap: a
     * re-filtered quest list goes through here rather than through a new controller, so focus and
     * history survive the replacement. The scroll offset is reset to the top by
     * {@link PanelInteractionState#withContent(CanvasModel, int)}.
     *
     * <p>Fails closed: a {@code null} canvas or a non-positive height is rejected, and while the
     * controller is detached (before {@code onInit} or after {@code onClose}) {@link #publish}
     * discards the transition and returns {@code false} without touching the current state or
     * projection. An equal replacement is published as no change and also reports {@code false}.
     * </p>
     */
    public boolean replaceContent(CanvasModel canvas, int contentHeight) {
        if (canvas == null) {
            return false;
        }
        return publish(snapshot.state().withContent(canvas, contentHeight));
    }

    /**
     * The single gate that installs a changed state against the current clip. This is also the only
     * attachment check on the input paths: a transition computed while detached — before
     * {@code onInit} or after {@code onClose} — is discarded here and reported as unconsumed, so a
     * detached controller can never publish commands.
     */
    private boolean publish(PanelInteractionState nextState) {
        Snapshot current = snapshot;
        CanvasRect clip = current.clip();
        if (clip == null || nextState == null || nextState.equals(current.state())) {
            return false;
        }
        snapshot = Snapshot.attached(nextState, clip);
        return true;
    }

    /** Clears activation and any pending navigation intent, then blurs focus, in that order. */
    private static PanelInteractionState idle(PanelInteractionState state) {
        PanelInteractionState cleared = state.clearActivation();
        return cleared.recordNavigation(cleared.navigationModel().clearIntent()).blurFocus();
    }

    /** Returns the screen rectangle, or null when the reported size cannot be a clip. */
    private static CanvasRect screenClip(int width, int height) {
        if (width <= 0 || height <= 0) {
            return null;
        }
        try {
            return new CanvasRect(0, 0, width, height);
        } catch (IllegalArgumentException outsideCanvasBounds) {
            // A lifecycle callback must not escape; an unusable screen size simply stays detached.
            return null;
        }
    }

    /**
     * The immutable triple held by the one mutable cell. Deriving the projection here keeps state
     * and published commands from ever drifting apart.
     */
    private record Snapshot(
        PanelInteractionState state,
        CanvasRect clip,
        PanelRenderProjection projection
    ) {
        private static Snapshot detached(PanelInteractionState state) {
            return new Snapshot(state, null, PanelRenderProjection.empty());
        }

        private static Snapshot attached(PanelInteractionState state, CanvasRect clip) {
            return new Snapshot(state, clip, PanelRenderProjection.of(state, clip));
        }
    }
}
