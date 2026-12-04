package com.github.postyizhan.betterquesting.platform.fml.client;

import fi.dy.masa.malilib.event.InitializationHandler;
import net.fabricmc.api.ClientModInitializer;

/**
 * Client-only entry point of BetterQuesting, listed under the {@code "client"} entrypoints in
 * {@code fml.mod.json}.
 *
 * <p>FishModLoader invokes {@code client} entrypoints only when the client starts; a dedicated
 * server never loads or calls this class. {@link QuestListHotkeys#register()} is handed to ManyLib
 * as an initialization handler, so the actual hotkey registration runs during ManyLib's handler
 * phase and not at entrypoint time. The quest-sync and name-sync readers are registered here
 * directly: they must be live before the first login response can arrive, and loading their
 * classes also installs their tick handlers.</p>
 */
public final class BetterQuestingClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        QuestSyncClientWiring.registerReader();
        NameSyncClientWiring.registerReader();
        InitializationHandler.getInstance().registerInitializationHandler(QuestListHotkeys::register);
    }
}
