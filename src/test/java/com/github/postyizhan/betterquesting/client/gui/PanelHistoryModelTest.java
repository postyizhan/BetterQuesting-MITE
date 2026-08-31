package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelHistoryModelTest {
    @Test
    void startsEmptyWithAnExplicitCapacityAndImmutableOrderedIds() {
        PanelHistoryModel model = PanelHistoryModel.of(3);

        assertEquals(3, model.capacity());
        assertEquals(0, model.size());
        assertEquals(-1, model.cursor());
        assertEquals(-1, model.currentIndex());
        assertEquals(List.of(), model.panelIds());
        assertEquals(List.of(), model.history());
        assertEquals(Optional.empty(), model.currentPanel());
        assertFalse(model.hasCurrentPanel());
        assertFalse(model.canGoBack());
        assertFalse(model.canGoForward());
        assertSame(model, model.back());
        assertSame(model, model.forward());
    }

    @Test
    void pushPreservesOrderMovesCursorAndEvictsOnlyTheOldestEntry() {
        PanelHistoryModel model = PanelHistoryModel.of(3)
            .push("home")
            .push("details")
            .push("rewards")
            .push("inventory");

        assertEquals(List.of("details", "rewards", "inventory"), model.panelIds());
        assertEquals(2, model.cursor());
        assertEquals(Optional.of("inventory"), model.currentPanel());
        assertFalse(model.canGoForward());
        assertTrue(model.canGoBack());
        assertSame(model, model.push("inventory"));
    }

    @Test
    void backAndForwardMoveOnlyTheImmutableCursorWithinBounds() {
        PanelHistoryModel original = PanelHistoryModel.of(4)
            .push("home")
            .push("details")
            .push("rewards");

        PanelHistoryModel details = original.back();
        PanelHistoryModel home = details.back();
        PanelHistoryModel stillHome = home.back();
        PanelHistoryModel detailsAgain = home.forward();
        PanelHistoryModel rewards = detailsAgain.forward();
        PanelHistoryModel stillRewards = rewards.forward();

        assertEquals(2, original.cursor());
        assertEquals(Optional.of("details"), details.currentPanel());
        assertEquals(Optional.of("home"), home.currentPanel());
        assertSame(home, stillHome);
        assertEquals(details, detailsAgain);
        assertEquals(original, rewards);
        assertSame(rewards, stillRewards);
        assertEquals(List.of("home", "details", "rewards"), original.history());
    }

    @Test
    void pushingAfterGoingBackDropsTheForwardBranchDeterministically() {
        PanelHistoryModel original = PanelHistoryModel.of(4)
            .push("home")
            .push("details")
            .push("rewards");

        PanelHistoryModel branched = original.back().push("inventory");

        assertEquals(List.of("home", "details", "inventory"), branched.panelIds());
        assertEquals(2, branched.cursor());
        assertEquals(Optional.of("inventory"), branched.currentPanel());
        assertFalse(branched.canGoForward());
        assertEquals(List.of("home", "details", "rewards"), original.history());
    }

    @Test
    void navigationIntentsBecomePureHistoryTransitionsWithoutExecutingAnything() {
        PanelHistoryModel model = PanelHistoryModel.of(4)
            .push("home")
            .push("details")
            .push("rewards");

        PanelNavigationModel back = PanelNavigationModel.of("rewards").back();
        PanelNavigationModel forward = PanelNavigationModel.of("details").forward();
        PanelNavigationModel switchRequest = PanelNavigationModel.of("details").switchTo("inventory");

        assertEquals(Optional.of("details"), model.apply(back).currentPanel());
        assertEquals(Optional.of("rewards"), model.back().apply(forward).currentPanel());
        assertEquals(List.of("home", "details", "rewards", "inventory"), model.apply(switchRequest).history());
        assertEquals(Optional.of("rewards"), model.currentPanel());
        assertEquals(PanelNavigationModel.Intent.BACK, model.requestBack().intent());
        assertEquals(PanelNavigationModel.Intent.FORWARD, model.requestForward().intent());
        assertEquals(Optional.of("inventory"), model.requestSwitch("inventory").targetPanelId());
    }

    @Test
    void malformedIdsAndCapacitiesFailClosedOrRejectSafely() {
        PanelHistoryModel model = PanelHistoryModel.of(3).push("home");
        String overlong = "x".repeat(PanelNavigationModel.MAX_PANEL_ID_LENGTH + 1);

        assertSame(model, model.push(null));
        assertSame(model, model.push(""));
        assertSame(model, model.push(" \t\n"));
        assertSame(model, model.push("bad\u0000id"));
        assertSame(model, model.push(overlong));
        assertEquals(Optional.empty(), PanelHistoryModel.tryOf(0));
        assertEquals(Optional.empty(), PanelHistoryModel.tryOf(-1));
        assertEquals(Optional.empty(), PanelHistoryModel.tryOf(PanelHistoryModel.MAX_CAPACITY + 1));
        assertThrows(IllegalArgumentException.class, () -> PanelHistoryModel.of(0));
        assertThrows(IllegalArgumentException.class, () -> PanelHistoryModel.of(-1));
        assertThrows(
            IllegalArgumentException.class,
            () -> PanelHistoryModel.of(PanelHistoryModel.MAX_CAPACITY + 1));
        assertThrows(
            IllegalArgumentException.class,
            () -> new PanelHistoryModel(3, List.of("bad\u0000id"), 0));
        assertThrows(
            IllegalArgumentException.class,
            () -> new PanelHistoryModel(3, List.of("home"), -1));
        assertEquals(" home ", PanelHistoryModel.of(3).push(" home ").currentPanelId());
    }

    @Test
    void returnedCollectionsAndValuesAreImmutableAndStable() {
        PanelHistoryModel left = PanelHistoryModel.of(3).push("home").push("details");
        PanelHistoryModel right = PanelHistoryModel.of(3).push("home").push("details");

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left.toString(), right.toString());
        assertThrows(UnsupportedOperationException.class, () -> left.history().add("mutate"));
        assertTrue(Modifier.isFinal(PanelHistoryModel.class.getModifiers()));
        for (Field field : PanelHistoryModel.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
                assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
            }
        }
    }
}
