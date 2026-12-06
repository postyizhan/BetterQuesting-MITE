package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteExtraLifeItem;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class ExtraLifeStackMixin {
    @Inject(method = "writeToNBT(Lnet/minecraft/NBTTagCompound;)Lnet/minecraft/NBTTagCompound;", at = @At("HEAD"))
    private void bq$persistHeartSerial(NBTTagCompound nbt, CallbackInfoReturnable<NBTTagCompound> cir) {
        MiteExtraLifeItem.beforeStackSave((ItemStack) (Object) this);
    }
}
