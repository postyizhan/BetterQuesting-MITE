package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteHardcoreLives;
import net.minecraft.MemoryConnection;
import net.minecraft.NetHandler;
import net.minecraft.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MemoryConnection.class)
abstract class MemoryLifeObserverMixin {
    @Redirect(method = {"processReadPackets()V", "processOrCachePacket(Lnet/minecraft/Packet;)V"}, require = 2,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/Packet;processPacket(Lnet/minecraft/NetHandler;)V"))
    private void bq$dispatchObserverPacket(Packet packet, NetHandler handler) {
        MiteHardcoreLives.dispatchObserverSafe(packet, handler);
    }
}
