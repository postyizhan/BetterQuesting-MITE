package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import java.net.SocketAddress;
import net.minecraft.INetworkManager;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerConfigurationManager.class)
abstract class ServerLifePlayerManagerMixin {
    @Shadow @Final private MinecraftServer mcServer;

    @Inject(method = "respawnPlayer(Lnet/minecraft/ServerPlayer;IZ)Lnet/minecraft/ServerPlayer;",
        at = @At("HEAD"), cancellable = true)
    private void bq$checkLifeBeforeRespawn(ServerPlayer player, int dimension, boolean keepEverything,
        CallbackInfoReturnable<ServerPlayer> cir) {
        if (!MiteHardcoreLives.canRespawn(player)) cir.setReturnValue(player);
    }

    @Inject(method = "respawnPlayer(Lnet/minecraft/ServerPlayer;IZ)Lnet/minecraft/ServerPlayer;",
        at = @At("RETURN"))
    private void bq$applyLifeAfterRespawn(ServerPlayer player, int dimension, boolean keepEverything,
        CallbackInfoReturnable<ServerPlayer> cir) {
        ServerPlayer respawned = cir.getReturnValue();
        if (respawned != player) MiteHardcoreLives.afterRespawn(respawned, player.playerConqueredTheEnd);
    }

    @Inject(method = "allowUserToConnect(Ljava/net/SocketAddress;Ljava/lang/String;)Ljava/lang/String;",
        at = @At("RETURN"), cancellable = true)
    private void bq$checkLifeBeforeAdmission(SocketAddress address, String username,
        CallbackInfoReturnable<String> cir) {
        if (cir.getReturnValue() != null) return;
        String rejection = MiteHardcoreLives.loginRejection(mcServer, username);
        if (rejection != null) cir.setReturnValue(rejection);
    }

    @Inject(method = "initializeConnectionToPlayer(Lnet/minecraft/INetworkManager;Lnet/minecraft/ServerPlayer;)V",
        at = @At("RETURN"))
    private void bq$applyLifeAfterAdmission(INetworkManager connection, ServerPlayer player, CallbackInfo ci) {
        MiteHardcoreLives.afterLogin(player);
    }

    @ModifyArg(method = "initializeConnectionToPlayer(Lnet/minecraft/INetworkManager;Lnet/minecraft/ServerPlayer;)V",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Packet1Login;<init>(ILnet/minecraft/WorldType;Lnet/minecraft/EnumGameType;ZIIIIBLjava/util/HashMap;IIZJJ)V"),
        index = 3)
    private boolean bq$useNormalDeathScreen(boolean nativeHardcore) {
        // The native hardcore screen offers to leave or delete the world instead of requesting a respawn.
        return nativeHardcore && !MiteHardcoreLives.enabled();
    }
}
