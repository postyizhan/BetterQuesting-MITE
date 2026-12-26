package com.github.postyizhan.betterquesting.api2.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.GameSettings;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;
import net.minecraft.KeyBinding;
import net.minecraft.Minecraft;
import net.minecraft.StatFileWriter;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class GuiScreenCanvasAndSlotSafetyTest {

    @Test
    void volatileScreenBlocksNavigateBackAndBackspace() throws Exception {
        Minecraft previous = Minecraft.theMinecraft;
        Minecraft mc = newStubMinecraft(18); // E
        Minecraft.theMinecraft = mc;
        try {
            GuiScreenCanvas parent = new GuiScreenCanvas(null);
            AtomicInteger backChecks = new AtomicInteger();
            VolatileTestCanvas screen = new VolatileTestCanvas(parent, backChecks);
            screen.setMc(mc);
            mc.currentScreen = screen;

            assertTrue(screen.isVolatileScreen());
            assertFalse(screen.canNavigateBack());
            assertFalse(screen.navigateBack());

            screen.keyTyped('\b', 14);
            assertTrue(backChecks.get() > 0);
            // Volatile screen never leaves currentScreen via Backspace.
            assertSame(screen, mc.currentScreen);
        } finally {
            Minecraft.theMinecraft = previous;
        }
    }

    @Test
    void setVolatileAndActivePopupBlockBackspaceAndInventoryCloseConsumesKey() throws Exception {
        Minecraft previous = Minecraft.theMinecraft;
        Minecraft mc = newStubMinecraft(14); // Backspace bound to inventory
        Minecraft.theMinecraft = mc;
        try {
            GuiScreenCanvas parent = new GuiScreenCanvas(null);
            AtomicInteger backChecks = new AtomicInteger();
            TrackingCanvas canvas = new TrackingCanvas(parent, backChecks);
            canvas.setMc(mc);
            mc.currentScreen = canvas;

            // Non-volatile canvas allows navigateBack when no popup is open.
            assertTrue(canvas.canNavigateBack());

            // setVolatile(true) disables navigateBack() and makes requestClose() open a popup and consume key.
            canvas.setVolatile(true);
            assertFalse(canvas.canNavigateBack());
            assertFalse(canvas.navigateBack());

            // Inventory key == 14 (Backspace): onKeyTyped opens closing confirmation popup and returns true,
            // so keyTyped does NOT fall through to the Backspace back-navigation branch.
            backChecks.set(0);
            canvas.keyTyped('\b', 14);
            assertEqualsZero(backChecks.get());
            assertTrue(getPopup(canvas) != null);
            assertSame(canvas, mc.currentScreen);

            // Even on a non-volatile screen, an active popup blocks Backspace back-navigation.
            canvas.setVolatile(false);
            assertTrue(canvas.canNavigateBack());
            mc.gameSettings.keyBindInventory = new KeyBinding("key.inventory", 18);
            backChecks.set(0);
            canvas.keyTyped('\b', 14);
            assertEqualsZero(backChecks.get());
            assertSame(canvas, mc.currentScreen);
        } finally {
            Minecraft.theMinecraft = previous;
        }
    }

    @Test
    void nonVolatileCanvasWithoutPopupNavigatesToParentOnBackspace() throws Exception {
        Minecraft previous = Minecraft.theMinecraft;
        Minecraft mc = newStubMinecraft(18); // E
        Minecraft.theMinecraft = mc;
        try {
            GuiScreenCanvas parent = new GuiScreenCanvas(null);
            AtomicInteger backChecks = new AtomicInteger();
            TrackingCanvas canvas = new TrackingCanvas(parent, backChecks);
            canvas.setMc(mc);
            mc.currentScreen = canvas;

            canvas.keyTyped('\b', 14);

            assertTrue(backChecks.get() > 0);
            assertSame(parent, mc.currentScreen);
        } finally {
            Minecraft.theMinecraft = previous;
        }
    }

    @Test
    void panelItemSlotGetTooltipSafelyReturnsNullWhenStackOrMinecraftMissing() throws Exception {
        Minecraft previous = Minecraft.theMinecraft;
        try {
            // Case 1: null baseStack inside BigItemStack (avoid triggering Item.<clinit> in headless tests)
            BigItemStack nullBase = allocate(BigItemStack.class);
            PanelItemSlot nullSlot = new PanelItemSlot(new GuiRectangle(0, 0, 18, 18), 0, nullBase);
            assertNull(nullSlot.getTooltip(5, 5));

            // Case 2: valid stack, Minecraft.getMinecraft() == null
            Minecraft.theMinecraft = null;
            BigItemStack valid = allocate(BigItemStack.class);
            Field baseField = BigItemStack.class.getDeclaredField("baseStack");
            baseField.setAccessible(true);
            baseField.set(valid, allocate(ItemStack.class));
            PanelItemSlot validSlot = new PanelItemSlot(new GuiRectangle(0, 0, 18, 18), 0, valid);
            assertNull(validSlot.getTooltip(5, 5));

            // Case 3: Minecraft instance exists, but thePlayer == null
            Minecraft stub = allocate(Minecraft.class);
            stub.thePlayer = null;
            stub.gameSettings = null;
            Minecraft.theMinecraft = stub;
            assertNull(validSlot.getTooltip(5, 5));
        } finally {
            Minecraft.theMinecraft = previous;
        }
    }

    private static void assertEqualsZero(int value) {
        assertFalse(value != 0, "Expected 0 back-navigation checks, got " + value);
    }

    private static IGuiPanel getPopup(GuiScreenCanvas screen) throws Exception {
        Field popup = GuiScreenCanvas.class.getDeclaredField("popup");
        popup.setAccessible(true);
        return (IGuiPanel) popup.get(screen);
    }

    private static Minecraft newStubMinecraft(int inventoryKeyCode) throws Exception {
        Minecraft mc = allocate(Minecraft.class);
        mc.gameSettings = allocate(GameSettings.class);
        mc.gameSettings.keyBindInventory = new KeyBinding("key.inventory", inventoryKeyCode);
        mc.gameSettings.guiScale = 1;
        mc.displayWidth = 854;
        mc.displayHeight = 480;
        mc.inGameHasFocus = false;
        mc.statFileWriter = allocate(NoOpStatFileWriter.class);
        return mc;
    }

    private static final class NoOpStatFileWriter extends StatFileWriter {
        NoOpStatFileWriter() {
            super(null, null);
        }

        @Override
        public void syncStats() {
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (T) ((Unsafe) f.get(null)).allocateInstance(type);
    }

    private static final class VolatileTestCanvas extends GuiScreenCanvas implements IVolatileScreen {
        private final AtomicInteger backChecks;

        VolatileTestCanvas(GuiScreen parent, AtomicInteger backChecks) {
            super(parent);
            this.backChecks = backChecks;
        }

        void setMc(Minecraft mc) {
            this.mc = mc;
        }

        @Override
        protected boolean canNavigateBack() {
            backChecks.incrementAndGet();
            return super.canNavigateBack();
        }
    }

    private static final class TrackingCanvas extends GuiScreenCanvas {
        private final AtomicInteger backChecks;

        TrackingCanvas(GuiScreen parent, AtomicInteger backChecks) {
            super(parent);
            this.backChecks = backChecks;
        }

        void setMc(Minecraft mc) {
            this.mc = mc;
        }

        @Override
        protected boolean canNavigateBack() {
            backChecks.incrementAndGet();
            return super.canNavigateBack();
        }
    }
}
