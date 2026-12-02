package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure logic session that turns query edits into a rebuilt {@link QuestListCanvasModel}.
 *
 * <p>It holds exactly three immutable values: the {@link LoginQuestSnapshot} the list was opened
 * with, the screen-space {@link CanvasRect} the list is drawn into, and the current
 * {@link QuestListSearch}. Every editing method returns a new session whose only difference is the
 * query; the canvas is never stored, it is derived on demand from the snapshot and the query, so
 * it can never drift from them.</p>
 *
 * <p>This type is the "query edit → canvas rebuild" step only. It holds no screen and no
 * {@link PanelInteractionController}, reads no input, draws nothing, and never scrolls. Installing
 * the rebuilt canvas is the caller's job, through
 * {@link PanelInteractionController#replaceContent(CanvasModel, int)} with
 * {@link #canvas()} and {@link #contentHeight()}, which also resets the scroll offset to the top.
 * </p>
 *
 * <p>Editing methods return {@code this} whenever the query does not change: an ignored control
 * character, a lone surrogate, a backspace on an empty query, or clearing an already empty query
 * are all no-ops, so a caller can compare identities instead of re-installing an equal canvas.</p>
 *
 * <p>A {@code null} snapshot is a legitimate value: {@link QuestListCanvasModel#of} then renders
 * the empty list and {@link QuestListSearch#filter} yields no quests. A {@code null} query is
 * normalized to {@link QuestListSearch#empty()}. Bounds must be a positive-area rectangle inside
 * the canvas limits; {@link #tryOf} fails closed to {@link Optional#empty()} for unusable bounds,
 * mirroring {@link QuestListScreenContent#tryOf}.</p>
 */
public final class QuestListQueryState {
    private final LoginQuestSnapshot snapshot;
    private final CanvasRect bounds;
    private final QuestListSearch query;

    private QuestListQueryState(
        LoginQuestSnapshot snapshot,
        CanvasRect bounds,
        QuestListSearch query
    ) {
        this.snapshot = snapshot;
        this.bounds = validateBounds(bounds);
        this.query = query == null ? QuestListSearch.empty() : query;
    }

    /** Opens a session with the empty query for a positive screen-space panel rectangle. */
    public static QuestListQueryState of(LoginQuestSnapshot snapshot, CanvasRect bounds) {
        return new QuestListQueryState(snapshot, bounds, QuestListSearch.empty());
    }

    /**
     * Opens a session with the empty query, or fails closed to {@link Optional#empty()} when
     * {@code bounds} is {@code null} or cannot be a viewport.
     */
    public static Optional<QuestListQueryState> tryOf(
        LoginQuestSnapshot snapshot,
        CanvasRect bounds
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

    /** Returns the snapshot this session filters; may be {@code null}. */
    public LoginQuestSnapshot snapshot() {
        return snapshot;
    }

    /** Returns the screen-space panel rectangle the rebuilt canvas is drawn into. */
    public CanvasRect bounds() {
        return bounds;
    }

    /** Returns the current normalized query, never {@code null}. */
    public QuestListSearch query() {
        return query;
    }

    /** Returns the canvas for the current query: only matching quests are drawn. */
    public CanvasModel canvas() {
        return QuestListCanvasModel.of(snapshot, query);
    }

    /** Returns the content height of the filtered canvas, padding included. */
    public int contentHeight() {
        return QuestListCanvasModel.contentHeight(snapshot, query);
    }

    /** Returns how many matching quests are drawn, at most {@link QuestListCanvasModel#MAX_VISIBLE_QUESTS}. */
    public int visibleQuestCount() {
        return QuestListCanvasModel.visibleQuestCount(snapshot, query);
    }

    /** Returns the session with {@code character} appended to the query; {@code this} if ignored. */
    public QuestListQueryState appended(char character) {
        return withQuery(query.appended(character));
    }

    /** Returns the session with the query's last code point removed; {@code this} if already empty. */
    public QuestListQueryState withoutLastCharacter() {
        return withQuery(query.withoutLastCharacter());
    }

    /** Returns the session with the empty query; {@code this} if the query is already empty. */
    public QuestListQueryState cleared() {
        return withQuery(QuestListSearch.empty());
    }

    private QuestListQueryState withQuery(QuestListSearch next) {
        return next.equals(query) ? this : new QuestListQueryState(snapshot, bounds, next);
    }

    private static CanvasRect validateBounds(CanvasRect bounds) {
        Objects.requireNonNull(bounds, "bounds");
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            throw new IllegalArgumentException("bounds dimensions must be positive");
        }
        return bounds;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof QuestListQueryState that)) {
            return false;
        }
        return Objects.equals(snapshot, that.snapshot)
            && bounds.equals(that.bounds)
            && query.equals(that.query);
    }

    @Override
    public int hashCode() {
        return Objects.hash(snapshot, bounds, query);
    }

    @Override
    public String toString() {
        return "QuestListQueryState[snapshot=" + snapshot
            + ",bounds=" + bounds
            + ",query=" + query + "]";
    }
}
