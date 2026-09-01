package com.github.postyizhan.betterquesting.platform.fml.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The nesting state machine behind {@code beginClip}/{@code endClip}, with no GL call in it.
 *
 * <p>MITE's mapped jar contains no {@code glScissor} use at all, so there is no platform helper to
 * lean on: the stack, the confinement of a child scope to its parent, and the decision of what to
 * restore on the way out all live here. Each transition returns an {@link Action} describing what the
 * caller must ask of GL, which is what keeps the arithmetic and the decisions testable.</p>
 *
 * <p>Not thread-safe, and not meant to be: GUI drawing happens on the client render thread, and one
 * instance belongs to one draw target.</p>
 */
public final class ScissorScopeStack {
    /** What the caller must do to GL for a transition to take effect. */
    public record Action(Kind kind, ScissorBox box) {
        public enum Kind {
            /** Enable {@code GL_SCISSOR_TEST}, then install {@link Action#box()}. */
            ENABLE_AND_SET,
            /** Install {@link Action#box()}; the test is already enabled. */
            SET,
            /** Disable {@code GL_SCISSOR_TEST}; {@link Action#box()} is null. */
            DISABLE
        }

        public Action {
            Objects.requireNonNull(kind, "kind");
            if (kind == Kind.DISABLE) {
                if (box != null) {
                    throw new IllegalArgumentException("disabling carries no box");
                }
            } else {
                Objects.requireNonNull(box, "box");
            }
        }
    }

    private final Deque<ScissorBox> scopes = new ArrayDeque<>();
    /** Null until the outermost scope opens; the sample is dropped when the stack empties again. */
    private PriorScissorState prior;

    /** Number of scopes currently open. */
    public int depth() {
        return scopes.size();
    }

    /**
     * Opens a scope for {@code requested}, confined to the enclosing scope. {@code priorState} is
     * consulted only when this is the outermost scope, because reading GL state stalls the pipeline.
     */
    public Action begin(ScissorBox requested, Supplier<PriorScissorState> priorState) {
        Objects.requireNonNull(requested, "requested");
        Objects.requireNonNull(priorState, "priorState");
        if (scopes.isEmpty()) {
            PriorScissorState sampled = Objects.requireNonNull(
                priorState.get(), "priorState.get()");
            prior = sampled;
            // An already-enabled foreign box is the enclosing scope, so this scope is confined to it
            // and the enable flag is already where it needs to be.
            ScissorBox effective = sampled.enabled()
                ? requested.intersect(sampled.box())
                : requested;
            scopes.push(effective);
            return new Action(
                sampled.enabled() ? Action.Kind.SET : Action.Kind.ENABLE_AND_SET, effective);
        }
        // A child can only shrink: the box pushed is the one actually in force, so the next child
        // intersects against the effective scope rather than an unclipped ancestor.
        ScissorBox effective = requested.intersect(scopes.peek());
        scopes.push(effective);
        return new Action(Action.Kind.SET, effective);
    }

    /** Closes the innermost scope. Throws when there is no matching {@code begin}. */
    public Action end() {
        if (scopes.isEmpty()) {
            throw new IllegalStateException("endClip without a matching beginClip");
        }
        scopes.pop();
        ScissorBox enclosing = scopes.peek();
        if (enclosing != null) {
            // Reinstall the parent instead of disabling: the parent still has content to draw.
            return new Action(Action.Kind.SET, enclosing);
        }
        PriorScissorState sampled = prior;
        prior = null;
        return sampled != null && sampled.enabled()
            ? new Action(Action.Kind.SET, sampled.box())
            : new Action(Action.Kind.DISABLE, null);
    }
}
