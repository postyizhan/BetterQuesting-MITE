package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardTagSubstitution;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardChoice;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Choice reward configuration: the player picks one of several item stacks to receive.
 *
 * <p>Only the configuration is persisted here. Upstream {@code RewardChoice.claimReward0}
 * (RewardChoice.java:108-152) copies the selected stack, substitutes {@code VAR_NAME} /
 * {@code VAR_UUID} inside the stack tags and then adds the stack to the player's inventory or
 * drops it. The substitution is ported in {@link #claim} through {@link RewardTagSubstitution};
 * handing the stack to a real inventory remains the platform {@link RewardClaimTarget}'s job.
 *
 * <p>{@link #choices} holds {@link ItemTypeSpec}s rather than upstream's {@code BigItemStack}s,
 * for the same reason as {@link RewardItem#items}: the save format is the same, but the item is a
 * registry name string, so this class touches no item registry.
 */
public class RewardChoice implements IReward {

    /** Selectable item stacks in list order; each is written as one compound under {@code choices}. */
    public final List<ItemTypeSpec> choices = new ArrayList<>();

    /**
     * Whether this reward ignores the global "rewards disabled" setting.
     *
     * <p>Upstream declares this field on {@code AbstractReward} (AbstractReward.java:14) with the
     * value of {@code getDefaultIgnoreDisabled()}, which is {@code false} unless a subclass
     * overrides it; {@code RewardChoice} does not override it. Upstream reads it as
     * {@code hasKey("ignoreDisabled") ? getBoolean("ignoreDisabled") : getDefaultIgnoreDisabled()}
     * (AbstractReward.java:33-36). The gate itself belongs to the deferred claim path and is not
     * implemented here.
     */
    public boolean ignoreDisabled = false;

    /**
     * Selected choice index per player UUID, valid only within this object's lifetime.
     *
     * <p>Upstream declares the same map (RewardChoice.java:43) and never writes it to NBT: its
     * {@code writeToNBT} (RewardChoice.java:164-173) only stores {@link #choices} and
     * {@code ignoreDisabled}, so the selection is not persisted here either and starts empty on
     * every load.
     */
    private final TreeMap<UUID, Integer> selected = new TreeMap<>();

    /**
     * Returns the index this UUID selected, or {@code -1} when there is no record. A {@code null}
     * UUID also returns {@code -1}: {@code TreeMap.get(null)} throws, and upstream's
     * {@code getSelecton} (RewardChoice.java:55-61) has no null handling to preserve here.
     */
    public int getSelection(UUID uuid) {
        if (uuid == null || !selected.containsKey(uuid)) {
            return -1;
        }
        return selected.get(uuid);
    }

    /**
     * Records the selected index for this UUID, replacing any earlier record. A {@code null} UUID
     * is ignored, because {@code TreeMap.put(null, ..)} would throw.
     */
    public void setSelection(UUID uuid, int value) {
        if (uuid == null) {
            return;
        }
        selected.put(uuid, value);
    }

    /**
     * Pure part of upstream {@code RewardChoice.canClaim} (RewardChoice.java:100-106): with no
     * {@link #choices} every recorded UUID is claimable; otherwise only a recorded UUID whose
     * index lies in {@code [0, choices.size())} is. A UUID without a record, or a {@code null}
     * UUID, is never claimable.
     */
    public boolean isSelectionClaimable(UUID uuid) {
        if (uuid == null || !selected.containsKey(uuid)) {
            return false;
        }
        int index = selected.get(uuid);
        return choices.isEmpty() || (index >= 0 && index < choices.size());
    }

    /** Returns how many UUIDs currently hold a selection record. */
    public int selectionCount() {
        return selected.size();
    }

    /**
     * Replaces every field.
     *
     * <p>{@code ignoreDisabled} is read first, like upstream's {@code super.readFromNBT}; an absent
     * key yields {@code false}. MITE's {@code getBoolean} throws on any tag that is not a byte
     * (id 1), so the tag id is checked first and a wrongly typed key reads as {@code false}.
     *
     * <p>{@link #choices} is cleared and rebuilt from the {@code choices} list (upstream
     * RewardChoice.java:154-162), which is read through {@link NbtCompat#getListOrEmpty}; only
     * compound elements (id 10) become specs, anything else is skipped.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ignoreDisabled = NbtCompat.getTagId(nbt, "ignoreDisabled") == 1 && nbt.getBoolean("ignoreDisabled");
        choices.clear();
        NBTTagList choiceList = NbtCompat.getListOrEmpty(nbt, "choices");
        for (NBTBase element : NbtCompat.elements(choiceList)) {
            if (element.getId() != 10) {
                continue;
            }
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.readFromNBT((NBTTagCompound) element);
            choices.add(spec);
        }
    }

    /**
     * Writes {@code ignoreDisabled} and the {@code choices} list, one compound per choice, both
     * unconditionally; the list is written even when {@link #choices} is empty, like upstream
     * (RewardChoice.java:164-173). {@link #selected} is not written.
     *
     * <p>{@link ItemTypeSpec#writeToNBT} detaches the {@code tag} compound itself, so a later
     * change to {@code spec.tags} cannot leak into the already written NBT and no copy is needed
     * here.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ignoreDisabled", ignoreDisabled);
        NBTTagList choiceList = new NBTTagList();
        for (ItemTypeSpec spec : choices) {
            choiceList.appendTag(spec.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("choices", choiceList);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardChoice.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.choice";
    }

    /**
     * Hands the selected entry of {@link #choices} to the target through
     * {@link RewardClaimTarget#giveItem}. This is the platform-agnostic counterpart of upstream
     * {@code claimReward0} (RewardChoice.java:109-152), which copies the selected stack,
     * substitutes {@code VAR_NAME} / {@code VAR_UUID} and adds it to the player's inventory.
     *
     * <p>The selected index is this object's own in-memory record, read through
     * {@link #getSelection(UUID)}: the GUI records it there and the target is not asked for
     * it. {@link #isSelectionClaimable} is checked first with {@code playerId}: without a recorded
     * selection the claim is {@code false} and nothing is given. That mirrors upstream
     * {@code canClaim} (RewardChoice.java:101-106), which the caller is expected to have
     * consulted. The index is validated the same way as upstream (RewardChoice.java:120-126): an
     * index outside {@code [0, choices.size())} returns {@code false} without giving anything.
     *
     * <p>The {@code VAR_NAME} / {@code VAR_UUID} substitution is applied through
     * {@link RewardTagSubstitution} on a detached copy, exactly like {@link RewardItem#claim};
     * upstream's rejection of a zero-sized stack
     * (RewardChoice.java:131-134) is not repeated, consistent with {@link RewardItem#claim}.
     *
     * <p>A {@code null} {@code playerId} or {@code target} returns {@code false} without calling
     * the target. {@link #ignoreDisabled} is not consulted here; the global "rewards disabled"
     * switch belongs to the caller.
     *
     * @return the result of {@code giveItem} for the selected entry
     */
    @Override
    public boolean claim(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null || !isSelectionClaimable(playerId)) {
            return false;
        }
        return claimSelection(playerId, target, getSelection(playerId));
    }

    /** Validates a server-supplied option index before reserving the player's selection. */
    public boolean hasClaimableOption(int index) {
        return index >= 0 && index < choices.size() && choices.get(index) != null && choices.get(index).amount > 0;
    }

    /** Issues the already validated option from the player's durable claim. */
    public boolean claimSelection(UUID playerId, RewardClaimTarget target, int index) {
        if (index < 0 || index >= choices.size()) return false;
        return RewardItem.giveStack(playerId, target, choices.get(index));
    }
}
