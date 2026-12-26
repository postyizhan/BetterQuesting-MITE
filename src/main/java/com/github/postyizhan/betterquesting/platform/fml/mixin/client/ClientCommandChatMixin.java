package com.github.postyizhan.betterquesting.platform.fml.mixin.client;

import com.github.postyizhan.betterquesting.platform.fml.client.BqClientCommandHandler;
import net.minecraft.EntityClientPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts {@code /bq_client} commands before they are sent to the server.
 * {@code sendChatMessage(String)} delegates directly to {@code sendChatMessage(String, boolean)}.
 */
@Mixin(EntityClientPlayerMP.class)
public abstract class ClientCommandChatMixin {
    @Inject(method = "sendChatMessage(Ljava/lang/String;Z)V", at = @At("HEAD"), cancellable = true)
    private void betterquesting$interceptClientCommand(String message, boolean sendToServer, CallbackInfo ci) {
        if (BqClientCommandHandler.tryHandle(message)) {
            ci.cancel();
        }
    }
}
