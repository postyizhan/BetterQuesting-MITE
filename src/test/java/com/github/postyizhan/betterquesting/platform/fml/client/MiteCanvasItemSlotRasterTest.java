package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotView;
import com.github.postyizhan.betterquesting.client.gui.QuestListKeyInput;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class MiteCanvasItemSlotRasterTest {
    private static final int WIDTH = 110;
    private static final int HEIGHT = 100;
    private static final CanvasRect PANEL = new CanvasRect(10, 10, 84, 80);
    private static final int FIRST = 17;
    private static final int SECOND = 41;
    private static final int THIRD = 65;
    private static final int SLOT_Y = 39;
    private static final ResourceKey DIAMOND = ResourceKey.parse("minecraft:textures/items/diamond.png");
    private static final int DIAMOND_COLOR = 0xFF229E96;
    private static final int SLOT_BASE = 0xFF404040;
    private static final int FALLBACK = 0xFF779AC5;
    private static final int TITLE_TEXT = 0xFFFFFFFF;

    private final List<MiteCanvasScreen.ItemSlotMove> moves = new ArrayList<>();
    private SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT,
        Map.of(DIAMOND, DIAMOND_COLOR));

    @Test
    void drawsLoadedIconBetweenTheSlotBaseAndTheRightAlignedCount() {
        MiteCanvasScreen screen = diamondScreen(12);

        draw(screen, 0, 0);

        assertPixel(17, 39, SLOT_BASE);
        assertPixel(18, 41, SLOT_BASE);
        assertPixel(19, 41, DIAMOND_COLOR);
        assertPixel(32, 56, DIAMOND_COLOR);
        assertPixel(33, 56, TITLE_TEXT);
        assertPixel(34, 56, TITLE_TEXT);
        assertPixel(34, 57, SLOT_BASE);
        assertEquals(List.of(DIAMOND), raster.attemptedItemIcons());
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(33, 56, "12", TITLE_TEXT)));
    }

    @Test
    void missingTextureUsesTheThemeAccentAndInitial() {
        raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        MiteCanvasScreen screen = diamondScreen(12);

        draw(screen, 0, 0);

        assertEquals(List.of(DIAMOND), raster.attemptedItemIcons());
        assertPixel(17, 39, SLOT_BASE);
        assertPixel(19, 41, FALLBACK);
        assertPixel(25, 48, FALLBACK);
        assertPixel(26, 48, TITLE_TEXT);
        assertPixel(33, 56, TITLE_TEXT);
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(26, 48, "D", TITLE_TEXT)));
    }

    @Test
    void unresolvedItemUsesItsRegistryPathForTheInitialAndTooltip() {
        MiteCanvasScreen screen = screen(spec -> null, slot("from", "other:amber", 2, true));

        draw(screen, 0, 0);
        assertPixel(19, 41, FALLBACK);
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(26, 48, "A", TITLE_TEXT)));
        assertTrue(raster.attemptedItemIcons().isEmpty());

        draw(screen, FIRST + 1, SLOT_Y + 1);
        assertTrue(drewText("amber"));
        assertTrue(drewText("×2"));
    }

    @Test
    void singleItemDoesNotDrawCount() {
        MiteCanvasScreen screen = diamondScreen(1);

        draw(screen, 0, 0);

        assertPixel(34, 56, DIAMOND_COLOR);
        assertFalse(drewText("1"));
    }

    @Test
    void tooltipClipsItsBoxAndTextAtTheContentEdge() {
        String name = "Long item name ".repeat(6).strip();
        MiteCanvasScreen screen = screen(spec -> new ItemSlotRenderer.Appearance(name, DIAMOND),
            empty("first"), empty("second"), slot("third", "minecraft:diamond", 2, true));

        draw(screen, 82, 50);

        assertPixel(86, 54, 0xFF3C3C3C);
        assertPixel(86, 55, 0xFF282828);
        assertPixel(86, 57, TITLE_TEXT);
        assertPixel(87, 54, 0xE0101010);
        assertPixel(87, 55, 0xE0101010);
        assertPixel(87, 57, 0xE0101010);
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(20, 57, name, TITLE_TEXT)));
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(20, 58, "×2", TITLE_TEXT)));
    }

    @Test
    void pickupClearsSourceAndDropFillsTargetAndNotifiesOnce() {
        MiteCanvasScreen screen = diamondScreen(12);
        click(screen, FIRST);
        assertTrue(moves.isEmpty());

        draw(screen, 24, 49);
        assertPixel(19, 41, 0xFF536982);
        assertPixel(32, 56, 0xFF536982);
        assertPixel(40, 65, DIAMOND_COLOR);
        assertTrue(raster.textCommands().contains(new CanvasTextCommand(54, 80, "12", TITLE_TEXT)));

        click(screen, SECOND);
        assertEquals(1, moves.size());
        MiteCanvasScreen.ItemSlotMove move = moves.get(0);
        assertEquals("from", move.source().id());
        assertNull(move.source().stack());
        assertEquals("to", move.target().id());
        assertEquals("minecraft:diamond", move.target().stack().item().itemId);
        assertEquals(12, move.target().stack().count());
        assertEquals(75, move.target().stack().item().amount);
        draw(screen, 0, 0);
        assertPixel(19, 41, SLOT_BASE);
        assertPixel(43, 41, DIAMOND_COLOR);
        assertPixel(57, 56, TITLE_TEXT);
    }

    @Test
    void carriedPreviewLeavesItsSourceEmptyInASingleSlotPanel() {
        MiteCanvasScreen screen = screen(new CanvasRect(10, 10, 34, 56),
            MiteCanvasItemSlotRasterTest::appearance, slot("from", "minecraft:diamond", 12, true));
        click(screen, FIRST);

        draw(screen, FIRST + 4, SLOT_Y + 4);

        assertPixel(19, 41, 0xFF536982);
        assertTrue(raster.attemptedItemIcons().isEmpty());
        assertTrue(moves.isEmpty());
    }

    @Test
    void escapeBlankAndSourceClicksRestoreWithoutAMove() {
        MiteCanvasScreen screen = diamondScreen(12);

        click(screen, FIRST);
        screen.keyTyped('\0', QuestListKeyInput.KEY_ESCAPE);
        draw(screen, 0, 0);
        assertPixel(19, 41, DIAMOND_COLOR);

        click(screen, FIRST);
        click(screen, FIRST + 20); // The right edge is the first pixel in the gap.
        draw(screen, 0, 0);
        assertPixel(19, 41, DIAMOND_COLOR);

        click(screen, FIRST);
        click(screen, FIRST);
        draw(screen, 0, 0);
        assertPixel(19, 41, DIAMOND_COLOR);
        assertTrue(moves.isEmpty());
    }

    @Test
    void occupiedDestinationSwapsBothStacks() {
        MiteCanvasScreen screen = screen(MiteCanvasItemSlotRasterTest::appearance,
            slot("from", "minecraft:diamond", 12, true), slot("to", "other:amber", 3, true));

        click(screen, FIRST);
        click(screen, SECOND);

        assertEquals(1, moves.size());
        assertEquals("other:amber", moves.get(0).source().stack().item().itemId);
        assertEquals(3, moves.get(0).source().stack().count());
        assertEquals("minecraft:diamond", moves.get(0).target().stack().item().itemId);
        assertEquals(12, moves.get(0).target().stack().count());
        draw(screen, 0, 0);
        assertPixel(19, 41, FALLBACK);
        assertPixel(43, 41, DIAMOND_COLOR);
    }

    @Test
    void readOnlySlotsHaveTooltipsButDoNotPickUpOrAcceptStacks() {
        MiteCanvasScreen screen = screen(MiteCanvasItemSlotRasterTest::appearance,
            slot("fixed", "other:amber", 1, false), slot("from", "minecraft:diamond", 12, true), empty("to"));

        draw(screen, FIRST, SLOT_Y);
        assertPixel(FIRST, SLOT_Y, SLOT_BASE);
        assertTrue(drewText("amber"));
        assertTrue(drewText("×1"));
        click(screen, FIRST);
        click(screen, THIRD);
        assertTrue(moves.isEmpty());

        click(screen, SECOND);
        click(screen, FIRST);
        assertTrue(moves.isEmpty());
        click(screen, THIRD);
        assertEquals("from", moves.get(0).source().id());
        assertEquals("to", moves.get(0).target().id());
        draw(screen, 0, 0);
        assertPixel(19, 41, FALLBACK);
        assertPixel(43, 41, SLOT_BASE);
        assertPixel(67, 41, DIAMOND_COLOR);
    }

    @Test
    void rightClickAndReleaseDoNotMoveItemsAndCloseRestoresThePickup() {
        MiteCanvasScreen screen = diamondScreen(12);
        screen.mouseClicked(FIRST, SLOT_Y, 1);
        draw(screen, 0, 0);
        assertPixel(19, 41, DIAMOND_COLOR);

        screen.mouseClicked(FIRST, SLOT_Y, 0);
        screen.mouseMovedOrUp(SECOND, SLOT_Y, 0);
        draw(screen, 0, 0);
        assertPixel(19, 41, SLOT_BASE);
        assertPixel(43, 41, SLOT_BASE);
        screen.onGuiClosed();
        click(screen, SECOND);
        screen.initGui();
        draw(screen, 0, 0);
        assertPixel(19, 41, DIAMOND_COLOR);
        assertTrue(moves.isEmpty());
    }

    private MiteCanvasScreen diamondScreen(int count) {
        return screen(MiteCanvasItemSlotRasterTest::appearance, slot("from", "minecraft:diamond", count, true),
            empty("to"));
    }

    private MiteCanvasScreen screen(Function<ItemTypeSpec, ItemSlotRenderer.Appearance> resolve,
                                    ItemSlotView.Entry... entries) {
        return screen(PANEL, resolve, entries);
    }

    private MiteCanvasScreen screen(CanvasRect panel, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> resolve,
                                    ItemSlotView.Entry... entries) {
        MiteCanvasScreen screen = MiteCanvasScreen.forItemSlots(panel, "Items", BQTheme.DEFAULT, List.of(entries),
            moves::add, raster, resolve);
        screen.width = WIDTH;
        screen.height = HEIGHT;
        screen.initGui();
        return screen;
    }

    private static ItemSlotRenderer.Appearance appearance(ItemTypeSpec item) {
        return "minecraft:diamond".equals(item.itemId) ? new ItemSlotRenderer.Appearance("Diamond", DIAMOND) : null;
    }

    private static ItemSlotView.Entry slot(String id, String itemId, int count, boolean interactive) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.amount = 75;
        return new ItemSlotView.Entry(id, new ItemSlotView.Stack(spec, count), interactive);
    }

    private static ItemSlotView.Entry empty(String id) {
        return new ItemSlotView.Entry(id, null, true);
    }

    private static void click(MiteCanvasScreen screen, int x) {
        screen.mouseClicked(x, SLOT_Y, 0);
        screen.mouseMovedOrUp(x, SLOT_Y, 0);
    }

    private void draw(MiteCanvasScreen screen, int mouseX, int mouseY) {
        raster.clear();
        screen.drawScreen(mouseX, mouseY, 0);
    }

    private boolean drewText(String value) {
        return raster.textCommands().stream().anyMatch(command -> command.text().equals(value));
    }

    private void assertPixel(int x, int y, int expected) {
        assertEquals("%08X".formatted(expected), "%08X".formatted(raster.pixel(x, y)),
            "pixel (" + x + ", " + y + ")");
    }
}
