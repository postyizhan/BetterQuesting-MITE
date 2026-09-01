package com.github.postyizhan.betterquesting.platform.fml.client;

import java.util.Objects;

/**
 * The GL scissor state that was in effect before this mod opened its outermost clip scope.
 *
 * <p>Sampled once per outermost scope so the outermost {@code endClip} can put back what it found
 * instead of switching clipping off unconditionally, which is what upstream
 * {@code RenderUtils.endScissor} does. When clipping was already on, the box it was using becomes the
 * enclosing scope: this mod's own box is confined to it, and it is reinstalled on the way out, so a
 * foreign clip cannot be silently widened or left replaced.</p>
 */
public record PriorScissorState(boolean enabled, ScissorBox box) {
    public PriorScissorState {
        if (enabled) {
            Objects.requireNonNull(box, "box");
        } else if (box != null) {
            throw new IllegalArgumentException("a disabled scissor test cannot carry a box");
        }
    }

    /** Nothing was clipping, so the outermost scope owns the enable flag and must clear it again. */
    public static PriorScissorState disabled() {
        return new PriorScissorState(false, null);
    }

    /** Something outside this mod was already clipping to {@code box}. */
    public static PriorScissorState enabled(ScissorBox box) {
        return new PriorScissorState(true, box);
    }
}
