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
 * <p>This value never draws and never touches a renderer, resources, network, or permissions.
 * Because a render path must not throw, null, stale, and invalid input fail closed to
 * {@link #empty()}; that includes a clipped result exceeding the composition command bound.</p>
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
            CanvasCommandComposition rootComposition =
                CanvasCommandComposition.of(layout.canvas()).clippedTo(clip, layout.transform());
            CanvasCommandComposition composition = rootComposition;
            List<Entry> entries = new ArrayList<>(layout.children().size());
            for (PanelLayoutSnapshot.Node child : layout.children()) {
                CanvasCommandComposition childComposition =
                    CanvasCommandComposition.of(child.canvas()).clippedTo(clip, child.transform());
                composition = composition.append(childComposition.model());
                entries.add(new Entry(
                    child.id(),
                    child.bounds(),
                    VisualState.of(
                        child.id().equals(focusedNodeId), child.id().equals(activatedNodeId)),
                    childComposition.commands()));
            }
            return new PanelRenderProjection(
                clip,
                composition,
                rootComposition.commands(),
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
