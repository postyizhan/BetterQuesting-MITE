package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtTagComparison;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskInteractEntity;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Interact entity task configuration plus the pure value rules upstream applies in
 * {@code onInteract} and {@code detect}.
 *
 * <p>The interact / hit event is not wired up yet: this class only persists the editor-facing
 * settings, the per-player use count and the value-only checks (interaction kind gate, entity
 * gate, held item gate, count advancement, completion check). Resolving {@link #entityID} and
 * {@link ItemTypeSpec#itemId} against the registries, the ore dictionary lookup, reading the
 * entity's NBT, deciding whether the target item is damageable and granting completion all need
 * live game objects and are out of scope.
 */
public class TaskInteractEntity extends TaskProgressableBase<Integer> {

    /** Required held item, or {@code null} when the task does not restrict what the player holds. */
    public ItemTypeSpec targetItem;

    public boolean ignoreItemNBT = false;
    public boolean partialItemMatch = true;

    public String entityID = "Villager";
    public NBTTagCompound entityTags = new NBTTagCompound();
    public boolean entitySubtypes = true;
    public boolean ignoreEntityNBT = true;

    public boolean onInteract = true;
    public boolean onHit = false;
    public int required = 1;

    /**
     * Reads the upstream key names verbatim and replaces every field, so no state from a previous
     * read survives.
     *
     * <p>{@code item}: only read when it holds a compound tag (id 10), because MITE's
     * {@code getCompoundTag} is unreliable on other tag types. An empty compound, a compound
     * without an {@code id} key, or a non-compound {@code item} key yields
     * {@code targetItem == null}, and so does an {@code id} that is present but blank (empty or
     * whitespace only): upstream's {@code BigItemStack.loadItemStackFromNBT} returns {@code null}
     * when the item cannot be found, and a blank name can never be found in the registry
     * (BigItemStack.java:159-169).
     *
     * <p>{@code targetNBT}: only read when it holds a compound tag (id 10); any other value reads
     * as an empty compound.
     *
     * <p>Booleans ({@code ignoreItemNBT}, {@code partialItemMatch}, {@code ignoreTargetNBT},
     * {@code targetSubtypes}, {@code onInteract}, {@code onHit}) are read through
     * {@link #readBooleanOrFalse}: an absent key yields {@code false}, exactly like upstream's
     * {@code getBoolean} default. Note the key is {@code ignoreTargetNBT}, not
     * {@code ignoreEntityNBT}.
     *
     * <p>{@code requiredUses} is read through {@link NbtCompat#isNumeric} +
     * {@link NbtNumbers#readAsInt} because MITE's {@code getInteger} throws on byte / short tags;
     * an absent or non-numeric value yields {@code 0}.
     *
     * <p>Consequently an empty compound reads back with {@code entityID == ""},
     * {@code required == 0} and every boolean {@code false}, which differs from the field defaults
     * ({@code entityID == "Villager"}, {@code required == 1}, {@code partialItemMatch},
     * {@code entitySubtypes}, {@code ignoreEntityNBT} and {@code onInteract} {@code true}).
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        targetItem = null;
        if (NbtCompat.getTagId(nbt, "item") == 10) {
            NBTTagCompound itemNbt = nbt.getCompoundTag("item");
            if (!itemNbt.hasNoTags() && NbtCompat.getTagId(itemNbt, "id") != 0) {
                ItemTypeSpec item = new ItemTypeSpec();
                item.readFromNBT(itemNbt);
                targetItem = item.itemId == null || item.itemId.trim().isEmpty() ? null : item;
            }
        }
        ignoreItemNBT = readBooleanOrFalse(nbt, "ignoreItemNBT");
        partialItemMatch = readBooleanOrFalse(nbt, "partialItemMatch");

        entityID = NbtCompat.getTagId(nbt, "targetID") == 8 ? nbt.getString("targetID") : "";
        entityTags = NbtCompat.getTagId(nbt, "targetNBT") == 10
            ? nbt.getCompoundTag("targetNBT")
            : new NBTTagCompound();
        ignoreEntityNBT = readBooleanOrFalse(nbt, "ignoreTargetNBT");
        entitySubtypes = readBooleanOrFalse(nbt, "targetSubtypes");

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
     * {@code null}. A {@code null} {@link #entityTags} is written as an empty compound, and a
     * {@code null} {@link #entityID} as an empty string, rather than thrown.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setTag("item", targetItem != null ? targetItem.writeToNBT(new NBTTagCompound()) : new NBTTagCompound());
        nbt.setBoolean("ignoreItemNBT", ignoreItemNBT);
        nbt.setBoolean("partialItemMatch", partialItemMatch);

        nbt.setString("targetID", entityID == null ? "" : entityID);
        nbt.setTag("targetNBT", entityTags != null ? entityTags : new NBTTagCompound());
        nbt.setBoolean("ignoreTargetNBT", ignoreEntityNBT);
        nbt.setBoolean("targetSubtypes", entitySubtypes);

        nbt.setInteger("requiredUses", required);
        nbt.setBoolean("onInteract", onInteract);
        nbt.setBoolean("onHit", onHit);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskInteractEntity.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.interact_entity";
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
     * (TaskInteractEntity.java:137).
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
     * Returns whether the entity the player interacted with passes upstream's entity gate
     * (TaskInteractEntity.java:140-153).
     *
     * <p>Unregistered subject: {@code subjectEntityId == null} returns {@code false}, matching
     * upstream's {@code EntityList.getEntityString(entity) == null} guard
     * (TaskInteractEntity.java:145).
     *
     * <p>Type gate: with {@link #entitySubtypes} set, {@link #entityID} is ignored and only the
     * platform's {@code assignableToTargetClass} verdict is passed through (upstream
     * {@code targetClass.isAssignableFrom(subjectClass)}); otherwise the entity qualifies only
     * when its registered id string equals {@link #entityID} exactly, case included.
     *
     * <p>NBT gate: with {@link #ignoreEntityNBT} set it is skipped; otherwise
     * {@link NbtTagComparison#compareCompounds} decides with {@link #entityTags} as the required
     * compound and {@code subjectTags} as the sample (upstream
     * {@code ItemComparison.CompareNBTTag(entityTags, subjectTags, true)}), so extra subject keys
     * are ignored.
     *
     * <p>{@code assignableToTargetClass} is computed by the caller through the entity registry,
     * which this class must not touch. Upstream's {@code targetClass == null} early return
     * (TaskInteractEntity.java:141, the configured {@code entityID} names no registered class)
     * corresponds to the caller passing {@code false}.
     *
     * @param subjectEntityId registered entity id string of the entity interacted with, or
     *                        {@code null} when it is not registered
     * @param assignableToTargetClass whether the subject's class is assignable to the class
     *                                registered under {@link #entityID}, as computed by the
     *                                caller; {@code false} when that class does not exist
     * @param subjectTags NBT of the entity, or {@code null} for none
     */
    public boolean matchesEntity(String subjectEntityId, boolean assignableToTargetClass, NBTTagCompound subjectTags) {
        if (subjectEntityId == null) {
            return false;
        }
        if (entitySubtypes) {
            if (!assignableToTargetClass) {
                return false;
            }
        } else if (entityID == null || !entityID.equals(subjectEntityId)) {
            return false;
        }
        if (ignoreEntityNBT) {
            return true;
        }
        return NbtTagComparison.compareCompounds(entityTags, subjectTags, true);
    }

    /**
     * Returns whether the held item passes upstream's item gate (TaskInteractEntity.java:155-166).
     *
     * <p>No restriction: {@link #targetItem == null} passes everything.
     *
     * <p>Ore dictionary branch: when {@link #targetItem} declares an ore entry, upstream calls
     * {@code ItemComparison.OreDictionaryMatch(ore, tags, item, !ignoreItemNBT, partialItemMatch)}
     * (TaskInteractEntity.java:156-161), reproduced by
     * {@link ItemTypeSpec#matchesOreDict}; the id / damage of the item are not looked at.
     *
     * <p>Id branch: otherwise upstream calls
     * {@code ItemComparison.StackMatch(baseStack, item, !ignoreItemNBT, partialItemMatch)}
     * (TaskInteractEntity.java:163), reproduced by {@link ItemTypeSpec#matches}.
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
            return targetItem.matchesOreDict(oreDictMatch, ignoreItemNBT, partialItemMatch, tags);
        }
        return targetItem.matches(itemId, itemMeta, damageable, ignoreItemNBT, partialItemMatch, tags);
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
     * <p>Consistent with {@link TaskHunt#advancedCount} and
     * {@link TaskInteractItem#advancedCount}; upstream is
     * {@code Math.min(required, value.getSecond() + 1)} (TaskInteractEntity.java:172). Because
     * upstream compares {@code np >= required} after advancing, a {@code required <= 0} task is
     * satisfied by the first qualifying interaction; this method reproduces that value rather
     * than second-guessing it: when {@code required <= 0} it returns {@code required} directly,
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
     * comparison upstream uses in {@code detect} (TaskInteractEntity.java:130) to grant completion.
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
     * {@code onInteract} (TaskInteractEntity.java:135-178) that follows the world object access,
     * followed by the completion pass of {@code detect} (TaskInteractEntity.java:127-133), for a
     * single player instead of a whole party.
     *
     * <p>The platform layer is responsible for collecting the event data: {@code itemId} is the
     * registry name of the held item, {@code itemMeta} its damage, {@code itemDamageable} whether
     * the target item named by {@link ItemTypeSpec#itemId} is damageable
     * ({@code Item.isDamageable()}), {@code itemOreDictMatch} whether the held item is in
     * {@link ItemTypeSpec#oreDict}, {@code itemTags} the held item's NBT ({@code null} for none),
     * {@code subjectEntityId} the registered entity id string of the entity interacted with
     * ({@code null} when it is not registered), {@code assignableToTargetClass} whether the
     * entity's class is assignable to the class registered under {@link #entityID} (the
     * unregistered-id guard upstream performs via {@code EntityList} is the caller's job, pass
     * {@code false} then), {@code subjectTags} the entity's NBT as {@code writeToNBTOptional}
     * would give ({@code null} for none) and {@code isHit} whether the event is a left-click
     * rather than a right-click.
     *
     * <p>The gates run in upstream order: interaction kind ({@link #shouldCount}), entity
     * ({@link #matchesEntity}), held item ({@link #matchesItem}), then the per-player "skip users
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
        String subjectEntityId, boolean assignableToTargetClass, NBTTagCompound subjectTags,
        boolean isHit) {
        if (player == null || isComplete(player)) {
            return false;
        }
        if (!shouldCount(isHit)) {
            return false;
        }
        if (!matchesEntity(subjectEntityId, assignableToTargetClass, subjectTags)) {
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
