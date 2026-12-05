package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import java.util.UUID;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;

/** The chunk stores a chest identity. Its roll and claims are committed in the world data directory. */
public final class TileLootChest extends TileEntity {
    private static final String CHEST_ID = "lootChestId";
    private UUID id;

    void initializeId() {
        id = UUID.randomUUID();
    }

    UUID id() {
        return id;
    }

    boolean canOpen(EntityPlayer player) {
        return worldObj != null && player.worldObj == worldObj && !isInvalid()
            && worldObj.getBlockTileEntity(xCoord, yCoord, zCoord) == this
            && getDistanceFrom(player.posX, player.posY, player.posZ) <= 64.0D;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        id = null;
        if (NbtCompat.getTagId(nbt, CHEST_ID) == 8) {
            String savedId = nbt.getString(CHEST_ID);
            try {
                UUID parsed = UUID.fromString(savedId);
                if (parsed.toString().equals(savedId)) id = parsed;
            } catch (IllegalArgumentException invalid) {
                // Keep the identity unset so the damaged chest stays empty.
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        if (id != null) nbt.setString(CHEST_ID, id.toString());
    }
}
