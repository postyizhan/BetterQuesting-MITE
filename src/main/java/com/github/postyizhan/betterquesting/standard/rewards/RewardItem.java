package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardTagSubstitution;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Item reward configuration: a list of item stacks handed out when the reward is claimed.
 *
 * <p>Only the configuration is persisted here. Upstream {@code RewardItem.claimReward0}
 * (RewardItem.java:49-71) copies each stack, substitutes {@code VAR_NAME} / {@code VAR_UUID}
 * inside the stack tags and then adds the stack to the player's inventory or drops it. The
 * substitution is ported in {@link #claim} through {@link RewardTagSubstitution}; handing the
 * stack to a real inventory remains the platform {@link RewardClaimTarget}'s job.
 *
 * <p>{@link #items} holds {@link ItemTypeSpec}s rather than upstream's {@code BigItemStack}s:
 * the save format is the same, but the item is a registry name string, so this class touches
 * no item registry.
 */
public class RewardItem implements IReward {

    /** Rewarded item stacks in list order; each is written as one compound under {@code rewards}. */
    public final List<ItemTypeSpec> items = new ArrayList<>();

    /**
     * Whether this reward ignores the global "rewards disabled" setting.
     *
     * <p>Upstream declares this field on {@code AbstractReward} (AbstractReward.java:14) with the
     * value of {@code getDefaultIgnoreDisabled()}, which is {@code false} unless a subclass
     * overrides it; {@code RewardItem} does not override it. Upstream reads it as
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
     * <p>{@link #items} is cleared and rebuilt from the {@code rewards} list (upstream
     * RewardItem.java:76-85), which is read through {@link NbtCompat#getListOrEmpty}; only
     * compound elements (id 10) become specs, anything else is skipped. Each spec is read with
     * {@link ItemTypeSpec#readFromNBT}.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ignoreDisabled = readBooleanOrFalse(nbt, "ignoreDisabled");
        items.clear();
        NBTTagList rewardList = NbtCompat.getListOrEmpty(nbt, "rewards");
        for (NBTBase element : NbtCompat.elements(rewardList)) {
            if (element.getId() != 10) {
                continue;
            }
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.readFromNBT((NBTTagCompound) element);
            items.add(spec);
        }
    }

    /**
     * Writes {@code ignoreDisabled} and the {@code rewards} list, one compound per item, both
     * unconditionally; the list is written even when {@link #items} is empty, like upstream
     * (RewardItem.java:89-97).
     *
     * <p>{@link ItemTypeSpec#writeToNBT} detaches the {@code tag} compound itself, so the
     * written element never aliases {@code spec.tags} and no copy is needed here.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ignoreDisabled", ignoreDisabled);
        NBTTagList rewardList = new NBTTagList();
        for (ItemTypeSpec spec : items) {
            rewardList.appendTag(spec.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("rewards", rewardList);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardItem.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.item";
    }

    /**
     * Hands every entry of {@link #items} to the target, in list order, through
     * {@link RewardClaimTarget#giveItem}. This is the platform-agnostic counterpart of upstream
     * {@code claimReward0} (RewardItem.java:50-71), which adds each stack to the player's
     * inventory or drops it.
     *
     * <p><b>Partial success:</b> the list is walked to the end even when an entry fails, so the
     * entries before and after a failed one are still handed out; the result is {@code false}
     * whenever at least one {@code giveItem} call returned {@code false}. There is no rollback.
     * Upstream also never reports a failure (it drops what does not fit), so this return value is
     * stricter than upstream.
     *
     * <p>An empty {@link #items} list is a no-op and returns {@code true}: there is nothing to
     * hand out, so nothing can fail. A {@code null} {@code playerId} or {@code target} returns
     * {@code false} without touching the target.
     *
     * <p>{@link #ignoreDisabled} is not consulted here; the global "rewards disabled" switch
     * belongs to the caller.
     *
     * @return {@code true} when every entry was handed out in full
     */
    @Override
    public boolean claim(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null) {
            return false;
        }
        boolean allGiven = true;
        for (int index = 0; index < items.size(); index++) {
            if (!claimItem(playerId, target, index)) {
                allGiven = false;
            }
        }
        return allGiven;
    }

    /** Issues one stack so the server can persist payout progress between stacks. */
    public boolean claimItem(UUID playerId, RewardClaimTarget target, int index) {
        return giveStack(playerId, target, items.get(index));
    }

    public static boolean giveStack(UUID playerId, RewardClaimTarget target, ItemTypeSpec spec) {
        return target.giveItem(spec.itemId, spec.meta, spec.amount,
            RewardTagSubstitution.substitute(spec.tags, playerId, target));
    }

    private static boolean readBooleanOrFalse(NBTTagCompound nbt, String key) {
        return NbtCompat.getTagId(nbt, key) == 1 && nbt.getBoolean(key);
    }
}
