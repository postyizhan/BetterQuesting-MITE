package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardScoreboard;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Scoreboard reward configuration: a score objective updated when the reward is claimed.
 *
 * <p>Only the configuration is persisted here. Upstream {@code RewardScoreboard.claimReward0}
 * (RewardScoreboard.java:57-87) looks up (or creates) the objective named {@code score} with the
 * criteria registered under {@code type}, then increments or sets the player's score by
 * {@code value} depending on {@code relative}; that needs a live player scoreboard and is
 * deferred with {@code IReward.claimReward} to stages 6/7.
 */
public class RewardScoreboard implements IReward {

    /** Name of the scoreboard objective to create or update. */
    public String score = "Reputation";

    /**
     * Registry name of the objective criteria used when the objective has to be created
     * (upstream reads it with {@code getString("type")}, RewardScoreboard.java:93).
     *
     * <p>Read but never written back: see {@link #writeToNBT}.
     */
    public String type = "dummy";

    /** Points added to ({@code relative}) or assigned to the player's score. */
    public int value = 1;

    /** Whether {@link #value} is added to the current score ({@code true}) or replaces it ({@code false}). */
    public boolean relative = true;

    /**
     * Whether this reward ignores the global "rewards disabled" setting.
     *
     * <p>Upstream declares this field on {@code AbstractReward} (AbstractReward.java:14) with the
     * value of {@code getDefaultIgnoreDisabled()}, whose base implementation returns {@code false}
     * (AbstractReward.java:26-28). That base value is what {@code RewardItem} and {@code RewardXP}
     * keep, so they default to {@code false}. Upstream {@code RewardScoreboard} overrides that method
     * to return {@code true} (RewardScoreboard.java:52-55), which is why this reward's default is
     * {@code true} and differs from those two. Upstream reads the field as
     * {@code hasKey("ignoreDisabled") ? getBoolean("ignoreDisabled") : getDefaultIgnoreDisabled()}
     * (AbstractReward.java:33-36) and uses it in {@code claimReward} to skip the
     * {@code BQ_Settings.noRewards} gate (AbstractReward.java:17-20). The gate itself belongs to
     * the deferred claim path and is not implemented here.
     */
    public boolean ignoreDisabled = true;

    /**
     * Replaces every field.
     *
     * <p>{@code ignoreDisabled} is read first, like upstream's {@code super.readFromNBT}; an absent
     * key yields {@code true}. MITE's {@code getBoolean} throws on any tag that is not a byte
     * (id 1), so the tag id is checked first and a wrongly typed key also reads as {@code true}.
     *
     * <p>{@code score} and {@code type} are read from keys of the same name (upstream
     * RewardScoreboard.java:92-93); an absent {@code score} key reads as {@code "Reputation"} and
     * a wrongly typed one as {@code ""}, like upstream's {@code getString}; {@code type} reads as
     * {@code ""} when absent or wrongly typed.
     *
     * <p>{@code value} follows upstream {@code getInteger("value")} (RewardScoreboard.java:94): an
     * absent key reads as {@code 1} and a wrongly typed one as {@code 0}. It is read through
     * {@link NbtNumbers#readAsInt} rather than {@code getInteger}, because MITE's
     * {@code getInteger} throws on byte / short tags.
     *
     * <p>{@code relative} is read from the {@code relative} key; an absent key yields {@code true}
     * and a wrongly typed one {@code false}. An empty compound therefore reads back as
     * {@code score == "Reputation"}, {@code type == ""}, {@code value == 1}, {@code relative == true},
     * {@code ignoreDisabled == true}; {@code readFromNBT} assigns unconditionally and never
     * consults the field values.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ignoreDisabled = readBooleanOr(nbt, "ignoreDisabled", true);
        score = readStringOr(nbt, "score", "Reputation");
        type = readStringOr(nbt, "type", "");
        value = nbt.hasKey("value") && !NbtCompat.isNumeric(nbt, "value") ? 0
            : nbt.hasKey("value") ? NbtNumbers.readAsInt(nbt.getTag("value")) : 1;
        relative = nbt.hasKey("relative") ? readBooleanOr(nbt, "relative", false) : true;
    }

    /**
     * Writes {@code ignoreDisabled}, {@code score}, {@code type}, {@code value} and {@code relative}
     * unconditionally so the compound keeps a stable shape regardless of values (upstream
     * RewardScoreboard.java:99-106 plus AbstractReward.java:39-42).
     *
     * <p><b>{@code type} is always written as the literal {@code "dummy"}, never as {@link #type}.</b>
     * Upstream hardcodes that value (RewardScoreboard.java:102: {@code json.setString("type", "dummy")}),
     * so a {@code type} read from an existing compound is not written back and is lost on the next
     * save. This is upstream behaviour and is kept as is; {@link #readFromNBT} still honours a
     * non-dummy {@code type} read from legacy data.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ignoreDisabled", ignoreDisabled);
        nbt.setString("score", score);
        nbt.setString("type", "dummy");
        nbt.setInteger("value", value);
        nbt.setBoolean("relative", relative);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardScoreboard.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.scoreboard";
    }

    /**
     * Updates the claiming player's score through
     * {@link RewardClaimTarget#setScore setScore(score, value, relative)}. This is the
     * platform-agnostic counterpart of upstream {@code claimReward0} (RewardScoreboard.java:57-87),
     * which looks up or creates the objective, then increments or sets the score.
     *
     * <p><b>Not done here:</b> upstream creates the objective with the criteria registered under
     * {@link #type} when it does not exist yet (RewardScoreboard.java:63-73) and silently does
     * nothing when the objective is read-only or cannot be created (RewardScoreboard.java:70-78);
     * that is the platform implementation's job, and {@code type} is therefore not passed on.
     *
     * <p>A {@code null} {@code playerId} or {@code target} returns {@code false} without calling
     * the target. {@link #ignoreDisabled} is not consulted here; the global "rewards disabled"
     * switch belongs to the caller.
     *
     * @return the result of {@code setScore}
     */
    @Override
    public boolean claim(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null) {
            return false;
        }
        return target.setScore(score, value, relative);
    }

    private static boolean readBooleanOr(NBTTagCompound nbt, String key, boolean fallback) {
        return NbtCompat.getTagId(nbt, key) == 1 ? nbt.getBoolean(key) : fallback;
    }

    private static String readStringOr(NBTTagCompound nbt, String key, String fallback) {
        if (!nbt.hasKey(key)) {
            return fallback;
        }
        return NbtCompat.getTagId(nbt, key) == 8 ? nbt.getString(key) : "";
    }
}
