package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import net.minecraft.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityPlayer.class)
abstract class EntityPlayerLifeObserverMixin {
    @Inject(method = "isGhost()Z", at = @At("HEAD"), cancellable = true)
    private void bq$applyObserverGhostRules(CallbackInfoReturnable<Boolean> cir) {
        if (MiteHardcoreLives.isObserver(this)) cir.setReturnValue(true);
    }

    @Inject(method = "canTriggerWalking()Z", at = @At("HEAD"), cancellable = true)
    private void bq$ignoreObserverSteps(CallbackInfoReturnable<Boolean> cir) {
        if (MiteHardcoreLives.isObserver(this)) cir.setReturnValue(false);
    }
}
