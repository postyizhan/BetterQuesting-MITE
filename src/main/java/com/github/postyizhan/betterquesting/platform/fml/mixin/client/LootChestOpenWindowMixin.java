package com.github.postyizhan.betterquesting.platform.fml.mixin.client;

import com.github.postyizhan.betterquesting.platform.fml.LootChestInventory;
import com.github.postyizhan.betterquesting.platform.fml.TileLootChest;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.InventoryBasic;
import net.minecraft.Packet100OpenWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Packet100OpenWindow.class)
public abstract class LootChestOpenWindowMixin {
    @Shadow public int x;
    @Shadow public int y;
    @Shadow public int z;

    @Redirect(method = "handleOpenWindow", at = @At(value = "NEW",
        target = "(Ljava/lang/String;ZI)Lnet/minecraft/InventoryBasic;", ordinal = 0))
    private InventoryBasic betterQuesting$showLoot(String title, boolean literalTitle, int slots,
        EntityClientPlayerMP player) {
        if (player.worldObj.getBlockTileEntity(x, y, z) instanceof TileLootChest) {
            return new LootChestInventory(title, literalTitle, slots);
        }
        return new InventoryBasic(title, literalTitle, slots);
    }
}
