package com.github.postyizhan.betterquesting.client.gui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Renderer that dispatches an immutable {@link CanvasModel} onto a {@link CanvasDrawTarget}.
 *
 * <p>{@link CanvasCommandComposition} selects commands, using positive-area intersection for
 * rectangles and anchor containment for text. This adapter dispatches the selected geometry
 * and breaks a missing nine-slice texture into solid border strips.</p>
 *
 * <p>Each entry point uses the command selection appropriate to its model.</p>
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
 * <li>The quest-line entry dispatches rectangle fills that were clipped during projection.</li>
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
    /** Optional viewport inside the projection's screen clip. */
    private final CanvasRect viewport;

    /** Creates a renderer that draws the model it is handed, unclipped. */
    public CanvasRenderAdapter(CanvasDrawTarget target) {
        this.target = Objects.requireNonNull(target, "target");
        this.controller = null;
        this.viewport = null;
    }

    /** Creates a renderer that draws the projection {@code controller} publishes, within its clip. */
    public CanvasRenderAdapter(CanvasDrawTarget target, PanelInteractionController controller) {
        this(target, controller, null);
    }

    /** Further restricts projection pixels to {@code viewport}, when one is supplied. */
    public CanvasRenderAdapter(
        CanvasDrawTarget target, PanelInteractionController controller, CanvasRect viewport
    ) {
        this.target = Objects.requireNonNull(target, "target");
        this.controller = Objects.requireNonNull(controller, "controller");
        this.viewport = viewport;
    }

    public CanvasDrawTarget target() {
        return target;
    }

    /** Returns the controller whose projection is drawn, empty when this renderer has none. */
    public Optional<PanelInteractionController> controller() {
        return Optional.ofNullable(controller);
    }

    /**
     * Dispatches the model in order without a clip scope and returns the number of commands drawn.
     * A zero-area rectangle draws nothing, and one nine-slice fallback can issue several fills.
     */
    public int draw(CanvasModel model) {
        if (model == null) {
            return 0;
        }
        return dispatch(model.commands());
    }

    /** Draws quest-line commands already confined to the content viewport. */
    public int drawQuestLine(QuestLineCanvasModel model) {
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
        if (clip != null && viewport != null) {
            clip = intersect(clip, viewport);
        }
        if (clip == null) {
            return;
        }
        // The projection already selected every command in content space and resolved it to draw
        // coordinates. Re-selecting those resolved coordinates here would drop a text anchor that
        // rounding moved up to half a unit onto the clip's half-open edge - the tolerance the
        // projection documents and the clip scope already bounds - so dispatch it verbatim.
        drawWithinClip(projection.commands(), clip);
    }

    private static CanvasRect intersect(CanvasRect first, CanvasRect second) {
        int left = Math.max(first.x(), second.x());
        int top = Math.max(first.y(), second.y());
        int right = Math.min(first.x() + first.width(), second.x() + second.width());
        int bottom = Math.min(first.y() + first.height(), second.y() + second.height());
        return right > left && bottom > top ? new CanvasRect(left, top, right - left, bottom - top) : null;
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

    private int dispatch(List<? extends CanvasCommand> commands) {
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
            target.drawText(textCommand.x(), textCommand.y(), textCommand.text(), textCommand.color(),
                textCommand.fontSize());
            return true;
        }
        if (command instanceof CanvasNineSliceCommand image) {
            CanvasRect rect = image.rectangle();
            if (rect.width() <= 0 || rect.height() <= 0) {
                return false;
            }
            if (!drawPanelTexture(image, image.panelTexture()) && !drawPanelTexture(image, image.defaultTexture())) {
                drawFallbackBorder(rect, image.borderWidth(), image.fallbackColor());
            }
            return true;
        }
        // A command kind with no primitive is dropped rather than guessed at.
        return false;
    }

    private boolean drawPanelTexture(CanvasNineSliceCommand image, CanvasNineSliceCommand.Texture texture) {
        return texture != null && target.drawNineSlice(image.rectangle(), texture.key(), texture.borderWidth(),
            image.borderWidth(), image.tileCenter());
    }

    private void drawFallbackBorder(CanvasRect rect, int border, int color) {
        int[] x = CanvasNineSliceCommand.destinationCuts(rect.x(), rect.width(), border);
        int[] y = CanvasNineSliceCommand.destinationCuts(rect.y(), rect.height(), border);
        fill(x[0], y[0], x[3], y[1], color);
        fill(x[0], y[2], x[3], y[3], color);
        fill(x[0], y[1], x[1], y[2], color);
        fill(x[2], y[1], x[3], y[2], color);
    }

    private void fill(int left, int top, int right, int bottom, int color) {
        if (right > left && bottom > top) {
            target.fillRectangle(left, top, right - left, bottom - top, color);
        }
    }
}
