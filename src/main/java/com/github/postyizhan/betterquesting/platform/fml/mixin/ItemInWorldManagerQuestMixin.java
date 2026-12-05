package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.platform.fml.MiteQuestEvents;
import net.minecraft.EnumFace;
import net.minecraft.ItemInWorldManager;
import net.minecraft.ServerPlayer;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInWorldManager.class)
abstract class ItemInWorldManagerQuestMixin {
    @Shadow public World theWorld;
    @Shadow public ServerPlayer thisPlayerMP;

    @Shadow
    private boolean removeBlock(int x, int y, int z) {
        throw new AssertionError();
    }

    @Redirect(method = "tryHarvestBlock(III)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/ItemInWorldManager;removeBlock(III)Z"))
    private boolean bq$bridgeSuccessfulRemoval(ItemInWorldManager manager, int x, int y, int z) {
        // The removal result is the harvest return value. Each recursive tree-felling call
        // captures its own block and tile data before removal.
        var capture = MiteQuestEvents.beforeBlockRemoval(thisPlayerMP, theWorld, x, y, z);
        boolean removed = removeBlock(x, y, z);
        MiteQuestEvents.afterBlockRemoval(capture, removed);
        return removed;
    }

    @Inject(method = "onBlockClicked(IIILnet/minecraft/EnumFace;)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/Block;onBlockClicked(Lnet/minecraft/World;IIILnet/minecraft/EntityPlayer;)V"))
    private void bq$bridgeBlockHit(int x, int y, int z, EnumFace face, CallbackInfo ci) {
        MiteQuestEvents.onBlockHit(thisPlayerMP, theWorld, x, y, z);
    }
}
