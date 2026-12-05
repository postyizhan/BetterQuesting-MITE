package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import net.minecraft.DamageSource;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerQuestDeathMixin {
    @Inject(method = "onDeath(Lnet/minecraft/DamageSource;)V", at = @At("HEAD"))
    private void bq$bridgePlayerDeath(DamageSource source, CallbackInfo ci) {
        // ServerPlayer overrides onDeath without calling the RIC hook in EntityLivingBase.
        MiteQuestEvents.onEntityDeath((ServerPlayer) (Object) this, source);
    }
}
