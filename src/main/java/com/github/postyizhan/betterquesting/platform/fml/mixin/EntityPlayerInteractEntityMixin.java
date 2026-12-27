package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import net.minecraft.EntityPlayer;
import net.minecraft.RaycastCollision;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityPlayer.class)
abstract class EntityPlayerInteractEntityMixin {
    @Inject(
        method = "checkForEntityInteraction(Lnet/minecraft/RaycastCollision;)Z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/EntityPlayer;getHeldItemStack()Lnet/minecraft/ItemStack;"
        )
    )
    private void bq$onEntityRightClick(RaycastCollision hit, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer sp && hit != null && hit.isEntity()) {
            MiteQuestEvents.onEntityInteract(sp, hit.getEntityHit(), false);
        }
    }
}
