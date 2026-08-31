package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable, bounded history of panel identifiers and a cursor within that history.
 *
 * <p>Adding a panel after moving backward discards the forward branch, just like a browser
 * history. Moving backward or forward only returns another value; it never opens a panel, reads
 * input, or invokes a callback. Navigation requests can be applied explicitly through
 * {@link #apply(PanelNavigationModel)}.</p>
 */
public final class PanelHistoryModel {
    /** Maximum UTF-16 code-unit length accepted for one panel identifier. */
    public static final int MAX_PANEL_ID_LENGTH = PanelNavigationModel.MAX_PANEL_ID_LENGTH;
    /** Alias used by callers that call panel identifiers simply IDs. */
    public static final int MAX_ID_LENGTH = MAX_PANEL_ID_LENGTH;
    /** Maximum number of panel IDs retained by one history value. */
    public static final int MAX_CAPACITY = 256;
    /** Alias for callers that name this bound as a history size. */
    public static final int MAX_HISTORY_CAPACITY = MAX_CAPACITY;
    /** Alias for callers that name the retained entry bound as a history size. */
    public static final int MAX_HISTORY_SIZE = MAX_CAPACITY;
    /** Alias for callers that use a generic size name for the bound. */
    public static final int MAX_SIZE = MAX_CAPACITY;
    /** Default capacity used by the no-argument factory and constructor. */
    public static final int DEFAULT_CAPACITY = MAX_CAPACITY;

    private final int capacity;
    private final List<String> panelIds;
    private final int cursor;

    /** Creates an empty history using {@link #DEFAULT_CAPACITY}. */
    public PanelHistoryModel() {
        this(DEFAULT_CAPACITY);
    }

    /** Creates an empty history with an explicit positive bounded capacity. */
    public PanelHistoryModel(int capacity) {
        this(capacity, List.of(), -1);
    }

    /** Creates a history containing the initial ID when it is valid; invalid IDs fail closed. */
    public PanelHistoryModel(int capacity, String initialPanelId) {
        this(
            capacity,
            PanelNavigationModel.isValidPanelId(initialPanelId)
                ? List.of(initialPanelId)
                : List.of(),
            PanelNavigationModel.isValidPanelId(initialPanelId) ? 0 : -1);
    }

    public PanelHistoryModel(String initialPanelId, int capacity) {
        this(capacity, initialPanelId);
    }

    public PanelHistoryModel(String initialPanelId) {
        this(DEFAULT_CAPACITY, initialPanelId);
    }

    /**
     * Creates a value from an already ordered history and cursor.
     *
     * <p>Unlike {@link #push(String)}, malformed IDs and cursor positions are rejected rather than
     * silently changed. The supplied list is copied into an immutable value.</p>
     */
    public PanelHistoryModel(int capacity, List<? extends String> panelIds, int cursor) {
        this.capacity = validateCapacity(capacity);
        Objects.requireNonNull(panelIds, "panelIds");
        if (panelIds.size() > this.capacity) {
            throw new IllegalArgumentException("history exceeds capacity: " + panelIds.size());
        }
        List<String> copy = new ArrayList<>(panelIds.size());
        for (String panelId : panelIds) {
            if (!PanelNavigationModel.isValidPanelId(panelId)) {
                throw new IllegalArgumentException("invalid panel ID");
            }
            copy.add(panelId);
        }
        if (!validCursor(cursor, copy.size())) {
            throw new IllegalArgumentException("cursor is outside the history");
        }
        this.panelIds = List.copyOf(copy);
        this.cursor = cursor;
    }

    public static PanelHistoryModel empty() {
        return new PanelHistoryModel(DEFAULT_CAPACITY);
    }

    public static PanelHistoryModel empty(int capacity) {
        return new PanelHistoryModel(capacity);
    }

    public static PanelHistoryModel of(int capacity) {
        return new PanelHistoryModel(capacity);
    }

    public static PanelHistoryModel of(int capacity, String initialPanelId) {
        return new PanelHistoryModel(capacity, initialPanelId);
    }

    public static PanelHistoryModel of(String initialPanelId, int capacity) {
        return of(capacity, initialPanelId);
    }

    public static PanelHistoryModel initial(int capacity, String initialPanelId) {
        return of(capacity, initialPanelId);
    }

    public static PanelHistoryModel initial(String initialPanelId, int capacity) {
        return of(capacity, initialPanelId);
    }

    public static PanelHistoryModel initial(String initialPanelId) {
        return of(DEFAULT_CAPACITY, initialPanelId);
    }

    public static Optional<PanelHistoryModel> tryOf(int capacity) {
        try {
            return Optional.of(of(capacity));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public static Optional<PanelHistoryModel> tryOf(int capacity, String initialPanelId) {
        if (!PanelNavigationModel.isValidPanelId(initialPanelId)) {
            return Optional.empty();
        }
        return tryOf(capacity).map(value -> value.push(initialPanelId));
    }

    public static Optional<PanelHistoryModel> tryOf(
        int capacity, List<? extends String> panelIds, int cursor
    ) {
        try {
            return Optional.of(new PanelHistoryModel(capacity, panelIds, cursor));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Optional.empty();
        }
    }

    public static boolean isValidPanelId(String panelId) {
        return PanelNavigationModel.isValidPanelId(panelId);
    }

    public int capacity() {
        return capacity;
    }

    public int maxCapacity() {
        return capacity;
    }

    public List<String> panelIds() {
        return panelIds;
    }

    public List<String> history() {
        return panelIds;
    }

    public List<String> orderedPanelIds() {
        return panelIds;
    }

    public List<String> entries() {
        return panelIds;
    }

    public List<String> ids() {
        return panelIds;
    }

    public List<String> panels() {
        return panelIds;
    }

    public int size() {
        return panelIds.size();
    }

    public boolean isEmpty() {
        return panelIds.isEmpty();
    }

    public int cursor() {
        return cursor;
    }

    public int currentIndex() {
        return cursor;
    }

    public int index() {
        return cursor;
    }

    public int currentCursor() {
        return cursor;
    }

    public int position() {
        return cursor;
    }

    public Optional<String> panelIdAt(int index) {
        return index < 0 || index >= panelIds.size()
            ? Optional.empty()
            : Optional.of(panelIds.get(index));
    }

    public Optional<String> idAt(int index) {
        return panelIdAt(index);
    }

    public Optional<String> currentPanel() {
        return panelIdAt(cursor);
    }

    public Optional<String> current() {
        return currentPanel();
    }

    public String currentPanelId() {
        return cursor < 0 ? null : panelIds.get(cursor);
    }

    public String currentId() {
        return currentPanelId();
    }

    public String getCurrentPanelId() {
        return currentPanelId();
    }

    public boolean hasCurrentPanel() {
        return cursor >= 0;
    }

    public boolean canGoBack() {
        return cursor > 0;
    }

    public boolean canBack() {
        return canGoBack();
    }

    public boolean hasBack() {
        return canGoBack();
    }

    public boolean canGoForward() {
        return cursor >= 0 && cursor < panelIds.size() - 1;
    }

    public boolean canForward() {
        return canGoForward();
    }

    public boolean hasForward() {
        return canGoForward();
    }

    /** Adds a valid panel ID, dropping the forward branch and then the oldest IDs as needed. */
    public PanelHistoryModel push(String panelId) {
        if (!PanelNavigationModel.isValidPanelId(panelId)
            || panelId.equals(currentPanelId())) {
            return this;
        }
        int retainedSize = cursor < 0 ? 0 : cursor + 1;
        List<String> next = new ArrayList<>(retainedSize + 1);
        next.addAll(panelIds.subList(0, retainedSize));
        next.add(panelId);
        int nextCursor = next.size() - 1;
        if (next.size() > capacity) {
            next.remove(0);
            nextCursor--;
        }
        return new PanelHistoryModel(capacity, next, nextCursor);
    }

    public PanelHistoryModel append(String panelId) {
        return push(panelId);
    }

    public PanelHistoryModel pushPanel(String panelId) {
        return push(panelId);
    }

    public PanelHistoryModel switchTo(String panelId) {
        return push(panelId);
    }

    public PanelHistoryModel switchPanel(String panelId) {
        return push(panelId);
    }

    /** Moves the cursor one entry toward the oldest retained panel. */
    public PanelHistoryModel back() {
        return canGoBack() ? withCursor(cursor - 1) : this;
    }

    public PanelHistoryModel navigateBack() {
        return back();
    }

    /** Moves the cursor one entry toward the newest retained panel. */
    public PanelHistoryModel forward() {
        return canGoForward() ? withCursor(cursor + 1) : this;
    }

    public PanelHistoryModel navigateForward() {
        return forward();
    }

    /** Creates a navigation request without changing this history value. */
    public PanelNavigationModel requestBack() {
        return hasCurrentPanel()
            ? PanelNavigationModel.of(currentPanelId()).back()
            : PanelNavigationModel.empty();
    }

    public PanelNavigationModel backRequest() {
        return requestBack();
    }

    public PanelNavigationModel requestForward() {
        return hasCurrentPanel()
            ? PanelNavigationModel.of(currentPanelId()).forward()
            : PanelNavigationModel.empty();
    }

    public PanelNavigationModel forwardRequest() {
        return requestForward();
    }

    public PanelNavigationModel requestSwitch(String panelId) {
        return hasCurrentPanel()
            ? PanelNavigationModel.of(currentPanelId()).switchTo(panelId)
            : PanelNavigationModel.empty();
    }

    public PanelHistoryModel requestBackState() {
        return back();
    }

    public PanelHistoryModel requestForwardState() {
        return forward();
    }

    /** Applies a recorded navigation intent as a pure history value transition. */
    public PanelHistoryModel apply(PanelNavigationModel navigation) {
        if (navigation == null) {
            return this;
        }
        return switch (navigation.intent()) {
            case NONE -> this;
            case BACK -> back();
            case FORWARD -> forward();
            case SWITCH -> navigation.targetPanelId().map(this::push).orElse(this);
        };
    }

    public PanelHistoryModel transition(PanelNavigationModel navigation) {
        return apply(navigation);
    }

    public PanelHistoryModel transition(PanelNavigationModel.Intent intent) {
        if (intent == null) {
            return this;
        }
        return switch (intent) {
            case NONE -> this;
            case BACK -> back();
            case FORWARD -> forward();
            case SWITCH -> this;
        };
    }

    public PanelHistoryModel transition(
        PanelNavigationModel.Intent intent, String panelId
    ) {
        if (intent == null) {
            return this;
        }
        return switch (intent) {
            case NONE -> this;
            case BACK -> panelId == null ? back() : this;
            case FORWARD -> panelId == null ? forward() : this;
            case SWITCH -> push(panelId);
        };
    }

    public PanelHistoryModel request(PanelNavigationModel navigation) {
        return apply(navigation);
    }

    public PanelHistoryModel accept(PanelNavigationModel navigation) {
        return apply(navigation);
    }

    private PanelHistoryModel withCursor(int nextCursor) {
        if (nextCursor == cursor) {
            return this;
        }
        return new PanelHistoryModel(capacity, panelIds, nextCursor);
    }

    private static int validateCapacity(int capacity) {
        if (capacity <= 0 || capacity > MAX_CAPACITY) {
            throw new IllegalArgumentException("capacity must be between 1 and " + MAX_CAPACITY);
        }
        return capacity;
    }

    private static boolean validCursor(int cursor, int size) {
        return (size == 0 && cursor == -1) || (size > 0 && cursor >= 0 && cursor < size);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PanelHistoryModel that)) {
            return false;
        }
        return capacity == that.capacity && cursor == that.cursor && panelIds.equals(that.panelIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(capacity, panelIds, cursor);
    }

    @Override
    public String toString() {
        return "PanelHistoryModel[capacity=" + capacity
            + ",panelIds=" + panelIds + ",cursor=" + cursor + "]";
    }
}
