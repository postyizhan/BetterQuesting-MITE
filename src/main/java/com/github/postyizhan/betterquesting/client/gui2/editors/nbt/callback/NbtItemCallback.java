package com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.NbtEditorHelpers;
import net.minecraft.Block;
import net.minecraft.NBTTagCompound;

/** Writes a selected {@link BigItemStack} back into the target NBT compound (stone fallback). */
public class NbtItemCallback implements ICallback<BigItemStack> {
    private final NBTTagCompound target;

    public NbtItemCallback(NBTTagCompound target) {
        this.target = target;
    }

    @Override
    public void setValue(BigItemStack stack) {
        if (target == null) {
            return;
        }
        BigItemStack baseStack = stack != null ? stack : new BigItemStack(Block.stone);
        NbtEditorHelpers.clearCompoundTag(target);
        NbtEditorHelpers.itemStackToNbt(baseStack, target);
    }
}
