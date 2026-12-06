package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** The rolled stacks in a claim, in payout order within each reward slot. */
public final class QuestClaimLoot {
    static final QuestClaimLoot EMPTY = new QuestClaimLoot(new byte[0], Map.of());
    private static final int MAX_BYTES = (int) QuestLootPersistence.MAX_DOCUMENT_BYTES;
    private static final NbtLimits LIMITS = new NbtLimits(128, MAX_BYTES, 65_535,
        RewardLootGroup.MAX_STACKS, 65_535, MAX_BYTES, MAX_BYTES / Integer.BYTES, MAX_BYTES);

    private final byte[] encoded;
    private final Map<Integer, List<ItemTypeSpec>> rolls;

    private QuestClaimLoot(byte[] encoded, Map<Integer, List<ItemTypeSpec>> rolls) {
        this.encoded = encoded;
        this.rolls = Map.copyOf(rolls);
    }

    public static QuestClaimLoot capture(Map<Integer, List<ItemTypeSpec>> rolls) throws IOException {
        var slots = new NBTTagList();
        int stacks = 0;
        for (var roll : rolls.entrySet()) {
            stacks += roll.getValue().size();
            if (stacks > RewardLootGroup.MAX_STACKS) throw new IllegalArgumentException("Too many rolled stacks");
            var slot = new NBTTagCompound();
            slot.setInteger("slot", roll.getKey());
            var items = new NBTTagList();
            for (var item : roll.getValue()) {
                if (item == null || item.itemId == null || item.itemId.isEmpty() || item.amount < 0 || item.meta < 0) {
                    throw new IllegalArgumentException("Invalid rolled item");
                }
                var tag = item.writeToNBT(new NBTTagCompound());
                if (item.meta == ItemTypeSpec.WILDCARD_META) tag.setInteger("Damage", 0);
                items.appendTag(tag);
            }
            slot.setTag("items", items);
            slots.appendTag(slot);
        }
        var root = new NBTTagCompound();
        root.setTag("slots", slots);
        return fromNbt(BoundedNbtWireCodec.encode(root, LIMITS), root);
    }

    static QuestClaimLoot read(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_BYTES) throw new IOException("Invalid claim loot length");
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length) throw new IOException("Truncated claim loot");
        var root = BoundedNbtWireCodec.decode(bytes, LIMITS)
            .orElseThrow(() -> new IOException("Invalid claim loot NBT"));
        return fromNbt(bytes, root);
    }

    private static QuestClaimLoot fromNbt(byte[] bytes, NBTTagCompound root) throws IOException {
        var slots = NbtCompat.getListOrEmpty(root, "slots");
        if (slots.tagCount() == 0) throw new IOException("Missing loot reward slots");
        Map<Integer, List<ItemTypeSpec>> result = new LinkedHashMap<>();
        int stacks = 0;
        for (int i = 0; i < slots.tagCount(); i++) {
            var slot = NbtCompat.getCompoundAt(slots, i);
            if (slot == null || NbtCompat.getTagId(slot, "slot") != 3 || NbtCompat.getTagId(slot, "items") != 9) {
                throw new IOException("Invalid claim loot slot");
            }
            int index = slot.getInteger("slot");
            var items = NbtCompat.getListOrEmpty(slot, "items");
            stacks += items.tagCount();
            if (index < 0 || result.containsKey(index) || stacks > RewardLootGroup.MAX_STACKS) {
                throw new IOException("Invalid claim loot slot or stack count");
            }
            List<ItemTypeSpec> captured = new ArrayList<>();
            for (int j = 0; j < items.tagCount(); j++) {
                var tag = NbtCompat.getCompoundAt(items, j);
                if (tag == null || NbtCompat.getTagId(tag, "id") != 8 || NbtCompat.getTagId(tag, "Count") != 3
                    || NbtCompat.getTagId(tag, "Damage") != 3 || NbtCompat.getTagId(tag, "tag") != 10
                    || tag.getString("id").isEmpty() || tag.getInteger("Count") < 0 || tag.getInteger("Damage") < 0) {
                    throw new IOException("Invalid claim loot item");
                }
                var item = new ItemTypeSpec();
                item.readFromNBT(tag);
                captured.add(item);
            }
            result.put(index, List.copyOf(captured));
        }
        return new QuestClaimLoot(bytes, result);
    }

    void write(DataOutputStream output) throws IOException {
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    public int slots() {
        return rolls.size();
    }

    public List<ItemTypeSpec> stacks(int slot) {
        return rolls.get(slot);
    }
}
