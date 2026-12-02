package com.github.postyizhan.betterquesting.client.gui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Renderer that dispatches an immutable {@link CanvasModel} onto a {@link CanvasDrawTarget}.
 *
 * <p>This is the only place in {@code client/gui} that turns published commands into draw calls, and
 * it is intentionally the thinnest possible layer: it selects nothing of its own and computes no
 * geometry. Clipping is delegated to {@link CanvasCommandComposition}, so the composition invariants
 * stay stated in exactly one place — positive-area intersection for rectangles, anchor containment
 * for text, half-open right and bottom edges, and a command whose transform arithmetic is invalid
 * excluded rather than escaping.</p>
 *
 * <p>There are two entry points, and they deliberately differ in <em>who</em> selected the commands.</p>
 * <ul>
 * <li>The raw-model entry ({@link #draw(CanvasModel)} and {@link #draw(CanvasModel, CanvasRect)})
 * is handed a model in the caller's own coordinate space; selection is this class's job and the
 * composition does it, in the model's own order.</li>
 * <li>The projection entry (a wired {@link #onDraw}) reads what a {@link PanelInteractionController}
 * published. That projection already performed the <em>only</em> selection, in each panel's own
 * content space, and resolved the survivors to draw coordinates. Those commands are dispatched
 * verbatim and must <em>not</em> be re-selected here: a re-selection would run strict half-open
 * anchor containment on resolved coordinates and drop a text anchor that rounding moved up to half
 * a unit onto the clip's half-open edge, a tolerance the projection publishes on purpose.</li>
 * </ul>
 * <p>Command order is always the source's own order.</p>
 *
 * <p>Because the model's own filter selects text by its anchor alone, a glyph run inside the clip can
 * still overflow it. That is why a clipped draw also opens one {@link CanvasDrawTarget#beginClip}
 * scope: the model decides <em>which</em> commands are published, the target enforces <em>where</em>
 * their pixels may land. At most one scope is opened per draw, and it is closed in a
 * {@code finally}, so a failing primitive cannot leak a clip state into the rest of the frame.</p>
 *
 * <p>Wired as a {@link CanvasAdapterListener}, this renderer reads what a
 * {@link PanelInteractionController} already published rather than the screen's own input model, so
 * the drawn commands and the clip they were selected against always come from one consistent
 * snapshot. A detached controller publishes nothing, so a closed or unusably sized screen draws
 * nothing instead of drawing something stale.</p>
 *
 * <p>Fail-closed rules: a null model, a null clip, and a clip without positive area all draw nothing
 * and return zero rather than throwing, and so does a command selection that the composition
 * rejects. A missing draw target is a wiring error instead of draw-time input, so it is rejected at
 * construction. A failure raised by the target itself is <em>not</em> swallowed — that would hide a
 * real platform bug — it propagates after the clip scope is closed.</p>
 *
 * <p><strong>Coordinate scope.</strong> This class applies no transform: it dispatches the geometry
 * the model carries, so a model must already hold resolved draw coordinates. Supplying that is the
 * projection layer's job, and {@link PanelRenderProjection} does it — every command it publishes has
 * been mapped through its own panel's content-to-screen transform, so a child whose bounds do not
 * start at the layout origin is drawn where its transform says it belongs. A raw
 * {@link CanvasModel} handed straight to {@link #draw(CanvasModel)} is still in the caller's own
 * coordinate space; nothing here rewrites it.</p>
 */
public final class CanvasRenderAdapter implements CanvasAdapterListener {
    private final CanvasDrawTarget target;
    /** Null when this renderer draws whatever model it is handed instead of a published projection. */
    private final PanelInteractionController controller;

    /** Creates a renderer that draws the model it is handed, unclipped. */
    public CanvasRenderAdapter(CanvasDrawTarget target) {
        this.target = Objects.requireNonNull(target, "target");
        this.controller = null;
    }

    /** Creates a renderer that draws the projection {@code controller} publishes, within its clip. */
    public CanvasRenderAdapter(CanvasDrawTarget target, PanelInteractionController controller) {
        this.target = Objects.requireNonNull(target, "target");
        this.controller = Objects.requireNonNull(controller, "controller");
    }

    public CanvasDrawTarget target() {
        return target;
    }

    /** Returns the controller whose projection is drawn, empty when this renderer has none. */
    public Optional<PanelInteractionController> controller() {
        return Optional.ofNullable(controller);
    }

    /**
     * Dispatches every command in the model's own order, without a clip scope. Returns the number of
     * primitives issued, which is at most the command count: a zero-area rectangle draws nothing.
     */
    public int draw(CanvasModel model) {
        if (model == null) {
            return 0;
        }
        return dispatch(model.commands());
    }

    /**
     * Dispatches the commands the composition keeps for {@code clip}, in order, inside one balanced
     * clip scope. A clip that is null or has no positive area draws nothing.
     */
    public int draw(CanvasModel model, CanvasRect clip) {
        if (model == null || clip == null || clip.width() <= 0 || clip.height() <= 0) {
            return 0;
        }
        List<CanvasCommand> visible;
        try {
            visible = CanvasCommandComposition.of(model).clippedTo(clip).commands();
        } catch (RuntimeException invalidSelection) {
            // Selection is the fail-closed boundary: a draw path renders nothing rather than escape.
            return 0;
        }
        if (visible.isEmpty()) {
            // Nothing survives the clip, so there is no reason to install a scissor for this frame.
            return 0;
        }
        return drawWithinClip(visible, clip);
    }

    /**
     * Draws what the wired controller published; without a controller, draws the handed model
     * unclipped. The projection is read once so the commands and their clip cannot come from
     * different states.
     */
    @Override
    public void onDraw(CanvasModel model, int mouseX, int mouseY, float partialTicks) {
        PanelInteractionController interactionController = controller;
        if (interactionController == null) {
            draw(model);
            return;
        }
        PanelRenderProjection projection = interactionController.projection();
        CanvasRect clip = projection.clip().orElse(null);
        if (clip == null) {
            return;
        }
        // The projection already selected every command in content space and resolved it to draw
        // coordinates. Re-selecting those resolved coordinates here would drop a text anchor that
        // rounding moved up to half a unit onto the clip's half-open edge - the tolerance the
        // projection documents and the clip scope already bounds - so dispatch it verbatim.
        drawWithinClip(projection.commands(), clip);
    }

    private int drawWithinClip(List<CanvasCommand> visible, CanvasRect clip) {
        if (visible.isEmpty()) {
            return 0;
        }
        target.beginClip(clip.x(), clip.y(), clip.width(), clip.height());
        try {
            return dispatch(visible);
        } finally {
            target.endClip();
        }
    }

    private int dispatch(List<CanvasCommand> commands) {
        int dispatched = 0;
        for (CanvasCommand command : commands) {
            if (issue(command)) {
                dispatched++;
            }
        }
        return dispatched;
    }

    /** Returns true when this command produced a primitive. */
    private boolean issue(CanvasCommand command) {
        if (command instanceof CanvasRectCommand rectangleCommand) {
            CanvasRect rectangle = rectangleCommand.rectangle();
            if (rectangle.width() <= 0 || rectangle.height() <= 0) {
                // The interface guarantees positive extents, and a zero-area fill is invisible anyway.
                return false;
            }
            target.fillRectangle(
                rectangle.x(), rectangle.y(), rectangle.width(), rectangle.height(),
                rectangleCommand.color());
            return true;
        }
        if (command instanceof CanvasTextCommand textCommand) {
            target.drawText(textCommand.x(), textCommand.y(), textCommand.text(), textCommand.color());
            return true;
        }
        // A command kind with no primitive is dropped rather than guessed at.
        return false;
    }
}
