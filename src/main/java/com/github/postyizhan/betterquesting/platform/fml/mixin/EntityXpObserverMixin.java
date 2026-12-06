package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import net.minecraft.EntityPlayer;
import net.minecraft.EntityXPOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityXPOrb.class)
abstract class EntityXpObserverMixin {
    @Inject(method = "onCollideWithPlayer(Lnet/minecraft/EntityPlayer;)V", at = @At("HEAD"), cancellable = true)
    private void bq$ignoreObserver(EntityPlayer player, CallbackInfo ci) {
        if (MiteHardcoreLives.isObserver(player)) ci.cancel();
    }
}
