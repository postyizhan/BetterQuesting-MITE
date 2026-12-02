package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestListKeyInputTest {
    private static final CanvasRect BOUNDS = new CanvasRect(10, 20, 300, 120);
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void printableCharacterAppends() {
        QuestListQueryState state = session();

        Optional<QuestListQueryState> edited = QuestListKeyInput.apply(state, 'q', 16);

        assertTrue(edited.isPresent());
        assertEquals(QuestListSearch.of("q"), edited.orElseThrow().query());
        assertNotSame(state, edited.orElseThrow());
    }

    @Test
    void backspaceDeletesTheLastCodePoint() {
        QuestListQueryState state = session().appended('a').appended('b');

        Optional<QuestListQueryState> edited = QuestListKeyInput.apply(state, '\b', 14);

        assertTrue(edited.isPresent());
        assertEquals(QuestListSearch.of("a"), edited.orElseThrow().query());
        assertNotSame(state, edited.orElseThrow());
    }

    @Test
    void backspaceOnEmptyQueryIsNotConsumed() {
        assertFalse(QuestListKeyInput.apply(session(), '\b', QuestListKeyInput.KEY_BACKSPACE).isPresent());
    }

    @Test
    void escapeIsNotConsumed() {
        QuestListQueryState typed = session().appended('q');

        assertFalse(QuestListKeyInput.apply(typed, '\u001b', QuestListKeyInput.KEY_ESCAPE).isPresent());
        assertFalse(QuestListKeyInput.apply(session(), '\u001b', QuestListKeyInput.KEY_ESCAPE).isPresent());
    }

    @Test
    void controlCharactersAreNotConsumed() {
        QuestListQueryState state = session();

        assertFalse(QuestListKeyInput.apply(state, '\n', 28).isPresent());
        assertFalse(QuestListKeyInput.apply(state, '\u0001', 0).isPresent());
        assertFalse(QuestListKeyInput.apply(state, '\u007f', 0).isPresent());
        assertFalse(QuestListKeyInput.apply(state, '\r', 0).isPresent());
        assertFalse(QuestListKeyInput.apply(state, '\t', 0).isPresent());
    }

    @Test
    void loneSurrogateIsNotConsumed() {
        QuestListQueryState state = session();

        Optional<QuestListQueryState> edited = QuestListKeyInput.apply(state, '\uD83D', 0);

        assertFalse(edited.isPresent());
    }

    @Test
    void nullStateIsNotConsumed() {
        assertFalse(QuestListKeyInput.apply(null, 'a', 30).isPresent());
        assertFalse(QuestListKeyInput.apply(null, '\b', QuestListKeyInput.KEY_BACKSPACE).isPresent());
        assertFalse(QuestListKeyInput.apply(null, 'a', QuestListKeyInput.KEY_ESCAPE).isPresent());
    }

    @Test
    void typingThenBackspaceRestoresTheOriginalQuery() {
        QuestListQueryState initial = session();
        List<CanvasCommand> initialCommands = initial.canvas().commands();
        QuestListQueryState state = initial;

        for (char typed : new char[] {'a', 'b', 'c'}) {
            state = QuestListKeyInput.apply(state, typed, 30).orElseThrow();
        }
        assertEquals(QuestListSearch.of("abc"), state.query());
        assertNotSame(initial.canvas(), state.canvas());

        for (int backspace = 0; backspace < 3; backspace++) {
            state = QuestListKeyInput.apply(state, '\b', QuestListKeyInput.KEY_BACKSPACE).orElseThrow();
        }
        assertTrue(state.query().isEmpty());
        assertEquals(QuestListSearch.empty(), state.query());
        assertEquals(initialCommands, state.canvas().commands());
        assertEquals(initial, state);
        assertFalse(QuestListKeyInput.apply(state, '\b', QuestListKeyInput.KEY_BACKSPACE).isPresent());
    }

    private static QuestListQueryState session() {
        return QuestListQueryState.of(snapshot(), BOUNDS);
    }

    private static LoginQuestSnapshot snapshot() {
        return new LoginQuestSnapshot(List.of(
            quest(FIRST, "Alpha", "first"),
            quest(SECOND, "Beta", "second")));
    }

    private static LoginQuestSnapshot.Quest quest(UUID questId, String name, String description) {
        return new LoginQuestSnapshot.Quest(
            questId, name, description, EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
    }
}
