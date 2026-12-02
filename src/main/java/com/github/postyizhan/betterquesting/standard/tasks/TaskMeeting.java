package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskMeeting;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Meeting task configuration plus the pure half of upstream's candidate filter.
 *
 * <p>Detection is not wired up yet: this class only persists the editor-facing settings, answers
 * the two value-only questions upstream asks in {@code detect} and, through
 * {@link #applyMeeting}, turns an already-counted number of matches into completion. Entity
 * lookup ({@code EntityList}), the AABB scan ({@code getEntitiesWithinAABBExcludingEntity}) and
 * the NBT comparison ({@code ItemComparison.CompareNBTTag}) all need live world objects and are
 * out of scope.
 */
public class TaskMeeting extends TaskBase {

    public static final String DEFAULT_TARGET_ID = "Villager";

    public String idName = DEFAULT_TARGET_ID;
    public int range = 4;
    public int amount = 1;
    public boolean ignoreNBT = true;
    public boolean subtypes = true;

    /**
     * NBT representation of the intended target. Used only for NBT comparison checks, which are
     * not implemented yet.
     */
    public NBTTagCompound targetTags = new NBTTagCompound();

    /**
     * Reads the upstream key names verbatim. Unlike {@code TaskLocation}, {@code target} is only
     * read when it holds a string tag (upstream guards it with {@code hasKey("target", 8)}), so a
     * missing or non-string value keeps {@link #DEFAULT_TARGET_ID} instead of blanking the field.
     *
     * <p>{@code range} / {@code amount} are read through {@link #readNumericOrZero} and
     * {@code subtypes} / {@code ignoreNBT} through {@link #readBooleanOrFalse}, so an absent key
     * yields {@code 0} / {@code false} rather than the field defaults. An empty compound therefore
     * reads back as {@code range == 0}, {@code amount == 0}, {@code ignoreNBT == false},
     * {@code subtypes == false}; this mirrors upstream and {@code TaskLocation}'s empty-compound
     * behaviour and is relied on by the editor when loading freshly created tasks.
     *
     * <p>{@code targetNBT} is only read when it holds a compound tag: MITE's
     * {@code getCompoundTag} is unreliable when the key holds a different tag type, so a
     * non-compound value reads as an empty compound.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        idName = NbtCompat.getTagId(nbt, "target") == 8 ? nbt.getString("target") : DEFAULT_TARGET_ID;
        range = readNumericOrZero(nbt, "range");
        amount = readNumericOrZero(nbt, "amount");
        subtypes = readBooleanOrFalse(nbt, "subtypes");
        ignoreNBT = readBooleanOrFalse(nbt, "ignoreNBT");
        targetTags = NbtCompat.getTagId(nbt, "targetNBT") == 10
            ? nbt.getCompoundTag("targetNBT")
            : new NBTTagCompound();
    }

    /**
     * Reads a numeric tag of any numeric id as an {@code int}, yielding {@code 0} when the key is
     * absent or holds a non-numeric tag. {@code getInteger} is deliberately not used: MITE's
     * implementation throws {@code ReportedException: Reading NBT data} when the key holds a byte
     * or short tag, so a hand-edited or foreign save would crash on load instead of being read.
     */
    private static int readNumericOrZero(NBTTagCompound nbt, String key) {
        return NbtCompat.isNumeric(nbt, key) ? NbtNumbers.readAsInt(nbt.getTag(key)) : 0;
    }

    /**
     * Reads a boolean tag, yielding {@code false} when the key is absent or does not hold a byte
     * tag. {@code getBoolean} is deliberately not used: like {@code getInteger}, MITE's
     * implementation throws when the key holds any tag type other than byte (id 1).
     */
    private static boolean readBooleanOrFalse(NBTTagCompound nbt, String key) {
        return NbtCompat.getTagId(nbt, key) == 1 && nbt.getBoolean(key);
    }

    /**
     * Writes every key unconditionally so the compound keeps a stable shape regardless of values.
     * A {@code null} {@link #targetTags} is written as an empty compound rather than {@code null}.
     * The public {@link #idName} field may be set to {@code null} by external code (e.g. the
     * editor), so it falls back to {@link #DEFAULT_TARGET_ID} when written rather than throwing.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("target", idName == null ? DEFAULT_TARGET_ID : idName);
        nbt.setInteger("range", range);
        nbt.setInteger("amount", amount);
        nbt.setBoolean("subtypes", subtypes);
        nbt.setBoolean("ignoreNBT", ignoreNBT);
        nbt.setTag("targetNBT", targetTags != null ? targetTags : new NBTTagCompound());
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskMeeting.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.meeting";
    }

    /**
     * Returns whether one scanned entity passes upstream's <em>entity id / subtype</em> filter.
     * With {@link #subtypes} set, {@link #idName} is ignored entirely and only the platform's
     * {@code assignableToTargetClass} verdict is passed through; otherwise the candidate qualifies
     * only when its registered entity id string equals {@link #idName} exactly, case included.
     * A {@code null} id never qualifies, matching upstream's {@code subjectID == null} guard.
     *
     * <p>This is only that one check. The NBT comparison upstream performs when
     * {@link #ignoreNBT} is {@code false} is handled elsewhere, and detection is not yet connected
     * to the game loop, so a {@code true} result here does <em>not</em> mean the task can currently
     * be completed in game. See {@link #applyMeeting} for the step that grants completion.
     */
    public boolean matchesEntityType(String candidateEntityId, boolean assignableToTargetClass) {
        if (candidateEntityId == null) {
            return false;
        }
        if (subtypes) {
            return assignableToTargetClass;
        }
        return candidateEntityId.equals(idName);
    }

    /**
     * Returns whether {@code matchedCount} matched entities satisfy the configured
     * {@link #amount} (boundary inclusive). Upstream increments its counter before comparing
     * ({@code if (++n >= amount)}), so completion always needs at least one match; consequently
     * {@code amount <= 0} still requires at least 1 match, consistent with upstream's loop.
     */
    public boolean reachedBy(int matchedCount) {
        return matchedCount >= Math.max(1, amount);
    }

    /**
     * Applies one already-counted scan to {@code player}: marks the player complete when the
     * scanned entity passed the entity type filter and the number of matches satisfies
     * {@link #amount}. This is the completion step of upstream's {@code detect}
     * (TaskMeeting.java:120-124), preceded by its entity type filter (TaskMeeting.java:106-112),
     * for a single player instead of a whole party.
     *
     * <p>The platform layer is responsible for collecting the data: {@code candidateEntityId} is
     * the registered entity id string of the scanned entity ({@code null} when it is not
     * registered), {@code assignableToTargetClass} whether the entity's class is assignable to the
     * class registered under {@link #idName} (the unregistered-id guard upstream performs via
     * {@code EntityList} is the caller's job, pass {@code false} then) and {@code matchedCount} the
     * number of entities in the scan range that passed the entity type filter and, when
     * {@link #ignoreNBT} is {@code false}, the NBT comparison.
     *
     * <p>Returns {@code true} when the player was marked complete by this call, {@code false}
     * otherwise. Nothing is written when {@code player} is {@code null}, the player is already
     * complete (a completed task is never granted again), the entity type does not match or the
     * count is below {@link #amount}. An incomplete call records no progress, because upstream
     * keeps no per-player count for this task: the count is rebuilt from the world on every scan.
     */
    public boolean applyMeeting(UUID player, String candidateEntityId, boolean assignableToTargetClass, int matchedCount) {
        if (player == null || isComplete(player)) {
            return false;
        }
        if (!matchesEntityType(candidateEntityId, assignableToTargetClass)) {
            return false;
        }
        if (!reachedBy(matchedCount)) {
            return false;
        }
        setComplete(player);
        return true;
    }
}
