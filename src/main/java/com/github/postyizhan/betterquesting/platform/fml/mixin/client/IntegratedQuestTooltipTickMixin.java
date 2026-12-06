package com.github.postyizhan.betterquesting.platform.fml.mixin.client;

import com.github.postyizhan.betterquesting.platform.fml.client.MiteQuestTooltips;
import net.minecraft.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IntegratedServer.class)
abstract class IntegratedQuestTooltipTickMixin {
    @Inject(method = "tick()V", at = @At("RETURN"))
    private void betterquesting$sampleQuestTooltips(CallbackInfo ci) {
        MiteQuestTooltips.onHostTick((IntegratedServer) (Object) this);
    }
}
