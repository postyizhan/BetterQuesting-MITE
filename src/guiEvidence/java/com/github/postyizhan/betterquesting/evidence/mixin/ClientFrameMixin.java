package com.github.postyizhan.betterquesting.evidence.mixin;

import com.github.postyizhan.betterquesting.evidence.GuiEvidence;
import net.minecraft.EntityRenderer;
import net.minecraft.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class ClientFrameMixin {
    @Inject(method = "updateCameraAndRender(F)V", at = @At("TAIL"))
    private void bqEvidence$afterFrame(float partialTicks, CallbackInfo ci) {
        GuiEvidence.afterFrame(Minecraft.getMinecraft());
    }
}
