package com.github.postyizhan.betterquesting.client.gui2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.platform.fml.MiteStandardItems;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.ToIntFunction;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class Batch3ClientHygieneTest {
    private boolean prevEditMode;
    private boolean capturedEditMode;

    private void captureEditMode() {
        if (!capturedEditMode) {
            prevEditMode = Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE));
            capturedEditMode = true;
        }
    }

    @AfterEach
    void tearDown() {
        QuestNotification.resetNotices();
        MiteStandardItems.registerEditModeTooltipClient(null);
        if (capturedEditMode) {
            QuestSettings.INSTANCE.setProperty(NativeProps.EDIT_MODE, prevEditMode);
            capturedEditMode = false;
        }
    }

    @Test
    void restorePendingScreenOpensWhenCurrentScreenIsNullAndClearsState() {
        GuiScreen target = new GuiScreen();
        QuestNotification.setPendingScreen(target);
        AtomicReference<GuiScreen> opened = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();

        QuestNotification.restorePendingScreen(true, null, screen -> {
            calls.incrementAndGet();
            opened.set(screen);
        });

        assertEquals(1, calls.get());
        assertSame(target, opened.get());
        assertNull(QuestNotification.getPendingScreen());
    }

    @Test
    void restorePendingScreenDoesNotHijackOpenScreenButStillClearsState() {
        GuiScreen target = new GuiScreen();
        GuiScreen activePauseMenu = new GuiScreen();
        QuestNotification.setPendingScreen(target);
        AtomicInteger calls = new AtomicInteger();

        QuestNotification.restorePendingScreen(true, activePauseMenu, screen -> calls.incrementAndGet());

        assertEquals(0, calls.get());
        assertNull(QuestNotification.getPendingScreen());
    }

    @Test
    void restorePendingScreenSkipsWhenMinecraftIsNullAndStillClearsState() {
        QuestNotification.setPendingScreen(new GuiScreen());
        AtomicInteger calls = new AtomicInteger();

        QuestNotification.restorePendingScreen(false, null, screen -> calls.incrementAndGet());

        assertEquals(0, calls.get());
        assertNull(QuestNotification.getPendingScreen());
    }

    @Test
    void restorePendingScreenIsNoOpWhenPendingScreenIsNull() {
        QuestNotification.resetNotices();
        AtomicInteger calls = new AtomicInteger();

        QuestNotification.restorePendingScreen(true, null, screen -> calls.incrementAndGet());

        assertEquals(0, calls.get());
        assertNull(QuestNotification.getPendingScreen());
    }

    @Test
    @SuppressWarnings("unchecked")
    void emiTitleClampCapsLongTitlesAndLeavesShortTitlesUntouched() throws Exception {
        Class<?> clampClass = Class.forName(
            "com.github.postyizhan.betterquesting.compat.emi.client.EmiQuestRecipe$TitleClamp");
        Method clampMethod = clampClass.getDeclaredMethod(
            "clampTitleLines", List.class, ToIntFunction.class, int.class);
        clampMethod.setAccessible(true);

        ToIntFunction<String> mono6 = s -> s.length() * 6;

        assertEquals(List.of(), clampMethod.invoke(null, List.of(), mono6, 60));
        assertEquals(List.of("Short"), clampMethod.invoke(null, List.of("Short"), mono6, 60));
        List<String> twoLines = List.of("First line", "Second");
        assertEquals(twoLines, clampMethod.invoke(null, twoLines, mono6, 60));

        // Room for ellipsis without trimming
        List<String> threeShort = List.of("Line 1", "Line2", "Line 3");
        assertEquals(List.of("Line 1", "Line2..."), clampMethod.invoke(null, threeShort, mono6, 60));

        // Must trim line 2 so line 2 + "..." fits within maxWidth (60px = 10 chars)
        List<String> threeFull = List.of("0123456789", "abcdefghij", "klmnopqrst");
        List<String> clamped = (List<String>) clampMethod.invoke(null, threeFull, mono6, 60);
        assertEquals(2, clamped.size());
        assertEquals("0123456789", clamped.get(0));
        assertEquals("abcdefg...", clamped.get(1));
        assertTrue(mono6.applyAsInt(clamped.get(1)) <= 60);

        // Strips dangling section sign before ellipsis
        ToIntFunction<String> fmtWidth = s -> s.replaceAll("\u00a7.?", "").length() * 6;
        List<String> withSection = List.of("Title", "abcd\u00a7nxyz", "overflow");
        List<String> clampedFmt = (List<String>) clampMethod.invoke(null, withSection, fmtWidth, 42);
        assertEquals(2, clampedFmt.size());
        assertFalse(clampedFmt.get(1).endsWith("\u00a7..."));
        assertTrue(clampedFmt.get(1).endsWith("..."));
        assertTrue(fmtWidth.applyAsInt(clampedFmt.get(1)) <= 42);

        // When maxWidth cannot even fit "...", return empty line 2
        List<String> tinyWidth = (List<String>) clampMethod.invoke(null, threeFull, mono6, 12);
        assertEquals(List.of("0123456789", ""), tinyWidth);
    }

    @Test
    void miteStandardItemsEditModeTooltipHookOverridesAndFallsBack() throws Exception {
        captureEditMode();
        Method isEditMode = MiteStandardItems.class.getDeclaredMethod("isEditModeForTooltip");
        isEditMode.setAccessible(true);

        // No client hook -> falls back to QuestSettings.INSTANCE
        MiteStandardItems.registerEditModeTooltipClient(null);
        QuestSettings.INSTANCE.setProperty(NativeProps.EDIT_MODE, false);
        assertFalse((boolean) isEditMode.invoke(null));
        QuestSettings.INSTANCE.setProperty(NativeProps.EDIT_MODE, true);
        assertTrue((boolean) isEditMode.invoke(null));

        // Client hook registered -> overrides QuestSettings.INSTANCE
        MiteStandardItems.registerEditModeTooltipClient(() -> false);
        assertFalse((boolean) isEditMode.invoke(null));

        QuestSettings.INSTANCE.setProperty(NativeProps.EDIT_MODE, false);
        MiteStandardItems.registerEditModeTooltipClient(() -> true);
        assertTrue((boolean) isEditMode.invoke(null));

        // Clearing client hook restores fallback
        MiteStandardItems.registerEditModeTooltipClient(null);
        assertFalse((boolean) isEditMode.invoke(null));
    }
}
