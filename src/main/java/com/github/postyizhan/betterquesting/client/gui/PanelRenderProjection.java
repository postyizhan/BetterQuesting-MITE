package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable read-only draw-command projection derived from one {@link PanelInteractionState}.
 *
 * <p>The command order is the existing composition order: the panel canvas first, then each direct
 * child in paint order, each filtered through its own content-to-screen transform against the
 * screen-space clip. Every child also carries an explicit {@link VisualState} so a renderer marks
 * focus and activation without consulting live state.</p>
 *
 * <h2>Coordinate contract</h2>
 * <p>Published commands carry <em>resolved draw coordinates</em>, which is what
 * {@link CanvasDrawTarget} and {@link CanvasRenderAdapter} require: a panel's commands are authored
 * in that panel's own content space, and this projection maps each surviving command through that
 * same panel's {@link CanvasScrollTransform#contentToScreen} before publishing it. A child whose
 * bounds do not start at the layout origin is therefore drawn where its transform says it belongs.
 * Selection is unchanged and stays owned by {@link CanvasCommandComposition} — positive-area
 * intersection for rectangles, anchor containment for text, half-open right and bottom edges — so
 * translation only rewrites the geometry of commands the clip already kept, never their order.</p>
 *
 * <p>Because commands are integer-typed and bounded, a translated coordinate is rounded to the
 * nearest draw unit. A rectangle is confined to the clip <em>before</em> it is rounded, in that
 * order: the selection layer works to {@link CanvasScrollTransform#MAX_COORDINATE} while a draw
 * coordinate is bounded by {@link CanvasRect}, so an edge reaching far outside the clip still
 * belongs to a fill the clip keeps, and confining it is what lets that fill be published at all.
 * Since {@link CanvasRenderAdapter} opens one clip scope for this same clip, the confined rectangle
 * covers exactly the pixels the unconfined one would. A rectangle left with no area after that —
 * one whose whole extent is below a single draw unit — is dropped, because the draw seam is
 * promised positive extents.</p>
 *
 * <p>A text anchor is <em>not</em> confined, because it is a glyph-box origin rather than an extent
 * and moving it would reflow the run instead of trimming it. Rounding may therefore leave an anchor
 * up to half a draw unit outside the clip, on its half-open right or bottom edge. That tolerance is
 * deliberate, and it is the same one {@link CanvasDrawTarget#beginClip} already documents for a
 * glyph run whose anchor is inside the clip: the clip scope, not the anchor, bounds the pixels. The
 * wired renderer ({@link CanvasRenderAdapter#onDraw}) therefore dispatches these published commands
 * verbatim inside one clip scope for this same clip; they must never be re-selected on their resolved
 * coordinates, which would apply strict anchor containment and drop exactly these edge anchors.</p>
 *
 * <p>A child's {@link Entry#bounds()} is <em>not</em> translated, because a panel's bounds are its
 * transform viewport, which {@link CanvasScrollTransform} already defines in screen coordinates.</p>
 *
 * <p>This value never draws and never touches a renderer, resources, network, or permissions.
 * Because a render path must not throw, null, stale, and invalid input fail closed to
 * {@link #empty()}; that includes a set of <em>published</em> commands exceeding the composition
 * command bound. Commands are translated before they are appended, so the bound applies to what
 * survives translation and a command dropped there does not count towards it.</p>
 */
public final class PanelRenderProjection {
    private static final PanelRenderProjection EMPTY = new PanelRenderProjection(
        null, CanvasCommandComposition.empty(), List.of(), List.of(), null, null, null);

    private final CanvasRect clip;
    private final CanvasCommandComposition composition;
    private final List<CanvasCommand> rootCommands;
    private final List<Entry> entries;
    private final Map<String, Entry> entriesById;
    private final String panelId;
    private final String focusedNodeId;
    private final String activatedNodeId;

    private PanelRenderProjection(
        CanvasRect clip,
        CanvasCommandComposition composition,
        List<? extends CanvasCommand> rootCommands,
        List<? extends Entry> entries,
        String panelId,
        String focusedNodeId,
        String activatedNodeId
    ) {
        this.clip = clip;
        this.composition = Objects.requireNonNull(composition, "composition");
        this.rootCommands = List.copyOf(rootCommands);
        this.entries = List.copyOf(entries);
        Map<String, Entry> byId = new LinkedHashMap<>(this.entries.size());
        for (Entry entry : this.entries) {
            byId.put(entry.nodeId(), entry);
        }
        this.entriesById = Collections.unmodifiableMap(byId);
        this.panelId = panelId;
        this.focusedNodeId = focusedNodeId;
        this.activatedNodeId = activatedNodeId;
    }
    /** Returns the canonical projection that draws nothing. */
    public static PanelRenderProjection empty() {
        return EMPTY;
    }

    /** Projects a state clipped to its own panel bounds in screen space. */
    public static PanelRenderProjection of(PanelInteractionState state) {
        if (state == null) {
            return EMPTY;
        }
        PanelLayoutSnapshot layout = state.focusModel().layout();
        return derive(state, layout, layout.bounds());
    }

    /** Projects a state against an explicit screen-space clip. */
    public static PanelRenderProjection of(PanelInteractionState state, CanvasRect clip) {
        if (state == null) {
            return EMPTY;
        }
        return derive(state, state.focusModel().layout(), clip);
    }

    /** Projects a state only when {@code layout} is still the state's own layout. */
    public static PanelRenderProjection of(
        PanelInteractionState state, PanelLayoutSnapshot layout, CanvasRect clip
    ) {
        if (state == null || layout == null || !layout.equals(state.focusModel().layout())) {
            return EMPTY;
        }
        return derive(state, layout, clip);
    }

    public static PanelRenderProjection from(PanelInteractionState state) {
        return of(state);
    }

    public static PanelRenderProjection from(PanelInteractionState state, CanvasRect clip) {
        return of(state, clip);
    }

    private static PanelRenderProjection derive(
        PanelInteractionState state, PanelLayoutSnapshot layout, CanvasRect clip
    ) {
        if (clip == null || clip.width() <= 0 || clip.height() <= 0) {
            return EMPTY;
        }
        String focusedNodeId = presentChild(layout, state.focusModel().focusedNodeId().orElse(null));
        String activatedNodeId = presentChild(
            layout, state.activationIntent().targetNodeId().orElse(null));
        try {
            List<CanvasCommand> rootCommands = toDrawSpace(
                CanvasCommandComposition.of(layout.canvas())
                    .clippedTo(clip, layout.transform())
                    .commands(),
                layout.transform(),
                clip);
            CanvasCommandComposition composition =
                CanvasCommandComposition.ofCommands(rootCommands);
            List<Entry> entries = new ArrayList<>(layout.children().size());
            for (PanelLayoutSnapshot.Node child : layout.children()) {
                List<CanvasCommand> childCommands = toDrawSpace(
                    CanvasCommandComposition.of(child.canvas())
                        .clippedTo(clip, child.transform())
                        .commands(),
                    child.transform(),
                    clip);
                composition = composition.append(CanvasModel.of(childCommands));
                entries.add(new Entry(
                    child.id(),
                    child.bounds(),
                    VisualState.of(
                        child.id().equals(focusedNodeId), child.id().equals(activatedNodeId)),
                    childCommands));
            }
            return new PanelRenderProjection(
                clip,
                composition,
                rootCommands,
                entries,
                state.historySnapshot().currentPanel().orElse(null),
                focusedNodeId,
                activatedNodeId);
        } catch (RuntimeException invalidProjection) {
            // A render path must draw nothing rather than escape with a partial projection.
            return EMPTY;
        }
    }

    private static String presentChild(PanelLayoutSnapshot layout, String nodeId) {
        return nodeId != null && layout.childrenById().containsKey(nodeId) ? nodeId : null;
    }

    /**
     * Maps one panel's already-selected commands from its content space into resolved draw
     * coordinates against {@code clip}, keeping their order. A command that cannot be expressed as a
     * bounded integer draw command is left out instead of being published where it does not belong.
     */
    private static List<CanvasCommand> toDrawSpace(
        List<CanvasCommand> commands, CanvasScrollTransform transform, CanvasRect clip
    ) {
        List<CanvasCommand> drawCommands = new ArrayList<>(commands.size());
        for (CanvasCommand command : commands) {
            CanvasCommand drawCommand = toDrawSpace(command, transform, clip);
            if (drawCommand != null) {
                drawCommands.add(drawCommand);
            }
        }
        return drawCommands;
    }

    /** Returns the screen-space command, or null when it has no drawable representation. */
    private static CanvasCommand toDrawSpace(
        CanvasCommand command, CanvasScrollTransform transform, CanvasRect clip
    ) {
        try {
            if (command instanceof CanvasRectCommand rectangleCommand) {
                CanvasRect rectangle = rectangleCommand.rectangle();
                CanvasPoint topLeft = transform.contentToScreen(rectangle.x(), rectangle.y());
                CanvasPoint bottomRight = transform.contentToScreen(
                    (double) rectangle.x() + rectangle.width(),
                    (double) rectangle.y() + rectangle.height());
                double clipRight = (double) clip.x() + clip.width();
                double clipBottom = (double) clip.y() + clip.height();
                // Confine each edge to the clip first, then round. Selection works to 1e9 while a
                // draw coordinate is bounded by CanvasRect, so an edge far outside the clip would
                // otherwise take the whole fill with it; the renderer scissors to this same clip, so
                // the confined fill covers exactly the pixels the unconfined one would.
                int left = drawCoordinate(confined(topLeft.x(), clip.x(), clipRight));
                int top = drawCoordinate(confined(topLeft.y(), clip.y(), clipBottom));
                int right = drawCoordinate(confined(bottomRight.x(), clip.x(), clipRight));
                int bottom = drawCoordinate(confined(bottomRight.y(), clip.y(), clipBottom));
                if (right <= left || bottom <= top) {
                    // Sub-draw-unit after confining and rounding: the draw seam is promised positive
                    // extents, and a zero-area fill is invisible anyway, so publish nothing for it.
                    return null;
                }
                return new CanvasRectCommand(
                    new CanvasRect(left, top, right - left, bottom - top),
                    rectangleCommand.color());
            }
            if (command instanceof CanvasNineSliceCommand image) {
                // Keep the image edges in place so clipping can't change the slice positions or UVs.
                CanvasRect rect = image.rectangle();
                CanvasPoint start = transform.contentToScreen(rect.x(), rect.y());
                CanvasPoint end = transform.contentToScreen(rect.x() + rect.width(), rect.y() + rect.height());
                int left = drawCoordinate(start.x());
                int top = drawCoordinate(start.y());
                int width = drawCoordinate(end.x()) - left;
                int height = drawCoordinate(end.y()) - top;
                return new CanvasNineSliceCommand(
                    new CanvasRect(left, top, width, height), image.texture(), image.borderWidth(),
                    image.fallbackColor());
            }
            if (command instanceof CanvasTextCommand textCommand) {
                // An anchor is deliberately not confined: it is a glyph-box origin rather than an
                // extent, so moving it would reflow the run instead of trimming it. Rounding may
                // leave it up to half a draw unit outside the clip's half-open edge, the tolerance
                // CanvasDrawTarget#beginClip already carries for glyph runs.
                CanvasPoint anchor = transform.contentToScreen(textCommand.x(), textCommand.y());
                return new CanvasTextCommand(
                    drawCoordinate(anchor.x()),
                    drawCoordinate(anchor.y()),
                    textCommand.text(),
                    textCommand.color());
            }
        } catch (RuntimeException undrawableGeometry) {
            // Defence in depth: selection evaluates the same corners through the same transform, so
            // it already excluded geometry whose arithmetic overflows. If that ever stops holding,
            // this drops the one command rather than escaping a render path or blanking the panel.
            return null;
        }
        // A command kind with no known geometry is dropped rather than published unchanged.
        return null;
    }

    /**
     * Rounds a transformed coordinate onto the integer draw grid, rejecting unbounded results.
     *
     * <p>Both guards are unreachable defence in depth rather than live filters:
     * {@link CanvasScrollTransform} only ever returns finite coordinates, and every value handed
     * here is either an edge already confined to the clip or a text anchor selection placed inside
     * it, so it lies within a {@link CanvasRect}'s own bound. They stay so that a future change
     * which breaks either property drops one command loudly instead of publishing nonsense.</p>
     */
    private static int drawCoordinate(double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("non-finite draw coordinate: " + value);
        }
        long rounded = Math.round(value);
        if (rounded < -CanvasRect.MAX_COORDINATE || rounded > CanvasRect.MAX_COORDINATE) {
            throw new IllegalArgumentException("draw coordinate outside canvas bounds: " + value);
        }
        return (int) rounded;
    }

    /**
     * Confines one translated edge to the clip so a bounded draw command can carry it.
     *
     * <p>A non-finite input propagates rather than being silently pinned to an edge, so
     * {@link #drawCoordinate} stays the single place that rejects it.</p>
     */
    private static double confined(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
    /** Returns the screen-space clip, or empty for the projection that draws nothing. */
    public Optional<CanvasRect> clip() {
        return Optional.ofNullable(clip);
    }

    /** Returns every command in draw order: the panel canvas, then each child in paint order. */
    public List<CanvasCommand> commands() {
        return composition.commands();
    }

    /** Returns the visible commands contributed by the panel's own canvas. */
    public List<CanvasCommand> rootCommands() {
        return rootCommands;
    }

    /** Returns one entry per direct child, in paint order, including fully clipped children. */
    public List<Entry> entries() {
        return entries;
    }

    public Map<String, Entry> entriesById() {
        return entriesById;
    }

    public Optional<Entry> entry(String nodeId) {
        return nodeId == null ? Optional.empty() : Optional.ofNullable(entriesById.get(nodeId));
    }

    /** Returns a child's marked visual state; unknown and null IDs read as {@link VisualState#IDLE}. */
    public VisualState visualState(String nodeId) {
        return entry(nodeId).map(Entry::visualState).orElse(VisualState.IDLE);
    }

    public CanvasCommandComposition composition() {
        return composition;
    }

    public CanvasModel model() {
        return composition.model();
    }

    public Optional<String> panelId() {
        return Optional.ofNullable(panelId);
    }

    public Optional<String> focusedNodeId() {
        return Optional.ofNullable(focusedNodeId);
    }

    public Optional<String> activatedNodeId() {
        return Optional.ofNullable(activatedNodeId);
    }

    public int size() {
        return composition.size();
    }

    /** Returns true when this projection carries no draw command. */
    public boolean isEmpty() {
        return composition.isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelRenderProjection that)) {
            return false;
        }
        return Objects.equals(clip, that.clip)
            && composition.equals(that.composition)
            && rootCommands.equals(that.rootCommands)
            && entries.equals(that.entries)
            && Objects.equals(panelId, that.panelId)
            && Objects.equals(focusedNodeId, that.focusedNodeId)
            && Objects.equals(activatedNodeId, that.activatedNodeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
            clip, composition, rootCommands, entries, panelId, focusedNodeId, activatedNodeId);
    }

    @Override
    public String toString() {
        return "PanelRenderProjection[clip=" + clip
            + ",panelId=" + panelId
            + ",focusedNodeId=" + focusedNodeId
            + ",activatedNodeId=" + activatedNodeId
            + ",entries=" + entries.size()
            + ",commands=" + composition.size() + "]";
    }
    /** The four marked combinations of focus and activation for one panel child. */
    public enum VisualState {
        IDLE(false, false),
        FOCUSED(true, false),
        ACTIVATED(false, true),
        FOCUSED_ACTIVATED(true, true);

        private final boolean focused;
        private final boolean activated;

        VisualState(boolean focused, boolean activated) {
            this.focused = focused;
            this.activated = activated;
        }

        static VisualState of(boolean focused, boolean activated) {
            if (focused) {
                return activated ? FOCUSED_ACTIVATED : FOCUSED;
            }
            return activated ? ACTIVATED : IDLE;
        }

        public boolean isFocused() {
            return focused;
        }

        public boolean isActivated() {
            return activated;
        }

        public boolean isIdle() {
            return this == IDLE;
        }
    }

    /** One child's marked visual state and its own visible commands, detached from the caller. */
    public record Entry(
        String nodeId,
        CanvasRect bounds,
        VisualState visualState,
        List<CanvasCommand> commands
    ) {
        public Entry {
            Objects.requireNonNull(nodeId, "nodeId");
            Objects.requireNonNull(bounds, "bounds");
            Objects.requireNonNull(visualState, "visualState");
            commands = List.copyOf(Objects.requireNonNull(commands, "commands"));
        }

        public boolean isFocused() {
            return visualState.isFocused();
        }

        public boolean isActivated() {
            return visualState.isActivated();
        }

        public boolean isEmpty() {
            return commands.isEmpty();
        }
    }
}
