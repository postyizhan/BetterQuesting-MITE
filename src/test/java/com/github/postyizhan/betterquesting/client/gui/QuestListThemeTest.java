package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

/**
 * {@link QuestListTheme} replaces the hardcoded quest-list colours without changing any of them:
 * {@link QuestListTheme#DEFAULT} must equal the legacy constants, the theme-less overloads must be
 * the themed ones under {@link QuestListTheme#DEFAULT}, and a theme may only ever change colours
 * (plus the border thickness), never geometry.
 */
class QuestListThemeTest {
    private static final CanvasRect PANEL = new CanvasRect(10, 20, 100, 50);
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void defaultThemeMatchesTheLegacyConstants() {
        assertEquals(CanvasPanelChrome.BACKGROUND_COLOR, QuestListTheme.DEFAULT.background());
        assertEquals(CanvasPanelChrome.BORDER_COLOR, QuestListTheme.DEFAULT.border());
        assertEquals(QuestListCanvasModel.TITLE_COLOR, QuestListTheme.DEFAULT.title());
        assertEquals(QuestListCanvasModel.NAME_COLOR, QuestListTheme.DEFAULT.name());
        assertEquals(QuestListCanvasModel.ID_COLOR, QuestListTheme.DEFAULT.id());
        assertEquals(QuestListCanvasModel.DESCRIPTION_COLOR, QuestListTheme.DEFAULT.description());
        assertEquals(QuestListCanvasModel.NOTICE_COLOR, QuestListTheme.DEFAULT.notice());
        assertEquals(CanvasPanelChrome.BORDER_THICKNESS, QuestListTheme.DEFAULT.borderThickness());
    }

    @Test
    void defaultFrameIsIdenticalToTheLegacyFrame() {
        assertEquals(CanvasPanelChrome.frame(PANEL), CanvasPanelChrome.frame(PANEL, QuestListTheme.DEFAULT));
        assertEquals(
            CanvasPanelChrome.frame(null, QuestListTheme.DEFAULT), CanvasPanelChrome.frame(null));
        assertEquals(
            CanvasPanelChrome.frame(new CanvasRect(0, 0, 1, 1), QuestListTheme.DEFAULT),
            CanvasPanelChrome.frame(new CanvasRect(0, 0, 1, 1)));
    }

    @Test
    void lightThemeChangesColorsButNotGeometry() {
        List<CanvasRectCommand> legacy = CanvasPanelChrome.frame(PANEL);
        List<CanvasRectCommand> light = CanvasPanelChrome.frame(PANEL, QuestListTheme.LIGHT);

        assertEquals(legacy.size(), light.size());
        for (int index = 0; index < legacy.size(); index++) {
            assertEquals(legacy.get(index).rectangle(), light.get(index).rectangle());
            assertNotEquals(legacy.get(index).color(), light.get(index).color());
        }
        assertEquals(QuestListTheme.LIGHT.background(), light.get(0).color());
        for (int index = 1; index < light.size(); index++) {
            assertEquals(QuestListTheme.LIGHT.border(), light.get(index).color());
        }

        LoginQuestSnapshot snapshot = sequentialSnapshot(QuestListCanvasModel.MAX_VISIBLE_QUESTS + 1);
        List<CanvasCommand> legacyCommands = QuestListCanvasModel.of(snapshot, QuestListSearch.empty())
            .commands();
        List<CanvasCommand> lightCommands =
            QuestListCanvasModel.of(snapshot, QuestListSearch.empty(), QuestListTheme.LIGHT).commands();

        assertEquals(legacyCommands.size(), lightCommands.size());
        for (int index = 0; index < legacyCommands.size(); index++) {
            CanvasTextCommand legacyText = (CanvasTextCommand) legacyCommands.get(index);
            CanvasTextCommand lightText = (CanvasTextCommand) lightCommands.get(index);
            assertEquals(legacyText.x(), lightText.x());
            assertEquals(legacyText.y(), lightText.y());
            assertEquals(legacyText.text(), lightText.text());
            assertNotEquals(legacyText.color(), lightText.color());
        }
        assertEquals(QuestListTheme.LIGHT.title(), ((CanvasTextCommand) lightCommands.get(0)).color());
        assertEquals(QuestListTheme.LIGHT.name(), ((CanvasTextCommand) lightCommands.get(1)).color());
        assertEquals(QuestListTheme.LIGHT.id(), ((CanvasTextCommand) lightCommands.get(2)).color());
        assertEquals(
            QuestListTheme.LIGHT.description(), ((CanvasTextCommand) lightCommands.get(3)).color());
        assertEquals(QuestListTheme.LIGHT.notice(),
            ((CanvasTextCommand) lightCommands.get(lightCommands.size() - 1)).color());
    }

