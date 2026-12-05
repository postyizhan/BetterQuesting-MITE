package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable initial content for the read-only quest-list screen.
 *
 * <p>It bundles the one value a screen needs to open: the idle {@link PanelInteractionState} a
 * {@link PanelInteractionController} is constructed from, whose root {@link PanelLayoutSnapshot}
 * already carries the {@link QuestListCanvasModel} canvas and its content-to-screen transform. The
 * canvas is reachable through {@link #canvas()} rather than stored twice, so the model handed to a
 * screen can never drift from the model the published projection is derived from.</p>
 *
 * <p>The root panel has no children: this MVP draws text only, so there is nothing focusable and
 * nothing to activate. The transform's content width is the panel width, and its content height is
 * the taller of the panel and the rendered content, which is what makes an over-long list
 * scrollable without this factory deciding when to scroll.</p>
 *
 * <p>This factory is pure. It opens no screen, reads no resources or font metrics, sends nothing,
 * binds no hotkey, and touches no completion, editing, or reward state. {@code bounds} is a
 * screen-space rectangle supplied by the caller, because only the platform knows the scaled GUI
 * size.</p>
 */
public record QuestListScreenContent(PanelInteractionState state) {
    public QuestListScreenContent {
        Objects.requireNonNull(state, "state");
    }

    /** Builds the content for a positive screen-space panel rectangle. */
    public static QuestListScreenContent of(LoginQuestSnapshot snapshot, CanvasRect bounds) {
        Objects.requireNonNull(bounds, "bounds");
        return build(bounds, QuestListCanvasModel.of(snapshot), QuestListCanvasModel.contentHeight(snapshot));
    }

    /** Builds just the scrollable list for a panel that already paints its own header. */
    public static QuestListScreenContent forPanel(
        LoginQuestSnapshot snapshot, QuestListPanelLayout panel, BQTheme theme
    ) {
        return forPanel(snapshot, panel, theme, QuestListCanvasModel.EMPTY_LABEL);
    }

    public static QuestListScreenContent forPanel(
        LoginQuestSnapshot snapshot, QuestListPanelLayout panel, BQTheme theme, String emptyLabel
    ) {
        CanvasRect bounds = panel.contentBounds();
        if (bounds.width() == 0 || bounds.height() == 0) {
            return build(panel.panelBounds(), CanvasModel.empty(), 0);
        }
        int padding = theme.padding();
        return build(bounds, QuestListCanvasModel.body(snapshot, padding, emptyLabel),
            QuestListCanvasModel.bodyHeight(snapshot, padding));
    }

    private static QuestListScreenContent build(CanvasRect bounds, CanvasModel canvas, int contentHeight) {
        CanvasScrollTransform transform = new CanvasScrollTransform(
            bounds, bounds.width(), Math.max(bounds.height(), contentHeight));
        PanelLayoutSnapshot layout = new PanelLayoutSnapshot(bounds, canvas, transform, List.of());
        return new QuestListScreenContent(PanelInteractionState.initial(
            new PanelFocusModel(layout, List.of()),
            PanelHistorySnapshotAdapter.from(
                PanelHistoryModel.initial(QuestListCanvasModel.PANEL_ID))));
    }

    /** Fails closed for a caller holding an unvalidated screen size. */
    public static Optional<QuestListScreenContent> tryOf(
        LoginQuestSnapshot snapshot, CanvasRect bounds
    ) {
        if (bounds == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(of(snapshot, bounds));
        } catch (IllegalArgumentException unusableBounds) {
            return Optional.empty();
        }
    }

    public PanelLayoutSnapshot layout() {
        return state.focusModel().layout();
    }

    public CanvasModel canvas() {
        return layout().canvas();
    }
}
