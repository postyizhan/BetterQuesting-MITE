package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.XpCurve;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * XP reward configuration.
 *
 * <p>Only the configuration is persisted here. Upstream {@code RewardXP.claimReward0}
 * (RewardXP.java:43-45) adds {@code amount} levels, or {@code amount} raw XP when
 * {@code levels} is {@code false}, through {@code XPHelper}; the level-to-XP conversion and the
 * player write need live game objects and are deferred with {@code IReward.claimReward} to
 * stages 6/7.
 */
public class RewardXP implements IReward {

    /** Amount of XP to award: levels when {@link #levels} is set, otherwise raw XP points. */
    public int amount = 1;

    /** Whether {@link #amount} is a level count ({@code true}) or a raw XP amount ({@code false}). */
    public boolean levels = true;

    /**
     * Whether this reward ignores the global "rewards disabled" setting.
     *
     * <p>Upstream declares this field on {@code AbstractReward} (AbstractReward.java:14) with the
     * value of {@code getDefaultIgnoreDisabled()}, which is {@code false} unless a subclass
     * overrides it; {@code RewardXP} does not override it. Upstream reads it as
     * {@code hasKey("ignoreDisabled") ? getBoolean("ignoreDisabled") : getDefaultIgnoreDisabled()}
     * (AbstractReward.java:33-36) and uses it in {@code claimReward} to skip the
     * {@code BQ_Settings.noRewards} gate (AbstractReward.java:17-20).
     *
     * <p>This repository has no {@code AbstractReward} yet, so this class only carries the field
     * and its codec with the same key name and the same {@code false} default. The gate itself
     * belongs to the deferred claim path and is not implemented here.
     */
    public boolean ignoreDisabled = false;

    /**
     * Replaces every field.
     *
     * <p>{@code ignoreDisabled} is read first, like upstream's {@code super.readFromNBT}; an absent
     * key yields {@code false}. MITE's {@code getBoolean} throws on any tag that is not a byte
     * (id 1), so the tag id is checked first and a wrongly typed key reads as {@code false}.
     *
     * <p>{@code amount} follows upstream {@code getInteger("amount")} (RewardXP.java:50): an
     * absent or non-numeric key reads as {@code 0}, unlike {@code TaskXP} which keeps its default.
     * It is read through {@link NbtNumbers#readAsInt} rather than {@code getInteger}, because
     * MITE's {@code getInteger} throws on byte / short tags.
     *
     * <p>{@code levels} is read from the {@code isLevels} key; an absent or wrongly typed key
     * yields {@code false}. An empty compound therefore reads back as {@code amount == 0},
     * {@code levels == false}, {@code ignoreDisabled == false}, which differs from the field
     * defaults; upstream behaves the same way.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ignoreDisabled = readBooleanOrFalse(nbt, "ignoreDisabled");
        amount = NbtCompat.isNumeric(nbt, "amount") ? NbtNumbers.readAsInt(nbt.getTag("amount")) : 0;
        levels = readBooleanOrFalse(nbt, "isLevels");
    }

    /**
     * Writes {@code ignoreDisabled}, {@code amount} and {@code isLevels} unconditionally so the
     * compound keeps a stable shape regardless of values (upstream RewardXP.java:55-60 plus
     * AbstractReward.java:39-42).
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ignoreDisabled", ignoreDisabled);
        nbt.setInteger("amount", amount);
        nbt.setBoolean("isLevels", levels);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardXP.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.xp";
    }

    /**
     * Grants the experience through {@link RewardClaimTarget#grantXp}: {@link XpCurve#levelXp}
     * of {@link #amount} when {@link #levels} is set, otherwise {@link #amount} raw points,
     * mirroring upstream {@code claimReward0} (RewardXP.java:43-45). A negative raw amount is
     * clamped to {@code 0} rather than taking experience away; upstream does not clamp.
     *
     * <p>A {@code null} {@code playerId} or {@code target} returns {@code false} without calling
     * the target. {@link #ignoreDisabled} is not consulted here; the global "rewards disabled"
     * switch belongs to the caller.
     *
     * @return the result of {@code grantXp}
     */
    @Override
    public boolean claim(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null) {
            return false;
        }
        return target.grantXp(levels ? XpCurve.levelXp(amount) : Math.max(0, amount));
    }

    private static boolean readBooleanOrFalse(NBTTagCompound nbt, String key) {
        return NbtCompat.getTagId(nbt, key) == 1 && nbt.getBoolean(key);
    }
}