    @Test
    void lightThemeDiffersFromDefaultInEveryColour() {
        assertNotEquals(QuestListTheme.DEFAULT.background(), QuestListTheme.LIGHT.background());
        assertNotEquals(QuestListTheme.DEFAULT.border(), QuestListTheme.LIGHT.border());
        assertNotEquals(QuestListTheme.DEFAULT.title(), QuestListTheme.LIGHT.title());
        assertNotEquals(QuestListTheme.DEFAULT.name(), QuestListTheme.LIGHT.name());
        assertNotEquals(QuestListTheme.DEFAULT.id(), QuestListTheme.LIGHT.id());
        assertNotEquals(QuestListTheme.DEFAULT.description(), QuestListTheme.LIGHT.description());
        assertNotEquals(QuestListTheme.DEFAULT.notice(), QuestListTheme.LIGHT.notice());
        assertEquals(QuestListTheme.DEFAULT.borderThickness(), QuestListTheme.LIGHT.borderThickness());
    }

    @Test
    void nullThemeFallsBackToDefault() {
        assertEquals(CanvasPanelChrome.frame(PANEL), CanvasPanelChrome.frame(PANEL, null));
        assertEquals(CanvasPanelChrome.frame(null), CanvasPanelChrome.frame(null, null));

        LoginQuestSnapshot snapshot = snapshot(
            quest(SECOND, "Beta", "b"), quest(FIRST, "Alpha", "a"));
        assertEquals(
            QuestListCanvasModel.of(snapshot, QuestListSearch.empty()).commands(),
            QuestListCanvasModel.of(snapshot, QuestListSearch.empty(), null).commands());
        assertEquals(
            QuestListCanvasModel.of(snapshot, QuestListSearch.of("a")).commands(),
            QuestListCanvasModel.of(snapshot, QuestListSearch.of("a"), null).commands());
        assertEquals(
            QuestListCanvasModel.of(null, null, null).commands(),
            QuestListCanvasModel.of(null).commands());
    }

    @Test
    void borderThicknessMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> themed(0));
        assertThrows(IllegalArgumentException.class, () -> themed(-1));
        assertDoesNotThrow(() -> themed(1));
        assertEquals(1, themed(1).borderThickness());
        assertEquals(3, QuestListTheme.DEFAULT.withBorderThickness(3).borderThickness());
        assertEquals(QuestListTheme.DEFAULT.background(),
            QuestListTheme.DEFAULT.withBorderThickness(3).background());
        assertThrows(IllegalArgumentException.class,
            () -> QuestListTheme.DEFAULT.withBorderThickness(0));
    }

    @Test
    void aThickerBorderWidensEveryStripAndKeepsTheCommandOrder() {
        List<CanvasRectCommand> commands =
            CanvasPanelChrome.frame(PANEL, QuestListTheme.DEFAULT.withBorderThickness(3));

        assertEquals(5, commands.size());
        assertEquals(PANEL, commands.get(0).rectangle());
        assertEquals(new CanvasRect(10, 20, 100, 3), commands.get(1).rectangle());
        assertEquals(new CanvasRect(10, 67, 100, 3), commands.get(2).rectangle());
        assertEquals(new CanvasRect(10, 20, 3, 50), commands.get(3).rectangle());
        assertEquals(new CanvasRect(107, 20, 3, 50), commands.get(4).rectangle());
        for (CanvasRectCommand command : commands) {
            assertTrue(command.rectangle().width() > 0);
            assertTrue(command.rectangle().height() > 0);
        }
    }

    private static QuestListTheme themed(int borderThickness) {
        return new QuestListTheme(
            0xE0101010, 0xFF3C3C3C, borderThickness,
            0xFFFFFFFF, 0xFFFFFFFF, 0xFF808080, 0xFFC0C0C0, 0xFF808080);
    }

    private static LoginQuestSnapshot snapshot(LoginQuestSnapshot.Quest... quests) {
        return new LoginQuestSnapshot(List.of(quests));
    }

    private static LoginQuestSnapshot sequentialSnapshot(int count) {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            quests.add(quest(new UUID(0L, index), "Quest " + index, "Description " + index));
        }
        return new LoginQuestSnapshot(quests);
    }

    private static LoginQuestSnapshot.Quest quest(UUID questId, String name, String description) {
        return new LoginQuestSnapshot.Quest(
            questId, name, description, EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
    }
}
