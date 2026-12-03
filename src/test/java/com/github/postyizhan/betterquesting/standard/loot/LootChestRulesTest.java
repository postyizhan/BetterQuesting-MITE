package com.github.postyizhan.betterquesting.standard.loot;

import com.github.postyizhan.betterquesting.standard.loot.LootChestRules.Mode;
import com.github.postyizhan.betterquesting.standard.loot.LootChestRules.UsePlan;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks {@link LootChestRules} to upstream
 * {@code bq_standard.items.ItemLootChest.onItemRightClick}.
 */
class LootChestRulesTest {

    @Test
    void fixedListMetadataUsesTheStackNbtList() {
        UsePlan survival = LootChestRules.plan(104, false, false, 0.5f);
        assertEquals(Mode.FIXED_LIST, survival.mode());
        assertTrue(survival.consumeItem());
        assertFalse(survival.openEditor());
        assertEquals(0f, survival.rarity());

        UsePlan creative = LootChestRules.plan(104, true, false, 0.5f);
        assertEquals(Mode.FIXED_LIST, creative.mode());
        assertFalse(creative.consumeItem());
    }

    @Test
    void lootTableMetadataRollsVanillaTable() {
        UsePlan survival = LootChestRules.plan(103, false, true, 0.5f);
        assertEquals(Mode.LOOT_TABLE, survival.mode());
        assertTrue(survival.consumeItem());
        assertFalse(survival.openEditor());

        assertFalse(LootChestRules.plan(103, true, true, 0.5f).consumeItem());
    }

    @Test
    void editorMetadataNeverConsumesTheItem() {
        UsePlan allowed = LootChestRules.plan(102, false, true, 0.5f);
        assertEquals(Mode.EDITOR, allowed.mode());
        assertTrue(allowed.openEditor());
        assertFalse(allowed.consumeItem(), "editor branch returns early before the tail decrement");

        UsePlan refused = LootChestRules.plan(102, false, false, 0.5f);
        assertEquals(Mode.EDITOR, refused.mode());
        assertFalse(refused.openEditor());
        assertFalse(refused.consumeItem());

        assertFalse(LootChestRules.plan(102, true, true, 0.5f).consumeItem());
    }

    @Test
    void metadataAboveTheEditorThresholdAlsoOpensTheEditor() {
        for (int meta : new int[] {105, 200, Integer.MAX_VALUE}) {
            UsePlan plan = LootChestRules.plan(meta, false, true, 0.5f);
            assertEquals(Mode.EDITOR, plan.mode(), "meta " + meta);
            assertTrue(plan.openEditor());
            assertFalse(plan.consumeItem());
        }
    }

    @Test
    void metadata101RollsTheSuppliedRarity() {
        for (float roll : new float[] {0f, 0.37f, 0.999f}) {
            UsePlan plan = LootChestRules.plan(101, false, false, roll);
            assertEquals(Mode.RANDOM, plan.mode());
            assertEquals(roll, plan.rarity());
            assertTrue(plan.consumeItem());
        }
    }

    @Test
    void rarityIsDerivedFromClampedMetadata() {
        assertEquals(1f, LootChestRules.plan(100, false, false, 0.5f).rarity());
        assertEquals(0f, LootChestRules.plan(0, false, false, 0.5f).rarity());
        assertEquals(0.5f, LootChestRules.plan(50, false, false, 0.5f).rarity());
        assertEquals(0f, LootChestRules.plan(-5, false, false, 0.5f).rarity());
        assertEquals(Mode.EDITOR, LootChestRules.plan(150, false, false, 0.5f).mode(),
                "150 is past the editor threshold, not a clamped rarity");
    }

    @Test
    void tableRollsStayWithinOneAndSeven() {
        assertEquals(1, LootChestRules.tableRolls(0));
        assertEquals(7, LootChestRules.tableRolls(6));
        assertEquals(1, LootChestRules.tableRolls(-3));
        assertEquals(7, LootChestRules.tableRolls(9));
        for (int i = 0; i <= 6; i++) {
            assertEquals(i + 1, LootChestRules.tableRolls(i));
        }
    }

    @Test
    void everyModeIsReachable() {
        Set<Mode> modes = EnumSet.of(
                LootChestRules.plan(104, false, false, 0f).mode(),
                LootChestRules.plan(103, false, false, 0f).mode(),
                LootChestRules.plan(102, false, false, 0f).mode(),
                LootChestRules.plan(0, false, false, 0f).mode());
        assertEquals(EnumSet.allOf(Mode.class), modes);
    }
}
