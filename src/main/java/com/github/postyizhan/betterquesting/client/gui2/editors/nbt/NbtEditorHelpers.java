package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityListAccessor;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.EntityListEntry;
import net.minecraft.EntityPig;
import net.minecraft.Item;
import net.minecraft.Minecraft;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.World;

/**
 * MITE 1.6.4 NBT conversion and list-mutation helpers backing the NBT editor and item/entity
 * selection screens. Uses {@link NbtCompat}, {@link MiteItemLookup}, {@link EntityListAccessor},
 * and {@link EntityList} without Forge registries or {@code FluidRegistry}.
 */
public final class NbtEditorHelpers {
    private NbtEditorHelpers() {
    }

    public static void clearCompoundTag(@Nullable NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        for (String key : NbtCompat.sortedKeys(tag)) {
            tag.removeTag(key);
        }
    }

    public static boolean isItemCompound(@Nullable NBTTagCompound nbt) {
        if (nbt == null || !nbt.hasKey("id")
            || !NbtCompat.isNumeric(nbt, "Count")
            || !NbtCompat.isNumeric(nbt, "Damage")) {
            return false;
        }
        return resolveItem(nbt) != null;
    }

    @Nullable
    private static Item resolveItem(NBTTagCompound nbt) {
        int idType = NbtCompat.getTagId(nbt, "id");
        if (idType == 8) {
            String id = nbt.getString("id");
            return id == null || id.isEmpty() ? null : MiteItemLookup.findTaskItem(id);
        }
        if (idType >= 1 && idType <= 6) {
            int id = NbtNumbers.readAsInt(nbt.getTag("id"));
            return Item.itemsList != null && id >= 0 && id < Item.itemsList.length ? Item.itemsList[id] : null;
        }
        return null;
    }

    public static boolean isEntityCompound(@Nullable NBTTagCompound nbt) {
        if (nbt == null || NbtCompat.getTagId(nbt, "id") != 8) {
            return false;
        }
        return isKnownEntityId(nbt.getString("id"));
    }

    public static boolean isKnownEntityId(@Nullable String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        try {
            return EntityListAccessor.bq$getStringToClassMapping().containsKey(id);
        } catch (AssertionError ignored) {
            // Mixin accessor stub is untransformed inside headless unit tests.
            if (EntityList.entries != null) {
                for (Object raw : EntityList.entries) {
                    if (raw instanceof EntityListEntry entry && id.equals(entry.name)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    public static NBTTagCompound itemStackToNbt(@Nullable BigItemStack stack, NBTTagCompound nbt) {
        if (stack != null && nbt != null) {
            stack.writeToNBT(nbt);
        }
        return nbt;
    }

    @Nullable
    public static BigItemStack nbtToItemStack(@Nullable NBTTagCompound nbt) {
        return nbt == null ? null : BigItemStack.loadItemStackFromNBT(nbt);
    }

    public static NBTTagCompound entityToNbt(@Nullable Entity entity, NBTTagCompound tags) {
        if (entity == null || tags == null) {
            return tags;
        }
        entity.writeToNBTOptional(tags);
        String id = EntityList.getEntityString(entity);
        tags.setString("id", id != null ? id : "");
        return tags;
    }

    @Nullable
    public static Entity nbtToEntity(@Nullable NBTTagCompound tags) {
        Minecraft mc = Minecraft.getMinecraft();
        return nbtToEntity(tags, mc == null ? null : mc.theWorld);
    }

    @Nullable
    public static Entity nbtToEntity(@Nullable NBTTagCompound tags, @Nullable World world) {
        if (tags == null || world == null || !isEntityCompound(tags)) {
            return null;
        }
        return EntityList.createEntityFromNBT(tags, world);
    }

    /**
     * Inserts {@code tag} into {@code list} at {@code index} by rebuilding via MITE's public
     * {@code tagCount()}/{@code tagAt(int)}/{@code removeTag(int)}/{@code appendTag(NBTBase)} API.
     * Enforces homogeneous {@link NBTTagList} element types: returns {@code false} without
     * mutating {@code list} when {@code list} is non-empty and {@code tag.getId()} differs from
     * existing elements.
     */
    public static boolean insertListTagAt(@Nullable NBTTagList list, int index, @Nullable NBTBase tag) {
        if (list == null || tag == null) {
            return false;
        }
        if (list.tagCount() > 0 && tag.getId() != list.tagAt(0).getId()) {
            return false;
        }
        int clamped = Math.max(0, Math.min(index, list.tagCount()));
        if (clamped == list.tagCount()) {
            list.appendTag(tag);
            return true;
        }
        List<NBTBase> copy = NbtCompat.elements(list);
        copy.add(clamped, tag);
        while (list.tagCount() > 0) {
            list.removeTag(list.tagCount() - 1);
        }
        for (NBTBase elem : copy) {
            list.appendTag(elem);
        }
        return true;
    }

    /** Safely removes the entry at {@code index} from a {@link NBTTagList}. */
    @Nullable
    public static NBTBase removeListTagAt(@Nullable NBTTagList list, int index) {
        if (list == null || index < 0 || index >= list.tagCount()) {
            return null;
        }
        return list.removeTag(index);
    }

    /** Creates a default stone item NBT compound (resolved lazily outside entrypoint init). */
    public static NBTTagCompound createDefaultItemNbt() {
        return itemStackToNbt(new BigItemStack(Block.stone), new NBTTagCompound(""));
    }

    /** Creates a default pig entity NBT compound when a world is available, else a minimal id tag. */
    public static NBTTagCompound createDefaultEntityNbt(@Nullable World world) {
        NBTTagCompound tag = new NBTTagCompound("");
        if (world != null) {
            return entityToNbt(new EntityPig(world), tag);
        }
        tag.setString("id", "Pig");
        return tag;
    }
}
