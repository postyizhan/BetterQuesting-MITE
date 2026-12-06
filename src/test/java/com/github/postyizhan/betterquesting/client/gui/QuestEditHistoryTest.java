package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class QuestEditHistoryTest {
    @Test
    void dropsOldestOnlyAtCapacityAndEmitsOneNotice() {
        var history = new QuestEditHistory<Integer>();
        for (int i = 0; i < 50; i++) history.record(i);
        assertFalse(history.takeLimitNotice());
        history.record(50);
        assertTrue(history.takeLimitNotice());
        history.record(51);
        assertFalse(history.takeLimitNotice());
        int state = 52;
        for (int i = 51; i >= 2; i--) {
            state = history.undo(state);
            assertEquals(i, state);
        }
        assertFalse(history.canUndo());
        for (int i = 3; i <= 52; i++) {
            state = history.redo(state);
            assertEquals(i, state);
        }
        assertFalse(history.canRedo());
        assertFalse(history.takeLimitNotice());
    }

    @Test
    void editingAfterUndoDropsRedoAndClearingDropsBothDirections() {
        var history = new QuestEditHistory<Integer>();
        history.record(0);
        history.record(1);
        assertEquals(1, history.undo(2));
        assertTrue(history.canRedo());
        history.record(1);
        assertFalse(history.canRedo());
        assertEquals(1, history.undo(3));
        assertTrue(history.canUndo());
        assertTrue(history.canRedo());
        history.clear();
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
    }
}
