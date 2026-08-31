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

class PanelHistorySnapshotAdapterTest {
    @Test
    void exposesOnlyTheRequestedImmutableHistorySnapshot() {
        PanelHistoryModel history = PanelHistoryModel.of(3)
            .push("home")
            .push("details")
            .push("rewards")
            .back();

        PanelHistorySnapshotAdapter snapshot = PanelHistorySnapshotAdapter.from(history);

        assertEquals(Optional.of("details"), snapshot.currentPanel());
        assertEquals(List.of("home", "details", "rewards"), snapshot.panelIds());
        assertEquals(1, snapshot.cursor());
        assertEquals(3, snapshot.capacity());
        assertTrue(snapshot.canBack());
        assertTrue(snapshot.canForward());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.panelIds().add("mutate"));
        assertEquals(Optional.of("details"), history.currentPanel());
    }

    @Test
    void appliesOnlyMatchingNavigationRequestsAsPureHistoryValues() {
        PanelHistorySnapshotAdapter snapshot = PanelHistorySnapshotAdapter.from(
            PanelHistoryModel.of(3).push("home").push("details").push("rewards").back());

        PanelHistorySnapshotAdapter forward = snapshot.apply(
            PanelNavigationModel.of("details").forward());
        PanelHistorySnapshotAdapter switched = snapshot.apply(
            PanelNavigationModel.of("details").switchTo("inventory"));

        assertEquals(Optional.of("rewards"), forward.currentPanel());
        assertEquals(List.of("home", "details", "inventory"), switched.panelIds());
        assertEquals(2, switched.cursor());
        assertFalse(switched.canForward());
        assertEquals(List.of("home", "details", "rewards"), snapshot.panelIds());
        assertEquals(Optional.of("details"), snapshot.currentPanel());
    }

    @Test
    void rejectsNullIdleStaleAndUnavailableRequestsWithoutChangingTheSnapshot() {
        PanelHistorySnapshotAdapter snapshot = PanelHistorySnapshotAdapter.from(
            PanelHistoryModel.of(2).push("home").push("details"));

        assertSame(snapshot, snapshot.apply(null));
        assertSame(snapshot, snapshot.apply(PanelNavigationModel.empty()));
        assertSame(snapshot, snapshot.apply(PanelNavigationModel.of("home").back()));
        assertSame(snapshot, snapshot.apply(PanelNavigationModel.of("details").forward()));
        assertSame(snapshot, snapshot.apply(PanelNavigationModel.of("details").switchTo("details")));
        PanelHistorySnapshotAdapter empty = PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(2));
        assertSame(empty, empty.apply(PanelNavigationModel.of("home").back()));
    }

    @Test
    void isAnImmutableValue() {
        PanelHistorySnapshotAdapter left = PanelHistorySnapshotAdapter.from(
            PanelHistoryModel.of(3).push("home"));
        PanelHistorySnapshotAdapter right = PanelHistorySnapshotAdapter.from(
            PanelHistoryModel.of(3).push("home"));

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left.toString(), right.toString());
        assertTrue(Modifier.isFinal(PanelHistorySnapshotAdapter.class.getModifiers()));
        for (Field field : PanelHistorySnapshotAdapter.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(Modifier.isPrivate(field.getModifiers()), field.getName());
                assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
            }
        }
    }
}
