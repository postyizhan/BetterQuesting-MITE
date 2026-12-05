package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.List;
import org.junit.jupiter.api.Test;

class ItemSlotViewTest {
    @Test
    void stackSnapshotsTheItemAndItsTagTree() {
        ItemTypeSpec item = new ItemTypeSpec();
        item.itemId = "minecraft:diamond";
        item.meta = ItemTypeSpec.WILDCARD_META;
        item.amount = 75;
        item.tags.setString("marker", "original");
        ItemSlotView.Stack stack = new ItemSlotView.Stack(item, 7);

        item.itemId = "minecraft:coal";
        item.tags.setString("marker", "edited original");
        stack.item().tags.setString("marker", "edited view");

        assertEquals("minecraft:diamond", stack.item().itemId);
        assertEquals("original", stack.item().tags.getString("marker"));
        assertEquals(ItemTypeSpec.WILDCARD_META, stack.item().meta);
        assertEquals(75, stack.item().amount);
        assertEquals(7, stack.count());
    }

    @Test
    void rejectsDuplicateIdsAndNonPositiveStackCounts() {
        ItemSlotView.Entry entry = new ItemSlotView.Entry("same", null, true);
        assertThrows(IllegalArgumentException.class, () ->
            ItemSlotView.grid(new CanvasRect(0, 0, 20, 20), BQTheme.DEFAULT, List.of(entry, entry)));
        assertThrows(IllegalArgumentException.class, () -> new ItemSlotView.Stack(new ItemTypeSpec(), 0));
    }
}
