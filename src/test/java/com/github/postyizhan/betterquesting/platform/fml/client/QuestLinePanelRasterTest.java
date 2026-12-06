package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestLineCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout.ScreenRect;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.Test;

class QuestLinePanelRasterTest {
    private static final int WIDTH = 160;
    private static final int HEIGHT = 128;
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 136, 104);
    private static final CanvasRect CONTENT = new CanvasRect(19, 57, 122, 52);
    private static final int BACKGROUND = 0xFF1A1A1A;
    private static final int NODE = 0xFF686868;
    private static final int COMPLETED = 0xFF779AC5;
    private static final int CONNECTION = 0xFF3C3C3C;
    private static final int TITLE = 0xFF282828;
    private static final int PANEL_BACKGROUND = 0xE0101010;
    private static final int TEXT = 0xFFFFFFFF;
    private static final UUID A = new UUID(0, 3);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 1);
    private static final UUID VIEWER = new UUID(1, 1);

    private static final UUID LEAF = new UUID(0, 10);
    private static final UUID UPPER = new UUID(0, 20);
    private static final UUID LOWER = new UUID(0, 30);
    private static final UUID ROOT = new UUID(0, 40);
    private static final UUID OTHER_ROOT = new UUID(0, 50);
    private static final Set<UUID> COMPLETED_QUESTS = Set.of(LOWER, LEAF);
    private static final QuestLineLayout GRAPH = new QuestLineLayout(
        Map.of(LEAF, List.of(LOWER), UPPER, List.of(ROOT), LOWER, List.of(ROOT),
            ROOT, List.of(), OTHER_ROOT, List.of()), BQTheme.DEFAULT);

    @Test
    void remoteSnapshotSuppliesTheTitleAndThreeDependencyColumns() throws Exception {
        Fixture remote = new Fixture("Remote route");
        Fixture host = new Fixture("Host route");
        QuestLineSource source = QuestLineSource.forConnection(false, remote.snapshot(), host.database());

        SoftwareCanvasDrawTarget raster = renderSource(source, translations("en_US"));

        assertLineTitle(raster, "Remote route");
        assertThreeColumns(raster, 13);
    }

    @Test
    void integratedHostReadsMembershipAndCompletionFromTheDatabase() throws Exception {
        Fixture host = new Fixture("Host route");
        QuestLineSource source = QuestLineSource.forConnection(true, () -> {
            throw new AssertionError("host must not read the remote snapshot");
        }, host.database());

        SoftwareCanvasDrawTarget raster = renderSource(source, translations("en_US"));

        assertLineTitle(raster, "Host route");
        assertThreeColumns(raster, 13);
    }

    @Test
    void missingRemoteSnapshotShowsLocalizedEmptyTextEvenWithALocalDatabase() throws Exception {
        Fixture host = new Fixture("Host route");
        QuestLineSource noSnapshot = new SnapshotQuestLineSource(Optional::empty, Optional::empty, Set::of);
        QuestLineSource source = QuestLineSource.forConnection(false, noSnapshot, host.database());

        SoftwareCanvasDrawTarget raster = renderSource(source, translations("en_US"));

        assertLineTitle(raster, "Quest Lines");
        assertContentNotice(raster, "No quests are available.");
    }

    @Test
    void emptyIntegratedDatabaseShowsChineseEmptyText() throws Exception {
        var source = new DatabaseQuestLineSource(new QuestDatabase(), new QuestLineDatabase(), VIEWER);

        SoftwareCanvasDrawTarget raster = renderSource(source, translations("zh_CN"));

        assertLineTitle(raster, "任务线");
        assertContentNotice(raster, "当前没有可显示的任务。");
    }

    @Test
    void sourceFailureReturnsALocalizedErrorScreen() throws Exception {
        UnaryOperator<String> translate = translations("zh_CN");
        SoftwareCanvasDrawTarget raster = assertDoesNotThrow(() -> renderSource(() -> {
            throw new IllegalStateException("broken source");
        }, translate));

        assertContentNotice(raster, "无法读取任务数据。");
    }

    @Test
    void definitionsWithoutChaptersUseTheLocalizedAllQuestsTitle() throws Exception {
        Fixture fixture = new Fixture("Stored chapter");
        var source = new SnapshotQuestLineSource(() -> Optional.of(LoginQuestSnapshot.capture(fixture.quests)),
            Optional::empty, () -> Set.of(B));

        SoftwareCanvasDrawTarget raster = renderSource(source, translations("zh_CN"));

        assertLineTitle(raster, "全部任务");
        assertThreeColumns(raster, 0);
    }

    @Test
    void tasksTabOpensTheListAndCanReturnToTheTaskLine() throws Exception {
        Fixture fixture = new Fixture("Chapter route");
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        AtomicReference<GuiScreen> opened = new AtomicReference<>();
        var book = book(fixture.snapshot(), raster, translations("en_US"), opened::set);
        assertTrue(book.open(QuestListPanelLayout.QUEST_LINES_TAB));
        MiteCanvasScreen first = draw(opened.get());
        assertLineTitle(raster, "Chapter route");

        first.mouseClicked(30, 46, 0);
        first.mouseMovedOrUp(30, 46, 0);
        MiteCanvasScreen list = draw(opened.get());
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(25, 22, "Quests", TEXT)));
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(24, 72, "Task C", TEXT)));
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(24, 82, "Chapter route", TEXT)));
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(24, 92, "Incomplete", TEXT)));

        list.mouseClicked(70, 46, 0);
        list.mouseMovedOrUp(70, 46, 0);
        draw(opened.get());
        assertThreeColumns(raster, 13);
    }

    @Test
    void nodeCentersReflectCompletionInTopologicalColumns() throws ReflectiveOperationException {
        SoftwareCanvasDrawTarget raster = render(GRAPH, 1, 0, 0, COMPLETED_QUESTS);

        assertPixel(raster, 37, 69, NODE);
        assertPixel(raster, 37, 89, NODE);
        assertPixel(raster, 77, 69, NODE);
        assertPixel(raster, 77, 89, COMPLETED);
        assertPixel(raster, 117, 69, COMPLETED);
    }

    @Test
    void paintsHorizontalThenVerticalConnectionsAtTheElbow() throws ReflectiveOperationException {
        SoftwareCanvasDrawTarget raster = render(GRAPH, 1, 0, 0, COMPLETED_QUESTS);

        assertPixel(raster, 51, 69, CONNECTION);
        assertPixel(raster, 64, 69, CONNECTION);
        assertPixel(raster, 64, 80, CONNECTION);
        assertPixel(raster, 64, 89, CONNECTION);
        assertPixel(raster, 104, 89, CONNECTION);
        assertPixel(raster, 104, 77, CONNECTION);
        assertPixel(raster, 52, 72, BACKGROUND);
        assertPixel(raster, 65, 80, BACKGROUND);
        assertPixel(raster, 103, 77, BACKGROUND);
    }

    @Test
    void zoomAndPanScaleBoxAndProjectItsOrigin() throws ReflectiveOperationException {
        QuestLineLayout single = new QuestLineLayout(Map.of(ROOT, List.of()), BQTheme.DEFAULT);
        SoftwareCanvasDrawTarget full = render(single, 1, 7, -2, Set.of());
        SoftwareCanvasDrawTarget half = render(single, 0.5, 7, -2, Set.of());

        assertEquals(new ScreenRect(32, 61, 24, 12), single.project(CONTENT, 1, 7, -2).get(ROOT));
        assertEquals(new ScreenRect(29, 58, 12, 6), single.project(CONTENT, 0.5, 7, -2).get(ROOT));
        assertRegion(full, new CanvasRect(32, 61, 24, 12), NODE);
        assertPixel(full, 31, 61, BACKGROUND);
        assertPixel(full, 56, 61, BACKGROUND);
        assertPixel(full, 42, 73, BACKGROUND);
        assertRegion(half, new CanvasRect(29, 58, 12, 6), NODE);
        assertPixel(half, 28, 58, BACKGROUND);
        assertPixel(half, 41, 58, BACKGROUND);
        assertPixel(half, 34, 64, BACKGROUND);
    }

    @Test
    void connectionStaysAttachedToSinglePixelNodesAtHalfZoom() {
        BQTheme theme = new BQTheme(
            0, CONNECTION, 0, 0, BACKGROUND, COMPLETED, NODE, 0, 1, 16, 2, 2, 2, 0, null);
        QuestLineLayout graph = new QuestLineLayout(Map.of(ROOT, List.of(), LEAF, List.of(ROOT)), theme);
        CanvasRect viewport = new CanvasRect(0, 0, 10, 10);
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(10, 10);
        raster.fillRectangle(0, 0, 10, 10, BACKGROUND);
        new CanvasRenderAdapter(raster).drawQuestLine(QuestLineCanvasModel.of(
            graph, viewport, 0.5, 0, 0, Set.of(LEAF)));

        assertPixel(raster, 0, 0, NODE);
        assertPixel(raster, 1, 0, CONNECTION);
        assertPixel(raster, 2, 0, COMPLETED);
        assertPixel(raster, 1, 1, BACKGROUND);
    }

    @Test
    void keepsOffscreenNodePixelsAtTheContentBackground() {
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(100, 80);
        raster.fillRectangle(0, 0, 100, 80, BACKGROUND);
        CanvasRect viewport = new CanvasRect(20, 20, 30, 30);
        QuestLineLayout twoNodes = new QuestLineLayout(
            Map.of(ROOT, List.of(), LEAF, List.of(ROOT)), BQTheme.DEFAULT);
        QuestLineCanvasModel model = QuestLineCanvasModel.of(twoNodes, viewport, 1, 0, 0, Set.of(LEAF));
        new CanvasRenderAdapter(raster).drawQuestLine(model);

        assertPixel(raster, 49, 32, NODE);
        assertRegion(raster, new CanvasRect(66, 26, 24, 12), BACKGROUND);
        assertPixel(raster, 50, 32, BACKGROUND); // The connection starts on the excluded right edge.
    }

    @Test
    void clipsPannedGraphAtTheTopAndLeftOfTheContent() throws ReflectiveOperationException {
        SoftwareCanvasDrawTarget raster = render(GRAPH, 1, -15, -30, COMPLETED_QUESTS);

        assertPixel(raster, 25, 34, TITLE);
        assertPixel(raster, 55, 56, PANEL_BACKGROUND);
        assertPixel(raster, 55, 57, COMPLETED);
        assertPixel(raster, 49, 56, PANEL_BACKGROUND);
        assertPixel(raster, 49, 57, CONNECTION);
        assertPixel(raster, 19, 58, NODE);
        assertPixel(raster, 18, 58, PANEL_BACKGROUND);
        assertPixel(raster, 10, 58, 0);
    }

    @Test
    void clipsPannedGraphAtTheBottomAndRightOfTheContent() throws ReflectiveOperationException {
        SoftwareCanvasDrawTarget raster = render(GRAPH, 1, 24, 43, COMPLETED_QUESTS);

        assertPixel(raster, 140, 108, COMPLETED);
        assertPixel(raster, 141, 108, PANEL_BACKGROUND);
        assertPixel(raster, 148, 108, 0);
        assertPixel(raster, 140, 109, PANEL_BACKGROUND);
        assertPixel(raster, 140, 116, 0);
    }

    private static SoftwareCanvasDrawTarget render(
        QuestLineLayout graph, double zoom, double panX, double panY, Set<UUID> completed
    ) throws ReflectiveOperationException {
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        draw(MiteCanvasScreen.forQuestLine(PANEL, graph, completed, zoom, panX, panY, raster, UnaryOperator.identity()));
        return raster;
    }

    private static SoftwareCanvasDrawTarget renderSource(QuestLineSource source, UnaryOperator<String> translate)
        throws ReflectiveOperationException {
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        AtomicReference<GuiScreen> opened = new AtomicReference<>();
        assertTrue(book(source, raster, translate, opened::set).open(QuestListPanelLayout.QUEST_LINES_TAB));
        draw(opened.get());
        return raster;
    }

    private static QuestListScreenOpener.QuestBook book(
        QuestLineSource source, SoftwareCanvasDrawTarget raster,
        UnaryOperator<String> translate, QuestListScreenOpener.ScreenSink sink
    ) {
        ThemeRegistry themes = new ThemeRegistry(key -> QuestLinePanelRasterTest.class.getResourceAsStream(
            "/assets/" + key.getDomain() + "/" + key.getPath()));
        return new QuestListScreenOpener.QuestBook(() -> PANEL, themes, ThemeRegistry.DEFAULT_ID,
            raster, translate, source, sink);
    }

    private static MiteCanvasScreen draw(GuiScreen opened) throws ReflectiveOperationException {
        MiteCanvasScreen screen = assertInstanceOf(MiteCanvasScreen.class, opened);
        screen.width = WIDTH;
        screen.height = HEIGHT;
        var buttonList = GuiScreen.class.getDeclaredField("buttonList");
        buttonList.setAccessible(true);
        buttonList.set(screen, new ArrayList<>());
        screen.initGui();
        screen.drawScreen(0, 0, 0);
        return screen;
    }

    private static void assertThreeColumns(SoftwareCanvasDrawTarget raster, int tabHeight) {
        assertRegion(raster, new CanvasRect(25, 63 + tabHeight, 24, 12), NODE);
        assertRegion(raster, new CanvasRect(65, 63 + tabHeight, 24, 12), COMPLETED);
        assertRegion(raster, new CanvasRect(105, 63 + tabHeight, 24, 12), NODE);
        CanvasRect belowTabs = new CanvasRect(CONTENT.x(), CONTENT.y() + tabHeight, CONTENT.width(),
            CONTENT.height() - tabHeight);
        assertEquals(2L * 24 * 12, countPixels(raster, NODE, belowTabs), "two incomplete nodes");
        assertEquals(24L * 12, countPixels(raster, COMPLETED, belowTabs), "one complete node");
        assertPixel(raster, 57, 69 + tabHeight, CONNECTION);
        assertPixel(raster, 97, 69 + tabHeight, CONNECTION);
    }

    private static void assertLineTitle(SoftwareCanvasDrawTarget raster, String name) {
        assertEquals(new CanvasTextCommand(25, 22, name, TEXT), raster.textCommands().get(0));
    }

    private static void assertContentNotice(SoftwareCanvasDrawTarget raster, String message) {
        var inside = raster.textCommands().stream().filter(command -> CONTENT.contains(command.x(), command.y())).toList();
        assertEquals(List.of(new CanvasTextCommand(25, 63, message, TEXT)), inside);
        assertEquals(0, countPixels(raster, NODE) + countPixels(raster, COMPLETED));
        int end = 25 + message.codePointCount(0, message.length());
        for (int y = CONTENT.y(); y < CONTENT.y() + CONTENT.height(); y++) {
            for (int x = CONTENT.x(); x < CONTENT.x() + CONTENT.width(); x++) {
                assertPixel(raster, x, y, y == 63 && x >= 25 && x < end ? TEXT : BACKGROUND);
            }
        }
    }

    private static long countPixels(SoftwareCanvasDrawTarget raster, int color) {
        return countPixels(raster, color, CONTENT);
    }

    private static long countPixels(SoftwareCanvasDrawTarget raster, int color, CanvasRect area) {
        long count = 0;
        for (int y = area.y(); y < area.y() + area.height(); y++) {
            for (int x = area.x(); x < area.x() + area.width(); x++) {
                if (raster.pixel(x, y) == color) {
                    count++;
                }
            }
        }
        return count;
    }

    private static UnaryOperator<String> translations(String lang) throws IOException {
        Properties translations = new Properties();
        try (var asset = QuestLinePanelRasterTest.class.getResourceAsStream("/assets/betterquesting/lang/" + lang + ".lang")) {
            assertNotNull(asset);
            translations.load(new InputStreamReader(asset, StandardCharsets.UTF_8));
        }
        return key -> key.startsWith("betterquesting.") ? (String) translations.get(key) : key;
    }

    private static final class Fixture {
        private final QuestDatabase quests = new QuestDatabase();
        private final QuestLineDatabase chapters = new QuestLineDatabase();

        Fixture(String name) {
            quests.createNew(A).setProperty(NativeProps.NAME, "Task A");
            var middle = quests.createNew(B);
            middle.setProperty(NativeProps.NAME, "Task B");
            middle.setRequirements(List.of(A));
            middle.setComplete(VIEWER, 0L);
            var end = quests.createNew(C);
            end.setProperty(NativeProps.NAME, "Task C");
            end.setRequirements(List.of(B));
            var chapter = chapters.createNew(new UUID(0, 4));
            chapter.setProperty(NativeProps.NAME, name);
            chapter.createNew(A);
            chapter.createNew(B);
            chapter.createNew(C);
        }

        SnapshotQuestLineSource snapshot() {
            return new SnapshotQuestLineSource(() -> Optional.of(LoginQuestSnapshot.capture(quests)),
                () -> Optional.of(LoginChapterSnapshot.capture(chapters)), () -> Set.of(B));
        }

        DatabaseQuestLineSource database() {
            return new DatabaseQuestLineSource(quests, chapters, VIEWER);
        }
    }

    private static void assertRegion(SoftwareCanvasDrawTarget raster, CanvasRect region, int argb) {
        for (int y = region.y(); y < region.y() + region.height(); y++) {
            for (int x = region.x(); x < region.x() + region.width(); x++) {
                assertPixel(raster, x, y, argb);
            }
        }
    }

    private static void assertPixel(SoftwareCanvasDrawTarget raster, int x, int y, int argb) {
        assertEquals("%08X".formatted(argb), "%08X".formatted(raster.pixel(x, y)),
            "pixel (" + x + ", " + y + ")");
    }
}
