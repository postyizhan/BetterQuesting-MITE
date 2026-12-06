package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import net.minecraft.DamageSource;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerQuestDeathMixin implements MiteHardcoreLives.Observer {
    @Unique private boolean bq$deathRecorded;
    @Unique private volatile boolean bq$observing;

    @Override
    public boolean bq$isObserver() {
        return bq$observing;
    }

    @Override
    public void bq$setObserver(boolean observing) {
        bq$observing = observing;
    }

    @Inject(method = "onDeath(Lnet/minecraft/DamageSource;)V", at = @At("HEAD"), cancellable = true)
    private void bq$bridgePlayerDeath(DamageSource source, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (MiteHardcoreLives.enabled()) {
            if (bq$deathRecorded || !MiteHardcoreLives.recordDeath(player)) {
                ci.cancel();
                return;
            }
            bq$deathRecorded = true;
        }
        // ServerPlayer overrides onDeath without calling the RIC hook in EntityLivingBase.
        MiteQuestEvents.onEntityDeath(player, source);
    }

    @Inject(method = "onDeath(Lnet/minecraft/DamageSource;)V", at = @At("RETURN"))
    private void bq$applyDeathPolicy(DamageSource source, CallbackInfo ci) {
        if (bq$deathRecorded) MiteHardcoreLives.afterDeath((ServerPlayer) (Object) this);
    }
}
