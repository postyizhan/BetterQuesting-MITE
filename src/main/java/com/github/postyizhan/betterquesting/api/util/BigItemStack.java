package com.github.postyizhan.betterquesting.api.util;

import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;

/**
 * Container holding {@link ItemStack}s larger than 127, ported from upstream
 * {@code betterquesting.api.utils.BigItemStack} without Forge {@code OreDictionary} or client
 * dependencies. Tracks wildcard metadata separately so MITE's {@code ItemStack.setItemDamage}
 * restriction on non-damageable items never discards {@link #WILDCARD_METADATA}.
 */
public class BigItemStack {
    /** Equivalent of Forge {@code OreDictionary.WILDCARD_VALUE}. */
    public static final int WILDCARD_METADATA = 32767;

    public int stackSize;
    private String oreDict = "";
    private ItemStack baseStack;
    private boolean wildcardMetadata;

    public BigItemStack(ItemStack stack) {
        if (stack == null) {
            throw new NullPointerException("stack");
        }
        this.baseStack = stack.copy();
        this.stackSize = this.baseStack.stackSize;
        this.baseStack.stackSize = 1;
        this.wildcardMetadata = false;
    }

    public BigItemStack(Block block) {
        this(block, 1, 0);
    }

    public BigItemStack(Block block, int amount) {
        this(block, amount, 0);
    }

    public BigItemStack(Block block, int amount, int damage) {
        this.wildcardMetadata = isWildcard(damage);
        int concreteMeta = this.wildcardMetadata ? 0 : Math.max(0, damage);
        this.baseStack = new ItemStack(block, 1, concreteMeta);
        this.stackSize = amount;
    }

    public BigItemStack(Item item) {
        this(item, 1, 0);
    }

    public BigItemStack(Item item, int amount) {
        this(item, amount, 0);
    }

    public BigItemStack(Item item, int amount, int damage) {
        this.wildcardMetadata = isWildcard(damage);
        int concreteMeta = this.wildcardMetadata ? 0 : Math.max(0, damage);
        this.baseStack = new ItemStack(item, 1, concreteMeta);
        this.stackSize = amount;
    }

    public static BigItemStack fromItemTypeSpec(ItemTypeSpec spec, int count) {
        if (spec == null || spec.itemId == null || spec.itemId.isEmpty()) {
            return null;
        }
        Item item = MiteItemLookup.findTaskItem(spec.itemId);
        if (item == null) {
            return null;
        }
        BigItemStack stack = new BigItemStack(item, count, spec.meta);
        if (spec.tags != null && !spec.tags.hasNoTags()) {
            stack.setTagCompound((NBTTagCompound) spec.tags.copy());
        }
        if (spec.oreDict != null) {
            stack.setOreDict(spec.oreDict);
        }
        return stack;
    }

    private static boolean isWildcard(int damage) {
        return damage < 0 || damage == WILDCARD_METADATA;
    }

    public boolean isWildcardMetadata() {
        return wildcardMetadata;
    }

    public BigItemStack setWildcardMetadata(boolean wildcard) {
        this.wildcardMetadata = wildcard;
        return this;
    }

    public ItemStack getBaseStack() {
        return baseStack;
    }

    public boolean hasOreDict() {
        return this.oreDict != null && !this.oreDict.isEmpty();
    }

    public String getOreDict() {
        return this.oreDict;
    }

    public BigItemStack setOreDict(String ore) {
        this.oreDict = ore == null ? "" : ore;
        return this;
    }

    public NBTTagCompound getTagCompound() {
        return baseStack.getTagCompound();
    }

    public void setTagCompound(NBTTagCompound tags) {
        baseStack.setTagCompound(tags);
    }

    public boolean hasTagCompound() {
        return baseStack.hasTagCompound();
    }

    public List<ItemStack> getCombinedStacks() {
        List<ItemStack> list = new ArrayList<>();
        int remaining = Math.max(1, stackSize);
        int maxStack = Math.max(1, baseStack.getMaxStackSize());
        while (remaining > 0) {
            int size = Math.min(remaining, maxStack);
            ItemStack stack = baseStack.copy();
            stack.stackSize = size;
            list.add(stack);
            remaining -= size;
        }
        return list;
    }

    public BigItemStack copy() {
        BigItemStack copy = new BigItemStack(baseStack.copy());
        copy.stackSize = this.stackSize;
        copy.oreDict = this.oreDict;
        copy.wildcardMetadata = this.wildcardMetadata;
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        if (other == baseStack) return true;
        if (other instanceof ItemStack stack) {
            return baseStack.itemID == stack.itemID
                && baseStack.getItemSubtype() == stack.getItemSubtype()
                && baseStack.getItemDamage() == stack.getItemDamage()
                && ItemStack.areItemStackTagsEqual(baseStack, stack);
        }
        return super.equals(other);
    }

    public static BigItemStack loadItemStackFromNBT(NBTTagCompound nbt) {
        if (nbt == null || !nbt.hasKey("id")) {
            return null;
        }
        Item item = resolveItem(nbt);
        if (item == null) {
            return null;
        }
        int count = NbtCompat.isNumeric(nbt, "Count") ? NbtNumbers.readAsInt(nbt.getTag("Count")) : 1;
        int damage = NbtCompat.isNumeric(nbt, "Damage") ? NbtNumbers.readAsInt(nbt.getTag("Damage")) : 0;
        boolean wildcard = isWildcard(damage);
        int concreteMeta = wildcard ? 0 : Math.max(0, damage);

        BigItemStack bigStack = new BigItemStack(item, count, wildcard ? WILDCARD_METADATA : concreteMeta);
        if (NbtCompat.getTagId(nbt, "tag") == 10) {
            bigStack.setTagCompound((NBTTagCompound) nbt.getCompoundTag("tag").copy());
        }
        if (NbtCompat.getTagId(nbt, "OreDict") == 8) {
            bigStack.setOreDict(nbt.getString("OreDict"));
        }
        return bigStack;
    }

    private static Item resolveItem(NBTTagCompound nbt) {
        int idType = NbtCompat.getTagId(nbt, "id");
        if (idType >= 1 && idType <= 6) {
            int id = NbtNumbers.readAsInt(nbt.getTag("id"));
            return id >= 0 && id < Item.itemsList.length ? Item.itemsList[id] : null;
        }
        if (idType == 8) {
            return MiteItemLookup.findTaskItem(nbt.getString("id"));
        }
        return null;
    }

    public void readFromNBT(NBTTagCompound tags) {
        BigItemStack loaded = loadItemStackFromNBT(tags);
        if (loaded == null) return;
        this.baseStack = loaded.baseStack;
        this.oreDict = loaded.oreDict;
        this.stackSize = loaded.stackSize;
        this.wildcardMetadata = loaded.wildcardMetadata;
    }

    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        Item item = baseStack.getItem();
        if (item != null) {
            var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS);
            var key = registry == null ? null : registry.getRegistry().getKey(item);
            nbt.setString("id", key == null ? "mite:" + item.itemID : key.toString());
            int questDamage = wildcardMetadata
                ? WILDCARD_METADATA
                : (item.isDamageable() ? baseStack.getItemDamage() : baseStack.getItemSubtype());
            nbt.setInteger("Damage", questDamage);
        } else {
            nbt.setString("id", "minecraft:air");
            nbt.setInteger("Damage", 0);
        }
        nbt.setInteger("Count", this.stackSize);
        nbt.setString("OreDict", this.getOreDict());
        if (baseStack.hasTagCompound()) {
            nbt.setTag("tag", baseStack.getTagCompound().copy());
        }
        return nbt;
    }
}
