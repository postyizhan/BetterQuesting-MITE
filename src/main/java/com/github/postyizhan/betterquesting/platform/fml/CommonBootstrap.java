package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.compat.questbook.QuestBookCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.core.storage.StorageRecoveryReport;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Catalog;
import com.github.postyizhan.betterquesting.network.probe.ProbePackets;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginNameSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityResolution;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityService;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.StandardRewardFactories;
import com.github.postyizhan.betterquesting.standard.tasks.StandardTaskFactories;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestLootPersistence;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import com.github.postyizhan.betterquesting.storage.migration.MigrationReport;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.events.PlayerLoggedInEvent;
import moddedmite.rustedironcore.api.event.events.PlayerLoggedOutEvent;
import moddedmite.rustedironcore.api.event.listener.IInitializationListener;
import moddedmite.rustedironcore.api.event.listener.IPlayerEventListener;
import moddedmite.rustedironcore.api.event.listener.ITickListener;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.xiaoyu233.fml.FishModLoader;

public final class CommonBootstrap {
    private static boolean initialized;
    private static MinecraftServer questSettingsServer;
    private static QuestSettingsLifecycle questSettingsLifecycle;
    private static Object questDatabaseServer;
    private static QuestDatabaseLifecycle questDatabaseLifecycle;
    private static Object questDatabaseFailedServer;
    private static QuestDatabaseLifecycle questDatabaseFailedLifecycle;
    private static boolean questDatabaseStopPending;
    private static boolean questProgressWritesBlocked;
    private static Object questProgressServer;
    private static QuestProgressLifecycle questProgressLifecycle;
    private static MinecraftServer partyManagerServer;
    private static PartyManagerLifecycle partyManagerLifecycle;
    private static Object nameCacheServer;
    private static NameCacheLifecycle nameCacheLifecycle;
    private static MinecraftServer lifeDatabaseServer;
    private static LifeDatabaseLifecycle lifeDatabaseLifecycle;
    private static Object questLootServer;
    private static QuestLootLifecycle questLootLifecycle;
    private static LootRegistry questLootGroups;
    private static Catalog lootCatalog;

