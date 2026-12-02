package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCrafting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Crafting task configuration plus the pure value rules upstream applies in
 * {@code detect} and {@code onItemInternal}.
 *
 * <p>The craft / smelt / anvil event handlers and the statistics lookup are not wired up yet:
 * this class only persists the editor-facing settings, the per-player per-item counts and the
 * value-only checks (spec matching, completion check, which counter a crafted item belongs to).
 * Resolving {@link ItemTypeSpec#itemId} against the item registry, the ore dictionary lookup,
 * deciding whether the target item is damageable and granting completion all need live game
 * objects and are out of scope.
 */
public class TaskCrafting extends TaskProgressableBase<int[]> {

    /** Required items, one counter each, in list order. */
    public final List<ItemTypeSpec> requiredItems = new ArrayList<>();

    /**
     * Field defaults, identical to upstream's declarations (TaskCrafting.java:45-50):
     * {@code partialMatch}, {@code ignoreNBT}, {@code allowSmelt} and {@code allowCraft} start
     * {@code true}, {@code allowAnvil} and {@code allowCraftedFromStatistics} start {@code false}.
     *
     * <p>These two flags are read <em>unconditionally</em> by {@link #readFromNBT}, whose
     * absent-key default is {@code false}, so reading an empty compound yields
     * {@code partialMatch == false} and {@code ignoreNBT == false}. Upstream behaves the same way
     * (TaskCrafting.java:54-55); only {@code new TaskCrafting()} has the {@code true} defaults.
     */
    public boolean partialMatch = true;

    /** See {@link #partialMatch}: declared {@code true}, reads back {@code false} from an empty compound. */
    public boolean ignoreNBT = true;

    /**
     * The four {@code allow*} flags are read <em>conditionally</em>: an absent key keeps the
     * current value, so a task read from an empty compound keeps {@code allowSmelt == true} and
     * {@code allowCraft == true}. See {@link #readFromNBT}.
     */
    public boolean allowAnvil = false;

    /** See {@link #allowAnvil}: declared {@code true}, and an absent key keeps it {@code true}. */
    public boolean allowSmelt = true;

    /** See {@link #allowAnvil}: declared {@code true}, and an absent key keeps it {@code true}. */
    public boolean allowCraft = true;

    /** See {@link #allowAnvil}: declared {@code false}, and an absent key keeps it {@code false}. */
    public boolean allowCraftedFromStatistics = false;

    /**
     * Replaces every field: {@code requiredItems} is cleared and rebuilt.
     *
     * <p><b>Two different boolean reading rules, both taken from upstream
     * (TaskCrafting.java:54-60) and unlike {@link TaskRetrieval}, which reads all of its flags
     * unconditionally:</b>
     * <ul>
     *   <li>{@code partialMatch} and {@code ignoreNBT} are read unconditionally. An absent key
     *       yields {@code false}, exactly like upstream's {@code getBoolean} default, so an
     *       empty compound reads back with both {@code false} although their field defaults
     *       are {@code true}.</li>
     *   <li>{@code allowCraft}, {@code allowCraftedFromStatistics}, {@code allowSmelt} and
     *       {@code allowAnvil} are read only when the key is present (upstream:
     *       {@code if (nbt.hasKey(key)) flag = nbt.getBoolean(key)}). An absent key keeps the
     *       current value, which for a freshly constructed task is the field default. A freshly
     *       created task and a task read from an empty compound therefore <em>agree</em> on these
     *       four flags.</li>
     * </ul>
     * In both cases "present" and "boolean" are two different things: a present key that is not
     * a byte tag reads as {@code false} rather than keeping the old value, because upstream's
     * {@code getBoolean} would return {@code false} there. MITE's {@code getBoolean} throws on
     * a tag that is neither a byte tag nor absent, so the tag id is checked first.
     *
     * <p>{@code requiredItems} is read through {@link NbtCompat#getListOrEmpty}; only compound
     * elements (id 10) become specs, anything else is skipped. Each spec is read with
     * {@link ItemTypeSpec#readFromNBT}.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        partialMatch = readBooleanOrFalse(nbt, "partialMatch");
        ignoreNBT = readBooleanOrFalse(nbt, "ignoreNBT");
        allowCraft = readBooleanIfPresent(nbt, "allowCraft", allowCraft);
        allowCraftedFromStatistics = readBooleanIfPresent(nbt, "allowCraftedFromStatistics", allowCraftedFromStatistics);
        allowSmelt = readBooleanIfPresent(nbt, "allowSmelt", allowSmelt);
        allowAnvil = readBooleanIfPresent(nbt, "allowAnvil", allowAnvil);
        requiredItems.clear();
        NBTTagList itemList = NbtCompat.getListOrEmpty(nbt, "requiredItems");
        for (NBTBase element : NbtCompat.elements(itemList)) {
            if (element.getId() != 10) {
                continue;
            }
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.readFromNBT((NBTTagCompound) element);
            requiredItems.add(spec);
        }
    }

    private static boolean readBooleanOrFalse(NBTTagCompound nbt, String key) {
        return NbtCompat.getTagId(nbt, key) == 1 && nbt.getBoolean(key);
    }

    private static boolean readBooleanIfPresent(NBTTagCompound nbt, String key, boolean fallback) {
        return nbt.hasKey(key) ? readBooleanOrFalse(nbt, key) : fallback;
    }

    /**
     * Writes the six flags and {@code requiredItems} as a list of one compound per spec, all
     * unconditionally, so the compound keeps a stable shape even when there are no specs.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("partialMatch", partialMatch);
        nbt.setBoolean("ignoreNBT", ignoreNBT);
        nbt.setBoolean("allowCraft", allowCraft);
        nbt.setBoolean("allowCraftedFromStatistics", allowCraftedFromStatistics);
        nbt.setBoolean("allowSmelt", allowSmelt);
        nbt.setBoolean("allowAnvil", allowAnvil);
        NBTTagList itemList = new NBTTagList();
        for (ItemTypeSpec spec : requiredItems) {
            itemList.appendTag(spec.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("requiredItems", itemList);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskCrafting.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.crafting";
    }

    /**
     * Returns a copy of the recorded per-spec item counts of {@code uuid}; the array length always
     * equals {@code requiredItems.size()}. A {@code null} uuid, a player without a record, or a
     * record whose length no longer matches the spec list yields a fresh all-zero array, as
     * upstream does (TaskCrafting.java:114-117). A copy is returned so the caller cannot mutate
     * stored state through it.
     */
    @Override
    public int[] getUsersProgress(UUID uuid) {
        int[] progress = uuid == null ? null : userProgress.get(uuid);
        if (progress == null || progress.length != requiredItems.size()) {
            return new int[requiredItems.size()];
        }
        return Arrays.copyOf(progress, progress.length);
    }

    /**
     * Two shapes, both ending in an array of length {@code requiredItems.size()}:
     * <ul>
     *   <li>Legacy: {@code data} is a list (id 9), the shape upstream
     *       {@code readUserProgressFromNBT} handles first (TaskCrafting.java:122-134). Each
     *       numeric element is read with {@link NbtNumbers#readAsInt}; a non-numeric or missing
     *       element counts as {@code 0}, whereas upstream would throw a
     *       {@code ClassCastException} on a non-primitive element.</li>
     *   <li>Current: {@code data} is an int array (id 11), read with {@code getIntArray}
     *       (TaskCrafting.java:135-138).</li>
     * </ul>
     * Only {@code min(data, specs)} values are copied; the remaining slots stay {@code 0}. A
     * {@code data} key of any other tag type (or absent) yields all zeroes: MITE's
     * {@code getIntArray} / {@code getTagList} throw {@code ReportedException} on a type mismatch,
     * so the tag id is checked before either is called.
     */
    @Override
    public int[] readUserProgressFromNBT(NBTTagCompound nbt) {
        int[] progress = new int[requiredItems.size()];
        int dataId = NbtCompat.getTagId(nbt, "data");
        if (dataId == 9) {
            List<NBTBase> elements = NbtCompat.elements(nbt.getTagList("data"));
            for (int i = 0; i < progress.length && i < elements.size(); i++) {
                NBTBase element = elements.get(i);
                progress[i] = NbtNumbers.isNumeric(element) ? NbtNumbers.readAsInt(element) : 0;
            }
            return progress;
        }
        if (dataId != 11) {
            return progress;
        }
        int[] data = nbt.getIntArray("data");
        System.arraycopy(data, 0, progress, 0, Math.min(data.length, progress.length));
        return progress;
    }

    /**
     * Writes {@code progress} as the {@code data} int array. {@code null} is written as an empty
     * array and a non-null array is copied, so the stored state is never aliased by the compound.
     */
    @Override
    public void writeUserProgressToNBT(NBTTagCompound nbt, int[] progress) {
        nbt.setIntArray("data", progress == null ? new int[0] : Arrays.copyOf(progress, progress.length));
    }

    /**
     * Returns whether {@code progress} completes the task, reproducing the completion half of
     * upstream {@code detect} (TaskCrafting.java:155-181): {@code completed} starts {@code true}
     * and is cleared by every spec with {@code progress[i] < amount}; the task is marked complete
     * only when it is still {@code true} after the loop. An empty spec list is therefore satisfied,
     * because the initial value is {@code true} and the loop does not run. There is no
     * "any one item" mode here, unlike {@link TaskRetrieval#requireOnlyOneItem}.
     *
     * <p>{@code progress == null} or a length other than {@code requiredItems.size()} is never
     * satisfied.
     */
    public boolean isSatisfied(int[] progress) {
        if (progress == null || progress.length != requiredItems.size()) {
            return false;
        }
        boolean complete = true;
        for (int i = 0; i < requiredItems.size(); i++) {
            complete &= progress[i] >= requiredItems.get(i).amount;
            if (!complete) {
                break;
            }
        }
        return complete;
    }

    /**
     * Returns whether a candidate item matches the required item at {@code index}, reproducing the
     * condition upstream applies to every spec in {@code onItemInternal} (TaskCrafting.java:223-229):
     * {@code StackMatch(baseStack, stack, !ignoreNBT, partialMatch) || OreDictionaryMatch(ore, tags, stack, !ignoreNBT, partialMatch)}.
     * The two branches are alternatives joined by an <em>or</em>: the ore branch is evaluated first
     * and the id/meta branch second, and either one accepting the candidate is enough.
     *
     * <p>The two upstream calls differ only in which spec fields they read: {@code StackMatch}
     * uses the base stack (id + damage + tags), {@code OreDictionaryMatch} uses the ore entry and
     * tags. A spec that declares an ore entry is matched by <em>either</em> branch: a candidate
     * outside the ore entry can still be accepted through the id/meta branch, and a candidate
     * whose id or meta differs can still be accepted through the ore branch. A spec without an
     * ore entry can never satisfy the ore branch, so for such a spec this reduces to the id/meta
     * branch alone. An out-of-range index matches nothing.
     *
     * <p>Upstream {@code detect} (TaskCrafting.java:148-187) performs no item matching at all;
     * it only tops the counters up from the craft statistics and runs the completion check in
     * {@link #isSatisfied}.
     *
     * @param index position in {@link #requiredItems}
     * @param itemId registry name of the candidate item; {@code null} never matches the id branch
     * @param itemMeta item damage of the candidate item
     * @param damageable whether the <em>target</em> item named by {@link ItemTypeSpec#itemId} is
     *                  damageable, i.e. {@code Item.isDamageable()} of that item
     * @param oreDictMatch whether the caller found the candidate item in {@link ItemTypeSpec#oreDict}
     * @param tags NBT of the candidate item, or {@code null} for none
     */
    public boolean matchesRequired(int index, String itemId, int itemMeta, boolean damageable, boolean oreDictMatch, NBTTagCompound tags) {
        if (index < 0 || index >= requiredItems.size()) {
            return false;
        }
        ItemTypeSpec spec = requiredItems.get(index);
        return (spec.hasOreDict() && spec.matchesOreDict(oreDictMatch, ignoreNBT, partialMatch, tags))
            || spec.matches(itemId, itemMeta, damageable, ignoreNBT, partialMatch, tags);
    }

    /**
     * Returns the index of the first spec that the candidate item both matches and has not yet
     * been filled, i.e. the first {@code i} with {@code progress[i] < amount} and
     * {@link #matchesRequired} true; {@code -1} when there is none.
     *
     * <p>Upstream {@code onItemInternal} (TaskCrafting.java:219-245) walks the specs in order
     * and, for each one the candidate matches, tops up every player whose counter is still below
     * {@code stackSize}, capped at {@code stackSize}. A full spec therefore receives nothing, but
     * upstream still iterates it and still reaches the later specs. This method answers "which
     * open counter does this item count towards" by returning the first such index instead; the
     * skip rule is upstream's: a full spec is skipped even when it matches, and a later spec
     * that is still open can be returned.
     *
     * <p>{@code progress == null}, an array whose length differs from {@code requiredItems.size()}
     * or an empty spec list returns {@code -1}.
     */
    public int firstUnfilledMatchingIndex(String itemId, int itemMeta, boolean damageable, boolean oreDictMatch, NBTTagCompound tags, int[] progress) {
        if (progress == null || progress.length != requiredItems.size()) {
            return -1;
        }
        for (int i = 0; i < requiredItems.size(); i++) {
            if (progress[i] >= requiredItems.get(i).amount) {
                continue;
            }
            if (matchesRequired(i, itemId, itemMeta, damageable, oreDictMatch, tags)) {
                return i;
            }
        }
        return -1;
    }
}
