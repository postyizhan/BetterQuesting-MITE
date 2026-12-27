package com.github.postyizhan.betterquesting.platform.fml.mixin;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.platform.fml.StarterBookState;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerStarterBookMixin implements StarterBookState {
    @Unique
    private static final String BQ_STARTER_BOOK_TAG = "betterquesting:starterBook";

    @Unique
    private boolean bq$receivedStarterBook;

    @Override
    public boolean bq$hasReceivedStarterBook() {
        return bq$receivedStarterBook;
    }

    @Override
    public void bq$setReceivedStarterBook(boolean value) {
        bq$receivedStarterBook = value;
    }

    @Inject(method = "readEntityFromNBT(Lnet/minecraft/NBTTagCompound;)V", at = @At("RETURN"))
    private void bq$readStarterBook(NBTTagCompound nbt, CallbackInfo ci) {
        bq$receivedStarterBook = nbt != null
            && NbtCompat.getTagId(nbt, BQ_STARTER_BOOK_TAG) == 1
            && nbt.getBoolean(BQ_STARTER_BOOK_TAG);
    }

    @Inject(method = "writeEntityToNBT(Lnet/minecraft/NBTTagCompound;)V", at = @At("RETURN"))
    private void bq$writeStarterBook(NBTTagCompound nbt, CallbackInfo ci) {
        if (nbt != null) {
            nbt.setBoolean(BQ_STARTER_BOOK_TAG, bq$receivedStarterBook);
        }
    }

    @Inject(method = "clonePlayer(Lnet/minecraft/EntityPlayer;Z)V", at = @At("RETURN"))
    private void bq$cloneStarterBook(EntityPlayer oldPlayer, boolean keepEverything, CallbackInfo ci) {
        if (oldPlayer instanceof StarterBookState oldState) {
            bq$receivedStarterBook = oldState.bq$hasReceivedStarterBook();
        }
    }
}
