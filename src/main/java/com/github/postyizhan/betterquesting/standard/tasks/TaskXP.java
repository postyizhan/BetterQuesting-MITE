package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskXP;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * XP task configuration plus the pure value rules upstream applies in {@code detect} /
 * {@code tickTask}.
 *
 * The server poll supplies earned raw XP or earned levels. Level progress uses the portable
 * XP curve for storage, so existing saved progress keeps its meaning.
 */
public class TaskXP extends TaskProgressableBase<Long> {

    /** Whether {@link #amount} is a level count ({@code true}) or a raw XP amount ({@code false}). */
    public boolean levels = true;

    /** Target amount: levels when {@link #levels} is set, otherwise raw XP. */
    public int amount = 30;

    /** Whether the player's XP is spent while progressing ({@code true}) or merely observed. */
    public boolean consume = true;

    /**
     * Reads the upstream key names verbatim.
     *
     * <p>{@code amount} is only read when the key holds a numeric tag, which keeps the default
     * {@code 30} for an absent or non-numeric value. This differs from most tasks, where an empty
     * compound reads a numeric field as {@code 0}, and mirrors upstream's
     * {@code hasKey("amount", TAG_ANY_NUMERIC) ? getInteger("amount") : 30}. The value is read
     * through {@link NbtNumbers#readAsInt} rather than {@code getInteger}, because MITE's
     * {@code getInteger} throws on byte / short tags.
     *
     * <p>{@code isLevels} / {@code consume} are only read when the key holds a byte tag, so an
     * absent or wrongly typed value yields {@code false} instead of keeping the field defaults
     * {@code true}. An empty compound therefore reads back as {@code amount == 30},
     * {@code levels == false}, {@code consume == false}; this mirrors upstream and is relied on by
     * the editor when loading freshly created tasks.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        amount = NbtCompat.isNumeric(nbt, "amount") ? NbtNumbers.readAsInt(nbt.getTag("amount")) : 30;
        levels = readBooleanOrFalse(nbt, "isLevels");
        consume = readBooleanOrFalse(nbt, "consume");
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
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("amount", amount);
        nbt.setBoolean("isLevels", levels);
        nbt.setBoolean("consume", consume);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskXP.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.xp";
    }

    /**
     * Returns the recorded XP progress of {@code uuid}, or {@code 0L} when nothing has been
     * recorded yet. A {@code null} uuid yields {@code 0L}, satisfying the
     * {@link TaskProgressableBase} contract, in line with {@code setUserProgress} ignoring
     * {@code null}.
     */
    @Override
    public Long getUsersProgress(UUID uuid) {
        if (uuid == null) {
            return 0L;
        }
        Long progress = userProgress.get(uuid);
        return progress == null ? 0L : progress;
    }

    /**
     * Reads the {@code value} key as a {@code long}, yielding {@code 0L} when the key is absent or
     * does not hold a numeric tag (ids 1..6). Integral tags widen exactly, so a stored {@code long}
     * survives a round trip; float / double tags narrow to {@code long} by truncation toward zero,
     * matching upstream, whose {@code NBTPrimitive.getLong} routes the float tag through
     * {@code (long) data} and the double tag through {@code (long) data}.
     */
    @Override
    public Long readUserProgressFromNBT(NBTTagCompound nbt) {
        int tagId = NbtCompat.getTagId(nbt, "value");
        return tagId >= 1 && tagId <= 6 ? NbtNumbers.readAsNumber(nbt.getTag("value")).longValue() : 0L;
    }

    /**
     * Writes {@code progress} as the {@code value} long. A {@code null} progress is written as
     * {@code 0L} rather than thrown on unboxing; the base class never stores {@code null} values,
     * so this only guards against a subclass or external caller passing one in.
     */
    @Override
    public void writeUserProgressToNBT(NBTTagCompound nbt, Long progress) {
        nbt.setLong("value", progress == null ? 0L : progress);
    }

    /**
     * Returns the XP to spend on one detection pass, following upstream {@code detect} lines 96-97
     * ({@code remaining = rawXP - progress; cost = Math.min(remaining, plrXP)}).
     *
     * <p><b>Upstream quirk reproduced on purpose:</b> when {@code progress > rawXp} the result is
     * negative (at most {@code rawXp - progress}), and upstream then does {@code progress += cost},
     * moving the progress <em>backwards</em> while adding XP to the player. Callers that want to
     * avoid this must guarantee {@code progress <= rawXp} themselves; this method does not clamp.
     *
     * @param rawXp the target in raw XP (already converted from levels when {@link #levels} is set)
     * @param progress the player's recorded progress
     * @param availableXp the player's currently available XP
     */
    public long costToConsume(long rawXp, long progress, long availableXp) {
        long remaining = rawXp - progress;
        return Math.min(remaining, availableXp);
    }

    /**
     * Returns the progress after spending {@code cost} XP, following upstream {@code detect} line
     * 102 ({@code progress += cost}). The value is not clamped to {@code rawXp}: upstream stores the
     * exact sum, which can overshoot the target when the player had more XP than was remaining.
     */
    public long afterConsuming(long progress, long cost) {
        return progress + cost;
    }

