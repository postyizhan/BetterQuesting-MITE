package com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api.nbt_doc.INbtDoc;
import net.minecraft.GuiScreen;
import net.minecraft.NBTBase;

public class GArgsNBT<T extends NBTBase> extends GArgsCallback<T> {
    public final INbtDoc doc;

    public GArgsNBT(GuiScreen parent, T nbt, ICallback<T> callback, INbtDoc doc) {
        super(parent, nbt, callback);
        this.doc = doc;
    }
}
