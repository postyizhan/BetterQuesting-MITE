package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestListSearchTest {
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID THIRD = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Test
    void emptyQueryMatchesEverything() {
        LoginQuestSnapshot.Quest quest = quest(FIRST, "Alpha", "a");

        for (QuestListSearch search : List.of(
            QuestListSearch.of(null), QuestListSearch.of(""), QuestListSearch.of("   "))
        ) {
            assertTrue(search.isEmpty());
            assertEquals("", search.query());
            assertEquals(0, search.length());
            assertTrue(search.matches(quest));
            assertEquals(QuestListSearch.empty(), search);
        }
        assertTrue(QuestListSearch.empty().matches(null));
    }

    @Test
    void normalizesControlCharactersAndCase() {
        QuestListSearch search = QuestListSearch.of("  AbC\n");

        assertEquals("abc", search.query());
        assertFalse(search.isEmpty());
        assertEquals(3, search.length());
        assertEquals(search, QuestListSearch.of("ABC"));
        assertEquals(search.hashCode(), QuestListSearch.of("ABC").hashCode());
        assertNotEquals(search, QuestListSearch.of("abcd"));
    }

    @Test
    void boundsTheQueryLength() {
        QuestListSearch search = QuestListSearch.of("x".repeat(200));

        assertEquals(QuestListSearch.MAX_QUERY_LENGTH, search.query().length());
        assertEquals(QuestListSearch.MAX_QUERY_LENGTH, search.length());

        String straddling = "x".repeat(QuestListSearch.MAX_QUERY_LENGTH - 1) + "😀" + "y".repeat(10);
        String bounded = QuestListSearch.of(straddling).query();

        assertEquals(QuestListSearch.MAX_QUERY_LENGTH - 1, bounded.length());
        assertFalse(Character.isHighSurrogate(bounded.charAt(bounded.length() - 1)));
        assertFalse(bounded.chars().anyMatch(unit -> Character.isSurrogate((char) unit)));
    }

    @Test
    void queryLengthBoundSurvivesCaseMapping() {
        QuestListSearch search = QuestListSearch.of("İ".repeat(64));

        assertTrue(search.query().length() <= QuestListSearch.MAX_QUERY_LENGTH);
        assertTrue(search.length() <= QuestListSearch.MAX_QUERY_LENGTH);
        assertTrue(search.matches(quest(FIRST, "İ".repeat(64), "unrelated")));
    }

    @Test
    void matchingFlattensControlCharactersLikeRendering() {
        LoginQuestSnapshot.Quest quest = quest(FIRST, "alpha\nbeta", "unrelated");

        assertTrue(QuestListSearch.of("alpha beta").matches(quest));
        assertTrue(QuestListSearch.of("alpha\tbeta").matches(quest));
        assertFalse(QuestListSearch.of("alphabeta").matches(quest));
    }

    @Test
    void matchesNameAndDescriptionCaseInsensitively() {
        QuestListSearch search = QuestListSearch.of("KeY");

        assertTrue(search.matches(quest(FIRST, "The Key", "unrelated")));
        assertTrue(search.matches(quest(FIRST, "unrelated", "turn the KEY now")));
        assertFalse(search.matches(quest(FIRST, "unrelated", "nothing here")));
        assertTrue(search.matches(quest(FIRST, "KeY", "KeY")));
    }

    @Test
    void nullQuestNeverMatchesANonEmptyQuery() {
        QuestListSearch search = QuestListSearch.of("key");

        assertFalse(search.matches(null));
        assertTrue(QuestListSearch.empty().matches(null));
    }

    @Test
    void theSnapshotRecordRejectsNullFields() {
        NullPointerException nullName = assertThrows(NullPointerException.class,
            () -> quest(FIRST, null, "described"));
        NullPointerException nullDescription = assertThrows(NullPointerException.class,
            () -> quest(FIRST, "named", null));

        assertEquals("name", nullName.getMessage());
        assertEquals("description", nullDescription.getMessage());
    }

    @Test
    void controlCharacterOnlyFieldsDoNotMatch() {
        LoginQuestSnapshot.Quest quest = quest(FIRST, "\n\t", "   ");

        assertFalse(QuestListSearch.of("key").matches(quest));
        assertTrue(QuestListSearch.empty().matches(quest));
    }

    @Test
    void filterPreservesSnapshotOrder() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "key one", "a"),
            quest(SECOND, "middle", "b"),
            quest(THIRD, "key three", "c"));

        List<LoginQuestSnapshot.Quest> matched = QuestListSearch.of("key").filter(snapshot);

        assertEquals(List.of(FIRST, THIRD),
            matched.stream().map(LoginQuestSnapshot.Quest::questId).toList());
        assertTrue(List.copyOf(matched).equals(matched));
        assertEquals(List.of(), QuestListSearch.of("key").filter(null));
        assertEquals(3, QuestListSearch.empty().filter(snapshot).size());
    }

    @Test
    void filteredCanvasDrawsOnlyMatchesAndShowsTheQueryInTheTitle() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "Alpha key", "first"),
            quest(SECOND, "Beta", "second"),
            quest(THIRD, "Gamma", "third key"));
        QuestListSearch search = QuestListSearch.of("KEY");

        List<CanvasCommand> commands = QuestListCanvasModel.of(snapshot, search).commands();

        assertEquals(new CanvasTextCommand(6, 6, "Quest Lines [key] 2", 0xFFFFFFFF),
            commands.get(0));
        List<String> texts = texts(commands);
        assertTrue(texts.contains("Alpha key"));
        assertTrue(texts.contains("Gamma"));
        assertFalse(texts.contains("Beta"));
        assertFalse(texts.contains("second"));
        assertEquals("Quest Lines [key] 2", ((CanvasTextCommand) commands.get(0)).text());
        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines [key] 2", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, "Alpha key", 0xFFFFFFFF),
            new CanvasTextCommand(14, 30, FIRST.toString(), 0xFF808080),
            new CanvasTextCommand(14, 40, "first", 0xFFC0C0C0),
            new CanvasTextCommand(6, 54, "Gamma", 0xFFFFFFFF),
            new CanvasTextCommand(14, 64, THIRD.toString(), 0xFF808080),
            new CanvasTextCommand(14, 74, "third key", 0xFFC0C0C0)),
            commands);
    }

    @Test
    void noMatchDrawsTheNoMatchLabel() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "Alpha", "first"), quest(SECOND, "Beta", "second"));

        CanvasModel model = QuestListCanvasModel.of(snapshot, QuestListSearch.of("zzz"));

        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines [zzz] 0", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, QuestListCanvasModel.NO_MATCH_LABEL, 0xFF808080)),
            model.commands());
        assertEquals("No matching quests", QuestListCanvasModel.NO_MATCH_LABEL);
        assertEquals(0, QuestListCanvasModel.visibleQuestCount(snapshot, QuestListSearch.of("zzz")));
        assertEquals(0, QuestListCanvasModel.hiddenQuestCount(snapshot, QuestListSearch.of("zzz")));
        assertEquals(QuestListCanvasModel.contentHeight(snapshot()),
            QuestListCanvasModel.contentHeight(snapshot, QuestListSearch.of("zzz")));
    }

    @Test
    void filteredContentHeightUsesTheFilteredCount() {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>();
        for (int index = 1; index <= 40; index++) {
            quests.add(quest(new UUID(0L, index), "Quest " + index, "Description " + index));
        }
        quests.set(4, quest(new UUID(0L, 5), "Quest 5 needle", "Description 5"));
        quests.set(30, quest(new UUID(0L, 31), "Quest 31", "Description 31 needle"));
        LoginQuestSnapshot snapshot = new LoginQuestSnapshot(quests);
        QuestListSearch search = QuestListSearch.of("needle");

        assertTrue(QuestListCanvasModel.contentHeight(snapshot, search)
            < QuestListCanvasModel.contentHeight(snapshot));
        assertEquals(2, QuestListCanvasModel.visibleQuestCount(snapshot, search));
        assertEquals(0, QuestListCanvasModel.hiddenQuestCount(snapshot, search));
        assertEquals(40, QuestListCanvasModel.visibleQuestCount(snapshot));
        assertEquals(7, QuestListCanvasModel.of(snapshot, search).commands().size());
    }

    @Test
    void theSingleArgumentFactoryEqualsTheEmptySearchFactory() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "Alpha", "a"), quest(SECOND, "Beta", "b"));

        assertEquals(QuestListCanvasModel.of(snapshot).commands(),
            QuestListCanvasModel.of(snapshot, QuestListSearch.empty()).commands());
        assertEquals(QuestListCanvasModel.of(snapshot).commands(),
            QuestListCanvasModel.of(snapshot, null).commands());
        assertEquals(QuestListCanvasModel.contentHeight(snapshot),
            QuestListCanvasModel.contentHeight(snapshot, null));
        assertEquals(QuestListCanvasModel.visibleQuestCount(snapshot),
            QuestListCanvasModel.visibleQuestCount(snapshot, null));
        assertEquals(QuestListCanvasModel.hiddenQuestCount(snapshot),
            QuestListCanvasModel.hiddenQuestCount(snapshot, null));
        assertEquals(QuestListCanvasModel.of(snapshot()).commands(),
            QuestListCanvasModel.of(snapshot(), QuestListSearch.empty()).commands());
        assertEquals(QuestListCanvasModel.of(null).commands(),
            QuestListCanvasModel.of(null, QuestListSearch.empty()).commands());
    }

    @Test
    void aFilteredOverflowIsCountedAgainstTheMatchedQuests() {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>();
        for (int index = 1; index <= QuestListCanvasModel.MAX_VISIBLE_QUESTS + 3; index++) {
            quests.add(quest(new UUID(0L, index), "Quest " + index, "needle " + index));
        }
        LoginQuestSnapshot snapshot = new LoginQuestSnapshot(quests);
        QuestListSearch search = QuestListSearch.of("needle");

        List<CanvasCommand> commands = QuestListCanvasModel.of(snapshot, search).commands();

        assertEquals(254, commands.size());
        assertEquals(QuestListCanvasModel.MAX_VISIBLE_QUESTS,
            QuestListCanvasModel.visibleQuestCount(snapshot, search));
        assertEquals(3, QuestListCanvasModel.hiddenQuestCount(snapshot, search));
        assertEquals(new CanvasTextCommand(6, 2876, "... 3 more quests not shown", 0xFF808080),
            commands.get(commands.size() - 1));
    }

    private static List<String> texts(List<CanvasCommand> commands) {
        List<String> texts = new ArrayList<>();
        for (CanvasCommand command : commands) {
            texts.add(((CanvasTextCommand) command).text());
        }
        return texts;
    }

    private static LoginQuestSnapshot snapshot(LoginQuestSnapshot.Quest... quests) {
        return new LoginQuestSnapshot(List.of(quests));
    }

    private static LoginQuestSnapshot.Quest quest(UUID questId, String name, String description) {
        return new LoginQuestSnapshot.Quest(
            questId, name, description, EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
    }
}
