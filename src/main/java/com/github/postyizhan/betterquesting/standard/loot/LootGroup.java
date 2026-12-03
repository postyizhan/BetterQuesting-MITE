package com.github.postyizhan.betterquesting.standard.loot;

import java.util.ArrayList;
import java.util.List;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;

import com.github.postyizhan.betterquesting.api.storage.INBTSaveLoad;
import com.github.postyizhan.betterquesting.api.storage.SimpleDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.questing.loot.WeightedSelector;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * A named, weighted collection of {@link LootEntry} objects, ported from
 * upstream {@code bq_standard.rewards.loot.LootGroup}.
 *
 * <p>Entries are stored in a {@link SimpleDatabase} keyed by non-negative ids.
 * NBT layout:</p>
 * <ul>
 *   <li>{@code name} (string) — display name.</li>
 *   <li>{@code weight} (numeric) — selection weight against sibling groups.</li>
 *   <li>{@code rewards} (list of compounds) — the entries, each carrying its
 *       own NBT plus an {@code ID} integer.</li>
 * </ul>
 */
public class LootGroup extends SimpleDatabase<LootEntry> implements INBTSaveLoad<NBTTagCompound> {

    /** The display name of this group. */
    public String name = "Loot Group";

    /** The relative probability of this group being selected by its parent registry. */
    public int weight = 1;

    /**
     * Returns the sum of all entry weights in ascending id order.
     *
     * @return the total weight of all entries in this group
     */
    public int getTotalWeight() {
        int total = 0;
        for (DBEntry<LootEntry> entry : getEntries()) {
            total += entry.getValue().weight;
        }
        return total;
    }

    /**
     * Selects one entry using the shared {@link WeightedSelector} and returns
     * the live item list of the winning entry, matching upstream's
     * {@code return entry.getValue().items}.
     *
     * <p>Candidates are built from {@link #getEntries()} preserving id order,
     * so a roll of {@code 0} always resolves to the first entry, even when
     * that entry has weight {@code 0}.</p>
     *
     * @param roll a uniform random value in {@code [0, 1)}, as produced by
     *             {@code random.nextFloat()}
     * @return the winning entry's live item list, or {@code List.of()} when
     *         nothing is selected (for example, an empty group)
     */
    public List<ItemTypeSpec> getRandomReward(float roll) {
        List<WeightedSelector.Candidate<LootEntry>> candidates = new ArrayList<>();
        for (DBEntry<LootEntry> entry : getEntries()) {
            LootEntry value = entry.getValue();
            candidates.add(new WeightedSelector.Candidate<>(value, value.weight));
        }
        int index = WeightedSelector.selectIndex(candidates, roll);
        if (index < 0) {
            return List.of();
        }
        return candidates.get(index).value().items;
    }

    /**
     * Writes this group to the given compound under the {@code name},
     * {@code weight}, and {@code rewards} keys. Each entry compound carries
     * its database id under the {@code ID} key.
     *
     * @param nbt the compound to write into
     * @return the same compound, for chaining
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("name", this.name);
        nbt.setInteger("weight", this.weight);
        NBTTagList rewardList = new NBTTagList();
        for (DBEntry<LootEntry> entry : getEntries()) {
            NBTTagCompound element = entry.getValue().writeToNBT(new NBTTagCompound());
            element.setInteger("ID", entry.getID());
            rewardList.appendTag(element);
        }
        nbt.setTag("rewards", rewardList);
        return nbt;
    }

    /**
     * Reads this group from the given compound, replacing any previous content.
     *
     * <p>Behavior notes:</p>
     * <ul>
     *   <li>The {@code name} is only read when the tag is a string (tag id 8);
     *       otherwise the default {@code "Loot Group"} is kept. Upstream would
     *       read an empty string for an absent name; this port fails safe to
     *       the default instead — a documented divergence.</li>
     *   <li>The {@code weight} is clamped to at least {@code 1}; a missing or
     *       wrong-typed weight counts as {@code 0} and therefore clamps to
     *       {@code 1}. {@code getInteger} is never called on an unverified tag.</li>
     *   <li>Entries with a valid non-negative numeric {@code ID} are added
     *       under that id unless the id is already occupied, in which case the
     *       duplicate is <em>skipped</em> — upstream would throw on duplicates;
     *       skipping is a documented divergence.</li>
     *   <li>Entries with a missing or non-numeric {@code ID} are queued and
     *       appended with {@link #nextID()} in document order afterwards.</li>
     *   <li>Non-compound elements in the {@code rewards} list are skipped.</li>
     * </ul>
     *
     * @param nbt the compound to read from
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        reset();
        this.name = "Loot Group";
        if (NbtCompat.getTagId(nbt, "name") == 8) {
            this.name = nbt.getString("name");
        }
        this.weight = Math.max(1, readNumeric(nbt, "weight"));
        NBTTagList rewardList = NbtCompat.getListOrEmpty(nbt, "rewards");
        List<LootEntry> pending = new ArrayList<>();
        for (int i = 0; i < rewardList.tagCount(); i++) {
            NBTTagCompound element = NbtCompat.getCompoundAt(rewardList, i);
            if (element == null) {
                continue;
            }
            LootEntry entry = new LootEntry();
            entry.readFromNBT(element);
            int idTagId = NbtCompat.getTagId(element, "ID");
            int id = (idTagId >= 1 && idTagId <= 6) ? NbtNumbers.readAsInt(element.getTag("ID")) : -1;
            if (id >= 0) {
                if (getValue(id) == null) {
                    add(id, entry);
                }
            } else {
                pending.add(entry);
            }
        }
        for (LootEntry entry : pending) {
            add(nextID(), entry);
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
