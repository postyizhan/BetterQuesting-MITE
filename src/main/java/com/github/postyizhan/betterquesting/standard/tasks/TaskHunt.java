package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtTagComparison;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Hunt (kill count) task configuration plus the pure value rules upstream applies in
 * {@code onKilledByPlayer}.
 *
 * <p>The kill event is not wired up yet: this class persists the editor-facing settings, the
 * per-player kill count, the value-only checks (damage type filter, entity id / subtype filter,
 * count advancement) and {@link #applyKill}, which turns an already-collected kill into progress
 * and completion. Entity registry lookup ({@code EntityList}), reading the entity NBT,
 * {@code DamageSource} access all need live game objects and are out of scope; the platform layer
 * does that and hands the results to {@link #applyKill}.
 */
public class TaskHunt extends TaskProgressableBase<Integer> {

    public static final String DEFAULT_ID_NAME = "Zombie";

    public String idName = DEFAULT_ID_NAME;
    public String damageType = "";
    public int required = 1;
    public boolean ignoreNBT = true;
    public boolean subtypes = true;

    /**
     * NBT representation of the intended target. Used only for the NBT comparison that
     * {@link #applyKill} performs when {@link #ignoreNBT} is {@code false}.
     */
    public NBTTagCompound targetTags = new NBTTagCompound();

    /**
     * Reads the upstream key names verbatim. {@code target} and {@code damageType} are only read
     * when they hold a string tag (upstream guards them with {@code getString}); an absent or
     * non-string value therefore yields an empty string, exactly like upstream's
     * {@code getString} default, rather than keeping the field defaults.
     *
     * <p>{@code required} is read through {@link #readNumericOrZero} and {@code subtypes} /
     * {@code ignoreNBT} through {@link #readBooleanOrFalse}, so an absent key yields {@code 0} /
     * {@code false} rather than the field defaults. An empty compound therefore reads back as
     * {@code idName == ""}, {@code damageType == ""}, {@code required == 0},
     * {@code ignoreNBT == false}, {@code subtypes == false}; this mirrors upstream and
     * {@code TaskMeeting}'s empty-compound behaviour for the numeric / boolean fields and is relied
     * on by the editor when loading freshly created tasks.
     *
     * <p>{@code targetNBT} is only read when it holds a compound tag: MITE's
     * {@code getCompoundTag} is unreliable when the key holds a different tag type, so a
     * non-compound value reads as an empty compound.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        idName = NbtCompat.getTagId(nbt, "target") == 8 ? nbt.getString("target") : "";
        required = readNumericOrZero(nbt, "required");
        subtypes = readBooleanOrFalse(nbt, "subtypes");
        ignoreNBT = readBooleanOrFalse(nbt, "ignoreNBT");
        targetTags = NbtCompat.getTagId(nbt, "targetNBT") == 10
            ? nbt.getCompoundTag("targetNBT")
            : new NBTTagCompound();
        damageType = NbtCompat.getTagId(nbt, "damageType") == 8 ? nbt.getString("damageType") : "";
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
     * The public {@link #idName} / {@link #damageType} fields may be set to {@code null} by
     * external code (e.g. the editor), so they fall back to {@link #DEFAULT_ID_NAME} / an empty
     * string when written rather than throwing.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("target", idName == null ? DEFAULT_ID_NAME : idName);
        nbt.setInteger("required", required);
        nbt.setBoolean("subtypes", subtypes);
        nbt.setBoolean("ignoreNBT", ignoreNBT);
        nbt.setTag("targetNBT", targetTags != null ? targetTags : new NBTTagCompound());
        nbt.setString("damageType", damageType == null ? "" : damageType);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskHunt.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.hunt";
    }

    /**
     * Returns the recorded kill count of {@code uuid}, or {@code 0} when nothing has been recorded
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
     * Returns whether a kill credited to {@code killedDamageType} passes upstream's damage type
     * filter. An empty {@link #damageType} accepts every source, including {@code null} (no
     * {@code DamageSource}); otherwise {@code null} is rejected and a non-null value is compared
     * case-insensitively, matching upstream's {@code equalsIgnoreCase(source.damageType)}.
     *
     * <p>Only covers the pure value part: the kill event bridge is not wired up yet.
     */
    public boolean acceptsDamageType(String killedDamageType) {
        if (damageType == null || damageType.isEmpty()) {
            return true;
        }
        return killedDamageType != null && damageType.equalsIgnoreCase(killedDamageType);
    }

    /**
     * Returns whether the killed entity passes upstream's <em>entity id / subtype</em> filter.
     * With {@link #subtypes} set, {@link #idName} is ignored entirely and only the platform's
     * {@code assignableToTargetClass} verdict is passed through; otherwise the entity qualifies
     * only when its registered entity id string equals {@link #idName} exactly, case included.
     * A {@code null} id never qualifies, matching upstream's {@code subjectID == null} guard.
     *
     * <p>Only covers the pure value part: the kill event bridge is not wired up yet, and the
     * {@code target == null} (unregistered id) guard upstream performs via {@code EntityList} is
     * the caller's responsibility once the bridge exists.
     */
    public boolean matchesEntityType(String subjectEntityId, boolean assignableToTargetClass) {
        if (subjectEntityId == null) {
            return false;
        }
        if (subtypes) {
            return assignableToTargetClass;
        }
        return subjectEntityId.equals(idName);
    }

    /**
     * Applies one already-collected kill to {@code player}: advances the kill count and marks the
     * player complete once {@link #required} is reached. This is the part of upstream
     * {@code onKilledByPlayer} (TaskHunt.java:119-149) that follows the world object access, for a
     * single player instead of a whole party.
     *
     * <p>The platform layer is responsible for collecting the event data: {@code entityId} is the
     * registered entity id string of the killed entity, {@code assignableToTargetClass} whether
     * the entity's class is assignable to the class registered under {@link #idName} (the
     * unregistered-id guard upstream performs via {@code EntityList} is the caller's job),
     * {@code killedDamageType} the {@code damageType} of the {@code DamageSource} ({@code null}
     * for none) and {@code entityTags} the entity's NBT as {@code writeToNBTOptional} would give.
     *
     * <p>The gates run in upstream order: damage type ({@link #acceptsDamageType}), entity type
     * ({@link #matchesEntityType}), then, unless {@link #ignoreNBT} is set, the NBT comparison
     * {@link NbtTagComparison#compareCompounds compareCompounds(targetTags, entityTags, true)},
     * where {@link #targetTags} is the required tag and {@code entityTags} the sample.
     *
     * <p>Returns {@code true} when the stored progress changed, {@code false} otherwise. Nothing is
     * written when {@code player} is {@code null}, the player is already complete (a completed
     * task is never advanced again) or any gate rejects the kill. A {@code required <= 0} task is
     * satisfied by the first qualifying kill, as {@link #advancedCount} already reproduces.
     */
    public boolean applyKill(UUID player, String entityId, boolean assignableToTargetClass, String killedDamageType,
        NBTTagCompound entityTags) {
        if (player == null || isComplete(player)) {
            return false;
        }
        if (!acceptsDamageType(killedDamageType)) {
            return false;
        }
        if (!matchesEntityType(entityId, assignableToTargetClass)) {
            return false;
        }
        if (!ignoreNBT && !NbtTagComparison.compareCompounds(targetTags, entityTags, true)) {
            return false;
        }
        int next = advancedCount(getUsersProgress(player));
        setUserProgress(player, next);
        if (reachesRequired(next)) {
            setComplete(player);
        }
        return true;
    }

    /**
     * Returns the kill count after one more qualifying kill, capped at {@link #required} so it
     * never exceeds the target. A negative {@code currentCount} (corrupt or hand-edited save) is
     * treated as {@code 0} first so one kill can never move the count backwards.
     *
     * <p>A {@code currentCount} already at or above {@link #required} is returned unchanged as
     * {@link #required} without incrementing first, so the {@code + 1} cannot overflow at
     * {@code Integer.MAX_VALUE} and wrap the result negative.
     *
     * <p>Because upstream compares {@code np >= required} after advancing, a {@code required <= 0}
     * task is satisfied by the first qualifying kill ({@code Math.min} then yields {@code required}
     * or less); this method reproduces that value rather than second-guessing it. Specifically,
     * when {@code required <= 0} this method returns {@code required} directly, whatever
     * {@code currentCount} is (including a count below {@code required}, which upstream would
     * clamp to {@code required} as well).
     *
     * <p>Only covers the pure value part: the kill event bridge is not wired up yet, and the
     * "skip users already complete" check is left to the caller.
     */
    public int advancedCount(int currentCount) {
        if (required <= 0 || currentCount >= required) {
            return required;
        }
        return Math.max(0, currentCount) + 1;
    }

    /**
     * Returns whether {@code count} satisfies {@link #required} (boundary inclusive), the same
     * comparison upstream uses to grant completion. With {@code required <= 0} even a count of
     * {@code 0} qualifies, mirroring upstream's {@code detect}.
     *
     * <p>Only covers the pure value part: the kill event bridge is not wired up yet.
     */
    public boolean reachesRequired(int count) {
        return count >= required;
    }
}
