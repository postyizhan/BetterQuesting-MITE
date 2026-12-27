package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents.CraftCapture;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.Container;
import net.minecraft.ContainerFurnace;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ContainerFurnace.class)
abstract class ContainerFurnaceQuestMixin {
    @Inject(
        method = "transferStackInSlot(Lnet/minecraft/EntityPlayer;I)Lnet/minecraft/ItemStack;",
        at = @At("HEAD")
    )
    private void bq$captureFurnaceShift(EntityPlayer player, int slotIndex,
                                        CallbackInfoReturnable<ItemStack> cir,
                                        @Share("smeltShift") LocalRef<CraftCapture> shiftCapture) {
        if (slotIndex != 2 || !(player instanceof ServerPlayer serverPlayer)) return;
        Container self = (Container) (Object) this;
        if (self.inventorySlots == null || slotIndex >= self.inventorySlots.size()) return;
        Slot slot = self.getSlot(slotIndex);
        if (slot == null || !slot.getHasStack()) return;
        ItemStack original = slot.getStack();
        if (original != null && original.stackSize > 0) {
            shiftCapture.set(MiteQuestEvents.beforeSmeltPickup(serverPlayer, original, original.stackSize));
        }
    }

    @WrapOperation(
        method = "transferStackInSlot(Lnet/minecraft/EntityPlayer;I)Lnet/minecraft/ItemStack;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/Slot;onPickupFromSlot(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)V"
        )
    )
    private void bq$wrapFurnaceShiftPickup(Slot slot, EntityPlayer player, ItemStack stack,
                                           Operation<Void> original,
                                           @Share("smeltShift") LocalRef<CraftCapture> shiftCapture) {
        CraftCapture capture = shiftCapture.get();
        if (capture == null || !(player instanceof ServerPlayer)) {
            original.call(slot, player, stack);
            return;
        }
        MiteQuestEvents.enterFurnaceShiftClick();
        try {
            original.call(slot, player, stack);
        } finally {
            MiteQuestEvents.exitFurnaceShiftClick();
        }
        int remaining = stack == null ? 0 : Math.max(0, stack.stackSize);
        int taken = capture.amount() - remaining;
        if (taken > 0) {
            MiteQuestEvents.afterSmeltPickup(capture, taken);
        }
    }
}
