package com.github.postyizhan.betterquesting.platform.fml.mixin.client;

import com.github.postyizhan.betterquesting.platform.fml.client.EditorChapterClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.EditorLootClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.EditorQuestClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.InviteSyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.LoginSyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.LootSyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.MiteQuestTooltips;
import com.github.postyizhan.betterquesting.platform.fml.client.NameSyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.PartySyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestEditClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestSyncClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.RewardClaimClientWiring;
import com.github.postyizhan.betterquesting.platform.fml.client.StandardChannelClientWiring;
import net.minecraft.NetClientHandler;
import net.minecraft.Packet;
import net.minecraft.Packet1Login;
import net.minecraft.Packet255KickDisconnect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetClientHandler.class)
public abstract class NetClientHandlerLoginSyncMixin {
    @Inject(
        method = "handleLogin(Lnet/minecraft/Packet1Login;)V",
        at = @At("RETURN"))
    private void betterquesting$onLogin(Packet1Login packet, CallbackInfo ci) {
        StandardChannelClientWiring.onLogin((NetClientHandler) (Object) this);
        RewardClaimClientWiring.onLogin((NetClientHandler) (Object) this);
        LootSyncClientWiring.onLogin((NetClientHandler) (Object) this);
        LoginSyncClientWiring.onLogin((NetClientHandler) (Object) this);
        QuestSyncClientWiring.onLogin((NetClientHandler) (Object) this);
        MiteQuestTooltips.onLogin((NetClientHandler) (Object) this);
        QuestEditClientWiring.onLogin((NetClientHandler) (Object) this);
        NameSyncClientWiring.onLogin();
        PartySyncClientWiring.onLogin((NetClientHandler) (Object) this);
        InviteSyncClientWiring.onLogin((NetClientHandler) (Object) this);
        EditorQuestClientWiring.resetConnection();
        EditorChapterClientWiring.resetConnection();
        EditorLootClientWiring.resetConnection();
    }

    @Inject(
        method = "quitWithPacket(Lnet/minecraft/Packet;)V",
        at = @At("HEAD"))
    private void betterquesting$onQuit(Packet packet, CallbackInfo ci) {
        terminate();
    }

    @Inject(
        method = "handleKickDisconnect(Lnet/minecraft/Packet255KickDisconnect;)V",
        at = @At("HEAD"))
    private void betterquesting$onKick(Packet255KickDisconnect packet, CallbackInfo ci) {
        terminate();
    }

    @Inject(
        method = "handleErrorMessage(Ljava/lang/String;[Ljava/lang/Object;)V",
        at = @At("HEAD"))
    private void betterquesting$onNetworkError(
        String message,
        Object[] arguments,
        CallbackInfo ci
    ) {
        terminate();
    }

    @Inject(method = "disconnect()V", at = @At("HEAD"))
    private void betterquesting$onDisconnect(CallbackInfo ci) {
        terminate();
    }

    @Inject(method = "cleanup()V", at = @At("HEAD"))
    private void betterquesting$onCleanup(CallbackInfo ci) {
        terminate();
    }

    private void terminate() {
        LoginSyncClientWiring.onTerminal((NetClientHandler) (Object) this);
        QuestSyncClientWiring.onTerminal((NetClientHandler) (Object) this);
        MiteQuestTooltips.onTerminal((NetClientHandler) (Object) this);
        QuestEditClientWiring.onTerminal((NetClientHandler) (Object) this);
        RewardClaimClientWiring.onTerminal((NetClientHandler) (Object) this);
        NameSyncClientWiring.onTerminal();
        PartySyncClientWiring.onTerminal((NetClientHandler) (Object) this);
        InviteSyncClientWiring.onTerminal((NetClientHandler) (Object) this);
        StandardChannelClientWiring.onTerminal((NetClientHandler) (Object) this);
        LootSyncClientWiring.onTerminal((NetClientHandler) (Object) this);
        EditorQuestClientWiring.resetConnection();
        EditorChapterClientWiring.resetConnection();
        EditorLootClientWiring.resetConnection();
    }
}