    /**
     * Returns the task's target in raw XP, following upstream {@code detect} line 94 and
     * {@code tickTask} line 137 ({@code rawXP = levels ? XPHelper.getLevelXP(amount) : amount}).
     * With {@link #levels} set, {@link #amount} is a level count and is converted through
     * {@link XpCurve#levelXp}; otherwise it is already a raw XP amount and is returned unchanged.
     * A negative {@link #amount} yields {@code 0L}: upstream would hand the negative value on
     * (making the task complete for everyone with any progress), but a negative level or XP target
     * cannot come from the editor and only arises from a corrupted or hand-edited save file, which
     * is not worth reproducing.
     */
    public long requiredXp() {
        if (levels) {
            return XpCurve.levelXp(amount);
        }
        return Math.max(0L, amount);
    }

    public long remainingGain(UUID player) {
        long progress = Math.max(0, getUsersProgress(player));
        return levels ? Math.max(0L, (long) amount - XpCurve.levelForXp(progress)) : Math.max(0L, amount - progress);
    }

    /** Records positive gains from the connection baseline in this task's configured units. */
    public boolean applyEarnedXp(UUID player, long earned) {
        if (player == null || isComplete(player) || earned <= 0) return false;
        long target = levels && amount > XpCurve.MAX_EXACT_LEVEL ? Long.MAX_VALUE : requiredXp();
        long progress = Math.max(0, getUsersProgress(player));
        long before = progress;
        long accepted = Math.min(earned, remainingGain(player));
        if (accepted > 0 && progress < target) {
            long increase = accepted;
            if (levels) {
                int level = XpCurve.levelForXp(progress);
                int next = (int) Math.min(level + accepted, XpCurve.MAX_EXACT_LEVEL);
                increase = XpCurve.levelXp(next) - XpCurve.levelXp(level);
            }
            progress += Math.min(increase, target - progress);
            if (progress != before) setUserProgress(player, progress);
        }
        if (progress >= target) setComplete(player);
        return progress >= target || progress != before;
    }

    /**
     * Returns whether {@code progress} meets the target, the comparison upstream uses to grant
     * completion in {@code detect} line 113 ({@code totalXP >= rawXP}) and {@code tickTask} line
     * 140. The boundary is inclusive.
     */
    public boolean isSatisfied(long progress, long rawXp) {
        return progress >= rawXp;
    }

    /**
     * Returns the progress value to store in non-consume mode: upstream does not accumulate XP in
     * that mode, it overwrites the stored progress with the player's current XP whenever the two
     * differ ({@code detect} line 107 {@code setUserProgress(pInfo.UUID, plrXP)} and
     * {@code tickTask} line 133). The value is therefore the player's XP itself, so progress can
     * also go down when the player spends XP.
     */
    public long syncedProgress(long playerXp) {
        return playerXp;
    }

    /**
     * Applies the player's current XP to the task, reproducing the state changes of upstream
     * {@code detect} (TaskXP.java:91-116) for a single player:
     * <ul>
     *   <li>{@link #consume} set: {@code cost = }{@link #costToConsume}{@code (rawXp, progress,
     *       playerXp)}. When {@code cost != 0} the progress becomes
     *       {@link #afterConsuming}{@code (progress, cost)} and is stored. <b>Upstream quirk
     *       reproduced on purpose:</b> a negative {@code cost} (progress past the target) is also
     *       written back, moving the progress <em>backwards</em>; upstream then credits the player
     *       with {@code -cost} XP.</li>
     *   <li>{@link #consume} cleared: the progress is overwritten with
     *       {@link #syncedProgress}{@code (playerXp)} whenever the two differ, so it can also go
     *       down.</li>
     * </ul>
     * In both modes the player is marked complete when {@link #isSatisfied}{@code (progress, rawXp)}
     * holds.
     *
     * <p>Reading the player's XP and actually deducting / crediting it ({@code XPHelper}) are not
     * done here; the platform layer computes {@code playerXp} and {@code rawXp} and hands them in,
     * and applies {@code -cost} to the player itself when {@link #consume} is set and a write-back
     * happened. {@code rawXp} is the target in raw XP, i.e. already converted from
     * {@link #amount} levels through {@code XPHelper.getLevelXP} when {@link #levels} is set.
     *
     * <p>Returns {@code true} when the stored progress or the completion flag changed,
     * {@code false} otherwise. Nothing is written when {@code player} is {@code null} or the player
     * is already complete (a completed task is never advanced again). Marking the quest dirty is
     * left to the caller, as with every other event entry point.
     */
    public boolean applyPlayerXp(UUID player, long playerXp, long rawXp) {
        if (player == null || isComplete(player)) {
            return false;
        }
        boolean changed = false;
        long progress = getUsersProgress(player);
        if (consume) {
            long cost = costToConsume(rawXp, progress, playerXp);
            if (cost != 0) {
                progress = afterConsuming(progress, cost);
                setUserProgress(player, progress);
                changed = true;
            }
        } else {
            progress = syncedProgress(playerXp);
            if (progress != getUsersProgress(player)) {
                setUserProgress(player, progress);
                changed = true;
            }
        }
        if (isSatisfied(progress, rawXp)) {
            setComplete(player);
            changed = true;
        }
        return changed;
    }
}
