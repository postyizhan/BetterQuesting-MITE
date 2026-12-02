package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardQuestCompletion;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Quest completion reward configuration: claiming it marks one other quest as complete.
 *
 * <p>Only the configuration is persisted here. Upstream {@code RewardQuestCompletion.claimReward0}
 * (RewardQuestCompletion.java:52-81) looks the target quest up in the quest database, marks it
 * complete for the claiming player, dirties the quest cache and posts a preset notice unless
 * {@link #isSilent} is set; that needs live player, database and cache objects and is deferred
 * with {@code IReward.claimReward} to stages 6/7.
 */
public class RewardQuestCompletion implements IReward {

    /** Quest that is marked complete when this reward is claimed; {@code null} means "do nothing". */
    public UUID questNum = null;

    /** Whether claiming skips the completion notice of the target quest. */
    public boolean isSilent = false;

    /**
     * Whether this reward ignores the global "rewards disabled" setting.
     *
     * <p>Upstream declares this field on {@code AbstractReward} (AbstractReward.java:14) with the
     * value of {@code getDefaultIgnoreDisabled()}. Upstream {@code RewardQuestCompletion} overrides
     * that method to return {@code true} (RewardQuestCompletion.java:47-50), which is why this
     * reward's default is {@code true} and differs from {@code RewardItem} / {@code RewardXP}.
     * Upstream reads the field as
     * {@code hasKey("ignoreDisabled") ? getBoolean("ignoreDisabled") : getDefaultIgnoreDisabled()}
     * (AbstractReward.java:33-36). The gate itself belongs to the deferred claim path and is not
     * implemented here.
     */
    public boolean ignoreDisabled = true;

    /**
     * Replaces every field.
     *
     * <p>{@code ignoreDisabled} is read first, like upstream's {@code super.readFromNBT}; an absent
     * or wrongly typed key yields {@code true}. MITE's {@code getBoolean} throws on any tag that is
     * not a byte (id 1), so the tag id is checked first.
     *
     * <p>{@code isSilent} is read from the {@code isSilent} key (upstream
     * RewardQuestCompletion.java:86); an absent or wrongly typed key yields {@code false}.
     *
     * <p>The quest id is read like upstream RewardQuestCompletion.java:87-95: the {@code questID}
     * string through {@link NbtUuid.UuidValueType#QUEST#tryReadIdString} first; if that has no
     * value, a numeric {@code quest} tag (ids 1..6, upstream's {@code hasKey("quest", 99)}) is
     * treated as a legacy quest line number and converted with
     * {@link UuidConverter#convertLegacyId}; otherwise {@link #questNum} becomes {@code null}.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ignoreDisabled = NbtCompat.getTagId(nbt, "ignoreDisabled") == 1 ? nbt.getBoolean("ignoreDisabled") : true;
        isSilent = NbtCompat.getTagId(nbt, "isSilent") == 1 && nbt.getBoolean("isSilent");
        Optional<UUID> uuid = NbtUuid.UuidValueType.QUEST.tryReadIdString(nbt);
        if (uuid.isPresent()) {
            questNum = uuid.get();
        } else if (NbtCompat.isNumeric(nbt, "quest")) {
            questNum = UuidConverter.convertLegacyId(NbtNumbers.readAsInt(nbt.getTag("quest")));
        } else {
            questNum = null;
        }
    }

    /**
     * Writes {@code ignoreDisabled}, {@code isSilent} and {@code questID} unconditionally (upstream
     * RewardQuestCompletion.java:98-104 plus AbstractReward.java:39-42). {@code questID} is written
     * by {@link NbtUuid.UuidValueType#QUEST#writeIdString}, which stores {@code ""} for a
     * {@code null} {@link #questNum}; the legacy numeric {@code quest} key is never written.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ignoreDisabled", ignoreDisabled);
        nbt.setBoolean("isSilent", isSilent);
        NbtUuid.UuidValueType.QUEST.writeIdString(questNum, nbt);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardQuestCompletion.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.questcompletion";
    }

    /**
     * Marks {@link #questNum} complete for the claiming player through
     * {@link RewardClaimTarget#completeQuest completeQuest(questNum, target.nowMillis())}. This is
     * the platform-agnostic counterpart of upstream {@code claimReward0}
     * (RewardQuestCompletion.java:53-81), which passes {@code System.currentTimeMillis()}.
     *
     * <p>A {@code null} {@link #questNum} returns {@code false} without calling the target, like
     * upstream's early return (RewardQuestCompletion.java:54-56). The timestamp comes from the
     * target's {@link RewardClaimTarget#nowMillis()}; {@code 0} is forwarded as is and means the
     * time is unknown.
     *
     * <p><b>Not handled here:</b> {@link #isSilent} only controls whether the target quest's
     * completion notice is posted (upstream RewardQuestCompletion.java:79), so it is not passed on
     * and does not change the result. Upstream also skips an already-complete quest
     * (RewardQuestCompletion.java:75) and refreshes the player's quest cache
     * (RewardQuestCompletion.java:77-78); both belong to the platform implementation.
     *
     * <p>A {@code null} {@code playerId} or {@code target} returns {@code false} without calling
     * the target. {@link #ignoreDisabled} is not consulted here; the global "rewards disabled"
     * switch belongs to the caller.
     *
     * @return the result of {@code completeQuest}
     */
    @Override
    public boolean claim(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null || questNum == null) {
            return false;
        }
        return target.completeQuest(questNum, target.nowMillis());
    }
}
