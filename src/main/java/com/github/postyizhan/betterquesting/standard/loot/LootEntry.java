package com.github.postyizhan.betterquesting.standard.loot;

import java.util.ArrayList;
import java.util.List;

import com.github.postyizhan.betterquesting.api.storage.INBTSaveLoad;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * A single weighted reward entry inside a {@link LootGroup}.
 *
 * <p>Ported from upstream {@code bq_standard.rewards.loot.LootGroup.LootEntry}.
 * Upstream stores a list of {@code BigItemStack} objects; this port stores a
 * list of {@link ItemTypeSpec} instead, because this repository has no
 * {@code BigItemStack} type. The serialized element shape is therefore
 * {@code ItemTypeSpec}'s key set ({@code id}/{@code Count}/{@code Damage}/
 * {@code OreDict}/{@code tag}), which is a documented divergence from
 * upstream's exact JSON-to-stack conversion.</p>
 *
 * <p>NBT layout:</p>
 * <ul>
 *   <li>{@code weight} (numeric) — selection weight, clamped to at least 1 on read.</li>
 *   <li>{@code items} (list of compounds) — the item specifications awarded by this entry.</li>
 * </ul>
 */
public class LootEntry implements INBTSaveLoad<NBTTagCompound> {

    /** The relative probability of this entry being selected by its parent group. */
    public int weight = 1;

    /** The item specifications awarded when this entry wins a roll. */
    public final List<ItemTypeSpec> items = new ArrayList<>();

    /**
     * Writes this entry to the given compound under the {@code weight} and
     * {@code items} keys.
     *
     * @param nbt the compound to write into
     * @return the same compound, for chaining
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("weight", this.weight);
        NBTTagList itemList = new NBTTagList();
        for (ItemTypeSpec spec : this.items) {
            itemList.appendTag(spec.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("items", itemList);
        return nbt;
    }

    /**
     * Reads this entry from the given compound.
     *
     * <p>The {@code weight} value is read defensively: only numeric tags
     * (byte, short, int, long, float, double) are consulted, and a missing or
     * wrong-typed weight counts as {@code 0} (which then clamps to {@code 1}).
     * {@code getInteger} is never called on an unverified tag, because it
     * throws on byte/short tags in this environment.</p>
     *
     * <p>Each element of the {@code items} list must be a compound; non-compound
     * elements are skipped. Because {@link ItemTypeSpec#readFromNBT} retains the
     * nested {@code tag} compound by reference (see its javadoc), a defensive
     * copy of each element is passed so the spec never aliases the input NBT.</p>
     *
     * @param nbt the compound to read from
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.weight = Math.max(1, readNumeric(nbt, "weight"));
        this.items.clear();
        NBTTagList itemList = NbtCompat.getListOrEmpty(nbt, "items");
        for (int i = 0; i < itemList.tagCount(); i++) {
            NBTTagCompound element = NbtCompat.getCompoundAt(itemList, i);
            if (element == null) {
                continue;
            }
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.readFromNBT((NBTTagCompound) element.copy());
            this.items.add(spec);
        }
    }

    /**
     * Reads an int from a numeric tag under the given key, returning {@code 0}
     * when the tag is absent or not one of the numeric tag types (ids 1 through 6).
     *
     * @param nbt the compound to read from
     * @param key the key to look up
     * @return the numeric value, or {@code 0} for absent or non-numeric tags
     */
    private static int readNumeric(NBTTagCompound nbt, String key) {
        int tagId = NbtCompat.getTagId(nbt, key);
        if (tagId < 1 || tagId > 6) {
            return 0;
        }
        return NbtNumbers.readAsInt(nbt.getTag(key));
    }
}
