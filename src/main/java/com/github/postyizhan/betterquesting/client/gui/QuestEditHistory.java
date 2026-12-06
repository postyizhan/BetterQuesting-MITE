package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

/** Bounded undo and redo for detached editor drafts. */
final class QuestEditHistory<S> {
    static final int LIMIT = 50;
    static final String LANG = "betterquesting.gui.edit_history.";

    private final Deque<S> undo = new ArrayDeque<>();
    private final Deque<S> redo = new ArrayDeque<>();
    private FieldSession<S> fieldSession;
    private boolean limitReached;
    private boolean limitNotice;

    void record(S previous) {
        redo.clear();
        if (undo.size() == LIMIT) {
            undo.removeFirst();
            if (!limitReached) {
                limitReached = true;
                limitNotice = true;
            }
        }
        undo.addLast(previous);
    }

    void beginField(QuestEditText field, Supplier<S> snapshot) {
        if (fieldSession == null) fieldSession = new FieldSession<>(field, field.value(), snapshot.get());
    }

    boolean finishField() {
        boolean changed = fieldChanged();
        if (changed) record(fieldSession.before());
        fieldSession = null;
        return changed;
    }

    private boolean fieldChanged() {
        return fieldSession != null && !fieldSession.value().equals(fieldSession.field().value());
    }

    boolean canUndo() { return fieldChanged() || !undo.isEmpty(); }

    boolean canRedo() { return !fieldChanged() && !redo.isEmpty(); }

    S undo(S current) {
        redo.addLast(current);
        return undo.removeLast();
    }

    S redo(S current) {
        undo.addLast(current);
        return redo.removeLast();
    }

    boolean takeLimitNotice() {
        boolean pending = limitNotice;
        limitNotice = false;
        return pending;
    }

    void clear() {
        undo.clear();
        redo.clear();
        fieldSession = null;
        limitReached = false;
        limitNotice = false;
    }

    private record FieldSession<S>(QuestEditText field, String value, S before) {}
}
