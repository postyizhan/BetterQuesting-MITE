package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.editor.EditorSettingTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.settings.SettingSync;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * Server-side handler for {@code betterquesting:eds} (upstream {@code NetSettingSync} write path).
 * Strictly requires OP (or integrated server owner) and delegates validation to
 * {@link SettingSync#decide}.
 */
final class EditorSettingServerWiring {
    private static final RejectionThrottle REJECTIONS = new RejectionThrottle(1_000_000_000L, 8, 64, 256);

    private EditorSettingServerWiring() {
    }

    static void registerReader() {
        EditorSettingTransportPackets.registerServer(EditorSettingServerWiring::receive);
    }

    private static void receive(EntityPlayer sender, NBTTagCompound envelope) {
        if (!(sender instanceof ServerPlayer player) || envelope == null) return;
        MinecraftServer server = player.mcServer;
        if (server == null) return;
        var configMgr = server.getConfigurationManager();
        boolean isOp = (configMgr != null && configMgr.isPlayerOpped(player.getCommandSenderName()))
            || (server.isSinglePlayer()
                && server.getServerOwner() != null
                && player.getCommandSenderName().equalsIgnoreCase(server.getServerOwner()));
        UUID playerId = MiteHardcoreLives.playerId(server, player.getEntityName());
        SettingSync.Sender resolved = new SettingSync.Sender(
            isOp, player.getCommandSenderName(), playerId == null ? "unknown" : playerId.toString());

        SettingSync.Outcome outcome = SettingSync.decide(resolved, envelope);
        switch (outcome.action()) {
            case REJECT_NOT_OPERATOR -> {
                if (REJECTIONS.onRejection(player.getEntityName(), System.nanoTime()).shouldReport()) {
                    if (outcome.warnLogMessage() != null) {
                        BetterQuestingMod.LOGGER.warn(outcome.warnLogMessage());
                    }
                    if (outcome.resyncSender()) {
                        SettingSyncServerWiring.sendOnLogin(player);
                    }
                }
            }
            case APPLY_AND_BROADCAST -> {
                QuestSettingsLifecycle lifecycle = CommonBootstrap.questSettings(server);
                if (lifecycle == null || lifecycle.isWritesDisabled()) {
                    BetterQuestingMod.LOGGER.warn(
                        "Rejected settings edit from {}: QuestSettings is unavailable or write-disabled",
                        player.getCommandSenderName());
                    return;
                }
                NBTTagCompound data = SettingSync.decode(envelope).orElse(null);
                if (data == null) return;
                QuestSettings staged = new QuestSettings();
                staged.readFromNBT(data);
                try {
                    LoginSettingsSnapshot.capture(staged);
                } catch (IllegalArgumentException invalid) {
                    BetterQuestingMod.LOGGER.warn(
                        "Rejected out-of-bounds settings edit from {}: {}",
                        player.getCommandSenderName(), invalid.getMessage());
                    return;
                }
                QuestSettings.INSTANCE.readFromNBT(data);
                try {
                    lifecycle.onWorldSave();
                } catch (IOException failure) {
                    BetterQuestingMod.LOGGER.warn("Failed saving edited QuestSettings.json", failure);
                }
                SettingSyncServerWiring.broadcast(server);
            }
            case REJECT_BAD_PAYLOAD, IGNORE -> {
            }
        }
    }
}
