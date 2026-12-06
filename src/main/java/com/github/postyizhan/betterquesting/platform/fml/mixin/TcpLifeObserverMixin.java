package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import net.minecraft.NetHandler;
import net.minecraft.Packet;
import net.minecraft.TcpConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TcpConnection.class)
abstract class TcpLifeObserverMixin {
    @Redirect(method = {"processReadPackets()V", "readPacket()Z"}, require = 2, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/Packet;processPacket(Lnet/minecraft/NetHandler;)V"))
    private void bq$dispatchObserverPacket(Packet packet, NetHandler handler) {
        MiteHardcoreLives.dispatchObserverSafe(packet, handler);
    }
}
