package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.loot.LootClaimFrame;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;

/** One stored roll per placed chest and at most one payout per server-resolved identity. */
final class LootChestService {
    private static final int WINDOW_TITLE_LIMIT = 32;
    private static final String CLAIMED = "claimed";
    private static final String EMPTY_TITLE = "Loot Chest";
    private static final LootClaimFrame EMPTY_ROLL = LootClaimFrame.of(EMPTY_TITLE, List.of());
    static final Display EMPTY = new Display(EMPTY_TITLE, List.of());

    private final JsonDocumentStore documents;
    private final LootRegistry groups;

    LootChestService(WorldStorage storage, LootRegistry groups) {
        this.documents = new JsonDocumentStore(storage);
        this.groups = groups;
    }

    /** Called on the server thread. Commit the roll and the claim together before touching inventory. */
    Display open(UUID chestId, UUID playerId, Random random, Consumer<ItemStack> give) {
        String path = "LootChests/" + chestId + ".json";
        try {
            JsonDocumentStore.LoadResult stored = documents.load(path, true);
            boolean firstOpen = stored.outcome() == JsonDocumentStore.Outcome.ABSENT;
            LootClaimFrame frame;
            NBTTagCompound claimed;
            List<ItemStack> stacks;
            if (firstOpen) {
                claimed = new NBTTagCompound();
                try {
                    frame = roll(random);
                    stacks = materialize(frame);
                } catch (RuntimeException invalidGroup) {
                    BetterQuestingMod.LOGGER.warn("Loot Chest {} will stay empty. {}",
                        chestId, invalidGroup.getMessage());
                    frame = EMPTY_ROLL;
                    stacks = List.of();
                }
            } else {
                if (stored.outcome() != JsonDocumentStore.Outcome.LOADED
                    || NbtCompat.getTagId(stored.root(), CLAIMED) != 10) {
                    throw new IOException("Invalid saved roll or claim history");
                }
                frame = LootClaimFrame.decode(stored.root())
                    .orElseThrow(() -> new IOException("Invalid saved loot frame"));
                claimed = stored.root().getCompoundTag(CLAIMED);
                for (String key : NbtCompat.sortedKeys(claimed)) {
                    if (NbtCompat.getTagId(claimed, key) != 1 || !claimed.getBoolean(key)
                        || !UUID.fromString(key).toString().equals(key)) {
                        throw new IOException("Invalid saved claimant");
                    }
                }
                stacks = materialize(frame);
            }

            Display display = Display.from(frame.title(), stacks);
            String claimant = playerId.toString();
            boolean grant = !stacks.isEmpty() && !claimed.hasKey(claimant);
            if (grant) claimed.setBoolean(claimant, true);
            if (firstOpen || grant) {
                NBTTagCompound root = frame.writeToNBT(new NBTTagCompound());
                root.setCompoundTag(CLAIMED, claimed);
                documents.save(path, root, true);
            }
            if (grant) {
                try {
                    stacks.forEach(give);
                } catch (RuntimeException payoutFailure) {
                    BetterQuestingMod.LOGGER.error(
                        "Loot Chest {} payout failed for {} after recording the claim",
                        chestId, playerId, payoutFailure);
                }
            }
            return display;
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Loot Chest {} could not load or store its roll and claims",
                chestId, failure);
            return EMPTY;
        }
    }

    private LootClaimFrame roll(Random random) {
        LootGroup group = groups.getWeightedGroup(random.nextFloat(), random.nextFloat());
        if (group == null) throw new IllegalArgumentException("No loot group is available");
        List<ItemTypeSpec> items = group.getRandomReward(random.nextFloat());
        if (items.isEmpty()) throw new IllegalArgumentException("The selected loot group has no rewards");
        String title = group.name == null || group.name.isBlank() ? EMPTY_TITLE : group.name;
        return LootClaimFrame.of(title.substring(0, Math.min(title.length(), WINDOW_TITLE_LIMIT)), items);
    }

    private static List<ItemStack> materialize(LootClaimFrame frame) {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemTypeSpec reward : frame.rewards()) {
            String itemId = reward.itemId;
            if (!itemId.isEmpty() && itemId.chars().allMatch(Character::isDigit)) itemId = "mite:" + itemId;
            Item item = MiteRewardClaimTarget.findItem(itemId);
            int meta = reward.meta == ItemTypeSpec.WILDCARD_META ? 0 : reward.meta;
            if (item == null || reward.amount <= 0 || meta < 0 || meta >= Short.MAX_VALUE) {
                throw new IllegalArgumentException("Invalid loot item, count or damage for " + itemId);
            }
            ItemStack stack = new ItemStack(item, 1, meta);
            if (reward.tags != null && !reward.tags.hasNoTags()) stack.setTagCompound(reward.tags);
            int limit = Math.min(64, stack.getMaxStackSize());
            if (limit < 1 || (reward.amount - 1) / limit >= LootClaimFrame.MAX_REWARDS - stacks.size()) {
                throw new IllegalArgumentException("The selected reward exceeds 54 legal stacks");
            }
            for (int remaining = reward.amount; remaining > 0; remaining -= limit) {
                ItemStack part = stack.copy();
                part.stackSize = Math.min(remaining, limit);
                stacks.add(part);
            }
        }
        return stacks;
    }

    record Display(String title, List<ItemStack> stacks) {
        static Display from(String title, List<ItemStack> stacks) {
            List<ItemStack> previews = new ArrayList<>(stacks.size());
            for (ItemStack stack : stacks) {
                previews.add(stack.copy().setTagCompound(null));
            }
            return new Display(title.substring(0, Math.min(title.length(), WINDOW_TITLE_LIMIT)), previews);
        }
    }
}
