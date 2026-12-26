package com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.NbtEditorHelpers;
import net.minecraft.Entity;
import net.minecraft.EntityPig;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;
import net.minecraft.World;

/** Writes a selected {@link Entity} back into the target NBT compound (pig fallback when world exists). */
public class NbtEntityCallback implements ICallback<Entity> {
    private final NBTTagCompound target;

    public NbtEntityCallback(NBTTagCompound target) {
        this.target = target;
    }

    @Override
    public void setValue(Entity entity) {
        if (target == null) {
            return;
        }
        Entity baseEntity = entity;
        if (baseEntity == null) {
            Minecraft mc = Minecraft.getMinecraft();
            World world = mc == null ? null : mc.theWorld;
            if (world != null) {
                baseEntity = new EntityPig(world);
            }
        }
        NbtEditorHelpers.clearCompoundTag(target);
        if (baseEntity != null) {
            NbtEditorHelpers.entityToNbt(baseEntity, target);
        } else {
            target.setString("id", "Pig");
        }
    }
}
