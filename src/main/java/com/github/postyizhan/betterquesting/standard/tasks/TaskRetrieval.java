package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskRetrieval;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Retrieval task configuration plus the pure value rules upstream applies in
 * {@code detect}, {@code submitItem} and {@code retrieveItems}.
 *
 * <p>Callers resolve item registry IDs and provide stack metadata. The task owns matching,
 * per-player counters and completion.
 */
public class TaskRetrieval extends TaskProgressableBase<int[]> {

    /** Required items, one counter each, in list order. */
    public final List<ItemTypeSpec> requiredItems = new ArrayList<>();

    /**
     * Field defaults, identical to upstream's declarations (TaskRetrieval.java:46-47):
     * {@code partialMatch} and {@code ignoreNBT} start {@code true}, the other four flags start
     * {@code false}.
     *
     * <p><b>A freshly created task and a task read from an empty compound differ.</b>
     * {@link #readFromNBT} uses {@code getBoolean} for all six flags, whose absent-key default is
     * {@code false}, so reading an empty compound (or any compound that omits a flag) yields
     * {@code partialMatch == false} and {@code ignoreNBT == false}. Upstream behaves the same way
     * (TaskRetrieval.java:73-78); only {@code new TaskRetrieval()} has the {@code true} defaults.
     */
    public boolean partialMatch = true;

    /** See {@link #partialMatch}: declared {@code true}, reads back {@code false} from an empty compound. */
    public boolean ignoreNBT = true;

    public boolean consume = false;
    public boolean groupDetect = false;
    public boolean autoConsume = false;

    /**
     * When {@code true}, the task is complete once <em>any</em> required item reached its amount;
     * when {@code false}, every required item must. See {@link #isSatisfied}.
     */
    public boolean requireOnlyOneItem = false;

    /**
     * Replaces every field: {@code requiredItems} is cleared and rebuilt, the six flags are read
     * with {@code getBoolean}.
     *
     * <p>{@code requiredItems} is read through {@link NbtCompat#getListOrEmpty}; only compound
     * elements (id 10) become specs, anything else is skipped. Each spec is read with
     * {@link ItemTypeSpec#readFromNBT}.
     *
     * <p>Booleans: an absent key yields {@code false}, exactly like upstream's {@code
     * getBoolean} default, so an empty compound reads back with all six flags {@code false},
     * including {@link #partialMatch} and {@link #ignoreNBT} whose field defaults are {@code true}.
     * MITE's {@code getBoolean} throws on a tag that is neither a byte tag nor absent, so the tag
     * id is checked first and a wrongly typed key reads as {@code false}.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        partialMatch = readBooleanOrFalse(nbt, "partialMatch");
        ignoreNBT = readBooleanOrFalse(nbt, "ignoreNBT");
        consume = readBooleanOrFalse(nbt, "consume");
        groupDetect = readBooleanOrFalse(nbt, "groupDetect");
        autoConsume = readBooleanOrFalse(nbt, "autoConsume");
        requireOnlyOneItem = readBooleanOrFalse(nbt, "requireOnlyOneItem");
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

    /**
     * Writes {@code requiredItems} as a list of one compound per spec, always, even when there are
     * none, followed by the six flags, all unconditionally, so the compound keeps a stable shape.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList itemList = new NBTTagList();
        for (ItemTypeSpec spec : requiredItems) {
            itemList.appendTag(spec.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("requiredItems", itemList);
        nbt.setBoolean("partialMatch", partialMatch);
        nbt.setBoolean("ignoreNBT", ignoreNBT);
        nbt.setBoolean("consume", consume);
        nbt.setBoolean("groupDetect", groupDetect);
        nbt.setBoolean("autoConsume", autoConsume);
        nbt.setBoolean("requireOnlyOneItem", requireOnlyOneItem);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskRetrieval.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.retrieval";
    }

    /**
     * Returns a copy of the recorded per-spec item counts of {@code uuid}; the array length always
     * equals {@code requiredItems.size()}. A {@code null} uuid, a player without a record, or a
     * record whose length no longer matches the spec list yields a fresh all-zero array, as
     * upstream does (TaskRetrieval.java:114-117). A copy is returned so the caller cannot mutate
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
     *       {@code readUserProgressFromNBT} handles first (TaskRetrieval.java:123-130). Each
     *       numeric element is read with {@link NbtNumbers#readAsInt}; a non-numeric or missing
     *       element counts as {@code 0}, whereas upstream would throw a
     *       {@code ClassCastException} on a non-primitive element.</li>
     *   <li>Current: {@code data} is an int array (id 11), read with {@code getIntArray}
     *       (TaskRetrieval.java:132-135).</li>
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
     * Returns whether {@code progress} completes the task, reproducing upstream
     * {@code checkAndComplete} (TaskRetrieval.java:174-188), which starts from
     * {@code complete = !requireOnlyOneItem} and then folds every spec in.
     * <ul>
     *   <li>{@code requireOnlyOneItem == false}: complete when <em>every</em> spec has
     *       {@code progress[i] >= amount}. An empty spec list is satisfied, because the initial
     *       value is {@code true} and the loop does not run.</li>
     *   <li>{@code requireOnlyOneItem == true}: complete when <em>any</em> spec has
     *       {@code progress[i] >= amount}. An empty spec list is <em>not</em> satisfied, because
     *       the initial value is {@code false} and no spec can ever flip it.</li>
     * </ul>
     * {@code progress == null} or a length other than {@code requiredItems.size()} is never
     * satisfied.
     */
    public boolean isSatisfied(int[] progress) {
        if (progress == null || progress.length != requiredItems.size()) {
            return false;
        }
        boolean complete = !requireOnlyOneItem;
        for (int i = 0; i < requiredItems.size(); i++) {
            if (requireOnlyOneItem) {
                complete |= progress[i] >= requiredItems.get(i).amount;
                if (complete) {
                    break;
                }
            } else {
                complete &= progress[i] >= requiredItems.get(i).amount;
                if (!complete) {
                    break;
                }
            }
        }
        return complete;
    }

