package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestDetail;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestListSearch;
import com.github.postyizhan.betterquesting.client.gui.QuestSearch;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

class QuestSearchRasterTest {
    private static final String QUESTS = QuestListPanelLayout.QUESTS_TAB;
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 396, 276);
    private static final UUID IRON = new UUID(0, 1);
    private static final UUID BLADE = new UUID(0, 2);
    private static final UUID LUMBER = new UUID(0, 3);
    private static final UUID TRAVEL = new UUID(0, 4);
    private static final UUID CAMP = new UUID(1, 1);
    private static final UUID WORKSHOP = new UUID(1, 2);
    private static final UUID VIEWER = new UUID(2, 1);

    @Test
    void tasksTabOverviewOpensTheDefaultChapterAndSelectingANodeCentersTheReadOnlyCanvas() throws Exception {
        var fixture = new Fixture("zh_CN");
        fixture.openTasks();
        var tasks = fixture.screen();

        fixture.clickLabel("总览");
        var map = fixture.screen();
        assertNotSame(tasks, map);
        assertTrue(fixture.hasText("返回画布"));
        assertTrue(fixture.hasText("荒野营地"));
        assertFalse(fixture.hasText("长途探索"));
        assertEquals(0xFF686868, fixture.raster.pixel(210, 238));

        map.mouseClicked(210, 238, 0);
        map.mouseMovedOrUp(210, 238, 0);
        fixture.draw();
        assertTrue(fixture.hasText("总览"));
        assertTrue(fixture.hasText("长途探索"));
        assertEquals(0xFFE6B865, fixture.raster.pixel(113, 170));
        assertEquals(0xFF686868, fixture.raster.pixel(113, 176));
    }

    @Test
    void typingFiltersImmediatelyWithoutReadingTheQuestDatabase() throws Exception {
        var fixture = new Fixture("en_US");
        fixture.openTasks();
        var screen = fixture.screen();
        assertEquals(List.of(IRON, BLADE, LUMBER, TRAVEL), fixture.results());
        assertTrue(fixture.hasText("Search quests"));
        screen.keyTyped('x', Keyboard.KEY_X);
        assertEquals(4, fixture.results().size(), "Unfocused field must leave the query unchanged");
        fixture.focusSearch();

        fixture.type("iron");

        assertEquals(List.of(IRON, BLADE), fixture.results());
        assertTrue(fixture.hasText("Iron Tools"));
        assertTrue(fixture.hasText("Steel Blade"));
        assertFalse(fixture.hasText("Lumber"));
        assertEquals(1, fixture.sourceReads, "Typing and drawing use the cached index");
    }

    @Test
    void chineseSubstringsMatchTitleDescriptionAndSecondaryChapter() throws Exception {
        var fixture = new Fixture("zh_CN");
        fixture.openTasks();
        fixture.focusSearch();
        fixture.type("途探");
        assertEquals(List.of(TRAVEL), fixture.results());
        assertTrue(fixture.hasText("长途探索"));
        fixture.backspace(2);
        fixture.type("铁砧");
        assertEquals(List.of(IRON), fixture.results());
        fixture.backspace(2);
        fixture.type("作坊");
        assertEquals(List.of(IRON, BLADE, LUMBER), fixture.results());
        assertEquals(WORKSHOP, fixture.book.search().view().rows().get(0).lineId());
        assertTrue(fixture.hasText("Workshop 作坊"));
        fixture.clickLabel("Iron Tools");
        assertEquals(0xFFE6B865, fixture.raster.pixel(25, 77));
        assertTrue(fixture.hasText("Workshop 作坊"));
    }

    @Test
    void jumpingHighlightsOtherMatchesDimsNonmatchesAndKeepsTheQuery() throws Exception {
        var fixture = new Fixture("en_US");
        fixture.openTasks();
        fixture.focusSearch();
        fixture.type("iron");
        fixture.clickLabel("Steel Blade");

        assertTrue(fixture.hasText("Workshop 作坊"));
        assertTrue(fixture.hasText("Steel Blade"));
        assertEquals(0xFFFFFFFF, fixture.raster.pixel(25, 77), "Another match's outline");
        assertEquals(0xFF686868, fixture.raster.pixel(28, 80), "Match's incomplete fill");
        assertEquals(0xFFE6B865, fixture.raster.pixel(25, 97), "Jump target's selection outline");
        assertEquals(0xFF779AC5, fixture.raster.pixel(28, 100), "Jump target's completed fill");
        assertEquals(0xFF414141, fixture.raster.pixel(25, 117), "Unmatched node's dimmed edge");
        assertEquals(0xFF414141, fixture.raster.pixel(28, 120), "Unmatched node's dimmed fill");

        fixture.clickLabel("Quests");
        assertTrue(fixture.hasText("iron"));
        assertEquals(List.of(IRON, BLADE), fixture.results());
        fixture.focusSearch();
        fixture.screen().keyTyped('\0', Keyboard.KEY_END);
        fixture.backspace(4);
        fixture.clickLabel("Steel Blade");
        assertEquals(0xFF686868, fixture.raster.pixel(25, 77), "Clearing the search restores the incomplete fill");
        assertEquals(0xFF779AC5, fixture.raster.pixel(25, 117), "Clearing the search restores the completed fill");
    }

    @Test
    void completionModesIntersectTheQueryAndReflectLiveUpdates() throws Exception {
        var fixture = new Fixture("en_US");
        fixture.openTasks();
        fixture.focusSearch();
        fixture.type("iron");
        fixture.clickLabel("All");
        assertEquals(List.of(IRON), fixture.results());
        assertTrue(fixture.hasText("Incomplete only"));
        assertTrue(fixture.hasText("Incomplete"));

        fixture.quests.get(IRON).setComplete(VIEWER, 2L);
        fixture.refresh();
        assertTrue(fixture.results().isEmpty());
        assertTrue(fixture.hasText("No matching quests."));
        fixture.clickLabel("Incomplete only");
        assertEquals(List.of(IRON, BLADE), fixture.results());
        assertTrue(fixture.hasText("Completed only"));
        assertTrue(fixture.book.search().view().rows().stream().allMatch(QuestSearch.Result::completed));

        fixture.quests.get(BLADE).setProperty(NativeProps.DESC, "Harden a blade.");
        fixture.refresh();
        assertEquals(List.of(IRON), fixture.results());
        fixture.clickLabel("Completed only");
        assertTrue(fixture.hasText("All"));
        assertEquals(List.of(IRON), fixture.results());
    }

    @Test
    void unmatchedQueryAndUnavailableClipboardUseLocalizedHints() throws Exception {
        var fixture = new Fixture("zh_CN");
        fixture.openTasks();
        fixture.focusSearch();
        fixture.type("无结果");
        assertTrue(fixture.hasText("输入法不可用时可粘贴文本"));
        assertTrue(fixture.results().isEmpty());
        assertTrue(fixture.raster.textCommands().contains(new CanvasTextCommand(25, 73, "没有匹配的任务", 0xFFFFFFFF)));
        assertEquals(0xFFFFFFFF, fixture.raster.pixel(25, 73));
        assertEquals(0xFF1A1A1A, fixture.raster.pixel(33, 73));

        for (int shortcut : List.of(Keyboard.KEY_A, Keyboard.KEY_C, Keyboard.KEY_V)) {
            fixture.screen().editKeyTyped('\0', shortcut, true, false, input -> Optional.empty());
            fixture.draw();
            assertTrue(fixture.hasText("剪贴板快捷键不可用"));
            assertTrue(fixture.hasText("无结果"));
            assertTrue(fixture.results().isEmpty());
        }
        fixture.backspace(1);
        assertTrue(fixture.hasText("无结"), "Unavailable select-all must leave the caret selection unchanged");
    }

    @Test
    void pastedQueryStopsAtTheInputLimitWithoutSplittingCodePoints() throws Exception {
        var fixture = new Fixture("zh_CN");
        String query = "界".repeat(QuestListSearch.MAX_QUERY_LENGTH - 2) + "😀";
        fixture.quests.get(IRON).setProperty(NativeProps.NAME, query);
        fixture.openTasks();
        fixture.focusSearch();
        fixture.screen().editKeyTyped('\0', Keyboard.KEY_V, true, false, input -> Optional.of(new Clipboard() {
            @Override
            public Optional<String> read() { return Optional.of(query + "末尾"); }

            @Override
            public boolean write(String text) { throw new AssertionError("Unexpected clipboard write"); }
        }));
        fixture.draw();
        assertEquals(List.of(IRON), fixture.results());
        assertTrue(fixture.raster.textCommands().stream().anyMatch(text -> text.y() == 57 && text.text().equals(query)));
        fixture.backspace(1);
        assertTrue(fixture.raster.textCommands().stream().anyMatch(text -> text.y() == 57
            && text.text().equals(query.substring(0, query.length() - 2))));
    }

    @Test
    void aResultRemovedDuringTheClickDoesNotOpenTheRowThatReplacesIt() throws Exception {
        var fixture = new Fixture("en_US");
        fixture.openTasks();
        MiteCanvasScreen screen = fixture.screen();
        var first = fixture.label("Iron Tools");
        screen.mouseClicked(first.x(), first.y(), 0);
        fixture.quests.remove(IRON);
        screen.mouseMovedOrUp(first.x(), first.y(), 0);

        assertSame(screen, fixture.opened.get());
        assertEquals(List.of(BLADE, LUMBER, TRAVEL), fixture.results());
    }

    @Test
    void scrollingToADeepResultJumpsToAndCentersTheOffscreenNode() throws Exception {
        var fixture = new Fixture("en_US");
        for (int i = 10; i <= 24; i++) {
            UUID id = new UUID(0, i);
            fixture.quest(id, "Checkpoint " + i, "");
            fixture.chapters.get(WORKSHOP).createNew(id);
        }
        fixture.openTasks();
        fixture.focusSearch();
        fixture.type("checkpoint");
        assertEquals(15, fixture.results().size());
        assertFalse(fixture.hasText("Checkpoint 24"));

        for (int notch = 0; notch < 20; notch++) {
            assertTrue(fixture.screen().scrollAt(30, 80, (int) MiteCanvasScreen.CONTENT_UNITS_PER_WHEEL_NOTCH));
        }
        fixture.draw();
        fixture.clickLabel("Checkpoint 24");
        assertTrue(fixture.hasText("Checkpoint 24"));
        assertEquals(0xFFE6B865, fixture.raster.pixel(113, 170));
        assertEquals(0xFF686868, fixture.raster.pixel(113, 176));
    }

    private static final class Fixture {
        private final QuestDatabase quests = new QuestDatabase();
        private final QuestLineDatabase chapters = new QuestLineDatabase();
        private final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(420, 300);
        private final AtomicReference<GuiScreen> opened = new AtomicReference<>();
        private final QuestListScreenOpener.QuestBook book;
        private int sourceReads;
        private MiteCanvasScreen current;

        Fixture(String locale) throws Exception {
            quest(IRON, "Iron Tools", "村庄铁砧");
            quest(BLADE, "Steel Blade", "Requires IRON for the blade.").setComplete(VIEWER, 1L);
            quest(LUMBER, "Lumber", "Gather logs.").setComplete(VIEWER, 1L);
            quest(TRAVEL, "长途探索", "四处旅行");
            chapter(CAMP, "荒野营地", IRON, TRAVEL);
            chapter(WORKSHOP, "Workshop 作坊", IRON, BLADE, LUMBER);
            var database = new DatabaseQuestLineSource(quests, chapters, VIEWER);
            var source = new QuestLineSource() {
                @Override
                public Optional<Line> load() { return database.load(); }

                @Override
                public Optional<Line> load(UUID id) { return database.load(id); }

                @Override
                public Optional<List<Tab>> tabs() { return database.tabs(); }

                @Override
                public Optional<QuestDetail> detail(UUID id) { return database.detail(id); }

                @Override
                public SearchData searchData() {
                    sourceReads++;
                    return database.searchData();
                }
            };
            var language = new Properties();
            try (var asset = getClass().getResourceAsStream("/assets/betterquesting/lang/" + locale + ".lang")) {
                language.load(new InputStreamReader(asset, StandardCharsets.UTF_8));
            }
            var themes = new ThemeRegistry(key -> getClass().getResourceAsStream(
                "/assets/" + key.getDomain() + "/" + key.getPath()));
            book = new QuestListScreenOpener.QuestBook(() -> PANEL, themes, ThemeRegistry.DEFAULT_ID, raster,
                key -> language.getProperty(key, key), source, opened::set);
        }

        private IQuest quest(UUID id, String title, String description) {
            IQuest quest = quests.createNew(id);
            quest.setProperty(NativeProps.NAME, title);
            quest.setProperty(NativeProps.DESC, description);
            return quest;
        }

        private void chapter(UUID id, String title, UUID... members) {
            var chapter = chapters.createNew(id);
            chapter.setProperty(NativeProps.NAME, title);
            chapters.setOrderIndex(id, chapters.size() - 1);
            for (UUID member : members) chapter.createNew(member);
        }

        void openTasks() throws Exception {
            assertTrue(book.open(QUESTS));
            draw();
        }

        MiteCanvasScreen screen() throws Exception {
            if (current != opened.get()) {
                if (current != null) current.onGuiClosed();
                current = assertInstanceOf(MiteCanvasScreen.class, opened.get());
                var buttons = GuiScreen.class.getDeclaredField("buttonList");
                buttons.setAccessible(true);
                buttons.set(current, new ArrayList<>());
                current.initGui();
            }
            return current;
        }

        void draw() throws Exception {
            raster.clear();
            screen().drawScreen(-1, -1, 0);
        }

        void focusSearch() throws Exception {
            screen().mouseClicked(20, 58, 0);
            screen().mouseMovedOrUp(20, 58, 0);
        }

        void clickLabel(String text) throws Exception {
            var label = label(text);
            screen().mouseClicked(label.x(), label.y(), 0);
            current.mouseMovedOrUp(label.x(), label.y(), 0);
            draw();
        }

        void type(String text) throws Exception {
            for (char character : text.toCharArray()) screen().keyTyped(character, Keyboard.KEY_NONE);
            draw();
        }

        void backspace(int count) throws Exception {
            for (int i = 0; i < count; i++) screen().keyTyped('\b', Keyboard.KEY_BACK);
            draw();
        }

        void refresh() throws Exception {
            for (int tick = 0; tick < 20; tick++) screen().updateScreen();
            draw();
        }

        List<UUID> results() {
            return book.search().view().rows().stream().map(QuestSearch.Result::questId).toList();
        }

        boolean hasText(String value) {
            return raster.textCommands().stream().anyMatch(text -> text.text().equals(value));
        }

        CanvasTextCommand label(String value) {
            return raster.textCommands().stream().filter(text -> text.text().equals(value)).findFirst().orElseThrow();
        }
    }
}
