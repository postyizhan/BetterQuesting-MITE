package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskInteractItem;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Interact item task configuration plus the pure value rules upstream applies in
 * {@code onInteract} and {@code detect}.
 *
 * <p>The interact / hit event is not wired up yet: this class only persists the editor-facing
 * settings, the per-player use count and the value-only checks (interaction kind gate, block gate,
 * held item gate, count advancement, completion check). Resolving
 * {@link BlockTypeSpec#blockId} / {@link ItemTypeSpec#itemId} against the registries, the ore
 * dictionary lookup, reading the tile entity NBT, deciding whether the target item is damageable
 * and granting completion all need live game objects and are out of scope.
 */
public class TaskInteractItem extends TaskProgressableBase<Integer> {

    /** Required held item, or {@code null} when the task does not restrict what the player holds. */
    public ItemTypeSpec targetItem;

    /** Required block being interacted with; an empty {@link BlockTypeSpec#blockId} means "any". */
    public final BlockTypeSpec targetBlock = new BlockTypeSpec();

    public boolean partialMatch = true;
    public boolean ignoreNBT = true;
    public boolean onInteract = true;
    public boolean onHit = false;
    public int required = 1;

    /**
     * Reads the upstream key names verbatim and replaces every field, so no state from a previous
     * read survives.
     *
     * <p>{@code item}: only read when it holds a compound tag (id 10), because MITE's
     * {@code getCompoundTag} is unreliable on other tag types. A compound without an {@code id}
     * key yields {@code targetItem == null}, as does a missing or non-compound {@code item} key,
     * and so does an {@code id} that is present but blank (empty or whitespace only): upstream's
     * {@code BigItemStack.loadItemStackFromNBT} returns {@code null} when the item cannot be
     * found, and a blank name can never be found in the registry (BigItemStack.java:159-169).
     *
     * <p>{@code block}: always read, exactly like upstream's
     * {@code targetBlock.readFromNBT(nbt.getCompoundTag("block"))} (TaskInteractItem.java:50).
     * Because MITE's {@code getCompoundTag} is unreliable on other tag types, a {@code block} key
     * that is missing or not a compound tag (id 10) is read as an empty compound instead. Either
     * way the result is the reader's defaults ({@code meta == 0}, {@code amount == 0}, empty
     * {@code blockId}), not the field defaults ({@code meta == -1}, {@code amount == 1}).
     *
     * <p>Booleans ({@code ignoreNbt}, {@code partialMatch}, {@code onInteract}, {@code onHit}) are
     * read through {@link #readBooleanOrFalse}: an absent key yields {@code false}, exactly like
     * upstream's {@code getBoolean} default, so an empty compound reads back with
     * {@code ignoreNbt == false} and {@code onInteract == false}, the opposite of the field
     * defaults. Note the key is {@code ignoreNbt}, not {@code ignoreNBT}.
     *
     * <p>{@code requiredUses} is read through {@link NbtCompat#isNumeric} +
     * {@link NbtNumbers#readAsInt} because MITE's {@code getInteger} throws on byte / short tags;
     * an absent or non-numeric value yields {@code 0}, the same default upstream's
     * {@code getInteger} gives for an empty compound.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        targetItem = null;
        if (NbtCompat.getTagId(nbt, "item") == 10) {
            NBTTagCompound itemNbt = nbt.getCompoundTag("item");
            if (NbtCompat.getTagId(itemNbt, "id") != 0) {
                ItemTypeSpec item = new ItemTypeSpec();
                item.readFromNBT(itemNbt);
                targetItem = item.itemId == null || item.itemId.trim().isEmpty() ? null : item;
            }
        }
        targetBlock.readFromNBT(
            NbtCompat.getTagId(nbt, "block") == 10 ? nbt.getCompoundTag("block") : new NBTTagCompound());
        ignoreNBT = readBooleanOrFalse(nbt, "ignoreNbt");
        partialMatch = readBooleanOrFalse(nbt, "partialMatch");
        required = NbtCompat.isNumeric(nbt, "requiredUses") ? NbtNumbers.readAsInt(nbt.getTag("requiredUses")) : 0;
        onInteract = readBooleanOrFalse(nbt, "onInteract");
        onHit = readBooleanOrFalse(nbt, "onHit");
    }

    private static boolean readBooleanOrFalse(NBTTagCompound nbt, String key) {
        return NbtCompat.getTagId(nbt, key) == 1 && nbt.getBoolean(key);
    }

    /**
     * Writes every key unconditionally so the compound keeps a stable shape regardless of values.
     * A {@code null} {@link #targetItem} is written as an empty compound, which reads back as
     * {@code null}.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setTag("item", targetItem != null ? targetItem.writeToNBT(new NBTTagCompound()) : new NBTTagCompound());
        nbt.setTag("block", targetBlock.writeToNBT(new NBTTagCompound()));
        nbt.setBoolean("ignoreNbt", ignoreNBT);
        nbt.setBoolean("partialMatch", partialMatch);
        nbt.setInteger("requiredUses", required);
        nbt.setBoolean("onInteract", onInteract);
        nbt.setBoolean("onHit", onHit);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskInteractItem.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.interact_item";
    }

    /**
     * Returns the recorded use count of {@code uuid}, or {@code 0} when nothing has been recorded
     * yet. A {@code null} uuid yields {@code 0}, satisfying the {@link TaskProgressableBase}
     * contract, in line with {@code setUserProgress} ignoring {@code null}.
     */
    @Override
    public Integer getUsersProgress(UUID uuid) {
        if (uuid == null) {
            return 0;
        }
        Integer progress = userProgress.get(uuid);
        return progress == null ? 0 : progress;
    }

    @Override
    public Integer readUserProgressFromNBT(NBTTagCompound nbt) {
        return NbtCompat.isNumeric(nbt, "value") ? NbtNumbers.readAsInt(nbt.getTag("value")) : 0;
    }

    /**
     * Writes {@code progress} as the {@code value} integer. A {@code null} progress is written as
     * {@code 0} rather than thrown on unboxing; the base class never stores {@code null} values,
     * so this only guards against a subclass or external caller passing one in.
     */
    @Override
    public void writeUserProgressToNBT(NBTTagCompound nbt, Integer progress) {
        nbt.setInteger("value", progress == null ? 0 : progress);
    }

    /**
     * Returns whether an event of the given kind is counted at all, reproducing upstream's first
     * gate {@code if ((!onHit && isHit) || (!onInteract && !isHit)) return;}
     * (TaskInteractItem.java:126).
     *
     * <p>Examples: the field defaults {@code onInteract == true}, {@code onHit == false} count
     * right-clicks ({@code shouldCount(false) == true}) and ignore left-clicks
     * ({@code shouldCount(true) == false}); with {@code onInteract == false},
     * {@code onHit == true} it is the other way round. With both {@code false} nothing counts,
     * with both {@code true} every event counts.
     *
     * @param isHit whether the event is a left-click (hit) rather than a right-click (interact)
     */
    public boolean shouldCount(boolean isHit) {
        return !((!onHit && isHit) || (!onInteract && !isHit));
    }

    /**
     * Returns whether the block the player interacted with passes upstream's block gate
     * (TaskInteractItem.java:128-146).
     *
     * <p>No restriction: when {@link BlockTypeSpec#blockId} is {@code null} or empty the gate is
     * skipped and every interaction passes, including one that is not against a block at all
     * ({@code blockId == null}), because upstream's
     * {@code targetBlock.b != Blocks.air && targetBlock.b != null} does not hold.
     *
     * <p>With a restriction and no block ({@code blockId == null}), this returns {@code false}:
     * upstream's {@code block == Blocks.air || block == null} makes the interaction return before
     * counting. Otherwise {@link BlockTypeSpec#matches} decides, which is the same rule
     * {@link TaskBlockBreak} uses for upstream's id / meta / ore dictionary / NBT condition.
     *
     * @param blockId registry name of the block interacted with, or {@code null} for none
     * @param meta block metadata
     * @param oreDictMatch whether the caller found the block in {@link BlockTypeSpec#oreDict}
     * @param tags tile entity NBT of the block, or {@code null} for none
     */
    public boolean matchesBlock(String blockId, int meta, boolean oreDictMatch, NBTTagCompound tags) {
        if (targetBlock.blockId == null || targetBlock.blockId.isEmpty()) {
            return true;
        }
        if (blockId == null) {
            return false;
        }
        return targetBlock.matches(blockId, meta, oreDictMatch, tags);
    }

    /**
     * Returns whether the held item passes upstream's item gate (TaskInteractItem.java:149-160).
     *
     * <p>No restriction: {@link #targetItem == null} passes everything.
     *
     * <p>Ore dictionary branch: when {@link #targetItem} declares an ore entry, upstream calls
     * {@code ItemComparison.OreDictionaryMatch(ore, tags, item, !ignoreNBT, partialMatch)}
     * (TaskInteractItem.java:150-155), reproduced by
     * {@link ItemTypeSpec#matchesOreDict}; the id / damage of the item are not looked at.
     *
     * <p>Id branch: otherwise upstream calls
     * {@code ItemComparison.StackMatch(baseStack, item, !ignoreNBT, partialMatch)}
     * (TaskInteractItem.java:157), reproduced by {@link ItemTypeSpec#matches}.
     *
     * @param itemId registry name of the held item; {@code null} never matches a restricted item
     * @param itemMeta item damage of the held item
     * @param damageable whether the <em>target</em> item named by {@link ItemTypeSpec#itemId} is
     *                  damageable, i.e. {@code Item.isDamageable()} of that item
     * @param oreDictMatch whether the caller found the held item in {@link ItemTypeSpec#oreDict}
     * @param tags NBT of the held item, or {@code null} for none
     */
    public boolean matchesItem(String itemId, int itemMeta, boolean damageable, boolean oreDictMatch, NBTTagCompound tags) {
        if (targetItem == null) {
            return true;
        }
        if (targetItem.hasOreDict()) {
            return targetItem.matchesOreDict(oreDictMatch, ignoreNBT, partialMatch, tags);
        }
        return targetItem.matches(itemId, itemMeta, damageable, ignoreNBT, partialMatch, tags);
    }

    /**
     * Returns the use count after one more qualifying interaction, capped at {@link #required} so
     * it never exceeds the target. A negative {@code current} (corrupt or hand-edited save) is
     * treated as {@code 0} first so one interaction can never move the count backwards.
     *
     * <p>A {@code current} already at or above {@link #required} is returned unchanged as
     * {@link #required} without incrementing first, so the {@code + 1} cannot overflow at
     * {@code Integer.MAX_VALUE} and wrap the result negative.
     *
     * <p>Consistent with {@link TaskHunt#advancedCount} (handoff §12.24); upstream is
     * {@code Math.min(required, value.getSecond() + 1)} (TaskInteractItem.java:166). Because
     * upstream compares {@code np >= required} after advancing, a {@code required <= 0} task is
     * satisfied by the first qualifying interaction; this method reproduces that value rather than
     * second-guessing it: when {@code required <= 0} it returns {@code required} directly,
     * whatever {@code current} is.
     *
     * <p>Only covers the pure value part: the interact event bridge is not wired up yet, and the
     * "skip users already complete" check is left to the caller.
     */
    public int advancedCount(int current) {
        if (required <= 0 || current >= required) {
            return required;
        }
        return Math.max(0, current) + 1;
    }

    /**
     * Returns whether {@code count} satisfies {@link #required} (boundary inclusive), the same
     * comparison upstream uses in {@code detect} (TaskInteractItem.java:118) to grant completion.
     * With {@code required <= 0} even a count of {@code 0} qualifies.
     *
     * <p>Only covers the pure value part: the interact event bridge is not wired up yet.
     */
    public boolean reachesRequired(int count) {
        return count >= required;
    }

    /**
     * Applies one already-collected interaction to {@code player}: advances the use count and
     * marks the player complete once {@link #required} is reached. This is the part of upstream
     * {@code onInteract} (TaskInteractItem.java:124-172) that follows the world object access,
     * followed by the completion pass of {@code detect} (TaskInteractItem.java:115-121), for a
     * single player instead of a whole party.
     *
     * <p>The platform layer is responsible for collecting the event data: {@code itemId} is the
     * registry name of the held item, {@code itemMeta} its damage, {@code itemDamageable} whether
     * the target item named by {@link ItemTypeSpec#itemId} is damageable
     * ({@code Item.isDamageable()}), {@code itemOreDictMatch} whether the held item is in
     * {@link ItemTypeSpec#oreDict}, {@code itemTags} the held item's NBT ({@code null} for none),
     * {@code blockId} the registry name of the block interacted with ({@code null} for none),
     * {@code blockMeta} its metadata, {@code blockOreDictMatch} whether the block is registered
     * under {@link BlockTypeSpec#oreDict}, {@code blockTags} the tile entity NBT
     * ({@code null} when the block has none) and {@code isHit} whether the event is a left-click
     * rather than a right-click.
     *
     * <p>The gates run in upstream order: interaction kind ({@link #shouldCount}), block
     * ({@link #matchesBlock}), held item ({@link #matchesItem}), then the per-player "skip users
     * already complete" check with the count advancement.
     *
     * <p>Returns {@code true} when the stored progress changed, {@code false} otherwise. Nothing is
     * written when {@code player} is {@code null}, the player is already complete (a completed
     * task is never advanced again) or any gate rejects the interaction. A {@code required <= 0}
     * task is satisfied by the first qualifying interaction, as {@link #advancedCount} already
     * reproduces.
     */
    public boolean applyInteract(UUID player, String itemId, int itemMeta, boolean itemDamageable,
        boolean itemOreDictMatch, NBTTagCompound itemTags,
        String blockId, int blockMeta, boolean blockOreDictMatch, NBTTagCompound blockTags,
        boolean isHit) {
        if (player == null || isComplete(player)) {
            return false;
        }
        if (!shouldCount(isHit)) {
            return false;
        }
        if (!matchesBlock(blockId, blockMeta, blockOreDictMatch, blockTags)) {
            return false;
        }
        if (!matchesItem(itemId, itemMeta, itemDamageable, itemOreDictMatch, itemTags)) {
            return false;
        }
        int next = advancedCount(getUsersProgress(player));
        setUserProgress(player, next);
        if (reachesRequired(next)) {
            setComplete(player);
        }
        return true;
    }
}
