package com.github.postyizhan.betterquesting.platform.fml.client;

import fi.dy.masa.malilib.event.InitializationHandler;
import net.fabricmc.api.ClientModInitializer;

/**
 * Client-only entry point of BetterQuesting, listed under the {@code "client"} entrypoints in
 * {@code fml.mod.json}.
 *
 * <p>FishModLoader invokes {@code client} entrypoints only when the client starts; a dedicated
 * server never loads or calls this class. The only thing done here is handing
 * {@link QuestListHotkeys#register()} to ManyLib as an initialization handler, so the actual
 * registration runs during ManyLib's handler phase and not at entrypoint time.</p>
 */
public final class BetterQuestingClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        InitializationHandler.getInstance().registerInitializationHandler(QuestListHotkeys::register);
    }
}
