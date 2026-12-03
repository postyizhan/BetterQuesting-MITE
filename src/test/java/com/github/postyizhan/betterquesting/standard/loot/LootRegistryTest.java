package com.github.postyizhan.betterquesting.standard.loot;

import java.util.List;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link LootRegistry} partial NBT persistence and weighted
 * group selection.
 */
public class LootRegistryTest {

    private static NBTTagCompound groupNbt(String name, int weight, Integer id) {
        NBTTagCompound group = new NBTTagCompound();
        group.setString("name", name);
        group.setInteger("weight", weight);
        if (id != null) {
            group.setInteger("ID", id);
        }
        return group;
    }

    private static NBTTagCompound docOf(NBTTagCompound... groups) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound group : groups) {
            list.appendTag(group);
        }
        NBTTagCompound doc = new NBTTagCompound();
        doc.setTag("groups", list);
        return doc;
    }

    private static LootGroup named(String name, int weight) {
        LootGroup group = new LootGroup();
        group.name = name;
        group.weight = weight;
        return group;
    }

    @Test
    public void roundTripWithSubsetFilter() {
        LootRegistry registry = new LootRegistry();
        registry.add(1, named("A", 2));
        registry.add(4, named("B", 3));

        LootRegistry all = new LootRegistry();
        all.readFromNBT(registry.writeToNBT(new NBTTagCompound(), null), false);
        assertEquals(2, all.size());
        assertEquals("A", all.getValue(1).name);
        assertEquals("B", all.getValue(4).name);

        LootRegistry onlyB = new LootRegistry();
        onlyB.readFromNBT(registry.writeToNBT(new NBTTagCompound(), List.of(4)), false);
        assertEquals(1, onlyB.size());
        assertEquals("B", onlyB.getValue(4).name);

        LootRegistry none = new LootRegistry();
        none.readFromNBT(registry.writeToNBT(new NBTTagCompound(), List.of()), false);
        assertEquals(0, none.size());
    }

    @Test
    public void replaceVersusMerge() {
        LootRegistry replaced = new LootRegistry();
        replaced.add(1, named("Old", 1));
        replaced.readFromNBT(docOf(groupNbt("New", 1, 2)), false);
        assertEquals(1, replaced.size(), "merge=false must replace existing content");
        assertEquals("New", replaced.getValue(2).name);

        LootRegistry merged = new LootRegistry();
        merged.add(1, named("Old", 1));
        merged.readFromNBT(docOf(groupNbt("New", 1, 2)), true);
        assertEquals(2, merged.size(), "merge=true must keep existing groups");
        assertNotNull(merged.getValue(1));
        assertEquals("Old", merged.getValue(1).name);
        assertEquals("New", merged.getValue(2).name);
    }

    @Test
    public void groupWithoutIdIsAppendedWithFreshId() {
        LootRegistry registry = new LootRegistry();
        registry.readFromNBT(docOf(groupNbt("Orphan", 3, null)), false);
        assertEquals(1, registry.size());

        boolean found = false;
        for (DBEntry<LootGroup> entry : registry.getEntries()) {
            if ("Orphan".equals(entry.getValue().name) && entry.getValue().weight == 3) {
                found = true;
            }
        }
        assertTrue(found, "the id-less group must exist under a fresh id");
    }

    @Test
    public void duplicateIdInOneListUpdatesInPlaceLastWins() {
        LootRegistry registry = new LootRegistry();
        registry.readFromNBT(docOf(groupNbt("First", 2, 5), groupNbt("Second", 9, 5)), false);
        assertEquals(1, registry.size());
        assertEquals("Second", registry.getValue(5).name, "the later compound is applied to the same group");
        assertEquals(9, registry.getValue(5).weight);
    }

    @Test
    public void totalWeightSumsGroups() {
        LootRegistry registry = new LootRegistry();
        registry.add(0, named("A", 2));
        registry.add(1, named("B", 3));
        assertEquals(5, registry.getTotalWeight());
    }

    @Test
    public void weightedGroupReturnsNullWhenTotalNotPositive() {
        assertNull(new LootRegistry().getWeightedGroup(0f, 0f));
    }

    @Test
    public void weightedGroupRarityZeroRollZeroPicksLightest() {
        LootRegistry registry = new LootRegistry();
        registry.add(0, named("Light", 1));
        registry.add(1, named("Heavy", 2));

        // total = 3; r = 0 * 3 / 4 + 0 * 3 * 0.75 = 0 -> first in sorted order (weight 1)
        assertEquals("Light", registry.getWeightedGroup(0f, 0f).name);
    }

    @Test
    public void weightedGroupRarityOnePicksLastGroup() {
        LootRegistry registry = new LootRegistry();
        registry.add(0, named("Light", 1));
        registry.add(1, named("Heavy", 2));

        // total = 3; r = 0 * 3 / 4 + 1 * 3 * 0.75 = 2.25
        // running sum over weight-ascending order: 1 < 2.25, then 3 >= 2.25 -> Heavy
        assertEquals("Heavy", registry.getWeightedGroup(1f, 0f).name);
    }

    @Test
    public void weightedGroupUsesWeightSortedOrderNotIdOrder() {
        LootRegistry registry = new LootRegistry();
        registry.add(0, named("Heavy", 5));
        registry.add(1, named("Light", 1));

        // total = 6; rarity 0, roll 1/3 -> r = (1/3) * 6 / 4 = 0.5
        // weight-ascending order: Light(1) then Heavy(5); running sum 1 >= 0.5 -> Light.
        // In id order the running sum would reach 5 immediately and select Heavy instead.
        assertEquals("Light", registry.getWeightedGroup(0f, 1f / 3f).name);
    }

    @Test
    void mergeWithOverlappingIdUpdatesTheExistingGroupInPlace() {
        LootRegistry registry = new LootRegistry();
        LootGroup existing = registry.createNew(1);
        existing.name = "first";
        existing.weight = 1;

        NBTTagCompound incoming = new NBTTagCompound();
        NBTTagList groups = new NBTTagList();
        NBTTagCompound group = new NBTTagCompound();
        group.setInteger("ID", 1);
        group.setString("name", "second");
        group.setInteger("weight", 2);
        groups.appendTag(group);
        incoming.setTag("groups", groups);

        registry.readFromNBT(incoming, true);

        assertEquals(1, registry.size());
        assertSame(existing, registry.getValue(1));
        assertEquals("second", existing.name);
        assertEquals(2, existing.weight);
    }
}
