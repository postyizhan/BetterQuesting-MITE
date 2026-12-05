package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.QuestLineCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout.ScreenRect;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
        MiteCanvasScreen screen = MiteCanvasScreen.forQuestLine(
            PANEL, graph, completed, zoom, panX, panY, raster, UnaryOperator.identity());
        screen.width = WIDTH;
        screen.height = HEIGHT;
        var buttonList = GuiScreen.class.getDeclaredField("buttonList");
        buttonList.setAccessible(true);
        buttonList.set(screen, new ArrayList<>());
        screen.initGui();
        screen.drawScreen(0, 0, 0);
        return raster;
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
