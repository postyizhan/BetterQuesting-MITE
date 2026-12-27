package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents.CraftCapture;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.ContainerRepairINNER2")
abstract class ContainerRepairOutputMixin {
    @Inject(method = "onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V", at = @At("HEAD"))
    private void bq$captureAnvil(EntityPlayer player, ItemStack stack, CallbackInfo ci,
                                 @Share("anvilResult") LocalRef<CraftCapture> result) {
        if (MiteQuestEvents.isAnvilShiftClickActive()) return;
        if (player instanceof ServerPlayer serverPlayer && stack != null && stack.stackSize > 0) {
            result.set(MiteQuestEvents.beforeAnvilPickup(serverPlayer, stack, stack.stackSize));
        }
    }

    @Inject(method = "onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V", at = @At("RETURN"))
    private void bq$applyAnvil(EntityPlayer player, ItemStack stack, CallbackInfo ci,
                               @Share("anvilResult") LocalRef<CraftCapture> result) {
        MiteQuestEvents.afterAnvilPickup(result.get());
    }
}
