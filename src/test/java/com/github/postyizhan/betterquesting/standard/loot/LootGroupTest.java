package com.github.postyizhan.betterquesting.standard.loot;

import com.github.postyizhan.betterquesting.api.storage.DBEntry;

import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link LootEntry} and {@link LootGroup} NBT round trips and
 * weighted selection behavior.
 */
public class LootGroupTest {

    private static NBTTagCompound specNbt(String id, int count) {
        NBTTagCompound spec = new NBTTagCompound();
        spec.setString("id", id);
        spec.setInteger("Count", count);
        spec.setInteger("Damage", 0);
        spec.setCompoundTag("tag", new NBTTagCompound());
        return spec;
    }

    private static NBTTagCompound entryNbt(int weight, Integer id) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setInteger("weight", weight);
        if (id != null) {
            entry.setInteger("ID", id);
        }
        return entry;
    }

    private static NBTTagCompound docOf(NBTTagCompound... entries) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound entry : entries) {
            list.appendTag(entry);
        }
        NBTTagCompound doc = new NBTTagCompound();
        doc.setTag("rewards", list);
        return doc;
    }

    private static LootEntry entryWithItem(int weight, String itemId) {
        LootEntry entry = new LootEntry();
        entry.weight = weight;
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        entry.items.add(spec);
        return entry;
    }

    @Test
    public void entryWeightClampsToAtLeastOne() {
        LootEntry entry = new LootEntry();
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("weight", 0);
        entry.readFromNBT(nbt);
        assertEquals(1, entry.weight);

        nbt.setInteger("weight", -5);
        entry.readFromNBT(nbt);
        assertEquals(1, entry.weight);

        entry.readFromNBT(new NBTTagCompound());
        assertEquals(1, entry.weight);
    }

    @Test
    public void entryRoundTripPreservesWeightAndItems() {
        ItemTypeSpec first = new ItemTypeSpec();
        first.itemId = "minecraft:stone";
        first.amount = 3;
        first.meta = 1;
        first.oreDict = "stone";
        first.tags = new NBTTagCompound();
        ItemTypeSpec second = new ItemTypeSpec();
        second.itemId = "minecraft:iron_ingot";
        second.amount = 5;

        LootEntry entry = new LootEntry();
        entry.weight = 7;
        entry.items.add(first);
        entry.items.add(second);

        NBTTagCompound nbt = entry.writeToNBT(new NBTTagCompound());
        LootEntry copy = new LootEntry();
        copy.readFromNBT(nbt);

        assertEquals(7, copy.weight);
        assertEquals(2, copy.items.size());
        assertEquals("minecraft:stone", copy.items.get(0).itemId);
        assertEquals(3, copy.items.get(0).amount);
        assertEquals(1, copy.items.get(0).meta);
        assertEquals("stone", copy.items.get(0).oreDict);
        assertEquals("minecraft:iron_ingot", copy.items.get(1).itemId);
        assertEquals(5, copy.items.get(1).amount);
    }

    @Test
    public void entryWithoutItemsIsEmpty() {
        LootEntry entry = new LootEntry();
        entry.readFromNBT(new NBTTagCompound());
        assertTrue(entry.items.isEmpty());
        assertEquals(1, entry.weight);
    }

    @Test
    public void entrySkipsNonCompoundListElements() {
        NBTTagCompound nbt = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagString("not a compound"));
        nbt.setTag("items", list);
        nbt.setInteger("weight", 2);

        LootEntry entry = new LootEntry();
        entry.readFromNBT(nbt);

        assertEquals(2, entry.weight);
        assertTrue(entry.items.isEmpty());
    }

    @Test
    public void entryReadsHandBuiltItemSpecs() {
        NBTTagList list = new NBTTagList();
        list.appendTag(specNbt("minecraft:stone", 3));
        list.appendTag(specNbt("minecraft:dirt", 1));
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("items", list);
        nbt.setInteger("weight", 4);

        LootEntry entry = new LootEntry();
        entry.readFromNBT(nbt);

        assertEquals(4, entry.weight);
        assertEquals(2, entry.items.size());
        assertEquals("minecraft:stone", entry.items.get(0).itemId);
        assertEquals(3, entry.items.get(0).amount);
        assertEquals("minecraft:dirt", entry.items.get(1).itemId);
    }

    @Test
    public void groupRoundTripPreservesIdsNameAndWeight() {
        LootGroup group = new LootGroup();
        group.name = "Chest";
        group.weight = 5;
        LootEntry first = new LootEntry();
        first.weight = 2;
        LootEntry second = new LootEntry();
        second.weight = 9;
        group.add(3, first);
        group.add(7, second);

        LootGroup copy = new LootGroup();
        copy.readFromNBT(group.writeToNBT(new NBTTagCompound()));

        assertEquals("Chest", copy.name);
        assertEquals(5, copy.weight);
        assertEquals(2, copy.size());
        assertEquals(2, copy.getValue(3).weight);
        assertEquals(9, copy.getValue(7).weight);
    }

    @Test
    public void groupEntryWithoutIdIsAppendedWithFreshId() {
        LootGroup group = new LootGroup();
        group.readFromNBT(docOf(entryNbt(4, 5), entryNbt(6, null)));

        assertEquals(2, group.size());
        assertEquals(4, group.getValue(5).weight);

        boolean appended = false;
        for (DBEntry<LootEntry> entry : group.getEntries()) {
            if (entry.getID() != 5 && entry.getValue().weight == 6) {
                appended = true;
            }
        }
        assertTrue(appended, "the id-less entry must exist under a fresh, non-colliding id");
    }

    @Test
    public void groupDuplicateIdIsSkipped() {
        LootGroup group = new LootGroup();
        group.readFromNBT(docOf(entryNbt(4, 2), entryNbt(8, 2)));

        assertEquals(1, group.size());
        assertEquals(4, group.getValue(2).weight, "the first entry wins; the duplicate is skipped");
    }

    @Test
    public void groupDefaultsWhenAbsentAndWeightClamps() {
        LootGroup group = new LootGroup();
        group.readFromNBT(new NBTTagCompound());
        assertEquals("Loot Group", group.name);
        assertEquals(1, group.weight);
        assertEquals(0, group.size());

        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("weight", 0);
        LootGroup clamped = new LootGroup();
        clamped.readFromNBT(nbt);
        assertEquals(1, clamped.weight);
    }

    @Test
    public void groupTotalWeightSumsEntries() {
        LootGroup group = new LootGroup();
        LootEntry first = new LootEntry();
        first.weight = 2;
        LootEntry second = new LootEntry();
        second.weight = 3;
        group.add(0, first);
        group.add(1, second);
        assertEquals(5, group.getTotalWeight());
    }

    @Test
    public void groupRandomRewardRollZeroPicksFirstEvenWithZeroWeight() {
        LootGroup group = new LootGroup();
        group.add(0, entryWithItem(0, "zero"));
        group.add(1, entryWithItem(4, "four"));

        assertEquals("zero", group.getRandomReward(0f).get(0).itemId);
        assertSame(group.getValue(0).items, group.getRandomReward(0f),
                "the live item list of the winning entry must be returned");
    }

    @Test
    public void groupRandomRewardCanLandOnSecondEntry() {
        LootGroup group = new LootGroup();
        group.add(0, entryWithItem(1, "first"));
        group.add(1, entryWithItem(3, "second"));

        // total = 4; roll 0.75 -> threshold 3.0 of the running sum (1, 4) -> second entry
        assertEquals("second", group.getRandomReward(0.75f).get(0).itemId);
    }

    @Test
    public void groupRandomRewardOnEmptyGroupIsEmpty() {
        assertTrue(new LootGroup().getRandomReward(0.5f).isEmpty());
    }

    @Test
    void readingAGroupWithoutNameRestoresTheDefaultName() {
        LootGroup group = new LootGroup();
        group.name = "custom";
        NBTTagCompound empty = new NBTTagCompound();
        NBTTagList rewards = new NBTTagList();
        empty.setTag("rewards", rewards);

        group.readFromNBT(empty);

        assertEquals("Loot Group", group.name);
    }
}
