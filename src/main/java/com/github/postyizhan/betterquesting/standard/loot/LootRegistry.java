package com.github.postyizhan.betterquesting.standard.loot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;

import com.github.postyizhan.betterquesting.api.storage.INBTPartial;
import com.github.postyizhan.betterquesting.api.storage.SimpleDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * A database of {@link LootGroup} objects with weighted group selection,
 * ported from upstream {@code bq_standard.rewards.loot.LootRegistry}.
 *
 * <p>NBT layout: a single {@code groups} list of compounds, each carrying a
 * group's NBT plus an {@code ID} integer. Partial writes are supported via
 * {@link INBTPartial}: a non-null subset restricts the output to those ids,
 * while a {@code null} subset writes every group.</p>
 */
public class LootRegistry extends SimpleDatabase<LootGroup> implements INBTPartial<NBTTagCompound, Integer> {

    /**
     * Returns the sum of all group weights in ascending id order.
     *
     * @return the total weight of all groups in this registry
     */
    public int getTotalWeight() {
        int total = 0;
        for (DBEntry<LootGroup> entry : getEntries()) {
            total += entry.getValue().weight;
        }
        return total;
    }

    /**
     * Selects a group using upstream's rarity-biased formula, with the random
     * value supplied by the caller instead of an internal {@code Random}.
     *
     * <p>With {@code total} the registry's total weight, the threshold is
     * {@code r = roll * total / 4F + weight * total * 0.75F}. Entries are
     * sorted by group weight ascending (stable sort); a running sum is taken
     * over that order and the first group whose running sum is greater than
     * or equal to {@code r} wins. Returns {@code null} when the total weight
     * is not positive, or when no group satisfies the threshold.</p>
     *
     * @param weight the rarity in {@code [0, 1]}, as documented upstream; higher
     *               values bias selection towards heavier groups
     * @param roll   a uniform random value in {@code [0, 1)}, as produced by
     *               {@code random.nextFloat()}
     * @return the selected group, or {@code null} when nothing can be selected
     */
    public LootGroup getWeightedGroup(float weight, float roll) {
        int total = getTotalWeight();
        if (total <= 0) {
            return null;
        }
        float r = roll * (float) total / 4F + weight * (float) total * 0.75F;
        List<DBEntry<LootGroup>> sorted = new ArrayList<>(getEntries());
        sorted.sort(Comparator.comparingInt(entry -> entry.getValue().weight));
        int cnt = 0;
        for (DBEntry<LootGroup> entry : sorted) {
            cnt += entry.getValue().weight;
            if ((float) cnt >= r) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Creates a new, empty group and registers it under the given id when the
     * id is non-negative. When the id is negative the group is created but not
     * registered, allowing the caller to assign a fresh id later.
     *
     * @param id the id to register the group under, or a negative value to
     *           create an unregistered group
     * @return the newly created group
     */
    public synchronized LootGroup createNew(int id) {
        LootGroup group = new LootGroup();
        if (id >= 0) {
            add(id, group);
        }
        return group;
    }

    /**
     * Writes groups to the given compound under the {@code groups} key.
     * When {@code subset} is non-null, only groups whose ids appear in the
     * subset are written; a {@code null} subset writes every group. Each
     * group compound carries its database id under the {@code ID} key.
     *
     * @param nbt    the compound to write into
     * @param subset the ids to write, or {@code null} for all groups
     * @return the same compound, for chaining
     */
    @Override
    public synchronized NBTTagCompound writeToNBT(NBTTagCompound nbt, List<Integer> subset) {
        NBTTagList groupList = new NBTTagList();
        for (DBEntry<LootGroup> entry : getEntries()) {
            if (subset != null && !subset.contains(entry.getID())) {
                continue;
            }
            NBTTagCompound element = entry.getValue().writeToNBT(new NBTTagCompound());
            element.setInteger("ID", entry.getID());
            groupList.appendTag(element);
        }
        nbt.setTag("groups", groupList);
        return nbt;
    }

    /**
     * Reads groups from the given compound's {@code groups} list.
     *
     * <p>Behavior notes:</p>
     * <ul>
     *   <li>When {@code merge} is {@code false} the registry is reset first
     *       (replace semantics); when {@code true} existing groups are kept
     *       (merge semantics).</li>
     *   <li>Compounds with a valid non-negative numeric {@code ID} are read
     *       into the group with that id, creating it when absent and updating
     *       it in place when present (upstream behaviour). Two compounds with
     *       the same id in one list therefore update the same group in document
     *       order, the last one winning.</li>
     *   <li>Compounds with a missing or non-numeric {@code ID} create an
     *       unregistered group and are appended with {@link #nextID()} in
     *       document order afterwards.</li>
     *   <li>Non-compound elements in the list are skipped.</li>
     * </ul>
     *
     * @param nbt   the compound to read from
     * @param merge {@code true} to keep existing groups, {@code false} to replace
     */
    @Override
    public synchronized void readFromNBT(NBTTagCompound nbt, boolean merge) {
        if (!merge) {
            reset();
        }
        NBTTagList groupList = NbtCompat.getListOrEmpty(nbt, "groups");
        List<LootGroup> pending = new ArrayList<>();
        for (int i = 0; i < groupList.tagCount(); i++) {
            NBTTagCompound element = NbtCompat.getCompoundAt(groupList, i);
            if (element == null) {
                continue;
            }
            int idTagId = NbtCompat.getTagId(element, "ID");
            int id = (idTagId >= 1 && idTagId <= 6) ? NbtNumbers.readAsInt(element.getTag("ID")) : -1;
            if (id >= 0) {
                LootGroup group = getValue(id);
                if (group == null) {
                    group = createNew(id);
                }
                group.readFromNBT(element);
            } else {
                LootGroup group = createNew(-1);
                group.readFromNBT(element);
                pending.add(group);
            }
        }
        for (LootGroup group : pending) {
            add(nextID(), group);
        }
    }
}
