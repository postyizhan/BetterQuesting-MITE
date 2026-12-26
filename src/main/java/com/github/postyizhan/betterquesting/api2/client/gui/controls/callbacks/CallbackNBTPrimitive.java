package com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;

/**
 * NBT primitive callback ported for MITE 1.6.4 (2-arg primitive NBT constructors and
 * {@link NbtCompat#setTagAt(NBTTagList, int, NBTBase)}).
 */
public class CallbackNBTPrimitive<T extends Number> implements ICallback<T> {
    private final NBTBase tag;
    private final String sKey;
    private final int iKey;
    private final int tagID;

    public CallbackNBTPrimitive(NBTTagCompound tag, String key, Class<T> c) {
        this.tag = tag;
        this.sKey = key;
        this.iKey = -1;
        this.tagID = getTagID(c);
    }

    public CallbackNBTPrimitive(NBTTagList tag, int key, Class<T> c) {
        this.tag = tag;
        this.sKey = null;
        this.iKey = key;
        this.tagID = getTagID(c);
    }

    @Override
    public void setValue(T value) {
        if (tag.getId() == 10) {
            setCompoundTag((NBTTagCompound) tag, value);
        } else {
            setListTag((NBTTagList) tag, value);
        }
    }

    private void setCompoundTag(NBTTagCompound compound, T value) {
        switch (tagID) {
            case 1 -> compound.setByte(sKey, value.byteValue());
            case 2 -> compound.setShort(sKey, value.shortValue());
            case 3 -> compound.setInteger(sKey, value.intValue());
            case 4 -> compound.setLong(sKey, value.longValue());
            case 5 -> compound.setFloat(sKey, value.floatValue());
            case 6 -> compound.setDouble(sKey, value.doubleValue());
            default -> {
            }
        }
    }

    private void setListTag(NBTTagList list, T value) {
        NBTBase replacement = switch (tagID) {
            case 1 -> new NBTTagByte("", value.byteValue());
            case 2 -> new NBTTagShort("", value.shortValue());
            case 3 -> new NBTTagInt("", value.intValue());
            case 4 -> new NBTTagLong("", value.longValue());
            case 5 -> new NBTTagFloat("", value.floatValue());
            case 6 -> new NBTTagDouble("", value.doubleValue());
            default -> null;
        };
        if (replacement != null) {
            NbtCompat.setTagAt(list, iKey, replacement);
        }
    }

    private static int getTagID(Class<?> c) {
        if (c == Byte.class) return 1;
        if (c == Short.class) return 2;
        if (c == Integer.class) return 3;
        if (c == Long.class) return 4;
        if (c == Float.class) return 5;
        if (c == Double.class) return 6;
        return 0;
    }
}
