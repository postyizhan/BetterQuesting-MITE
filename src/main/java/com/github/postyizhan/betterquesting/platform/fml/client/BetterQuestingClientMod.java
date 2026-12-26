package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.ResourceNameTextProcessor;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.compat.questbook.QuestBookCompat;
import com.github.postyizhan.betterquesting.network.settings.SettingSyncTransportPackets;
import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow;
import fi.dy.masa.malilib.event.InitializationHandler;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.Minecraft;
import net.minecraft.ReloadableResourceManager;

/**
 * Client-only entry point of BetterQuesting, listed under the {@code "client"} entrypoints in
 * {@code fml.mod.json}.
 *
 * <p>FishModLoader invokes {@code client} entrypoints only when the client starts; a dedicated
 * server never loads or calls this class. {@link QuestListHotkeys#register()} is handed to ManyLib
 * as an initialization handler, so the actual hotkey registration runs during ManyLib's handler
 * phase and not at entrypoint time. Register the quest-sync, name-sync, party-sync, setting-sync
 * and claim readers here so they can receive replies as soon as the client connects.</p>
 */
public final class BetterQuestingClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MiteQuestTooltips.register();
        QuestSyncClientWiring.registerReader();
        NameSyncClientWiring.registerReader();
        PartySyncClientWiring.registerReader();
        InviteSyncClientWiring.registerReader();
        MitePartyScreen.register();
        SettingSyncTransportPackets.registerClient(LoginSyncClientWiring::receiveSettingsFromRic);
        RewardClaimClientWiring.registerReader();
        QuestEditClientWiring.registerReader();
        StandardChannelClientWiring.registerReaders();
        LootSyncClientWiring.registerReader();
        SubmitStationWindow.registerClient(GuiSubmitStation::open);
        QuestBookCompat.registerClient(QuestListScreenOpener::openQuestList);
        ResourceNameTextProcessor.register();
        PanelTextBox.setQuestDatabaseProvider(QuestSyncClientWiring::activeDatabase);
        QuestViewContext.setLiveProvider(ClientQuestViewBridge::current);
        InitializationHandler.getInstance().registerInitializationHandler(() -> {
            QuestListHotkeys.register();
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.getResourceManager() instanceof ReloadableResourceManager reloadable) {
                reloadable.registerReloadListener(ThemeRegistry.INSTANCE);
                ThemeRegistry.INSTANCE.loadResourceThemes(reloadable);
            }
        });
    }
}
