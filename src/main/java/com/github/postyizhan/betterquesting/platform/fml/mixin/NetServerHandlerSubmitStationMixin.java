package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.ContainerSubmitStation;
import net.minecraft.NetServerHandler;
import net.minecraft.Packet101CloseWindow;
import net.minecraft.Packet102WindowClick;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class NetServerHandlerSubmitStationMixin {
    @Shadow public ServerPlayer playerEntity;

    @Inject(method = "handleWindowClick(Lnet/minecraft/Packet102WindowClick;)V", at = @At("HEAD"), cancellable = true)
    private void betterquesting$validateStationClick(Packet102WindowClick packet, CallbackInfo ci) {
        if (!(playerEntity.openContainer instanceof ContainerSubmitStation station) || packet.window_Id != station.windowId) {
            return;
        }
        if (!station.canInteractWith(playerEntity)) {
            playerEntity.closeScreen();
            ci.cancel();
        } else if (!station.acceptsClick(packet.inventorySlot, packet.mouseClick, packet.holdingShift)) {
            playerEntity.sendContainerToPlayer(station);
            ci.cancel();
        }
    }

    @Inject(method = "handleCloseWindow(Lnet/minecraft/Packet101CloseWindow;)V", at = @At("HEAD"), cancellable = true)
    private void betterquesting$validateStationClose(Packet101CloseWindow packet, CallbackInfo ci) {
        if (playerEntity.openContainer instanceof ContainerSubmitStation station && packet.windowId != station.windowId) {
            ci.cancel();
        }
    }
}
