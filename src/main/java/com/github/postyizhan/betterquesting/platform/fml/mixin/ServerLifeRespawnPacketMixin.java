package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import net.minecraft.NetServerHandler;
import net.minecraft.Packet205ClientCommand;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
abstract class ServerLifeRespawnPacketMixin {
    @Shadow public ServerPlayer playerEntity;

    @Inject(method = "handleClientCommand(Lnet/minecraft/Packet205ClientCommand;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/WorldInfo;isHardcoreModeEnabled()Z"),
        cancellable = true)
    private void bq$useWorldLifeRule(Packet205ClientCommand packet, CallbackInfo ci) {
        if (!MiteHardcoreLives.enabled()) return;
        // At this point vanilla has handled the End branch. Use its normal spawn path for a death.
        ci.cancel();
        if (playerEntity.getHealth() <= 0.0F) {
            playerEntity = playerEntity.mcServer.getConfigurationManager().respawnPlayer(playerEntity, 0, false);
        }
    }
}
