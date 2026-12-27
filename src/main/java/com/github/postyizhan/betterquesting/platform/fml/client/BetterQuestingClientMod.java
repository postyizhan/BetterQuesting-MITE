package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.ResourceNameTextProcessor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.client.gui2.GuiHome;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuestHelp;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuestLines;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiFileBrowser;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiTextEditor;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.GuiEntitySelection;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.GuiItemSelection;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.GuiNbtEditor;
import com.github.postyizhan.betterquesting.client.gui2.party.PartyViewContext;
import com.github.postyizhan.betterquesting.client.gui2.standard.BQSTextures;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestEditorRegistry;
import com.github.postyizhan.betterquesting.client.gui2.standard.GuiLootChest;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.GuiEditLootGroup;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskHunt;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskMeeting;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskScoreboard;
import com.github.postyizhan.betterquesting.client.importers.ImporterRegistry;
import com.github.postyizhan.betterquesting.client.importers.NativeJsonImporter;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxRegistry;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxTabMain;
import com.github.postyizhan.betterquesting.compat.questbook.QuestBookCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.loot.LootClaimTransportPackets;
import com.github.postyizhan.betterquesting.network.settings.SettingSyncTransportPackets;
import com.github.postyizhan.betterquesting.platform.fml.MiteStandardItems;
import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskScoreboard;
import fi.dy.masa.malilib.event.InitializationHandler;
import fi.dy.masa.malilib.event.WorldLoadHandler;
import fi.dy.masa.malilib.interfaces.IWorldLoadListener;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.ReloadableResourceManager;
import net.minecraft.WorldClient;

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
        PartyActionClientWiring.registerReader();
        InviteSyncClientWiring.registerReader();
        PartyScreenOpener.register();
        SettingSyncTransportPackets.registerClient(LoginSyncClientWiring::receiveSettingsFromRic);
        RewardClaimClientWiring.registerReader();
        QuestEditClientWiring.registerReader();
        EditorQuestClientWiring.registerReader();
        EditorChapterClientWiring.registerReader();
        EditorLootClientWiring.registerReader();
        StandardChannelClientWiring.registerReaders();
        LootSyncClientWiring.registerReader();
        LootClaimTransportPackets.registerClient((player, frame) -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && player == mc.thePlayer) {
                com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas.openScreen(
                    GuiLootChest.fromFrame(mc.currentScreen, frame));
            }
        });
        NoticeClientWiring.registerReader();
        QuestNotification.registerOverlay();
        WorldLoadHandler.getInstance().registerWorldLoadPreHandler(new IWorldLoadListener() {
            @Override
            public void onWorldLoadPre(WorldClient worldBefore, WorldClient worldAfter, Minecraft mc) {
                QuestNotification.resetNotices();
                EditorQuestClientWiring.resetConnection();
                EditorChapterClientWiring.resetConnection();
                EditorLootClientWiring.resetConnection();
                GuiHome.resetSessionState();
                GuiQuestLines.resetSessionState();
                GuiQuest.resetSessionState();
                PanelToolController.clearSelectionState();
            }
        });
        SubmitStationWindow.registerClient(GuiSubmitStation::handleMessage);
        MiteStandardItems.registerGuideClient(() -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null) {
                com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas.openScreen(
                    new GuiQuestHelp(mc.currentScreen));
            }
        });
        MiteStandardItems.registerLootEditorClient(() -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.thePlayer == null) {
                return;
            }
            boolean allowed = mc.isIntegratedServerRunning()
                || NameSyncClientWiring.isOperator(MiteQuestTooltips.viewerId(mc.thePlayer));
            if (!allowed) {
                // Server remains authoritative and sends the single "OP required" chat message.
                return;
            }
            com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas.openScreen(
                new GuiEditLootGroup(mc.currentScreen));
        });
        MiteStandardItems.registerEditModeTooltipClient(() -> QuestViewContext.live().isEditMode());
        QuestBookCompat.registerClient(QuestListScreenOpener::openQuestList);
        ResourceNameTextProcessor.register();
        PanelTextBox.setQuestDatabaseProvider(QuestSyncClientWiring::activeDatabase);
        QuestViewContext.setLiveProvider(ClientQuestViewBridge::current);
        PartyViewContext.setLiveProvider(ClientPartyViewBridge::current);
        InitializationHandler.getInstance().registerInitializationHandler(() -> {
            QuestListHotkeys.register();
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.mcDataDir != null) {
                ClientSettingsStorage.load(mc.mcDataDir.toPath().resolve("config").resolve(ClientSettingsStorage.FILE_NAME));
            }
            ClientSettingsStorage.setSyncListener(QuestListHotkeys::syncFromSettings);
            QuestListHotkeys.configs().loadStartup();
            ThemeRegistry.INSTANCE.setThemePersistence(
                () -> BQ_Settings.curTheme == null || BQ_Settings.curTheme.isBlank()
                    ? null
                    : ResourceKey.parse(BQ_Settings.curTheme),
                id -> {
                    BQ_Settings.curTheme = id == null ? "betterquesting:light" : id.toString();
                    ClientSettingsStorage.save();
                });
            if (mc != null && mc.getResourceManager() instanceof ReloadableResourceManager reloadable) {
                reloadable.registerReloadListener(ThemeRegistry.INSTANCE);
                ThemeRegistry.INSTANCE.loadResourceThemes(reloadable);
            }
            BQSTextures.registerTextures();
            ClientQuestEditorRegistry.registerTaskEditor(
                FactoryTaskHunt.INSTANCE.getRegistryName(),
                (parent, questId, quest, task) -> task instanceof TaskHunt hunt
                    ? new GuiEditTaskHunt(parent, questId, quest, hunt) : null);
            ClientQuestEditorRegistry.registerTaskEditor(
                FactoryTaskMeeting.INSTANCE.getRegistryName(),
                (parent, questId, quest, task) -> task instanceof TaskMeeting meeting
                    ? new GuiEditTaskMeeting(parent, questId, quest, meeting) : null);
            ClientQuestEditorRegistry.registerTaskEditor(
                FactoryTaskScoreboard.INSTANCE.getRegistryName(),
                (parent, questId, quest, task) -> task instanceof TaskScoreboard scoreboard
                    ? new GuiEditTaskScoreboard(parent, questId, quest, scoreboard) : null);
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.HOME, arg -> new GuiHome(arg.parent));
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.EDIT_TEXT, arg -> new GuiTextEditor(arg.parent, arg.value, arg.callback));
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.EDIT_NBT, arg -> {
                if (arg.value instanceof NBTTagCompound compound) {
                    return new GuiNbtEditor(arg.parent, compound, compoundCallback -> {
                        if (arg.callback != null) arg.callback.setValue(compoundCallback);
                    });
                }
                if (arg.value instanceof NBTTagList list) {
                    return new GuiNbtEditor(arg.parent, list, listCallback -> {
                        if (arg.callback != null) arg.callback.setValue(listCallback);
                    });
                }
                return null;
            });
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.EDIT_ITEM, arg -> new GuiItemSelection(arg.parent, arg.value, arg.callback));
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.EDIT_ENTITY, arg -> new GuiEntitySelection(arg.parent, arg.value, arg.callback));
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.FILE_EXPLORE, arg -> new GuiFileBrowser(arg.parent, arg.callback, arg.root, arg.filter).allowMultiSelect(arg.multiSelect));
            if (!ImporterRegistry.INSTANCE.getImporters().contains(NativeJsonImporter.INSTANCE)) {
                ImporterRegistry.INSTANCE.registerImporter(NativeJsonImporter.INSTANCE);
            }
            ToolboxRegistry.INSTANCE.registerToolTab(
                new ResourceKey(BetterQuestingConstants.MOD_ID, "main"),
                ToolboxTabMain.INSTANCE);
        });
    }
}
