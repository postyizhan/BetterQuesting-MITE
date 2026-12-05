package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.LootChestInventory;
import net.minecraft.ContainerChest;
import net.minecraft.EntityPlayer;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ContainerChest.class)
public abstract class LootChestContainerMixin {
    @Shadow
    public abstract IInventory getLowerChestInventory();

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/ContainerChest;addSlotToContainer(Lnet/minecraft/Slot;)Lnet/minecraft/Slot;",
        ordinal = 0), index = 0)
    private Slot betterQuesting$protectLootSlot(Slot slot) {
        if (slot.inventory instanceof LootChestInventory loot) {
            ContainerChest container = (ContainerChest) (Object) this;
            return loot.displaySlot(container.inventorySlots.size(), slot);
        }
        return slot;
    }

    @Inject(method = "transferStackInSlot", at = @At("HEAD"), cancellable = true)
    private void betterQuesting$preventShiftTransfer(EntityPlayer player, int index,
        CallbackInfoReturnable<ItemStack> result) {
        // Vanilla merges into equal non-empty stacks before checking Slot.isItemValid.
        if (getLowerChestInventory() instanceof LootChestInventory) result.setReturnValue(null);
    }
}
