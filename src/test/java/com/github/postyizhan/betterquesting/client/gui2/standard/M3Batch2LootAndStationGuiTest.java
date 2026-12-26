package com.github.postyizhan.betterquesting.client.gui2.standard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.client.gui2.inventory.GuiSubmitStation;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class M3Batch2LootAndStationGuiTest {
    @Test
    void guiLootChestComputesRowsAndCreatesRewardSlots() {
        assertEquals(0, GuiLootChest.computeRowCount(0));
        assertEquals(1, GuiLootChest.computeRowCount(1));
        assertEquals(1, GuiLootChest.computeRowCount(8));
        assertEquals(2, GuiLootChest.computeRowCount(9));
        assertEquals(3, GuiLootChest.computeRowCount(17));

        List<BigItemStack> rewards = new ArrayList<>(Collections.nCopies(10, null));
        GuiLootChest screen = new GuiLootChest(null, rewards, "Test Loot");
        screen.initPanel();

        List<PanelItemSlot> slots = screen.getRewardSlots();
        assertEquals(10, slots.size());
        assertEquals("Test Loot", screen.getTitle());
        // Row 0 has 8 items centered at y=-36; row 1 has 2 items centered at y=-72.
        assertEquals(slots.get(0).getTransform().getY(), slots.get(7).getTransform().getY());
        assertTrue(slots.get(8).getTransform().getY() < slots.get(0).getTransform().getY());
    }

    @Test
    void guiLootChestHandlesEmptyRewards() {
        GuiLootChest screen = new GuiLootChest(null, List.of(), "No Loot Setup");
        screen.initPanel();
        assertTrue(screen.getRewardSlots().isEmpty());
        assertEquals("No Loot Setup", screen.getTitle());
    }

    @Test
    void submitStationFiltersOnlyRetrievalQuests() {
        IQuest checkboxOnly = new QuestInstance();
        checkboxOnly.setProperty(NativeProps.NAME, "Check");
        checkboxOnly.getTasks().add(0, new TaskCheckbox());

        IQuest retrievalQuest = new QuestInstance();
        retrievalQuest.setProperty(NativeProps.NAME, "Retrieve");
        retrievalQuest.getTasks().add(0, new TaskRetrieval());

        assertFalse(GuiSubmitStation.hasRetrievalTask(checkboxOnly));
        assertTrue(GuiSubmitStation.hasRetrievalTask(retrievalQuest));
    }
}
