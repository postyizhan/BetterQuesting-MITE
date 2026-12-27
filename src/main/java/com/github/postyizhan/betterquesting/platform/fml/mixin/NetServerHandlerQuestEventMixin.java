package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import net.minecraft.Entity;
import net.minecraft.NetServerHandler;
import net.minecraft.RaycastCollision;
import net.minecraft.RightClickFilter;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NetServerHandler.class)
abstract class NetServerHandlerQuestEventMixin {
    @Redirect(method = "handleRightClick(Lnet/minecraft/Packet81RightClick;)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/ServerPlayer;onPlayerRightClickChecked(Lnet/minecraft/RaycastCollision;Lnet/minecraft/RightClickFilter;FZ)Lnet/minecraft/RightClickFilter;"))
    private RightClickFilter bq$bridgeRightClick(ServerPlayer player, RaycastCollision hit,
                                                RightClickFilter filter, float partialTick, boolean controlDown) {
        var capture = filter.allowsEntityInteractionOnly() || filter.allowsNoActions() ? null
            : MiteQuestEvents.beforeRightClick(player, hit);
        RightClickFilter result = player.onPlayerRightClickChecked(hit, filter, partialTick, controlDown);
        if (!result.allowsNoActions() && !player.rightClickCancelled()) MiteQuestEvents.applyInteraction(capture);
        return result;
    }

    @Redirect(method = "handleSimpleSignal(Lnet/minecraft/Packet85SimpleSignal;)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/ServerPlayer;attackTargetEntityWithCurrentItem(Lnet/minecraft/Entity;)V"))
    private void bq$bridgeAttackEntity(ServerPlayer player, Entity target) {
        try {
            if (target != null && !player.isImmuneByGrace() && target.canAttackWithItem()) {
                MiteQuestEvents.onEntityInteract(player, target, true);
            }
        } finally {
            player.attackTargetEntityWithCurrentItem(target);
        }
    }
}
