package com.github.postyizhan.betterquesting.client.gui2.standard;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import javax.annotation.Nullable;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;

/**
 * Headless-safe resolver turning {@link ItemTypeSpec}, {@link BlockTypeSpec}, and vanilla icon
 * references into {@link BigItemStack}s. Never touches {@code Item.*} or {@code Block.*} static
 * fields when {@link Minecraft#getMinecraft()} is {@code null} (avoids {@code StatList.<clinit>}
 * failures in unit tests).
 */
public final class ItemSpecResolver {
    private ItemSpecResolver() {
    }

    public static boolean isBootstrapped() {
        try {
            return Minecraft.getMinecraft() != null;
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    @Nullable
    public static BigItemStack resolveItem(@Nullable ItemTypeSpec spec) {
        if (spec == null || !isBootstrapped()) {
            return null;
        }
        try {
            Item item = MiteItemLookup.findTaskItem(spec.itemId);
            if (item == null) {
                return null;
            }
            int meta = spec.meta < 0 ? 32767 : spec.meta;
            ItemStack base = new ItemStack(item, 1, meta);
            if (spec.tags != null) {
                base.setTagCompound((NBTTagCompound) spec.tags.copy());
            }
            BigItemStack big = new BigItemStack(base);
            big.stackSize = Math.max(1, spec.amount);
            if (spec.hasOreDict()) {
                big.setOreDict(spec.oreDict);
            }
            return big;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    public static BigItemStack resolveBlock(@Nullable BlockTypeSpec spec) {
        if (spec == null || !isBootstrapped()) {
            return null;
        }
        try {
            Block block = findBlock(spec.blockId);
            if (block == null) {
                Item item = MiteItemLookup.findTaskItem(spec.blockId);
                if (item == null) return null;
                int meta = spec.meta < 0 ? 32767 : spec.meta;
                ItemStack base = new ItemStack(item, 1, meta);
                BigItemStack big = new BigItemStack(base);
                big.stackSize = Math.max(1, spec.amount);
                return big;
            }
            int meta = spec.meta < 0 ? 32767 : spec.meta;
            ItemStack base = new ItemStack(block, 1, meta);
            if (spec.tags != null) {
                base.setTagCompound((NBTTagCompound) spec.tags.copy());
            }
            BigItemStack big = new BigItemStack(base);
            big.stackSize = Math.max(1, spec.amount);
            if (spec.oreDict != null && !spec.oreDict.isEmpty()) {
                big.setOreDict(spec.oreDict);
            }
            return big;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    private static Block findBlock(@Nullable String id) {
        if (id == null || id.isEmpty()) return null;
        try {
            var remapper = RegistryRemapper.<Block>getRegistryRemapper(RegistryIds.BLOCKS);
            if (remapper != null) {
                var registry = remapper.getRegistry();
                Block exact = registry.getValue(registry.toKeyType(new Identifier(id)));
                if (exact != null) return exact;
                String stripped = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
                if (!stripped.contains(":")) {
                    Block vanilla = registry.getValue(registry.toKeyType(new Identifier("minecraft", stripped)));
                    if (vanilla != null) return vanilla;
                }
            }
            String num = id.startsWith("mite:") ? id.substring("mite:".length()) : id;
            int blockId = Integer.parseInt(num);
            if (blockId >= 0 && blockId < Block.blocksList.length) {
                return Block.blocksList[blockId];
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return null;
    }

    public static String displayName(@Nullable BigItemStack stack, @Nullable String fallbackId) {
        if (stack != null) {
            try {
                ItemStack base = stack.getBaseStack();
                if (base != null && base.getItem() != null) {
                    String name = base.getDisplayName();
                    if (name != null && !name.isEmpty()) {
                        return TextFormattingUtils.stripFormatting(name);
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        return fallbackId == null || fallbackId.isEmpty() ? "?" : fallbackId;
    }

    @Nullable
    public static BigItemStack workbenchIcon() {
        if (!isBootstrapped()) return null;
        try {
            return Block.workbench == null ? null : new BigItemStack(Block.workbench);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    public static BigItemStack furnaceIcon() {
        if (!isBootstrapped()) return null;
        try {
            return Block.furnaceIdle == null ? null : new BigItemStack(Block.furnaceIdle);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    public static BigItemStack anvilIcon() {
        if (!isBootstrapped()) return null;
        try {
            return Block.anvil == null ? null : new BigItemStack(Block.anvil);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    public static BigItemStack commandBlockIcon() {
        if (!isBootstrapped()) return null;
        try {
            return Block.commandBlock == null ? null : new BigItemStack(Block.commandBlock);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    public static BigItemStack expBottleIcon() {
        if (!isBootstrapped()) return null;
        try {
            return Item.expBottle == null ? null : new BigItemStack(Item.expBottle);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }
}
