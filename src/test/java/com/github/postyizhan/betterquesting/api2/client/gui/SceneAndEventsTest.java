package com.github.postyizhan.betterquesting.api2.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api2.client.gui.context.IQuestHoverListener;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestContextMenuRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestHoverRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestTooltipRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventFilter;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SceneAndEventsTest {
    @AfterEach
    void tearDown() {
        SceneController.onGuiOpen(null);
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
        QuestHoverRegistry.clearCurrentTarget();
    }

    @Test
    void sceneControllerTracksActiveSceneAndClearsOnNull() {
        IScene fake = new FakeScene();
        SceneController.setActiveScene(fake);
        assertSame(fake, SceneController.getActiveScene());

        SceneController.onGuiOpen(null);
        assertNull(SceneController.getActiveScene());
    }

    @Test
    void eventBroadcasterDispatchesCancellableAndParentEventsAndClearsOnGuiOpen() {
        AtomicInteger baseCount = new AtomicInteger();
        AtomicInteger btnCount = new AtomicInteger();

        PEventBroadcaster.INSTANCE.register((Consumer<PanelEvent>) e -> baseCount.incrementAndGet(), PanelEvent.class);
        PEventBroadcaster.INSTANCE.register((Consumer<PanelEvent>) e -> {
            btnCount.incrementAndGet();
            e.setCancelled(true);
        }, PEventButton.class);

        PEventButton event = new PEventButton(null);
        assertTrue(PEventBroadcaster.INSTANCE.postEvent(event));
        assertEquals(1, baseCount.get());
        assertEquals(1, btnCount.get());

        PEventFilter<PEventButton> filter = new PEventFilter<>(PEventButton.class);
        assertTrue(filter.isCompatible(event));
        assertSame(event, filter.castEvent(event));

        PanelEvent nonCancellable = new PanelEvent() {
            @Override
            public boolean canCancel() {
                return false;
            }
        };
        assertFalse(filter.isCompatible(nonCancellable));
        assertNull(filter.castEvent(nonCancellable));
        assertThrows(IllegalArgumentException.class, () -> nonCancellable.setCancelled(true));

        PEventBroadcaster.INSTANCE.onGuiOpen(null);
        assertFalse(PEventBroadcaster.INSTANCE.postEvent(new PEventButton(null)));
        assertEquals(1, baseCount.get());
        assertEquals(1, btnCount.get());
    }

    @Test
    void eventBroadcasterPreservesListenerIdentityAndSurvivesGuiTransitionDuringDispatch() {
        AtomicInteger calls = new AtomicInteger();
        IPEventListener listener = event -> calls.incrementAndGet();

        PEventBroadcaster.INSTANCE.register(listener, PEventButton.class);
        PEventBroadcaster.INSTANCE.register(listener, PEventButton.class);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(null));
        assertEquals(1, calls.get());

        PEventBroadcaster.INSTANCE.unregister(listener);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(null));
        assertEquals(1, calls.get());

        PEventBroadcaster.INSTANCE.register((Consumer<PanelEvent>) e -> PEventBroadcaster.INSTANCE.onGuiOpen(null),
            PanelEvent.class);
        PEventBroadcaster.INSTANCE.register((Consumer<PanelEvent>) e -> calls.incrementAndGet(),
            PEventButton.class);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(null));
        assertEquals(2, calls.get());
    }

    @Test
    void multiKeyChordMatchesOnlyWhenAllModifiersAreDown() {
        assertTrue(com.github.postyizhan.betterquesting.platform.fml.client.QuestListHotkeys
            .matchesKeyChord(List.of(29, 48), 48, k -> k == 29));
        assertFalse(com.github.postyizhan.betterquesting.platform.fml.client.QuestListHotkeys
            .matchesKeyChord(List.of(29, 48), 48, k -> false));
        assertFalse(com.github.postyizhan.betterquesting.platform.fml.client.QuestListHotkeys
            .matchesKeyChord(List.of(29, 48), 30, k -> k == 29));
        assertTrue(com.github.postyizhan.betterquesting.platform.fml.client.QuestListHotkeys
            .matchesKeyChord(List.of(48), 48, k -> false));
    }

    @Test
    void hoverRegistryPublishesChangesAndClearsAtEndOfFrame() {
        List<Object> seen = new ArrayList<>();
        IQuestHoverListener listener = seen::add;
        QuestHoverRegistry.register(listener);
        try {
            QuestHoverRegistry.beginFrame();
            QuestHoverRegistry.offerCurrentTarget("first");
            QuestHoverRegistry.offerCurrentTarget("second");
            QuestHoverRegistry.endFrame();
            assertEquals(List.of("first"), seen);

            QuestHoverRegistry.beginFrame();
            QuestHoverRegistry.endFrame();
            assertEquals(2, seen.size());
            assertNull(seen.get(1));
        } finally {
            QuestHoverRegistry.unregister(listener);
        }
    }

    @Test
    void tooltipAndContextRegistriesRejectNullAndDispatch() {
        assertThrows(IllegalArgumentException.class, () -> QuestContextMenuRegistry.register(null));
        var provider = (com.github.postyizhan.betterquesting.api2.client.gui.context.IQuestTooltipProvider)
            (target, tt) -> {
                if ("quest-marker".equals(target)) tt.add("Extra");
            };
        QuestTooltipRegistry.register(provider);
        try {
            List<String> lines = new ArrayList<>();
            QuestTooltipRegistry.appendTooltip("quest-marker", lines);
            assertEquals(List.of("Extra"), lines);
        } finally {
            QuestTooltipRegistry.unregister(provider);
        }
        assertNotNull(QuestContextMenuRegistry.getEntries());
    }

    private static final class FakeScene extends CanvasEmpty implements IScene {
        FakeScene() {
            super(new GuiRectangle(0, 0, 100, 100));
        }

        @Override
        public void openPopup(IGuiPanel panel) {
        }

        @Override
        public void closePopup() {
        }
    }
}
