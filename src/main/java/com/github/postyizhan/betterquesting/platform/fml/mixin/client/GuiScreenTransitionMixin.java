package com.github.postyizhan.betterquesting.platform.fml.mixin.client;

import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Forge's {@code GuiOpenEvent} for {@link SceneController} and {@link PEventBroadcaster}.
 */
@Mixin(Minecraft.class)
public abstract class GuiScreenTransitionMixin {
    @Inject(method = "displayGuiScreen(Lnet/minecraft/GuiScreen;)V", at = @At("HEAD"))
    private void betterquesting$onDisplayGuiScreen(GuiScreen screen, CallbackInfo ci) {
        SceneController.onGuiOpen(screen);
        PEventBroadcaster.INSTANCE.onGuiOpen(screen);
    }
}