    /**
     * Returns whether a candidate item matches the required item at {@code index}, reproducing the
     * condition upstream applies to every spec in {@code canAcceptItem} (TaskRetrieval.java:216-222)
     * and {@code Detector.run} (TaskRetrieval.java:340-346):
     * {@code StackMatch(...) || OreDictionaryMatch(...)}.
     *
     * <p>The two upstream calls differ only in which spec fields they read: {@code StackMatch}
     * uses the base stack (id + damage + tags), {@code OreDictionaryMatch} uses the ore entry and
     * tags. This method is therefore equivalent to upstream
     * {@code StackMatch(...) || OreDictionaryMatch(...)}: the ore branch is evaluated first and
     * the id/meta branch second, against the same candidate. That order is an evaluation detail
     * only; neither branch has side effects, so short-circuiting does not change the result. A
     * spec that declares an ore entry is matched by <em>either</em> branch: a candidate outside
     * the ore entry can still be accepted through the id/meta branch, and a candidate whose id
     * or meta differs can still be accepted through the ore branch. A spec without an ore entry
     * can never satisfy the ore branch, so for such a spec this reduces to the id/meta branch
     * alone. An out-of-range index matches nothing.
     *
     * <p>This deliberately differs from {@link TaskInteractItem} and {@link TaskInteractEntity},
     * where upstream (TaskInteractItem.java:150-159, TaskInteractEntity.java:156-165) uses an
     * {@code if (...) return; else if (...) return;} structure: there a spec that declares an
     * ore entry is decided by the ore check alone, and only a spec without one reaches
     * {@code StackMatch}. The two structures are not interchangeable.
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
     * <p>Upstream {@code canAcceptItem} (TaskRetrieval.java:211-224) walks the specs in order,
     * skips full ones, and returns a plain {@code boolean} on the first hit. A boolean is enough
     * to answer "may this item be handed in" but not to answer "which counter does it count
     * towards", which the submission handler needs; this method therefore returns the index of
     * that first hit instead. The skip rule is upstream's: a full spec is skipped even when a later
     * spec that is still open matches the same item.
     *
     * <p>{@code progress == null}, an array whose length differs from {@code requiredItems.size()}
     * or an empty spec list returns {@code -1}.
     */
    public int firstUnfilledMatchingIndex(String itemId, int itemMeta, boolean damageable, boolean oreDictMatch, NBTTagCompound tags, int[] progress) {
        return firstUnfilledMatchingIndex(progress,
            index -> matchesRequired(index, itemId, itemMeta, damageable, oreDictMatch, tags));
    }

