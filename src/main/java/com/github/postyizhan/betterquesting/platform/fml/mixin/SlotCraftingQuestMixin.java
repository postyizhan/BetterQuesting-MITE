package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents.CraftCapture;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.SlotCrafting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotCrafting.class)
abstract class SlotCraftingQuestMixin {
    @Inject(method = "onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V", at = @At("HEAD"))
    private void betterquesting$captureResult(EntityPlayer player, ItemStack stack, CallbackInfo ci,
                                               @Share("result") LocalRef<CraftCapture> result) {
        if (player instanceof ServerPlayer serverPlayer) {
            result.set(MiteQuestEvents.beforeCraftPickup(serverPlayer, (SlotCrafting) (Object) this, stack));
        }
    }

    @Inject(method = "onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V", at = @At("RETURN"))
    private void betterquesting$applyResult(EntityPlayer player, ItemStack stack, CallbackInfo ci,
                                             @Share("result") LocalRef<CraftCapture> result) {
        MiteQuestEvents.afterCraftPickup(result.get());
    }
}