    private CommonBootstrap() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        BetterQuestingRegistry.registerTileEntities();
        QuestBookCompat.register();
        MiteExtraLifeItem.register();
        MiteStandardItems.register();
        ProbePackets.register();
        LoginSyncServerWiring.registerReader();
        SettingSyncServerWiring.registerReader();
        QuestSyncServerWiring.registerReader();
        NameSyncServerWiring.registerReader();
        PartySyncServerWiring.registerReader();
        PartyActionServerWiring.registerReader();
        InviteSyncServerWiring.registerReader();
        MutationServerWiring.registerReader();
        QuestEditServerWiring.registerReader();
        EditorQuestServerWiring.registerReader();
        EditorChapterServerWiring.registerReader();
        EditorImportServerWiring.registerReader();
        EditorLootServerWiring.registerReader();
        EditorSettingServerWiring.registerReader();
        StationEditServerWiring.registerReader();
        RewardClaimServerWiring.registerReader();
        QuestActionServerWiring.registerReader();
        Handlers.Command.register(event -> event.register(new RewardClaimForCommand()));
        Handlers.Command.register(event -> event.register(new BqAdminCommand()));
        Handlers.Command.register(event -> event.register(new BqUserCommand()));
        Handlers.Command.register(event -> event.register(new BqCopyProgressCommand()));
        Handlers.Command.register(event -> event.register(new BqsLootCommand()));
        CommandBlockProgressCommand.register();
        StandardChannelServerWiring.registerReaders();
        LootSyncServerWiring.registerReader();
        StandardTaskFactories.register();
        StandardRewardFactories.register();
        MiteQuestEvents.register();
        Handlers.PlayerEvent.register(new IPlayerEventListener() {
            @Override
            public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
                updatePlayerNameCache(event.player());
                MutationServerWiring.onPlayerLoggedIn(event.player());
                MiteQuestEvents.onPlayerLoggedIn(event.player());
            }

            @Override
            public void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
                MiteQuestEvents.onPlayerLoggedOut(event.player());
                InviteSyncServerWiring.onPlayerLoggedOut(event.player());
                LoginSyncServerWiring.onPlayerLoggedOut(event.player());
                MutationServerWiring.onPlayerLoggedOut(event.player());
                EditorQuestServerWiring.onPlayerLoggedOut(event.player());
                EditorChapterServerWiring.onPlayerLoggedOut(event.player());
                EditorImportServerWiring.onPlayerLoggedOut(event.player());
                EditorLootServerWiring.onPlayerLoggedOut(event.player());
            }
        });
        Handlers.Tick.register(new ITickListener() {
            @Override
            public void onServerTick(MinecraftServer server) {
                InviteSyncServerWiring.onServerTick(server);
                MiteQuestEvents.onServerTick(server);
            }
        });
        Handlers.Initialization.register(new IInitializationListener() {
            @Override
            public void onServerStarted(MinecraftServer server) {
                BetterQuestingMod.LOGGER.info("Dedicated/integrated server start probe observed");
                if (FishModLoader.CONFIG_DIR != null) {
                    com.github.postyizhan.betterquesting.storage.ServerConfigStorage.load(
                        FishModLoader.CONFIG_DIR.toPath().resolve(
                            com.github.postyizhan.betterquesting.storage.ServerConfigStorage.FILE_NAME));
                }
                StorageRecoveryReport recovery = new StorageRecoveryReport();
                loadIdentityMappings(server);
                loadQuestSettings(server, recovery);
                loadQuestDatabases(server, recovery);
                loadQuestProgress(server, recovery);
                RewardClaimServerWiring.resetAttempts();
                QuestActionServerWiring.resetAttempts();
                PartySyncServerWiring.resetRequests();
                PartyActionServerWiring.reset();
                InviteSyncServerWiring.resetConnections();
                EditorQuestServerWiring.resetConnections();
                EditorChapterServerWiring.resetConnections();
                EditorImportServerWiring.resetConnections();
                EditorLootServerWiring.resetConnections();
                loadParties(server, recovery);
                loadNameCache(server, recovery);
                loadLifeDatabase(server, recovery);
                logStorageRecovery(MiteWorldStorage.resolve(server), recovery);
                loadQuestLoot(server);
                MiteQuestEvents.onServerStarted(server);
            }
        });
    }

    private static void updatePlayerNameCache(ServerPlayer player) {
        if (player == null) return;
        MinecraftServer server = player.mcServer;
        var identities = ServerIdentityContext.current(server).orElse(null);
        String reportedName = player.getEntityName();
        PlayerNameCacheConsumer.Outcome outcome = PlayerNameCacheConsumer.consume(
            server, reportedName, identities,
            identities == null ? null : () -> new MitePlayerIdentityAdapter(identities).resolve(player),
            ServerIdentityContext::current, nameCacheServer, nameCacheLifecycle, NameCache.INSTANCE);
        if (outcome == PlayerNameCacheConsumer.Outcome.UNRESOLVED) {
            BetterQuestingMod.LOGGER.warn(
                "Skipped BetterQuesting NameCache update for unresolved player username '{}'",
                reportedName);
        }
    }

    static Optional<LoginNameSnapshot> captureLoginNameSnapshot(
        Object serverOwner,
        Object handler,
        Object recipient
    ) {
        if (!(serverOwner instanceof MinecraftServer server)
            || !(handler instanceof NetServerHandler netHandler)
            || !(recipient instanceof ServerPlayer player)
            || netHandler.playerEntity != player) {
            return Optional.empty();
        }
        PlayerIdentityService identities = ServerIdentityContext.current(server).orElse(null);
        PlayerIdentityResolution resolution = identities == null
            ? null : new MitePlayerIdentityAdapter(identities).resolve(player);
        PlayerIdentityService currentIdentities = ServerIdentityContext.current(server).orElse(null);
        return captureLoginNameSnapshot(
            server,
            handler,
            player.mcServer,
            player.playerNetServerHandler,
            nameCacheServer,
            nameCacheLifecycle != null && nameCacheLifecycle.isWritable(),
            identities,
            currentIdentities,
            resolution,
            player.getEntityName(),
            NameCache.INSTANCE);
    }

    static Optional<LoginNameSnapshot> captureLoginNameSnapshot(
        Object serverOwner,
        Object handler,
        Object playerServer,
        Object playerHandler,
        Object cacheServer,
        boolean cacheWritable,
        PlayerIdentityService resolvingIdentities,
        PlayerIdentityService currentIdentities,
        PlayerIdentityResolution resolution,
        String reportedName,
        NameCache names
    ) {
        if (serverOwner == null || handler == null
            || playerServer != serverOwner || playerHandler != handler
            || cacheServer != serverOwner || !cacheWritable
            || resolvingIdentities == null || currentIdentities != resolvingIdentities
            || resolution == null || !resolution.resolved()
            || reportedName == null || names == null) {
            return Optional.empty();
        }
        var identity = resolution.identity().orElseThrow();
        if (!identity.normalizedUsername().equals(reportedName.toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        return LoginNameSnapshot.capture(names, identity.id(), reportedName);
    }

    static Optional<LoginChapterSnapshot> captureLoginChapterSnapshot(
        Object serverOwner,
        Object handler,
        Object recipient
    ) {
        if (!(serverOwner instanceof MinecraftServer server)
            || !(handler instanceof NetServerHandler netHandler)
            || !(recipient instanceof ServerPlayer player)
            || netHandler.playerEntity != player
            || player.mcServer != server
            || player.playerNetServerHandler != netHandler
            || questDatabaseServer != server
            || questDatabaseLifecycle == null) {
            return Optional.empty();
        }
        return captureLoginChapterSnapshot(
            server,
            handler,
            player.mcServer,
            player.playerNetServerHandler,
            questDatabaseServer,
            questDatabaseLifecycle,
            QuestLineDatabase.INSTANCE);
    }

    /**
     * 任务库是否真的可以为同步服务。{@code questDatabaseServer} 与 {@code questDatabaseLifecycle}
     * 只在 {@link #loadQuestDatabases} 成功路径上成对赋值；隔离、加载异常与「本会话已 blocked」
     * 的早退分支都会把前者置 null，所以「server 相等 + lifecycle 非 null + 不是 failed server」
     * 等价于「本会话确实加载成功」。这里再显式排除 failed 标记，是为了防止未来有人只改一处赋值。
     */
    static boolean questDatabaseActiveForSync(Object server) {
        return questDatabaseActive(
            server, questDatabaseServer, questDatabaseFailedServer, questDatabaseLifecycle);
    }

    static QuestProgressLifecycle writableQuestProgress(Object server) {
        QuestProgressLifecycle progress = questProgressLifecycle;
        return questDatabaseActiveForSync(server) && server == questProgressServer
            && !questProgressWritesBlocked && !questDatabaseStopPending && progress != null
            && progress.state() == QuestProgressLifecycle.State.WRITABLE
            ? progress : null;
    }

    static QuestDatabaseLifecycle writableQuestDatabase(Object server) {
        return questDatabaseActiveForSync(server) && !questProgressWritesBlocked && !questDatabaseStopPending
            ? questDatabaseLifecycle : null;
    }

    static boolean partyManagerActiveForSync(MinecraftServer server) {
        return server != null && server == partyManagerServer && partyManagerLifecycle != null
            && partyManagerLifecycle.isAvailableForSync();
    }

    static boolean lifeDatabaseActiveForSync(MinecraftServer server) {
        return server != null && server == lifeDatabaseServer && lifeDatabaseLifecycle != null
            && lifeDatabaseLifecycle.isWritable();
    }

    static boolean questProgressActiveForPartySync(MinecraftServer server) {
        return questDatabaseActiveForSync(server) && server == questProgressServer && questProgressLifecycle != null
            && !questProgressWritesBlocked && !questDatabaseStopPending;
    }

    static boolean questDatabaseActive(
        Object server, Object activeServer, Object failedServer, Object lifecycle
    ) {
        return server != null && server == activeServer && server != failedServer
            && lifecycle != null;
    }

    /**
     * 名称库是否真的可以为同步服务。{@code nameCacheServer} 与 {@code nameCacheLifecycle}
     * 只由 {@link #bindNameCache} 在加载结果为 {@code LOADED} / {@code ABSENT} 时成对赋值；
     * 隔离、加载异常与存储不可用都会清空绑定并清空缓存，所以「server 相等 + lifecycle 非 null」
     * 等价于「本会话确实加载成功」。加载失败时必须停止应答：否则全量回包会让客户端先清空
     * 本地名称缓存，再得到一份空快照。
     */
    static boolean nameCacheActiveForSync(Object server) {
        return nameCacheActive(server, nameCacheServer, nameCacheLifecycle);
    }

    static boolean nameCacheActive(Object server, Object activeServer, Object lifecycle) {
        return server != null && server == activeServer && lifecycle != null;
    }

    /** 只有真正载入（{@code LOADED}）或新世界无文件（{@code ABSENT}）才允许同步应答。 */
    static boolean nameCacheLoadAllowsSync(JsonDocumentStore.Outcome outcome) {
        return outcome == JsonDocumentStore.Outcome.LOADED
            || outcome == JsonDocumentStore.Outcome.ABSENT;
    }

    /**
     * 登记本会话的名称库供同步使用；加载结果不允许同步时清空绑定。
     *
     * <p>抽成函数是为了让测试用真实加载结果驱动生产 gate（{@link #nameCacheActiveForSync}），
     * 而不是只测一个恒真的谓词。隔离（{@code QUARANTINED}）与异常路径都不能留下可应答的绑定，
     * 否则 {@code merge = false} 的空快照会清掉客户端缓存。</p>
     */
    static boolean bindNameCache(
        Object server, NameCacheLifecycle lifecycle, JsonDocumentStore.Outcome outcome
    ) {
        if (server == null || lifecycle == null || !nameCacheLoadAllowsSync(outcome)) {
            clearNameCacheBinding();
            return false;
        }
        nameCacheServer = server;
        nameCacheLifecycle = lifecycle;
        return true;
    }

    static void clearNameCacheBinding() {
        nameCacheServer = null;
        nameCacheLifecycle = null;
    }

    static Optional<LoginQuestSnapshot> captureLoginQuestSnapshot(
        Object serverOwner, Object handler, Object recipient
    ) {
        if (!(serverOwner instanceof MinecraftServer server)
            || !(handler instanceof NetServerHandler netHandler)
            || !(recipient instanceof ServerPlayer player)
            || netHandler.playerEntity != player
            || player.mcServer != server
            || player.playerNetServerHandler != netHandler
            || questDatabaseServer != server || questDatabaseLifecycle == null) {
            return Optional.empty();
        }
        return captureLoginQuestSnapshot(server, handler, player.mcServer,
            player.playerNetServerHandler, questDatabaseServer, questDatabaseLifecycle,
            QuestDatabase.INSTANCE);
    }

    static Optional<LoginQuestSnapshot> captureLoginQuestSnapshot(
        Object serverOwner, Object handler, Object playerServer, Object playerHandler,
        Object databaseServer, Object activeLifecycle, QuestDatabase quests
    ) {
        if (serverOwner == null || handler == null || playerServer != serverOwner
            || playerHandler != handler || databaseServer != serverOwner
            || activeLifecycle == null || quests == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(LoginQuestSnapshot.capture(quests));
        } catch (RuntimeException invalidDatabase) {
            return Optional.empty();
        }
    }

    static Optional<LoginChapterSnapshot> captureLoginChapterSnapshot(
        Object serverOwner,
        Object handler,
        Object playerServer,
        Object playerHandler,
        Object databaseServer,
        Object activeLifecycle,
        QuestLineDatabase chapters
    ) {
        if (serverOwner == null || handler == null
            || playerServer != serverOwner || playerHandler != handler
            || databaseServer != serverOwner || activeLifecycle == null || chapters == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(LoginChapterSnapshot.capture(chapters));
        } catch (RuntimeException invalidDatabase) {
            return Optional.empty();
        }
    }

    private static void loadQuestLoot(MinecraftServer server) {
        if (server == questLootServer && questLootGroups != null) return;
        Optional<LootRegistry> loaded = Optional.empty();
        try {
            QuestLootPersistence persistence = new QuestLootPersistence(
                MiteWorldStorage.resolveQuestLootRoot(server));
            QuestLootPersistence.AnalysisResult result =
                startQuestLootLifecycle(server, new QuestLootLifecycle(persistence));
            loaded = persistence.loadGroups();
            if (loaded.isPresent()) {
                BetterQuestingMod.LOGGER.info("Loaded {} Loot Chest groups from read-only QuestLoot.json",
                    loaded.orElseThrow().size());
            } else {
                LoadLog decision = questLootLoadLog(result);
                if (decision.warning()) {
                    BetterQuestingMod.LOGGER.warn(decision.message());
                } else {
                    BetterQuestingMod.LOGGER.info(decision.message());
                }
            }
        } catch (IOException | RuntimeException failure) {
            unbindQuestLoot();
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting could not load QuestLoot.json. Unopened Loot Chests will be empty",
                failure);
        }
        questLootGroups = loaded.orElse(null);
        lootCatalog = loaded.map(LootSyncServerWiring::capture).orElse(null);
        questLootServer = server;
    }

    static LootRegistry questLootGroups(MinecraftServer server) {
        return server == questLootServer ? questLootGroups : null;
    }

    static Catalog lootCatalog(Object server) {
        return server == questLootServer ? lootCatalog : null;
    }

    static void refreshLootCatalog(MinecraftServer server) {
        if (server == questLootServer) {
            lootCatalog = questLootGroups == null ? null : LootSyncServerWiring.capture(questLootGroups);
        }
    }

    static void replaceQuestLootGroups(MinecraftServer server, LootRegistry next) {
        if (server == questLootServer) {
            questLootGroups = next;
            refreshLootCatalog(server);
        }
    }

    static void publishQuestLootGroups(MinecraftServer server, LootRegistry next) {
        if (server == null) {
            return;
        }
        questLootServer = server;
        questLootGroups = next;
        refreshLootCatalog(server);
    }

    static LoadLog questLootLoadLog(QuestLootPersistence.AnalysisResult result) {
        return switch (result.status()) {
            case ABSENT -> new LoadLog(false,
                "BetterQuesting QuestLoot.json absent; no loot data loaded and writes disabled");
            case BLOCKED -> new LoadLog(true,
                "BetterQuesting QuestLoot.json preserved but not loaded; exact backup copied to "
                    + result.backupPath().orElseThrow() + "; writes disabled: " + result.detail());
            case QUARANTINED -> new LoadLog(true,
                "BetterQuesting QuestLoot.json rejected; source preserved and evidence copied to "
                    + result.evidencePath().orElseThrow() + "; writes disabled: " + result.detail());
            case OVERSIZED -> new LoadLog(true,
                "BetterQuesting QuestLoot.json exceeded the 8 MiB analysis bound and was preserved; "
                    + "writes disabled");
        };
    }

    private static void loadParties(MinecraftServer server, StorageRecoveryReport recovery) {
        try {
            MiteWorldStorage storage = MiteWorldStorage.resolve(server);
            if (!storage.isAvailable()) {
                throw new IOException("BetterQuesting party storage is unavailable: "
                    + storage.getDisabledReason().orElse("unknown reason"));
            }
            PartyManagerLifecycle lifecycle = new PartyManagerLifecycle(
                storage, PartyManager.INSTANCE, currentBuild(), recovery);
            JsonDocumentStore.Outcome outcome = lifecycle.onServerStarted();
            partyManagerServer = server;
            partyManagerLifecycle = lifecycle;
            logIdentityDatabaseLoad(outcome, "QuestingParties.json", "party database");
        } catch (IOException | RuntimeException failure) {
            partyManagerServer = null;
            partyManagerLifecycle = null;
            PartyManager.INSTANCE.reset();
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting QuestingParties.json could not be loaded; parties remain empty",
                failure);
        }
    }

    private static void loadQuestDatabases(MinecraftServer server, StorageRecoveryReport recovery) {
        if (server == questDatabaseFailedServer && questDatabaseFailedLifecycle != null
            && questDatabaseFailedLifecycle.isSessionBlocked()) {
            QuestDatabase.INSTANCE.clear();
            QuestLineDatabase.INSTANCE.clear();
            questProgressWritesBlocked = true;
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting QuestDatabase.json remains blocked for this server session");
            return;
        }
        QuestDatabaseLifecycle lifecycle = server == questDatabaseFailedServer
            ? questDatabaseFailedLifecycle : null;
        try {
            MiteWorldStorage storage = MiteWorldStorage.resolve(server);
            if (!storage.isAvailable()) {
                throw new IOException("BetterQuesting quest database storage is unavailable: "
                    + storage.getDisabledReason().orElse("unknown reason"));
            }
            if (lifecycle == null) {
                lifecycle = new QuestDatabaseLifecycle(
                    storage, QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE, currentBuild(), recovery);
            }
            questDatabaseFailedLifecycle = lifecycle;
            JsonDocumentStore.Outcome outcome = lifecycle.onServerStarted();
            logMigrationReport(lifecycle.lastMigrationReport());
            if (outcome == JsonDocumentStore.Outcome.QUARANTINED) {
                questDatabaseFailedServer = server;
                questDatabaseServer = null;
                questDatabaseLifecycle = null;
                questDatabaseStopPending = false;
                questProgressWritesBlocked = true;
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestDatabase.json was rejected; quest database writes remain disabled for this server session");
                return;
            }
            questDatabaseServer = server;
            questDatabaseLifecycle = lifecycle;
            questDatabaseFailedServer = null;
            questDatabaseFailedLifecycle = null;
            questDatabaseStopPending = false;
            questProgressWritesBlocked = false;
            maybeLoadDefaultsOnStartup(
                outcome,
                BQ_Settings.loadDefaultsOnStartup,
                BQ_Settings.defaultDir,
                QuestDatabase.INSTANCE,
                QuestLineDatabase.INSTANCE,
                QuestSettings.INSTANCE);
            BetterQuestingMod.LOGGER.info("Loaded BetterQuesting QuestDatabase.json");
        } catch (IOException | RuntimeException failure) {
            questDatabaseServer = null;
            questDatabaseLifecycle = null;
            questDatabaseFailedServer = server;
            questDatabaseFailedLifecycle = lifecycle;
            questDatabaseStopPending = false;
            questProgressWritesBlocked = true;
            QuestDatabase.INSTANCE.clear();
            QuestLineDatabase.INSTANCE.clear();
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting QuestDatabase.json could not be loaded; quest databases remain empty",
                failure);
        }
    }

    /**
     * Loads {@code DefaultQuests.json} on server startup when the world database is absent, or
     * when {@code loadDefaultsOnStartup} is enabled on an existing database. Quarantined databases
     * are never overwritten, and a missing defaults file is a silent no-op.
     *
     * <p>When {@code outcome == ABSENT} and defaults are loaded, {@link NativeProps#EDIT_MODE} is
     * forced to {@code false} (matching upstream {@code SaveLoadHandler.java:285-288}).</p>
     */
    static boolean maybeLoadDefaultsOnStartup(
        JsonDocumentStore.Outcome outcome,
        boolean loadDefaultsOnStartup,
        String defaultDir,
        QuestDatabase quests,
        QuestLineDatabase lines,
        QuestSettings settings
    ) {
        if (outcome == null || outcome == JsonDocumentStore.Outcome.QUARANTINED) {
            return false;
        }
        if (outcome != JsonDocumentStore.Outcome.ABSENT && !loadDefaultsOnStartup) {
            return false;
        }
        try {
            Path resolvedDir = Path.of(defaultDir == null || defaultDir.isBlank()
                ? "config/betterquesting/" : defaultDir);
            Path defaultFile = resolvedDir.resolve(QuestDefaultsIo.DEFAULT_FILE);
            if (!Files.isRegularFile(defaultFile, LinkOption.NOFOLLOW_LINKS)) {
                return false;
            }
            Path loaded = QuestDefaultsIo.load(resolvedDir, null, quests, lines, settings);
            if (loaded == null) {
                return false;
            }
            if (outcome == JsonDocumentStore.Outcome.ABSENT) {
                settings.setProperty(NativeProps.EDIT_MODE, false);
            }
            BetterQuestingMod.LOGGER.info("Loaded default BetterQuesting quests from {}", loaded);
            return true;
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn(
                "Could not load default BetterQuesting quests on startup from '{}'",
                defaultDir, failure);
            return false;
        }
    }

    private static void logMigrationReport(java.util.Optional<MigrationReport.Update> report) {
        report.ifPresent(update -> {
            switch (update.status()) {
                case RECORDED -> BetterQuestingMod.LOGGER.warn(
                    "Preserved {} task placeholders requiring migration review; recorded {} new "
                        + "occurrences in {}",
                    update.observed(), update.added(), MigrationReport.PATH);
                case UNCHANGED -> BetterQuestingMod.LOGGER.warn(
                    "Preserved {} task placeholders requiring migration review; all occurrences "
                        + "are already recorded in {}",
                    update.observed(), MigrationReport.PATH);
                case BLOCKED -> BetterQuestingMod.LOGGER.error(
                    "Preserved {} task placeholders requiring migration review, but {} was rejected as {}; "
                        + "quarantine copy: {}",
                    update.observed(), MigrationReport.PATH,
                    update.blockReason().orElse(MigrationReport.BlockReason.MALFORMED),
                    update.quarantinePath().orElse("unavailable"));
            }
        });
    }

    private static void loadQuestProgress(MinecraftServer server, StorageRecoveryReport recovery) {
        if (server != questDatabaseServer || questDatabaseLifecycle == null) {
            QuestDatabase.INSTANCE.setDirtyPlayerSink(DirtyPlayerSink.NO_OP);
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting quest progress was not loaded because QuestDatabase.json is unavailable");
            return;
        }
        try {
            MiteWorldStorage storage = MiteWorldStorage.resolve(server);
            if (!storage.isAvailable()) {
                throw new IOException("BetterQuesting quest progress storage is unavailable: "
                    + storage.getDisabledReason().orElse("unknown reason"));
            }
            QuestProgressLifecycle lifecycle = new QuestProgressLifecycle(storage, QuestDatabase.INSTANCE, recovery);
            QuestProgressPersistence.LoadReport report = lifecycle.onServerStarted();
            questProgressServer = server;
            questProgressLifecycle = lifecycle;
            questProgressWritesBlocked = lifecycle.state() == QuestProgressLifecycle.State.WRITE_DISABLED;
            switch (report.status()) {
                case LOADED -> {
                    BetterQuestingMod.LOGGER.info(
                        "Loaded BetterQuesting progress for {} explicit UUID players", report.loadedPlayers().size());
                    logLegacyProgressMigration(report);
                }
                case ABSENT -> {
                    BetterQuestingMod.LOGGER.info(
                        "BetterQuesting QuestProgress directory absent; using empty progress");
                    logLegacyProgressMigration(report);
                }
                case QUARANTINED -> BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting per-player progress was rejected without a partial merge: {}",
                    report.issues());
                case BLOCKED -> BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting progress was preserved but not loaded because its semantics are unsupported: {}",
                    report.issues());
                case OVERSIZED -> BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting QuestProgress input exceeded the bounded read and was preserved: {}",
                    report.issues());
            }
        } catch (IOException | RuntimeException failure) {
            questProgressServer = null;
            questProgressLifecycle = null;
            questProgressWritesBlocked = false;
            QuestDatabase.INSTANCE.values().forEach(quest -> quest.resetUser(null, true));
            QuestDatabase.INSTANCE.setDirtyPlayerSink(DirtyPlayerSink.NO_OP);
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting player progress could not be loaded; progress remains empty", failure);
        }
    }

    private static void logLegacyProgressMigration(QuestProgressPersistence.LoadReport report) {
        report.legacyMigration()
            .filter(migration -> migration.status() == QuestProgressPersistence.MigrationStatus.MIGRATED)
            .ifPresent(migration -> BetterQuestingMod.LOGGER.warn(
                "Migrated completion-only QuestProgress.json into {} UUID files; exact source backup: {}. "
                    + "The original is retained and ignored only while all migration digests validate; "
                    + "legacy UUIDs were retained without automatic identity mapping",
                migration.discoveredUuids().size(), migration.backupPath().orElseThrow()));
    }

    /**
     * Binds the identity service after world load, which is the earliest point where the overworld
     * save handler can supply a world directory.
     *
     * <p>Failures are logged and leave the caller without a binding rather than propagating.
     * Throwing here would abort server start inside a third-party listener, and
     * {@code current(server)} already refuses to serve identities for an unbound caller, so no
     * caller can mistake a load failure for "no mappings exist".
     */
    private static void loadIdentityMappings(MinecraftServer server) {
        try {
            ServerIdentityContext.bind(server);
        } catch (IOException | RuntimeException failure) {
            ServerIdentityContext.retire(server);
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting identity mappings could not be loaded for this server; "
                    + "its identity-keyed features stay disabled",
                failure);
        }
    }

    /**
     * 加载名称库并登记同步绑定：生产启动路径与测试共用这一个入口。
     *
     * @return 实际的加载结果；{@code QUARANTINED} 与异常由调用方决定日志，但绑定已清空
     */
    static JsonDocumentStore.Outcome loadNameCacheFrom(Object server, NameCacheLifecycle lifecycle)
        throws IOException {
        JsonDocumentStore.Outcome outcome = lifecycle.onServerStarted();
        if (outcome == JsonDocumentStore.Outcome.QUARANTINED) {
            NameCache.INSTANCE.reset();
            clearNameCacheBinding();
            return outcome;
        }
        bindNameCache(server, lifecycle, outcome);
        return outcome;
    }

    private static void loadNameCache(MinecraftServer server, StorageRecoveryReport recovery) {
        try {
            MiteWorldStorage storage = MiteWorldStorage.resolve(server);
            if (!storage.isAvailable()) {
                throw new IOException("BetterQuesting name cache storage is unavailable: "
                    + storage.getDisabledReason().orElse("unknown reason"));
            }
            NameCacheLifecycle lifecycle = new NameCacheLifecycle(storage, NameCache.INSTANCE, currentBuild(), recovery);
            JsonDocumentStore.Outcome outcome = loadNameCacheFrom(server, lifecycle);
            logIdentityDatabaseLoad(outcome, "NameCache.json", "name cache");
        } catch (IOException | RuntimeException failure) {
            clearNameCacheBinding();
            NameCache.INSTANCE.reset();
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting NameCache.json could not be loaded; name cache remains empty", failure);
        }
    }

    private static void loadLifeDatabase(MinecraftServer server, StorageRecoveryReport recovery) {
        try {
            MiteWorldStorage storage = MiteWorldStorage.resolve(server);
            if (!storage.isAvailable()) {
                throw new IOException("BetterQuesting life database storage is unavailable: "
                    + storage.getDisabledReason().orElse("unknown reason"));
            }
            LifeDatabaseLifecycle lifecycle = new LifeDatabaseLifecycle(
                storage, LifeDatabase.INSTANCE, currentBuild(), recovery);
            JsonDocumentStore.Outcome outcome = lifecycle.onServerStarted();
            lifeDatabaseServer = server;
            lifeDatabaseLifecycle = lifecycle;
            logIdentityDatabaseLoad(outcome, "LifeDatabase.json", "life database");
        } catch (IOException | RuntimeException failure) {
            lifeDatabaseServer = null;
            lifeDatabaseLifecycle = null;
            LifeDatabase.INSTANCE.reset();
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting LifeDatabase.json could not be loaded; life database remains empty", failure);
        }
    }

    static LifeDatabaseLifecycle writableLifeDatabase(MinecraftServer server) {
        LifeDatabaseLifecycle lifecycle = lifeDatabaseLifecycle;
        return server != null && server == lifeDatabaseServer && lifecycle != null && lifecycle.isWritable()
            ? lifecycle : null;
    }

    static QuestSettingsLifecycle questSettings(MinecraftServer server) {
        return server != null && server == questSettingsServer ? questSettingsLifecycle : null;
    }

    private static void logIdentityDatabaseLoad(JsonDocumentStore.Outcome outcome, String document,
        String emptyState) {
        LoadLog decision = identityDatabaseLoadLog(outcome, document, emptyState);
        if (decision.warning()) {
            BetterQuestingMod.LOGGER.warn(decision.message());
        } else {
            BetterQuestingMod.LOGGER.info(decision.message());
        }
    }

    static LoadLog identityDatabaseLoadLog(JsonDocumentStore.Outcome outcome, String document,
        String emptyState) {
        return switch (outcome) {
            case LOADED -> new LoadLog(false, "Loaded BetterQuesting " + document);
            case ABSENT -> new LoadLog(false,
                "BetterQuesting " + document + " absent; using default-empty " + emptyState);
            case QUARANTINED -> new LoadLog(true,
                "BetterQuesting " + document + " quarantined; " + emptyState + " empty, writes disabled");
        };
    }

    record LoadLog(boolean warning, String message) {
    }

    static void logStorageRecovery(WorldStorage storage, StorageRecoveryReport report) {
        for (var recovery : report.recoveries()) {
            Object discarded = recovery.discardedEntries().isPresent()
                ? recovery.discardedEntries().getAsInt() : "unknown";
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting storage recovery for {} used {}, loaded entries={}, discarded entries={}, "
                    + "isolated files={}, {}",
                recovery.path(), recovery.source().orElse("empty/default data"), recovery.loadedEntries(),
                discarded, recovery.isolated(), recovery.detail());
        }
        var summary = report.summary();
        BetterQuestingMod.LOGGER.info(
            "BetterQuesting storage recovery summary: restored files={}, isolated files={}, "
                + "discarded entries={}, files with unknown entry count={}",
            summary.restoredFiles(), summary.isolatedFiles(), summary.discardedEntries(),
            summary.filesWithUnknownEntryCount());
        try {
            report.save(storage);
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not write {}", StorageRecoveryReport.PATH, failure);
        }
    }

    private static void loadQuestSettings(MinecraftServer server, StorageRecoveryReport recovery) {
        try {
            MiteWorldStorage storage = MiteWorldStorage.resolve(server);
            if (!storage.isAvailable()) {
                throw new IOException("BetterQuesting settings storage is unavailable: "
                    + storage.getDisabledReason().orElse("unknown reason"));
            }
            QuestSettingsLifecycle lifecycle = new QuestSettingsLifecycle(
                storage, QuestSettings.INSTANCE, currentBuild(), recovery);
            JsonDocumentStore.Outcome outcome = lifecycle.onServerStarted();
            questSettingsServer = server;
            questSettingsLifecycle = lifecycle;
            LoadLog log = questSettingsLoadLog(outcome);
            if (log.warning()) {
                BetterQuestingMod.LOGGER.warn(log.message());
            } else {
                BetterQuestingMod.LOGGER.info(log.message());
            }
        } catch (IOException | RuntimeException failure) {
            questSettingsServer = null;
            questSettingsLifecycle = null;
            QuestSettings.INSTANCE.reset();
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting QuestSettings.json could not be loaded; using defaults ({})",
                failure.getClass().getSimpleName());
        }
    }

    static LoadLog questSettingsLoadLog(JsonDocumentStore.Outcome outcome) {
        return switch (outcome) {
            case LOADED -> new LoadLog(false, "Loaded BetterQuesting QuestSettings.json");
            case ABSENT -> new LoadLog(false, "BetterQuesting QuestSettings.json missing; using defaults");
            case QUARANTINED -> new LoadLog(true,
                "BetterQuesting QuestSettings.json corrupt or incompatible; quarantined, using defaults");
        };
    }

    static LoginSettingsSnapshot captureQuestSettingsSnapshot(Object server) {
        return server == questSettingsServer && questSettingsLifecycle != null
            ? questSettingsLifecycle.captureSyncSnapshot() : QuestSettingsLifecycle.DEFAULT_SNAPSHOT;
    }

    public static void onWorldSave(MinecraftServer server) {
        onWorldSave(server, false);
    }

    public static void onWorldSave(MinecraftServer server, boolean worldBeingDeleted) {
        if (server == null) {
            return;
        }
        if (worldBeingDeleted) {
            ServerIdentityContext.retire(server);
        }
        saveQuestSettings(server, worldBeingDeleted);
        onQuestWorldSave(server, worldBeingDeleted);
        saveParties(server, worldBeingDeleted);
        saveNameCache(server, worldBeingDeleted);
        saveLifeDatabase(server, worldBeingDeleted);
        onQuestLootWorldSave(server, worldBeingDeleted);
    }

    static QuestLootPersistence.AnalysisResult startQuestLootLifecycle(Object owner,
        QuestLootLifecycle lifecycle) throws IOException {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(lifecycle, "lifecycle");
        if (owner == questLootServer && questLootLifecycle != null) {
            return questLootLifecycle.onServerStarted();
        }
        unbindQuestLoot();
        QuestLootPersistence.AnalysisResult result = lifecycle.onServerStarted();
        questLootServer = owner;
        questLootLifecycle = lifecycle;
        return result;
    }

    static void onQuestLootWorldSave(Object owner, boolean worldBeingDeleted) {
        if (owner != questLootServer) return;
        if (questLootLifecycle != null) questLootLifecycle.onWorldSave(worldBeingDeleted);
        if (worldBeingDeleted) unbindQuestLoot();
    }

    static void onQuestLootServerStopping(Object owner) {
        if (owner == questLootServer) unbindQuestLoot();
    }

    private static void unbindQuestLoot() {
        if (questLootLifecycle != null) questLootLifecycle.close();
        questLootServer = null;
        questLootLifecycle = null;
        questLootGroups = null;
        lootCatalog = null;
    }

    private static void saveQuestSettings(MinecraftServer server, boolean worldBeingDeleted) {
        if (server != questSettingsServer || questSettingsLifecycle == null) return;
        if (worldBeingDeleted) {
            try {
                questSettingsLifecycle.onWorldSave(true);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestSettings.json could not be discarded during world deletion", failure);
            } finally {
                questSettingsServer = null;
                questSettingsLifecycle = null;
            }
            return;
        }
        boolean retryingStopSave = questSettingsLifecycle.isRetryOnWorldSave();
        try {
            questSettingsLifecycle.onWorldSave();
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("BetterQuesting QuestSettings.json could not be saved", failure);
        } finally {
            if (retryingStopSave) {
                questSettingsServer = null;
                questSettingsLifecycle = null;
            }
        }
    }

    static void bindQuestLifecycles(Object owner, QuestDatabaseLifecycle database,
        QuestProgressLifecycle progress) {
        if (database != null && database.isWritesDisabled()) {
            questDatabaseServer = null;
            questDatabaseLifecycle = null;
            questDatabaseFailedServer = owner;
            questDatabaseFailedLifecycle = database;
        } else {
            questDatabaseServer = owner;
            questDatabaseLifecycle = database;
            questDatabaseFailedServer = null;
            questDatabaseFailedLifecycle = null;
        }
        questDatabaseStopPending = false;
        questProgressServer = owner;
        questProgressLifecycle = progress;
        questProgressWritesBlocked = (database != null && database.isWritesDisabled())
            || (progress != null && progress.state() == QuestProgressLifecycle.State.WRITE_DISABLED);
    }

    static void onQuestWorldSave(Object owner, boolean worldBeingDeleted) {
        if (!worldBeingDeleted && owner == questDatabaseFailedServer) {
            discardFailedQuestDatabases(owner);
            return;
        }
        if (worldBeingDeleted) {
            retireQuestLifecycles(owner);
            return;
        }
        if (questProgressWritesBlocked) {
            retireQuestLifecycles(owner);
            return;
        }
        if (questDatabaseStopPending && questProgressLifecycle == null) {
            saveQuestDatabases(owner, false);
            return;
        }
        boolean completingStop = owner == questProgressServer
            && questProgressLifecycle != null
            && questProgressLifecycle.isStopCallbackPending();
        if (!saveQuestProgress(owner, false)) {
            if (questProgressWritesBlocked) retireQuestLifecycles(owner);
            return;
        }
        if (completingStop && questDatabaseStopPending) {
            finishQuestDatabaseStop(owner);
        } else {
            saveQuestDatabases(owner, false);
        }
    }

    private static void saveQuestDatabases(Object server, boolean worldBeingDeleted) {
        if (server != questDatabaseServer || questDatabaseLifecycle == null) return;
        if (!worldBeingDeleted && questProgressWritesBlocked) return;
        if (worldBeingDeleted) {
            try {
                questDatabaseLifecycle.onWorldSave(true);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestDatabase.json could not be discarded during world deletion", failure);
            } finally {
                questDatabaseServer = null;
                questDatabaseLifecycle = null;
                questDatabaseStopPending = false;
            }
            return;
        }
        boolean retryingStopSave = questDatabaseLifecycle.isRetryOnWorldSave();
        try {
            questDatabaseLifecycle.onWorldSave();
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("BetterQuesting QuestDatabase.json could not be saved", failure);
        } finally {
            if (retryingStopSave) {
                questDatabaseServer = null;
                questDatabaseLifecycle = null;
                questDatabaseStopPending = false;
            }
        }
    }

    private static boolean saveQuestProgress(Object server, boolean worldBeingDeleted) {
        if (server != questProgressServer || questProgressLifecycle == null) return false;
        if (worldBeingDeleted) {
            try {
                questProgressLifecycle.onWorldSave(true);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestProgress files could not be discarded during world deletion", failure);
            } finally {
                questProgressServer = null;
                questProgressLifecycle = null;
            }
            return true;
        }
        boolean writesEnabled = questProgressLifecycle.state() != QuestProgressLifecycle.State.WRITE_DISABLED;
        boolean pendingStopCallback = questProgressLifecycle.isStopCallbackPending();
        boolean completed = false;
        try {
            questProgressLifecycle.onWorldSave();
            completed = true;
        } catch (IOException | RuntimeException failure) {
            if (questProgressLifecycle.state() == QuestProgressLifecycle.State.WRITE_DISABLED) {
                questProgressWritesBlocked = true;
            }
            BetterQuestingMod.LOGGER.error("BetterQuesting QuestProgress files could not be saved", failure);
        } finally {
            if (pendingStopCallback && completed && !questProgressLifecycle.isStopCallbackPending()) {
                questProgressServer = null;
                questProgressLifecycle = null;
            }
        }
        return completed && writesEnabled;
    }

    private static void retireQuestLifecycles(Object owner) {
        if (owner != questProgressServer && owner != questDatabaseServer
            && owner != questDatabaseFailedServer) return;
        saveQuestProgress(owner, true);
        saveQuestDatabases(owner, true);
        endFailedQuestDatabaseSession(owner);
        questDatabaseStopPending = false;
        questProgressWritesBlocked = false;
    }

    private static void discardFailedQuestDatabases(Object owner) {
        if (owner != questDatabaseFailedServer) return;
        try {
            if (questDatabaseFailedLifecycle != null) {
                questDatabaseFailedLifecycle.onWorldSave(true);
            }
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting failed QuestDatabase lifecycle could not be discarded", failure);
        } finally {
            QuestDatabase.INSTANCE.clear();
            QuestLineDatabase.INSTANCE.clear();
        }
    }

    private static void endFailedQuestDatabaseSession(Object owner) {
        if (owner != questDatabaseFailedServer) return;
        discardFailedQuestDatabases(owner);
        questDatabaseFailedServer = null;
        questDatabaseFailedLifecycle = null;
        questProgressWritesBlocked = false;
    }

    private static void saveParties(MinecraftServer server, boolean worldBeingDeleted) {
        if (server != partyManagerServer || partyManagerLifecycle == null) return;
        if (worldBeingDeleted) {
            InviteSyncServerWiring.resetConnections();
            try {
                partyManagerLifecycle.onWorldSave(true);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestingParties.json could not be discarded during world deletion", failure);
            } finally {
                partyManagerServer = null;
                partyManagerLifecycle = null;
            }
            return;
        }
        boolean retryingStopSave = partyManagerLifecycle.isRetryOnWorldSave();
        try {
            partyManagerLifecycle.onWorldSave();
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("BetterQuesting QuestingParties.json could not be saved", failure);
        } finally {
            if (retryingStopSave) {
                partyManagerServer = null;
                partyManagerLifecycle = null;
            }
        }
    }

    private static void saveNameCache(MinecraftServer server, boolean worldBeingDeleted) {
        if (server != nameCacheServer || nameCacheLifecycle == null) return;
        if (worldBeingDeleted) {
            try {
                nameCacheLifecycle.onWorldSave(true);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting NameCache.json could not be discarded during world deletion", failure);
            } finally {
                nameCacheServer = null;
                nameCacheLifecycle = null;
            }
            return;
        }
        boolean retryingStopSave = nameCacheLifecycle.isRetryOnWorldSave();
        try {
            nameCacheLifecycle.onWorldSave();
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("BetterQuesting NameCache.json could not be saved", failure);
        } finally {
            if (retryingStopSave) {
                nameCacheServer = null;
                nameCacheLifecycle = null;
            }
        }
    }

    private static void saveLifeDatabase(MinecraftServer server, boolean worldBeingDeleted) {
        if (server != lifeDatabaseServer || lifeDatabaseLifecycle == null) return;
        if (worldBeingDeleted) {
            try {
                lifeDatabaseLifecycle.onWorldSave(true);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting LifeDatabase.json could not be discarded during world deletion", failure);
            } finally {
                lifeDatabaseServer = null;
                lifeDatabaseLifecycle = null;
            }
            return;
        }
        boolean retryingStopSave = lifeDatabaseLifecycle.isRetryOnWorldSave();
        try {
            lifeDatabaseLifecycle.onWorldSave();
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("BetterQuesting LifeDatabase.json could not be saved", failure);
        } finally {
            if (retryingStopSave) {
                lifeDatabaseServer = null;
                lifeDatabaseLifecycle = null;
            }
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        onServerStopping(server, false);
    }

    public static void onServerStopping(MinecraftServer server, boolean worldBeingDeleted) {
        BetterQuestingMod.LOGGER.info("Server stop probe observed");
        MiteQuestEvents.onServerStopping(server);
        LoginSyncServerWiring.onServerStopping(server);
        MutationServerWiring.onServerStopping(server);
        QuestSyncServerWiring.resetLimits();
        EditorQuestServerWiring.resetConnections();
        EditorChapterServerWiring.resetConnections();
        EditorImportServerWiring.resetConnections();
        EditorLootServerWiring.resetConnections();
        onQuestServerStopping(server, worldBeingDeleted);
        if (server == questSettingsServer && questSettingsLifecycle != null) {
            try {
                questSettingsLifecycle.onServerStopping(worldBeingDeleted);
                questSettingsServer = null;
                questSettingsLifecycle = null;
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestSettings.json could not be flushed during server stop",
                    failure);
                if (!questSettingsLifecycle.isRetryOnWorldSave()) {
                    questSettingsServer = null;
                    questSettingsLifecycle = null;
                }
            }
        }
        if (server == partyManagerServer && partyManagerLifecycle != null) {
            InviteSyncServerWiring.resetConnections();
            try {
                partyManagerLifecycle.onServerStopping(worldBeingDeleted);
                partyManagerServer = null;
                partyManagerLifecycle = null;
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestingParties.json could not be flushed during server stop",
                    failure);
                if (!partyManagerLifecycle.isRetryOnWorldSave()) {
                    partyManagerServer = null;
                    partyManagerLifecycle = null;
                }
            }
        }
        if (server == nameCacheServer && nameCacheLifecycle != null) {
            try {
                nameCacheLifecycle.onServerStopping(worldBeingDeleted);
                nameCacheServer = null;
                nameCacheLifecycle = null;
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting NameCache.json could not be flushed during server stop", failure);
                if (!nameCacheLifecycle.isRetryOnWorldSave()) {
                    nameCacheServer = null;
                    nameCacheLifecycle = null;
                }
            }
        }
        if (server == lifeDatabaseServer && lifeDatabaseLifecycle != null) {
            try {
                lifeDatabaseLifecycle.onServerStopping(worldBeingDeleted);
                lifeDatabaseServer = null;
                lifeDatabaseLifecycle = null;
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting LifeDatabase.json could not be flushed during server stop", failure);
                if (!lifeDatabaseLifecycle.isRetryOnWorldSave()) {
                    lifeDatabaseServer = null;
                    lifeDatabaseLifecycle = null;
                }
            }
        }
        onQuestLootServerStopping(server);
        ServerIdentityContext.retire(server);
    }

    static void onQuestServerStopping(Object server, boolean worldBeingDeleted) {
        boolean progressCommitted = false;
        if (server == questProgressServer && questProgressLifecycle != null) {
            QuestProgressLifecycle lifecycle = questProgressLifecycle;
            boolean writesEnabled = lifecycle.state() != QuestProgressLifecycle.State.WRITE_DISABLED;
            try {
                lifecycle.onServerStopping(worldBeingDeleted);
                progressCommitted = worldBeingDeleted || writesEnabled;
                if (!lifecycle.isStopCallbackPending()) {
                    questProgressServer = null;
                    questProgressLifecycle = null;
                }
            } catch (IOException | RuntimeException failure) {
                if (lifecycle.state() == QuestProgressLifecycle.State.WRITE_DISABLED) {
                    questProgressWritesBlocked = true;
                }
                BetterQuestingMod.LOGGER.error(
                    "BetterQuesting QuestProgress files could not be flushed during server stop", failure);
                if (!lifecycle.isStopCallbackPending()) {
                    questProgressServer = null;
                    questProgressLifecycle = null;
                }
            }
        }
        if (worldBeingDeleted) {
            finishQuestDatabaseStop(server, true);
        } else if (progressCommitted) {
            finishQuestDatabaseStop(server);
        } else if (server == questDatabaseServer && questDatabaseLifecycle != null
            && server == questProgressServer && questProgressLifecycle != null
            && questProgressLifecycle.isStopCallbackPending()) {
            questDatabaseStopPending = true;
        } else {
            finishQuestDatabaseStop(server, true);
        }
        endFailedQuestDatabaseSession(server);
    }

    private static void finishQuestDatabaseStop(Object server) {
        finishQuestDatabaseStop(server, false);
    }

    private static void finishQuestDatabaseStop(Object server, boolean worldBeingDeleted) {
        if (server != questDatabaseServer || questDatabaseLifecycle == null) return;
        try {
            questDatabaseLifecycle.onServerStopping(worldBeingDeleted);
            questDatabaseServer = null;
            questDatabaseLifecycle = null;
            questDatabaseStopPending = false;
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error(
                "BetterQuesting QuestDatabase.json could not be flushed during server stop", failure);
            if (!questDatabaseLifecycle.isRetryOnWorldSave()) {
                questDatabaseServer = null;
                questDatabaseLifecycle = null;
                questDatabaseStopPending = false;
            } else {
                questDatabaseStopPending = true;
            }
        }
    }

    private static String currentBuild() {
        return FishModLoader.getModContainer(BetterQuestingConstants.MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("unknown");
    }
}