    private int firstUnfilledMatchingIndex(int[] progress, IntPredicate matches) {
        if (progress == null || progress.length != requiredItems.size()) {
            return -1;
        }
        for (int i = 0; i < requiredItems.size(); i++) {
            if (progress[i] >= requiredItems.get(i).amount) {
                continue;
            }
            if (matches.test(i)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Feeds {@code available} items of one candidate stack into {@code player}'s open counters and
     * completes the task for that player when the counters are satisfied afterwards. This is the
     * single-player part of upstream {@code Detector.run} (TaskRetrieval.java:332-380): the caller
     * has already read the stack's id, damage, tags and ore dictionary membership, and this method
     * only decides how many of the items count.
     *
     * <p>Per call:
     * <ol>
     *   <li>Nothing happens for a {@code null} player, {@code available <= 0} or a player who has
     *       already completed the task.</li>
     *   <li>The specs are visited in {@link #requiredItems} order. A spec that already reached its
     *       {@code amount}, or that {@link #matchesRequired} rejects for this candidate, is left
     *       alone. An open matching spec takes {@code min(amount - progress[i], what is left of
     *       available)}, exactly upstream's {@code remCounts} rule (TaskRetrieval.java:335-370).</li>
     *   <li>One stack may therefore feed several specs: whatever an earlier spec did not need is
     *       still available to the next open matching spec, in list order, until {@code available}
     *       is used up.</li>
     * </ol>
     *
     * <p>The progress is stored through {@link #setUserProgress} only when at least one counter
     * changed, and {@link #setComplete} is called only when {@link #isSatisfied} then holds.
     *
     * <p><b>{@code consume} is not handled here.</b> Nothing is removed from any inventory. The
     * return value is the number of items that counted, and a {@code consume} caller decides on
     * its basis how many items to remove from the stack. {@link #requireOnlyOneItem} only affects
     * {@link #isSatisfied}, i.e. whether this call completes the task; it does not change the
     * order in which the counters are fed. Upstream's {@code groupDetect} / non-consume reset of
     * partially filled counters (TaskRetrieval.java:309-325) is likewise not part of this method.
     *
     * @param player the player whose counters are fed
     * @param itemId registry name of the candidate item; {@code null} never matches the id branch
     * @param itemMeta item damage of the candidate item
     * @param itemDamageable whether the <em>target</em> item named by {@link ItemTypeSpec#itemId}
     *                      is damageable, i.e. {@code Item.isDamageable()} of that item
     * @param itemOreDictMatch whether the caller found the candidate item in the spec's
     *                        {@link ItemTypeSpec#oreDict}
     * @param itemTags NBT of the candidate item, or {@code null} for none
     * @param available how many items the candidate stack holds; only this many can count
     * @return the number of items that counted, between {@code 0} and {@code available};
     *         {@code 0} means no counter changed
     */
    public int applyItem(UUID player, String itemId, int itemMeta, boolean itemDamageable,
                         boolean itemOreDictMatch, NBTTagCompound itemTags, int available) {
        return applyItem(player, available,
            index -> matchesRequired(index, itemId, itemMeta, itemDamageable, itemOreDictMatch, itemTags));
    }

    private int applyItem(UUID player, int available, IntPredicate matches) {
        if (available <= 0 || !canReceiveItems(player)) {
            return 0;
        }
        int[] progress = getUsersProgress(player);
        int left = feedOpenSpecs(progress, matches, available);
        int taken = available - left;
        if (taken > 0) {
            setUserProgress(player, progress);
            if (isSatisfied(progress)) {
                setComplete(player);
            }
        }
        return taken;
    }

    /**
     * Manual-submission entry used by the submit station: counts items from a submitted stack,
     * but only when this task is configured to {@code consume} them.
     *
     * <p>Upstream {@code TaskRetrieval.submitItem} (TaskRetrieval.java:231-249) returns the input
     * stack untouched when {@code consume} is {@code false} or the task is already complete, and
     * otherwise runs the detector and returns whatever the detector did not take. This method
     * reduces that to the count the detector took: the caller keeps the leftover
     * ({@code available - returned}) in the input slot, exactly like the tile entity does.</p>
     *
     * <p><b>Divergence:</b> upstream returns the stack object; this port returns the consumed
     * amount so the caller owns the stack (the repository has no {@code ItemStack} in its task
     * layer). Upstream also resolves {@code ParticipantInfo} and writes progress for the whole
     * party; party sharing is out of scope here and stays with the platform event layer, exactly
     * like {@link #applyItem}. A {@code null} player, a non-positive {@code available} amount,
     * a {@code null} item id, or an already complete task consumes nothing.</p>
     *
     * @param player the submitting player
     * @param itemId registry name of the submitted item; {@code null} never matches
     * @param itemMeta item damage of the submitted item
     * @param itemDamageable whether the <em>target</em> item named by the spec is damageable
     * @param itemOreDictMatch whether the submitted item matched the spec's ore dictionary entry
     * @param itemTags NBT of the submitted item, or {@code null} for none
     * @param available stack size of the submitted items
     * @return how many items were consumed, between {@code 0} and {@code available}
     */
    public int submitItem(UUID player, String itemId, int itemMeta, boolean itemDamageable,
                          boolean itemOreDictMatch, NBTTagCompound itemTags, int available) {
        if (!consume) {
            return 0;
        }
        return applyItem(player, itemId, itemMeta, itemDamageable, itemOreDictMatch, itemTags, available);
    }

    /** Tests the configured IDs against the same live item, including registry aliases. */
    public boolean canAcceptItem(UUID player, Predicate<String> resolvesToItem, int meta,
                                 boolean damageable, NBTTagCompound tags) {
        return consume && canReceiveItems(player)
            && firstUnfilledMatchingIndex(getUsersProgress(player),
                index -> matchesResolvedItem(index, resolvesToItem, meta, damageable, tags)) >= 0;
    }

    protected boolean canReceiveItems(UUID player) {
        return player != null && !isComplete(player);
    }

    public int submitItem(UUID player, Predicate<String> resolvesToItem, int meta, boolean damageable,
                          NBTTagCompound tags, int available) {
        if (!consume) return 0;
        return applyItem(player, available, index -> matchesResolvedItem(index, resolvesToItem, meta, damageable, tags));
    }

    private boolean matchesResolvedItem(int index, Predicate<String> resolvesToItem, int meta,
                                        boolean damageable, NBTTagCompound tags) {
        String id = requiredItems.get(index).itemId;
        return id != null && resolvesToItem.test(id) && matchesRequired(index, id, meta, damageable, false, tags);
    }

    /**
     * Automatic detection entry used by the observation station and the login scan: counts the
     * items of one candidate stack without taking any of them, but only when this task is
     * <em>not</em> configured to {@code consume}.
     *
     * <p>Upstream {@code TaskRetrieval.retrieveItems} (TaskRetrieval.java:252-263) returns without
     * doing anything when {@code consume} is {@code true} or the task is already complete for the
     * player. Otherwise it runs the detector over every stack with a consumer that returns
     * {@code null} ("Never execute consumer", line 258): nothing is removed from any inventory,
     * only the counters are fed. This method delegates to {@link #applyItem}, which is the same
     * detector loop, so the item is <b>not</b> consumed here either.</p>
     *
     * <p><b>Return value:</b> upstream returns {@code void}; the count is only visible in the
     * stored progress. This repository has no {@code ItemStack} in its task layer, so this port
     * keeps the {@link #applyItem} "count" contract and returns the number of items that
     * <em>counted</em>, between {@code 0} and {@code available}. That number is never an amount
     * to remove from anything: a non-zero result means "this many items were credited to the
     * player's open counters", not "this many items were taken".</p>
     *
     * <p><b>Gate, the mirror image of {@link #submitItem}:</b> {@code submitItem} works only
     * when {@code consume == true} (manual submission at the submit station, items are taken),
     * {@code retrieveItems} works only when {@code consume == false} (automatic detection at the
     * observation station, items are only counted). Together the two cover both task
     * configurations; neither is ever active for the other's configuration.</p>
     *
     * <p><b>Caller:</b> upstream {@code TileObservationStation.updateEntity}
     * (TileObservationStation.java:98-99) calls {@code retrieveItems} for every {@code IItemTask}
     * of every quest shared with the station owner, once every 20 ticks, with the non-empty stacks
     * found in the inventories adjacent to the station. Scanning those inventories, resolving the
     * stack's id / damage / tags / ore dictionary membership and deciding whether the target item
     * is damageable is the caller's job.</p>
     *
     * <p><b>Divergence inherited from {@link #applyItem}, see its javadoc:</b> upstream's
     * detector resets partially filled counters to zero before a non-consume scan
     * (TaskRetrieval.java:309-325), so upstream detection is a "what is present right now"
     * snapshot. This method, like {@link #applyItem}, does <em>not</em> perform that reset and
     * only adds to the open counters. Party-wide progress ({@code pInfo.ALL_UUIDS}) is likewise
     * out of scope; only {@code player} is credited.</p>
     *
     * <p>A {@code null} player, {@code available <= 0} or an already complete task counts nothing,
     * exactly as in {@link #applyItem}.</p>
     *
     * @param player the player whose counters are fed
     * @param itemId registry name of the candidate item; {@code null} never matches the id branch
     * @param itemMeta item damage of the candidate item
     * @param itemDamageable whether the <em>target</em> item named by {@link ItemTypeSpec#itemId}
     *                      is damageable, i.e. {@code Item.isDamageable()} of that item
     * @param itemOreDictMatch whether the caller found the candidate item in the spec's
     *                        {@link ItemTypeSpec#oreDict}
     * @param itemTags NBT of the candidate item, or {@code null} for none
     * @param available how many items the candidate stack holds; only this many can count
     * @return the number of items that counted, between {@code 0} and {@code available};
     *         {@code 0} when {@code consume} is {@code true}, the player is {@code null},
     *         {@code available <= 0}, the task is complete or nothing matched
     */
    public int retrieveItems(UUID player, String itemId, int itemMeta, boolean itemDamageable,
                             boolean itemOreDictMatch, NBTTagCompound itemTags, int available) {
        if (consume) {
            return 0;
        }
        return applyItem(player, itemId, itemMeta, itemDamageable, itemOreDictMatch, itemTags, available);
    }

    /** One stack in a scan, with the platform's item-ID and alias resolution. */
    public record ObservedItem(Predicate<String> resolvesToItem, int meta, boolean damageable,
                               NBTTagCompound tags, int amount) {}

    /** Applies one nonempty inventory snapshot. Partial counts are recomputed before any stack is fed. */
    public boolean retrieveItems(UUID player, List<ObservedItem> observed) {
        if (consume || !canReceiveItems(player) || requiredItems.isEmpty() || observed.isEmpty()) return false;

        int[] previous = getUsersProgress(player);
        int[] progress = previous.clone();
        // Upstream Detector resets partial counts, or all counts with groupDetect (lines 309-325).
        for (int i = 0; i < progress.length; i++) {
            if (groupDetect || progress[i] < requiredItems.get(i).amount) progress[i] = 0;
        }
        for (ObservedItem stack : observed) {
            feedOpenSpecs(progress, index -> matchesResolvedItem(index, stack.resolvesToItem(), stack.meta(),
                stack.damageable(), stack.tags()), stack.amount());
            if (isSatisfied(progress)) break;
        }
        boolean changed = !Arrays.equals(progress, previous);
        if (changed) setUserProgress(player, progress);
        if (!isSatisfied(progress)) return changed;
        setComplete(player);
        return true;
    }

    /**
     * Adds items to every open matching counter of {@code progress}, in {@link #requiredItems}
     * order, each counter taking at most {@code amount - progress[i]} and at most what is left of
     * {@code budget}. Mutates {@code progress} in place.
     *
     * @return the part of {@code budget} that no counter took
     */
    private int feedOpenSpecs(int[] progress, IntPredicate matches, int budget) {
        int left = budget;
        for (int i = 0; i < requiredItems.size() && left > 0; i++) {
            if (progress[i] >= requiredItems.get(i).amount) {
                continue;
            }
            if (!matches.test(i)) {
                continue;
            }
            int take = Math.min(requiredItems.get(i).amount - progress[i], left);
            progress[i] += take;
            left -= take;
        }
        return left;
    }
}
