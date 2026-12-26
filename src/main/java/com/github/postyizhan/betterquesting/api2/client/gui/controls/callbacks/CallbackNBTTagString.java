package com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

/**
 * NBT string callback ported for MITE 1.6.4 (2-arg {@link NBTTagString} constructor and
 * {@link NbtCompat#setTagAt(NBTTagList, int, NBTBase)}).
 */
public class CallbackNBTTagString implements ICallback<String> {
    private final NBTBase tag;
    private final String sKey;
    private final int iKey;

    public CallbackNBTTagString(NBTTagCompound tag, String key) {
        this.tag = tag;
        this.sKey = key;
        this.iKey = -1;
    }

    public CallbackNBTTagString(NBTTagList tag, int key) {
        this.tag = tag;
        this.sKey = null;
        this.iKey = key;
    }

    @Override
    public void setValue(String value) {
        if (tag.getId() == 10) {
            ((NBTTagCompound) tag).setString(sKey, value);
        } else {
            NbtCompat.setTagAt((NBTTagList) tag, iKey, new NBTTagString("", value));
        }
    }
}
