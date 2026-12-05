package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.BqButton;
import com.github.postyizhan.betterquesting.client.gui.BqControls;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestListScreenContent;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class MiteCanvasControlsRasterTest {
    private static final int WIDTH = 112;
    private static final int HEIGHT = 96;
    private static final QuestListPanelLayout PANEL = QuestListPanelLayout.of(
        new CanvasRect(12, 12, 88, 72), BQTheme.DEFAULT);
    private static final CanvasRect BUTTON = new CanvasRect(24, 58, 36, 16);
    private static final int CENTER_X = 42;
    private static final int CENTER_Y = 66;

    private final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
    private final List<String> actions = new ArrayList<>();

    @Test
    void buttonCenterShowsNormalHoverAndPressedUntilRelease() {
        MiteCanvasScreen screen = screen(new BqControls(List.of(button(true))), UnaryOperator.identity());

        screen.drawScreen(CENTER_X, CENTER_Y, 0);
        assertPixel(CENTER_X, CENTER_Y, 0xFF404040);
        // Raw display point (48, 45) maps to the button's left edge and last row at scale 2.
        screen.movePointer(48, 45, WIDTH * 2, HEIGHT * 2);
        screen.drawScreen(0, 0, 0);
        assertPixel(CENTER_X, CENTER_Y, 0xFF536982);

        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.drawScreen(CENTER_X, CENTER_Y, 0);
        assertPixel(CENTER_X, CENTER_Y, 0xFF354D6B);
        assertTrue(actions.isEmpty());

        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        screen.drawScreen(CENTER_X, CENTER_Y, 0);
        assertPixel(CENTER_X, CENTER_Y, 0xFF536982);
        assertEquals(List.of("button"), actions);
    }

    @Test
    void disabledButtonKeepsItsColorAndNeverHitsOrDispatches() {
        BqButton disabled = button(false);
        BqControls controls = new BqControls(List.of(disabled));
        MiteCanvasScreen screen = screen(controls, UnaryOperator.identity());

        assertEquals(Optional.empty(), controls.hitTest(CENTER_X, CENTER_Y));
        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.drawScreen(CENTER_X, CENTER_Y, 0);
        assertFalse(disabled.hovered());
        assertFalse(disabled.pressed());
        assertPixel(CENTER_X, CENTER_Y, 0xFF686868);
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        assertTrue(actions.isEmpty());
    }

    @Test
    void lastDrawnButtonReceivesTheClickInAnOverlap() {
        BqButton back = button(true);
        BqButton front = new BqButton("front", new CanvasRect(40, 62, 32, 12), "test.front", true);
        BqControls controls = new BqControls(List.of(back, front));
        MiteCanvasScreen screen = screen(controls, UnaryOperator.identity());

        movePointer(screen, CENTER_X, CENTER_Y);
        screen.drawScreen(CENTER_X, CENTER_Y, 0);
        assertPixel(38, CENTER_Y, 0xFF404040);
        assertPixel(CENTER_X, CENTER_Y, 0xFF536982);
        assertEquals(Optional.of("front"), controls.hitTest(CENTER_X, CENTER_Y));
        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        assertEquals(List.of("front"), actions);
    }

    @Test
    void tabsChangeSelectedColorOnReleaseAndKeepAnAccentWhileHovered() {
        MiteCanvasScreen screen = screen(PANEL.createControls(QuestListPanelLayout.QUESTS_TAB),
            UnaryOperator.identity());

        screen.drawScreen(0, 0, 0);
        assertPixel(29, 46, 0xFF779AC5);
        assertPixel(55, 46, 0xFF404040);
        assertPixel(82, 46, 0xFF686868);

        screen.mouseClicked(55, 46, 0);
        screen.drawScreen(55, 46, 0);
        assertPixel(29, 46, 0xFF779AC5);
        assertPixel(55, 46, 0xFF354D6B);
        assertTrue(actions.isEmpty());

        screen.mouseMovedOrUp(55, 46, 0);
        assertEquals(List.of(QuestListPanelLayout.QUEST_LINES_TAB), actions);
        movePointer(screen, 0, 0);
        screen.drawScreen(0, 0, 0);
        assertPixel(29, 46, 0xFF404040);
        assertPixel(55, 46, 0xFF779AC5);
        movePointer(screen, 55, 46);
        screen.drawScreen(55, 46, 0);
        assertPixel(55, 50, 0xFF779AC5);

        screen.width = WIDTH - 2;
        screen.height = HEIGHT - 2;
        screen.initGui();
        screen.drawScreen(0, 0, 0);
        assertPixel(29, 46, 0xFF404040);
        assertPixel(55, 46, 0xFF779AC5);
    }

    @Test
    void translatedInkIsDrawnOnTopOfTheFillAndClippedToTheButton() {
        BqButton narrow = new BqButton("button", new CanvasRect(45, 59, 6, 12), "test.button", true);
        MiteCanvasScreen screen = screen(new BqControls(List.of(narrow)), key -> {
            assertEquals("test.button", key);
            return "long localized label";
        });

        screen.drawScreen(0, 0, 0);
        assertPixel(46, 60, 0xFF404040);
        assertPixel(47, 60, 0xFFFFFFFF);
        assertPixel(50, 60, 0xFFFFFFFF);
        assertPixel(51, 60, 0xFF1A1A1A);
    }

    @Test
    void releaseOnAnotherButtonOrWithAnotherMouseButtonCannotDispatch() {
        BqButton first = button(true);
        BqButton second = new BqButton("second", new CanvasRect(61, 58, 18, 16), "test.second", true);
        MiteCanvasScreen screen = screen(new BqControls(List.of(first, second)), UnaryOperator.identity());

        screen.mouseClicked(CENTER_X, CENTER_Y, 1);
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        assertTrue(actions.isEmpty());

        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.mouseMovedOrUp(60, CENTER_Y, 0);
        assertTrue(actions.isEmpty());

        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 1);
        assertTrue(first.pressed());
        screen.mouseMovedOrUp(70, CENTER_Y, 0);
        assertFalse(first.pressed());
        assertTrue(second.hovered());
        assertTrue(actions.isEmpty());
    }

    @Test
    void initAndCloseClearAnInProgressPress() {
        BqButton button = button(true);
        MiteCanvasScreen screen = screen(new BqControls(List.of(button)), UnaryOperator.identity());

        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.initGui();
        assertFalse(button.hovered());
        assertFalse(button.pressed());
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        assertTrue(actions.isEmpty());

        screen.mouseClicked(CENTER_X, CENTER_Y, 0);
        screen.onGuiClosed();
        assertFalse(button.hovered());
        assertFalse(button.pressed());
        screen.mouseMovedOrUp(CENTER_X, CENTER_Y, 0);
        assertTrue(actions.isEmpty());
    }

    private MiteCanvasScreen screen(BqControls controls, UnaryOperator<String> translate) {
        QuestListScreenContent content = QuestListScreenContent.forPanel(
            new LoginQuestSnapshot(List.of()), PANEL, PANEL.theme());
        MiteCanvasScreen screen = new MiteCanvasScreen(content.canvas(), new PanelInteractionController(content.state()),
            PANEL, raster, controls, translate, actions::add);
        screen.width = WIDTH;
        screen.height = HEIGHT;
        screen.initGui();
        return screen;
    }

    private static BqButton button(boolean enabled) {
        return new BqButton("button", BUTTON, "test.button", enabled);
    }

    private static void movePointer(MiteCanvasScreen screen, int x, int y) {
        screen.movePointer(x, HEIGHT - y - 1, WIDTH, HEIGHT);
    }

    private void assertPixel(int x, int y, int expected) {
        assertEquals("%08X".formatted(expected), "%08X".formatted(raster.pixel(x, y)),
            "pixel (" + x + ", " + y + ")");
    }
}
