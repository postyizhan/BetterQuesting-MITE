package com.github.postyizhan.betterquesting.api.properties.basic;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;

/**
 * Property type storing a {@link BigItemStack} as an NBT compound, ported from upstream
 * {@code betterquesting.api.properties.basic.PropertyTypeItemStack}.
 */
public class PropertyTypeItemStack extends PropertyTypeBase<BigItemStack> {
    public PropertyTypeItemStack(ResourceKey key, BigItemStack defaultValue) {
        super(key, defaultValue);
    }

    @Override
    public BigItemStack readValue(NBTBase nbt) {
        if (nbt == null || nbt.getId() != 10) {
            return getDefault();
        }
        BigItemStack stack = BigItemStack.loadItemStackFromNBT((NBTTagCompound) nbt);
        return stack != null ? stack : getDefault();
    }

    @Override
    public NBTBase writeValue(BigItemStack value) {
        if (value == null) {
            return new NBTTagCompound("");
        }
        return value.writeToNBT(new NBTTagCompound(""));
    }
}
