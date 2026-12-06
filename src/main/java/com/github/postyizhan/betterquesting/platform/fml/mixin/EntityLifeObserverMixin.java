package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import net.minecraft.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityLifeObserverMixin {
    @Inject(method = "doesEntityNotTriggerPressurePlate()Z", at = @At("HEAD"), cancellable = true)
    private void bq$skipObserver(CallbackInfoReturnable<Boolean> cir) {
        if (MiteHardcoreLives.isObserver(this)) cir.setReturnValue(true);
    }

    @Inject(method = "doBlockCollisions()V", at = @At("HEAD"), cancellable = true)
    private void bq$skipObserverBlockCollisions(CallbackInfo ci) {
        if (MiteHardcoreLives.isObserver(this)) ci.cancel();
    }
}
