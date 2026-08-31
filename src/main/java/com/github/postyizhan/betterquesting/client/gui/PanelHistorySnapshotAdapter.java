package com.github.postyizhan.betterquesting.client.gui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable, read-only history snapshot with guarded pure navigation transitions.
 *
 * <p>This value does not execute navigation. It only accepts a request recorded for its current
 * panel and returns the corresponding immutable history state.</p>
 */
public final class PanelHistorySnapshotAdapter {
    private final PanelHistoryModel history;

    private PanelHistorySnapshotAdapter(PanelHistoryModel history) {
        this.history = Objects.requireNonNull(history, "history");
    }

    public static PanelHistorySnapshotAdapter from(PanelHistoryModel history) {
        return new PanelHistorySnapshotAdapter(history);
    }

    public Optional<String> currentPanel() {
        return history.currentPanel();
    }

    public List<String> panelIds() {
        return history.panelIds();
    }

    public int cursor() {
        return history.cursor();
    }

    public int capacity() {
        return history.capacity();
    }

    public boolean canBack() {
        return history.canBack();
    }

    public boolean canForward() {
        return history.canForward();
    }

    /** Applies a matching, actionable request as a pure value transition. */
    public PanelHistorySnapshotAdapter apply(PanelNavigationModel navigation) {
        if (!isApplicable(navigation)) {
            return this;
        }
        PanelHistoryModel next = history.apply(navigation);
        return next == history ? this : new PanelHistorySnapshotAdapter(next);
    }

    private boolean isApplicable(PanelNavigationModel navigation) {
        if (navigation == null || !history.hasCurrentPanel()
            || !history.currentPanelId().equals(navigation.currentPanelId())) {
            return false;
        }
        return switch (navigation.intent()) {
            case NONE -> false;
            case BACK -> history.canBack() && navigation.targetPanelId().isEmpty();
            case FORWARD -> history.canForward() && navigation.targetPanelId().isEmpty();
            case SWITCH -> navigation.targetPanelId()
                .filter(PanelNavigationModel::isValidPanelId)
                .filter(target -> !target.equals(history.currentPanelId()))
                .isPresent();
        };
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof PanelHistorySnapshotAdapter that && history.equals(that.history);
    }

    @Override
    public int hashCode() {
        return history.hashCode();
    }

    @Override
    public String toString() {
        return "PanelHistorySnapshotAdapter[history=" + history + "]";
    }
}
