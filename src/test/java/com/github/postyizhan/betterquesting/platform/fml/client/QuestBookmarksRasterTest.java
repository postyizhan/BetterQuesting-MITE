package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestBookmarks;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestBookmarksRasterTest {
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 360, 204);
    private static final UUID FIRST_LINE = new UUID(1, 1);
    private static final UUID OTHER_LINE = new UUID(1, 2);
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID DEEP = new UUID(0, 40);
    private static final UUID VIEWER = new UUID(2, 1);
    private static final String LOCATION = "server:example.test:25565";
    private static final int STAR_X = 351;
    private static final int STAR_Y = 75;
    private static final int CONTENT_X = 19;
    private static final int CONTENT_Y = 57;
    private static final int COMPLETE_COLOR = 0xFF779AC5;
    private static final int SELECTION_COLOR = 0xFFE6B865;
    private static final int EMPTY_STAR = 0xFF404040;
    private static final int CONTENT_COLOR = 0xFF1A1A1A;
    private static final int INVALID_COLOR = 0xFF686868;

    @TempDir
    Path directory;

    @Test
    void starTogglesPixelsAndBookmarkRowsAndPersists() throws Exception {
        var f = new Fixture("en_US", false);
        f.open(QuestListPanelLayout.QUEST_LINES_TAB);
        f.click(32, 82);
        f.draw();
        assertEquals(EMPTY_STAR, f.raster.pixel(STAR_X, STAR_Y));
        f.draw(STAR_X, STAR_Y);
        assertTrue(f.labels().contains("Bookmark quest"));
        assertTrue(f.profile.entries().isEmpty());

        f.click(STAR_X, STAR_Y);
        f.draw();
        assertEquals(SELECTION_COLOR, f.raster.pixel(STAR_X, STAR_Y));
        f.draw(STAR_X, STAR_Y);
        assertTrue(f.labels().contains("Remove bookmark"));
        var saved = new QuestBookmarks.Entry(FIRST, FIRST_LINE, "Miners", "Find iron");
        assertEquals(List.of(saved), f.profile.entries());
        assertEquals(List.of(saved), f.reload().entries());

        var line = f.screen();
        f.click(280, 46);
        assertNotSame(line, f.screen());
        f.draw();
        assertEquals(1, f.labelCount("Find iron"));
        assertTrue(f.labels().containsAll(List.of("Miners", "Completed")));
        assertEquals(COMPLETE_COLOR, f.raster.pixel(CONTENT_X, CONTENT_Y + 1));
        f.click(50, 63);
        f.click(STAR_X, STAR_Y);
        f.draw();
        assertEquals(EMPTY_STAR, f.raster.pixel(STAR_X, STAR_Y));
        assertTrue(f.profile.entries().isEmpty());
        assertTrue(f.reload().entries().isEmpty());
        f.click(280, 46);
        f.draw();
        assertEquals(0, f.labelCount("Find iron"));
        assertTrue(f.labels().contains("No bookmarks yet."));
    }

    @Test
    void scrollingAndClickingBookmarkSelectsTheOffscreenNodeInItsOwnLine() throws Exception {
        var f = new Fixture("en_US", true);
        for (int i = 2; i < 13; i++) f.save(new UUID(0, i), OTHER_LINE, "Deep caves", "Side quest " + i);
        f.save(DEEP, OTHER_LINE, "Deep caves", "Deep marker quest");
        f.open(QuestListPanelLayout.BOOKMARKS_TAB);
        f.draw();
        assertTrue(f.labels().containsAll(List.of("Side quest 2", "Incomplete")));
        assertFalse(f.labels().contains("Deep marker quest"));
        var list = f.screen();
        assertFalse(list.scrollAt(50, 46, 10000));
        assertTrue(list.scrollAt(50, 66, 10000));
        f.draw();
        assertFalse(f.labels().contains("Side quest 2"));
        assertTrue(f.labels().contains("Deep marker quest"));
        assertEquals(CONTENT_COLOR, f.raster.pixel(CONTENT_X, 195));

        f.click(50, 170);
        assertNotSame(list, f.screen());
        f.draw();
        assertEquals(SELECTION_COLOR, f.raster.pixel(104, 134));
        assertEquals(COMPLETE_COLOR, f.raster.pixel(104, 140));
        assertEquals(SELECTION_COLOR, f.raster.pixel(STAR_X, STAR_Y));
        assertTrue(f.labels().containsAll(List.of("Deep caves", "Deep marker quest")));

        f.click(104, 140);
        f.draw();
        assertFalse(f.labels().contains("Deep marker quest"));
        assertEquals(COMPLETE_COLOR, f.raster.pixel(104, 134));
    }

    @Test
    void deletedQuestUsesInvalidStyleAndClearRemovesOnlyDeletedBookmarks() throws Exception {
        var f = new Fixture("zh_CN", true);
        f.save(FIRST, FIRST_LINE, "挖矿", "找铁");
        f.save(DEEP, OTHER_LINE, "Deep caves", "Deep marker quest");
        f.open(QuestListPanelLayout.BOOKMARKS_TAB);
        f.draw();
        assertTrue(f.labels().contains("已完成"));
        assertFalse(f.labels().contains("已失效"));
        assertEquals(COMPLETE_COLOR, f.raster.pixel(CONTENT_X, CONTENT_Y + 1));

        // The confirmed tree excludes the deleted quest while the login and detail caches still contain it.
        Map<UUID, QuestTreeSnapshot.Node> current = new HashMap<>();
        f.quests.forEach((id, quest) -> {
            if (!id.equals(FIRST)) {
                current.put(id, new QuestTreeSnapshot.Node(quest.getProperty(NativeProps.NAME), Map.of()));
            }
        });
        f.tree = new QuestTreeSnapshot(1, null, List.copyOf(current.keySet()), 0, current);
        f.refresh();
        f.draw(50, 63);
        assertTrue(f.labels().containsAll(List.of("挖矿", "找铁", "已失效", "清理失效书签")));
        assertEquals(INVALID_COLOR, f.raster.pixel(CONTENT_X, CONTENT_Y + 1));
        assertEquals(0xFF282828, f.raster.pixel(50, 63));

        var screen = f.screen();
        f.click(50, 63);
        assertSame(screen, f.screen());
        assertEquals(2, f.profile.entries().size());
        f.click(50, 200);
        f.draw();
        assertFalse(f.labels().contains("已失效"));
        assertTrue(f.labels().contains("Deep marker quest"));
        assertEquals(List.of(DEEP), f.reload().entries().stream().map(QuestBookmarks.Entry::questId).toList());
    }

    @Test
    void missingSnapshotCannotInvalidateOrClearBookmarks() throws Exception {
        var f = new Fixture("zh_CN", true);
        f.save(FIRST, FIRST_LINE, "挖矿", "找铁");
        f.definitions = null;
        f.open(QuestListPanelLayout.BOOKMARKS_TAB);
        f.draw();
        assertTrue(f.labels().contains("等待任务同步"));
        assertFalse(f.labels().contains("已失效"));
        assertFalse(f.labels().contains("清理失效书签"));

        f.definitions = new LoginQuestSnapshot(List.of());
        f.refresh();
        f.screen().mouseClicked(50, 200, 0);
        f.definitions = null;
        f.screen().mouseMovedOrUp(50, 200, 0);
        assertEquals(1, f.reload().entries().size());

        f.definitions = LoginQuestSnapshot.capture(f.quests);
        f.refresh();
        f.draw();
        assertTrue(f.labels().containsAll(List.of("Miners", "Find iron", "已完成")));
        assertFalse(f.labels().contains("等待任务同步"));
    }

    @Test
    void movingQuestToAnotherLineUpdatesTheDestinationAndCompletion() throws Exception {
        var f = new Fixture("en_US", true);
        f.save(FIRST, FIRST_LINE, "Miners", "Find iron");
        f.open(QuestListPanelLayout.BOOKMARKS_TAB);
        f.draw();
        assertTrue(f.labels().containsAll(List.of("Miners", "Completed")));

        f.chapters.get(FIRST_LINE).remove(FIRST);
        f.chapters.get(OTHER_LINE).createNew(FIRST);
        f.chapterSnapshot = LoginChapterSnapshot.capture(f.chapters);
        f.completed = Set.of();
        f.refresh();
        f.draw();
        assertTrue(f.labels().containsAll(List.of("Deep caves", "Find iron", "Incomplete")));
        assertFalse(f.labels().contains("Invalid"));
        f.click(50, 63);
        f.draw();
        assertTrue(f.labels().containsAll(List.of("Deep caves", "Find iron")));
        assertEquals(SELECTION_COLOR, f.raster.pixel(32, 77));
        assertEquals(INVALID_COLOR, f.raster.pixel(32, 82));
    }

    @Test
    void questWithoutAChapterStillOpensOnTheAllQuestsCanvas() throws Exception {
        var f = new Fixture("en_US", true);
        f.save(FIRST, FIRST_LINE, "Miners", "Find iron");
        f.chapters.remove(FIRST_LINE);
        f.chapterSnapshot = LoginChapterSnapshot.capture(f.chapters);
        f.open(QuestListPanelLayout.BOOKMARKS_TAB);
        f.draw();
        assertTrue(f.labels().containsAll(List.of("All Quests", "Find iron", "Completed")));
        f.click(50, 63);
        f.draw();
        assertTrue(f.labels().containsAll(List.of("All Quests", "Find iron")));
        assertEquals(SELECTION_COLOR, f.raster.pixel(32, 77));
    }

    private final class Fixture {
        final Path file = directory.resolve("config").resolve(QuestBookmarks.FILE_NAME);
        final QuestBookmarks.Profile profile = reload();
        final QuestDatabase quests = new QuestDatabase();
        final QuestLineDatabase chapters = new QuestLineDatabase();
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(384, 228);
        final AtomicReference<GuiScreen> opened = new AtomicReference<>();
        final QuestListScreenOpener.QuestBook book;
        LoginQuestSnapshot definitions;
        LoginChapterSnapshot chapterSnapshot;
        QuestTreeSnapshot tree;
        Set<UUID> completed = Set.of(FIRST, DEEP);
        MiteCanvasScreen initialized;

        Fixture(String locale, boolean remote) throws IOException {
            var mining = chapters.createNew(FIRST_LINE);
            mining.setProperty(NativeProps.NAME, "Miners");
            mining.createNew(FIRST);
            var first = quests.createNew(FIRST);
            first.setProperty(NativeProps.NAME, "Find iron");
            first.setComplete(VIEWER, 1);
            var caves = chapters.createNew(OTHER_LINE);
            caves.setProperty(NativeProps.NAME, "Deep caves");
            chapters.setOrderIndex(FIRST_LINE, 0);
            chapters.setOrderIndex(OTHER_LINE, 1);
            for (int i = 2; i < 15; i++) {
                UUID id = new UUID(0, i);
                caves.createNew(id);
                quests.createNew(id).setProperty(NativeProps.NAME, "Side quest " + i);
            }
            caves.createNew(DEEP);
            quests.createNew(DEEP).setProperty(NativeProps.NAME, "Deep marker quest");
            definitions = LoginQuestSnapshot.capture(quests);
            chapterSnapshot = LoginChapterSnapshot.capture(chapters);
            var database = new DatabaseQuestLineSource(quests, chapters, VIEWER);
            QuestLineSource source = remote
                ? new SnapshotQuestLineSource(() -> Optional.ofNullable(definitions), () -> Optional.of(chapterSnapshot),
                    () -> completed, database::detail, Optional::empty, () -> Optional.ofNullable(tree))
                : database;
            Properties language = new Properties();
            try (var input = QuestBookmarksRasterTest.class.getResourceAsStream(
                "/assets/betterquesting/lang/" + locale + ".lang")) {
                language.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            }
            var themes = new ThemeRegistry(key -> QuestBookmarksRasterTest.class.getResourceAsStream(
                "/assets/" + key.getDomain() + "/" + key.getPath()));
            book = new QuestListScreenOpener.QuestBook(() -> PANEL, themes, ThemeRegistry.DEFAULT_ID, raster,
                key -> language.getProperty(key, key), source, Optional::empty, null, spec -> null, null, null,
                profile, opened::set);
        }

        QuestBookmarks.Profile reload() {
            return new QuestBookmarks(file).profile("Alice", LOCATION);
        }

        void save(UUID id, UUID line, String name, String title) {
            assertTrue(profile.toggle(new QuestBookmarks.Entry(id, line, name, title)));
        }

        void open(String tab) throws ReflectiveOperationException {
            assertTrue(book.open(tab));
            screen();
        }

        MiteCanvasScreen screen() throws ReflectiveOperationException {
            var screen = assertInstanceOf(MiteCanvasScreen.class, opened.get());
            if (initialized != screen) {
                var buttons = GuiScreen.class.getDeclaredField("buttonList");
                buttons.setAccessible(true);
                buttons.set(screen, new ArrayList<>());
                screen.initGui();
                initialized = screen;
            }
            return screen;
        }

        void click(int x, int y) throws ReflectiveOperationException {
            var screen = screen();
            screen.mouseClicked(x, y, 0);
            screen.mouseMovedOrUp(x, y, 0);
        }

        void refresh() throws ReflectiveOperationException {
            for (int i = 0; i < 20; i++) screen().updateScreen();
        }

        void draw() throws ReflectiveOperationException {
            draw(0, 0);
        }

        void draw(int x, int y) throws ReflectiveOperationException {
            raster.clear();
            screen().drawScreen(x, y, 0);
        }

        List<String> labels() {
            return raster.textCommands().stream().map(CanvasTextCommand::text).toList();
        }

        long labelCount(String text) {
            return labels().stream().filter(text::equals).count();
        }
    }
}
