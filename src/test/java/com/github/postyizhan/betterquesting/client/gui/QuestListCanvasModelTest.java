package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestListCanvasModelTest {
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void rendersATitleThenNameIdAndDescriptionPerQuestInSnapshotOrder() {
        CanvasModel model = QuestListCanvasModel.of(snapshot(
            quest(SECOND, "Beta", "Second description"),
            quest(FIRST, "Alpha", "First description")));

        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, "Alpha", 0xFFFFFFFF),
            new CanvasTextCommand(14, 30, FIRST.toString(), 0xFF808080),
            new CanvasTextCommand(14, 40, "First description", 0xFFC0C0C0),
            new CanvasTextCommand(6, 54, "Beta", 0xFFFFFFFF),
            new CanvasTextCommand(14, 64, SECOND.toString(), 0xFF808080),
            new CanvasTextCommand(14, 74, "Second description", 0xFFC0C0C0)),
            model.commands());
        assertEquals(90, QuestListCanvasModel.contentHeight(snapshot(
            quest(SECOND, "Beta", "Second description"),
            quest(FIRST, "Alpha", "First description"))));
        assertEquals(2, QuestListCanvasModel.visibleQuestCount(snapshot(
            quest(FIRST, "Alpha", "a"), quest(SECOND, "Beta", "b"))));
        assertEquals(0, QuestListCanvasModel.hiddenQuestCount(snapshot(
            quest(FIRST, "Alpha", "a"), quest(SECOND, "Beta", "b"))));
    }

    @Test
    void anEmptySnapshotRendersTheTitleAndAnExplicitEmptyLabel() {
        CanvasModel model = QuestListCanvasModel.of(snapshot());

        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, "No quests", 0xFF808080)),
            model.commands());
        assertEquals(36, QuestListCanvasModel.contentHeight(snapshot()));
        assertEquals(0, QuestListCanvasModel.visibleQuestCount(snapshot()));
    }

    @Test
    void aNullSnapshotFailsClosedToTheEmptyLabelWithoutThrowing() {
        CanvasModel model = QuestListCanvasModel.of(null);

        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, "No quests", 0xFF808080)),
            model.commands());
        assertEquals(36, QuestListCanvasModel.contentHeight(null));
        assertEquals(0, QuestListCanvasModel.visibleQuestCount(null));
        assertEquals(0, QuestListCanvasModel.hiddenQuestCount(null));
    }

    @Test
    void blankAndControlBearingTextIsSanitizedIntoOneSafeDrawableLine() {
        CanvasModel blank = QuestListCanvasModel.of(snapshot(quest(FIRST, "   ", "\t\n")));
        CanvasModel control = QuestListCanvasModel.of(
            snapshot(quest(FIRST, "Line\nBreak", "Tab\tSeparated\r\nWrapped")));

        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, "-", 0xFFFFFFFF),
            new CanvasTextCommand(14, 30, FIRST.toString(), 0xFF808080),
            new CanvasTextCommand(14, 40, "-", 0xFFC0C0C0)),
            blank.commands());
        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines", 0xFFFFFFFF),
            new CanvasTextCommand(6, 20, "Line Break", 0xFFFFFFFF),
            new CanvasTextCommand(14, 30, FIRST.toString(), 0xFF808080),
            new CanvasTextCommand(14, 40, "Tab Separated  Wrapped", 0xFFC0C0C0)),
            control.commands());
    }

    @Test
    void overlongTextIsTruncatedWithinTheLineBound() {
        CanvasModel model = QuestListCanvasModel.of(snapshot(quest(
            FIRST, "n".repeat(LoginQuestSnapshot.MAX_NAME_UTF16), "d".repeat(200))));
        List<CanvasCommand> commands = model.commands();

        String name = ((CanvasTextCommand) commands.get(1)).text();
        assertEquals(QuestListCanvasModel.MAX_LINE_LENGTH, name.length());
        assertEquals("n".repeat(93) + "...", name);
        assertEquals("d".repeat(93) + "...", ((CanvasTextCommand) commands.get(3)).text());
        assertEquals("x".repeat(96), ((CanvasTextCommand) QuestListCanvasModel
            .of(snapshot(quest(FIRST, "a", "x".repeat(96))))
            .commands().get(3)).text());
    }

    @Test
    void truncationBacksOffASurrogatePairInsteadOfSplittingIt() {
        // The pair occupies exactly the last two retained units, so a plain substring at the cut
        // would publish its lone high surrogate.
        String straddling = "x".repeat(92) + "😀" + "y".repeat(10);

        String description = ((CanvasTextCommand) QuestListCanvasModel
            .of(snapshot(quest(FIRST, "a", straddling)))
            .commands().get(3)).text();

        assertEquals("x".repeat(92) + "...", description);
        assertFalse(description.contains("\ud83d"));
        assertFalse(description.chars().anyMatch(unit -> Character.isSurrogate((char) unit)));
    }

    @Test
    void theQuestCountIsBoundedAndTheOverflowIsReportedInsteadOfSilentlyDropped() {
        assertEquals(84, QuestListCanvasModel.MAX_VISIBLE_QUESTS);
        LoginQuestSnapshot oversized = sequentialSnapshot(
            QuestListCanvasModel.MAX_VISIBLE_QUESTS + 6);

        CanvasModel model = QuestListCanvasModel.of(oversized);
        List<CanvasCommand> commands = model.commands();

        assertEquals(254, commands.size());
        assertTrue(commands.size() <= CanvasModel.MAX_COMMANDS);
        assertEquals(84, QuestListCanvasModel.visibleQuestCount(oversized));
        assertEquals(6, QuestListCanvasModel.hiddenQuestCount(oversized));
        assertEquals(new CanvasTextCommand(6, 2876, "... 6 more quests not shown", 0xFF808080),
            commands.get(commands.size() - 1));
        assertEquals(2892, QuestListCanvasModel.contentHeight(oversized));
        // Sorted by UUID, so the retained window is the first 84; the 85th must not leak.
        assertFalse(commands.stream()
            .anyMatch(command -> command instanceof CanvasTextCommand text
                && text.text().equals(sequentialId(85).toString())));
    }

    @Test
    void aSingleHiddenQuestIsReportedInTheSingularAndStaysWithinTheCanvasBound() {
        LoginQuestSnapshot oversized = sequentialSnapshot(
            QuestListCanvasModel.MAX_VISIBLE_QUESTS + 1);

        List<CanvasCommand> commands = QuestListCanvasModel.of(oversized).commands();

        assertEquals(new CanvasTextCommand(6, 2876, "... 1 more quest not shown", 0xFF808080),
            commands.get(commands.size() - 1));
        assertEquals(1, QuestListCanvasModel.hiddenQuestCount(oversized));
    }

    @Test
    void repeatedFactoryCallsOnEqualDataProduceIdenticalCommands() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(SECOND, "Beta", "b"), quest(FIRST, "Alpha", "a"));

        assertEquals(
            QuestListCanvasModel.of(snapshot).commands(),
            QuestListCanvasModel.of(snapshot(
                quest(FIRST, "Alpha", "a"), quest(SECOND, "Beta", "b"))).commands());
        assertEquals(
            QuestListCanvasModel.of(snapshot).commands(),
            QuestListCanvasModel.of(snapshot).commands());
    }

    private static LoginQuestSnapshot snapshot(LoginQuestSnapshot.Quest... quests) {
        return new LoginQuestSnapshot(List.of(quests));
    }

    private static LoginQuestSnapshot sequentialSnapshot(int count) {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            quests.add(quest(sequentialId(index), "Quest " + index, "Description " + index));
        }
        return new LoginQuestSnapshot(quests);
    }

    private static UUID sequentialId(int index) {
        return new UUID(0L, index);
    }

    private static LoginQuestSnapshot.Quest quest(UUID questId, String name, String description) {
        return new LoginQuestSnapshot.Quest(
            questId, name, description, EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
    }
}
