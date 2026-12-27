package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents.CraftCapture;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.EntityPlayer;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.SlotCraftingBase;
import net.minecraft.SlotFurnace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotFurnace.class)
abstract class SlotFurnaceQuestMixin extends SlotCraftingBase {
    SlotFurnaceQuestMixin(EntityPlayer player, IInventory inventory, int slotIndex, int x, int y) {
        super(player, inventory, slotIndex, x, y);
    }

    @Inject(method = "onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V", at = @At("HEAD"))
    private void bq$captureSmelt(EntityPlayer player, ItemStack stack, CallbackInfo ci,
                                 @Share("smeltResult") LocalRef<CraftCapture> result) {
        if (MiteQuestEvents.isFurnaceShiftClickActive()) return;
        if (player instanceof ServerPlayer serverPlayer && this.quantity_taken > 0) {
            result.set(MiteQuestEvents.beforeSmeltPickup(serverPlayer, stack, this.quantity_taken));
        }
    }

    @Inject(method = "onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V", at = @At("RETURN"))
    private void bq$applySmelt(EntityPlayer player, ItemStack stack, CallbackInfo ci,
                               @Share("smeltResult") LocalRef<CraftCapture> result) {
        MiteQuestEvents.afterSmeltPickup(result.get());
    }
}
