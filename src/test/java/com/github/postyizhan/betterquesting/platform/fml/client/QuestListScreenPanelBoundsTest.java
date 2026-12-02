package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import org.junit.jupiter.api.Test;

/**
 * Locks the centred-panel geometry of {@link QuestListScreenOpener#panelBounds(int, int)}: equal
 * margin on all four sides, the panel always inside the screen, and fail-closed for sizes where
 * the margin leaves no positive area.
 */
class QuestListScreenPanelBoundsTest {
    @Test
    void centresThePanelWithEqualMarginsAt854x480() {
        CanvasRect panel = QuestListScreenOpener.panelBounds(854, 480);

        assertNotNull(panel);
        int margin = Math.max(6, Math.min(854, 480) / 8);
        assertEquals(margin, panel.x());
        assertEquals(margin, panel.y());
        assertEquals(854 - 2 * margin, panel.width());
        assertEquals(480 - 2 * margin, panel.height());
        assertEquals(panel.x(), 854 - (panel.x() + panel.width()));
        assertEquals(panel.y(), 480 - (panel.y() + panel.height()));
    }

    @Test
    void panelStaysInsideTheScreenForCommonSizes() {
        int[][] sizes = {{854, 480}, {1920, 1080}, {640, 360}, {427, 240}, {1024, 768}};
        for (int[] size : sizes) {
            CanvasRect panel = QuestListScreenOpener.panelBounds(size[0], size[1]);

            assertNotNull(panel, size[0] + "x" + size[1]);
            assertTrue(panel.x() >= 6 && panel.y() >= 6, size[0] + "x" + size[1]);
            assertTrue(panel.width() > 0 && panel.height() > 0, size[0] + "x" + size[1]);
            assertTrue((long) panel.x() + panel.width() <= size[0], size[0] + "x" + size[1]);
            assertTrue((long) panel.y() + panel.height() <= size[1], size[0] + "x" + size[1]);
        }
    }

    @Test
    void oddSizesStayInsideTheScreen() {
        CanvasRect panel = QuestListScreenOpener.panelBounds(855, 481);

        assertNotNull(panel);
        assertEquals(Math.max(6, 481 / 8), panel.x());
        assertEquals(Math.max(6, 481 / 8), panel.y());
        assertTrue((long) panel.x() + panel.width() <= 855);
        assertTrue((long) panel.y() + panel.height() <= 481);
        assertEquals(855, panel.x() + panel.width() + panel.x());
        assertEquals(481, panel.y() + panel.height() + panel.y());
    }

    @Test
    void oddSizeHasSymmetricMarginsOnAllFourSides() {
        CanvasRect panel = QuestListScreenOpener.panelBounds(855, 481);

        assertNotNull(panel);
        int left = panel.x();
        int right = 855 - (panel.x() + panel.width());
        int top = panel.y();
        int bottom = 481 - (panel.y() + panel.height());
        assertEquals(left, right, "odd width must leave equal left and right margins");
        assertEquals(top, bottom, "odd height must leave equal top and bottom margins");
        assertEquals(left, top, "margin is derived from the smaller side, so it is the same on every side");
        assertTrue(left >= 6 && top >= 6);
    }

    @Test
    void oddSizeDoesNotOverflowThroughTruncation() {
        for (int[] size : new int[][] {{855, 481}, {853, 479}, {1023, 767}, {639, 359}}) {
            CanvasRect panel = QuestListScreenOpener.panelBounds(size[0], size[1]);

            assertNotNull(panel, size[0] + "x" + size[1]);
            assertTrue(panel.width() > 0 && panel.height() > 0, size[0] + "x" + size[1]);
            assertTrue((long) panel.x() + panel.width() <= size[0], size[0] + "x" + size[1]);
            assertTrue((long) panel.y() + panel.height() <= size[1], size[0] + "x" + size[1]);
            assertEquals(size[0], panel.x() + panel.width() + panel.x(), size[0] + "x" + size[1]);
            assertEquals(size[1], panel.y() + panel.height() + panel.y(), size[0] + "x" + size[1]);
        }
    }

    @Test
    void narrowScreenFailsClosedWhenMarginConsumesTheWidth() {
        assertNull(QuestListScreenOpener.panelBounds(10, 400));
        assertEquals(-2, 10 - 2 * Math.max(6, Math.min(10, 400) / 8), "10 wide: margin overruns the width");
        assertNull(QuestListScreenOpener.panelBounds(12, 400));
        assertEquals(0, 12 - 2 * Math.max(6, Math.min(12, 400) / 8), "12 wide: margin consumes the width exactly");
        assertNotNull(QuestListScreenOpener.panelBounds(13, 400));
        assertEquals(1, 13 - 2 * Math.max(6, Math.min(13, 400) / 8), "13 wide: one pixel of width remains");
    }

    @Test
    void tinySquareKeepsPositiveAreaInsideTheScreen() {
        CanvasRect panel = QuestListScreenOpener.panelBounds(20, 20);

        assertEquals(new CanvasRect(6, 6, 8, 8), panel);
        assertTrue(panel.width() > 0 && panel.height() > 0);
        assertTrue(panel.x() >= 0 && panel.y() >= 0);
        assertTrue(panel.x() + panel.width() <= 20);
        assertTrue(panel.y() + panel.height() <= 20);
        assertEquals(6, 20 - (panel.x() + panel.width()));
        assertEquals(6, 20 - (panel.y() + panel.height()));
    }

    @Test
    void tinyHeightFailsClosed() {
        assertNull(QuestListScreenOpener.panelBounds(400, 10));
        assertNull(QuestListScreenOpener.panelBounds(400, 12));
    }

    @Test
    void smallestUsableSizeIsOnePixelLargerThanTheMargin() {
        CanvasRect panel = QuestListScreenOpener.panelBounds(13, 400);

        assertNotNull(panel);
        assertEquals(6, panel.x());
        assertEquals(1, panel.width());
        assertEquals(388, panel.height());
    }

    @Test
    void nonPositiveSizeFailsClosed() {
        assertNull(QuestListScreenOpener.panelBounds(0, 480));
        assertNull(QuestListScreenOpener.panelBounds(854, 0));
        assertNull(QuestListScreenOpener.panelBounds(-1, 480));
        assertNull(QuestListScreenOpener.panelBounds(854, -1));
    }

    @Test
    void marginNeverDropsBelowSix() {
        CanvasRect at47 = QuestListScreenOpener.panelBounds(47, 400);
        CanvasRect at48 = QuestListScreenOpener.panelBounds(48, 400);
        CanvasRect at56 = QuestListScreenOpener.panelBounds(56, 400);

        assertNotNull(at47);
        assertNotNull(at48);
        assertNotNull(at56);
        assertEquals(6, at47.x());
        assertEquals(6, at48.x());
        assertEquals(7, at56.x());
    }
}
