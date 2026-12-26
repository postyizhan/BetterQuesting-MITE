package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.commands.LivesCommand;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;
import net.minecraft.server.MinecraftServer;

/**
 * Full {@code /bq_admin} command with all 13 upstream subcommands
 * ({@code BetterQuesting/src/main/java/betterquesting/commands/BQ_CommandAdmin.java:34-46}).
 */
final class BqAdminCommand extends CommandBase {
    private static final Properties CONSOLE_LANG = loadConsoleLang();
    private static final Set<ICommandSender> CLEANUP_CONFIRMATIONS =
        Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    static final QuestCommandRouter ROUTER = new QuestCommandRouter(QuestCommandRouter.Root.ADMIN, List.of(
        new QuestCommandRouter.SubCommand("edit", "[true|false]", args -> args.length == 1 || args.length == 2),
        new QuestCommandRouter.SubCommand("hardcore", "[true|false]", args -> args.length == 1 || args.length == 2),
        new QuestCommandRouter.SubCommand("reset", "<all|quest_id> [username|uuid]",
            args -> args.length == 2 || args.length == 3),
        new QuestCommandRouter.SubCommand("complete", "<all|quest_id> [username|uuid]",
            args -> args.length == 2 || args.length == 3),
        new QuestCommandRouter.SubCommand("delete", "<all|quest_id>", args -> args.length == 2),
        new QuestCommandRouter.SubCommand("default", "<help|load|save|set|exportlang> [name]",
            args -> args.length >= 1 && args.length <= 3),
        new QuestCommandRouter.SubCommand("lives", "[get|reset|set|add|max|default]", args -> args.length <= 4),
        new QuestCommandRouter.SubCommand("purge_hidden_quests", "", args -> args.length == 1),
        new QuestCommandRouter.SubCommand("check", "<username|uuid> <quest_id>", args -> args.length == 3),
        new QuestCommandRouter.SubCommand("check_all", "<username|uuid>", args -> args.length == 2),
        new QuestCommandRouter.SubCommand("cleanup_questline", "", args -> args.length == 1),
        new QuestCommandRouter.SubCommand("migrateprogress", "", args -> args.length == 1),
        new QuestCommandRouter.SubCommand("retryglobalprogress", "", args -> args.length == 1)));

    @Override
    public String getCommandName() {
        return QuestCommandRouter.ADMIN_ROOT;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return ROUTER.rootUsage();
    }

    @Override
    public int getRequiredPermissionLevel() {
        return QuestCommandRouter.ADMIN_PERMISSION_LEVEL;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return BQ_Settings.unrestrictAdminCommands || super.canCommandSenderUseCommand(sender);
    }

    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args,
                "edit", "hardcore", "reset", "complete", "delete", "default",
                "lives", "purge_hidden_quests", "check", "check_all",
                "cleanup_questline", "migrateprogress", "retryglobalprogress");
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "edit", "hardcore" -> getListOfStringsMatchingLastWord(args, "true", "false", "on", "off");
                case "default" -> getListOfStringsMatchingLastWord(args, "help", "load", "save", "set", "exportlang");
                case "lives" -> getListOfStringsMatchingLastWord(args, "get", "reset", "set", "add", "max", "default");
                case "reset", "complete", "delete" -> {
                    List<String> opts = new ArrayList<>();
                    opts.add("all");
                    for (UUID id : QuestDatabase.INSTANCE.keySet()) opts.add(id.toString());
                    yield getListOfStringsFromIterableMatchingLastWord(args, opts);
                }
                case "check", "check_all" -> getListOfStringsMatchingLastWord(args, onlineNames(sender));
                default -> null;
            };
        }
        if (args.length == 3) {
            if ("reset".equals(sub) || "complete".equals(sub)) {
                return getListOfStringsMatchingLastWord(args, onlineNames(sender));
            }
            if ("check".equals(sub)) {
                List<String> opts = new ArrayList<>();
                for (UUID id : QuestDatabase.INSTANCE.keySet()) opts.add(id.toString());
                return getListOfStringsFromIterableMatchingLastWord(args, opts);
            }
        }
        return null;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        boolean permitted = canCommandSenderUseCommand(sender);
        QuestCommandRouter.Route route = ROUTER.route(args, permitted, BQ_Settings.unrestrictAdminCommands);
        switch (route.status()) {
            case NO_PERMISSION -> throw new CommandException("commands.generic.permission");
            case WRONG_USAGE -> throw new WrongUsageException(route.usage());
            case DISPATCH -> { }
        }

        MinecraftServer server = sender instanceof ServerPlayer p ? p.mcServer : MinecraftServer.getServer();
        String sub = route.subCommand().name();
        try {
            switch (sub) {
                case "edit" -> handleToggleSetting(sender, server, NativeProps.EDIT_MODE, "betterquesting.cmd.edit", args);
                case "hardcore" -> handleToggleSetting(sender, server, NativeProps.HARDCORE, "betterquesting.cmd.hardcore", args);
                case "reset" -> handleReset(sender, server, args);
                case "complete" -> handleComplete(sender, server, args);
                case "delete" -> handleDelete(sender, server, args);
                case "default" -> handleDefaults(sender, server, args);
                case "lives" -> handleLives(sender, server, args);
                case "purge_hidden_quests" -> handlePurgeHidden(sender, server);
                case "check" -> handleCheck(sender, server, args);
                case "check_all" -> handleCheckAll(sender, server, args);
                case "cleanup_questline" -> handleCleanupQuestLine(sender, server);
                case "migrateprogress" -> handleMigrateProgress(sender, server);
                case "retryglobalprogress" -> handleRetryGlobalProgress(sender, server);
                default -> throw new WrongUsageException(route.usage());
            }
        } catch (CommandException ex) {
            throw commandException(sender, ex);
        } catch (IOException | RuntimeException ex) {
            BetterQuestingMod.LOGGER.error("Failed executing /bq_admin {}", sub, ex);
            send(sender, "betterquesting.cmd.error");
        }
    }

    private static void handleToggleSetting(
        ICommandSender sender,
        MinecraftServer server,
        com.github.postyizhan.betterquesting.api.properties.IPropertyType<Boolean> prop,
        String msgKey,
        String[] args
    ) throws IOException {
        boolean current = Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(prop));
        boolean next = args.length == 2 ? parseToggle(args[1], !current) : !current;
        QuestSettings.INSTANCE.setProperty(prop, next);
        saveSettings(server);
        SettingSyncServerWiring.broadcast(server);
        String stateKey = next ? "options.on" : "options.off";
        if (sender instanceof ServerPlayer) {
            sender.sendChatToPlayer(ChatMessageComponent.createFromTranslationWithSubstitutions(
                msgKey, ChatMessageComponent.createFromTranslationKey(stateKey)));
        } else {
            send(sender, msgKey, next ? "ON" : "OFF");
        }
    }

    static boolean parseToggle(String arg, boolean fallback) {
        if (arg == null) return fallback;
        String lower = arg.toLowerCase(Locale.ROOT);
        if ("true".equals(lower) || "on".equals(lower) || "1".equals(lower)) return true;
        if ("false".equals(lower) || "off".equals(lower) || "0".equals(lower)) return false;
        return fallback;
    }

    private static void handleReset(ICommandSender sender, MinecraftServer server, String[] args) {
        boolean allQuests = "all".equalsIgnoreCase(args[1]);
        UUID questId = allQuests ? null : parseUuidOrNull(args[1]);
        if (!allQuests && (questId == null || QuestDatabase.INSTANCE.get(questId) == null)) {
            throw new WrongUsageException(ROUTER.rootUsage());
        }
        String targetArg = args.length == 3 ? args[2] : null;
        UUID targetId = targetArg == null ? null : resolvePlayerId(server, targetArg);
        if (targetArg != null && targetId == null) {
            throw new CommandException("betterquesting.cmd.lives.unknown_player", targetArg);
        }

        Set<UUID> touched = new LinkedHashSet<>();
        if (allQuests) {
            for (Map.Entry<UUID, IQuest> entry : QuestDatabase.INSTANCE.entrySet()) {
                if (entry.getValue() instanceof QuestInstance qi) {
                    qi.resetUser(targetId, true);
                    touched.add(entry.getKey());
                }
            }
            if (targetId != null) {
                send(sender, "betterquesting.cmd.reset.player_all", displayName(targetId, targetArg));
            } else {
                send(sender, "betterquesting.cmd.reset.all_all");
            }
        } else {
            IQuest q = QuestDatabase.INSTANCE.get(questId);
            if (q instanceof QuestInstance qi) {
                qi.resetUser(targetId, true);
                touched.add(questId);
            }
            String qName = q == null ? questId.toString() : q.getProperty(NativeProps.NAME);
            if (targetId != null) {
                send(sender, "betterquesting.cmd.reset.player_single", qName, displayName(targetId, targetArg));
            } else {
                send(sender, "betterquesting.cmd.reset.all_single", qName);
            }
        }
        syncProgressToAffected(server, targetId, touched);
    }

    private static void handleComplete(ICommandSender sender, MinecraftServer server, String[] args) {
        boolean all = "all".equalsIgnoreCase(args[1]);
        UUID questId = all ? null : parseUuidOrNull(args[1]);
        if (!all && (questId == null || QuestDatabase.INSTANCE.get(questId) == null)) {
            throw new WrongUsageException(ROUTER.rootUsage());
        }
        UUID targetId;
        String targetName;
        if (args.length == 3) {
            targetName = args[2];
            targetId = resolvePlayerId(server, targetName);
        } else if (sender instanceof ServerPlayer player) {
            targetName = player.getEntityName();
            targetId = MiteHardcoreLives.playerId(server, targetName);
        } else {
            throw new WrongUsageException(ROUTER.rootUsage());
        }
        if (targetId == null) {
            throw new CommandException("betterquesting.cmd.lives.unknown_player", targetName);
        }

        long now = System.currentTimeMillis();
        Set<UUID> touched = new LinkedHashSet<>();
        if (all) {
            for (Map.Entry<UUID, IQuest> entry : QuestDatabase.INSTANCE.entrySet()) {
                if (entry.getValue() instanceof QuestInstance qi && !qi.isComplete(targetId)) {
                    qi.setComplete(targetId, now);
                    touched.add(entry.getKey());
                }
            }
            send(sender, "betterquesting.cmd.complete_all", touched.size(), displayName(targetId, targetName));
        } else {
            IQuest q = QuestDatabase.INSTANCE.get(questId);
            if (q instanceof QuestInstance qi) {
                qi.setComplete(targetId, now);
                touched.add(questId);
            }
            send(sender, "betterquesting.cmd.complete",
                q == null ? questId.toString() : q.getProperty(NativeProps.NAME),
                displayName(targetId, targetName));
        }
        syncProgressToAffected(server, targetId, touched);
    }

    private static void handleDelete(ICommandSender sender, MinecraftServer server, String[] args) {
        boolean all = "all".equalsIgnoreCase(args[1]);
        if (all) {
            Set<UUID> affected = new HashSet<>();
            for (IQuest quest : QuestDatabase.INSTANCE.values()) {
                if (quest instanceof QuestInstance qi) {
                    qi.getUsersWithProgressData(affected);
                }
            }
            QuestDatabase.INSTANCE.markDefinitionProgressDirty(affected);
            QuestDatabase.INSTANCE.clear();
            QuestLineDatabase.INSTANCE.clear();
            send(sender, "betterquesting.cmd.delete.all");
        } else {
            UUID questId = parseUuidOrNull(args[1]);
            if (questId == null || QuestDatabase.INSTANCE.get(questId) == null) {
                throw new WrongUsageException(ROUTER.rootUsage());
            }
            QuestDatabase.INSTANCE.remove(questId);
            QuestLineDatabase.INSTANCE.removeQuest(questId);
            send(sender, "betterquesting.cmd.delete.single", questId.toString());
        }
        CommonBootstrap.onQuestWorldSave(server, false);
        QuestSyncServerWiring.sendAll(server);
    }

    private static void handleDefaults(ICommandSender sender, MinecraftServer server, String[] args) throws IOException {
        String action = args.length == 1 ? "help" : args[1].toLowerCase(Locale.ROOT);
        String name = args.length == 3 ? args[2] : null;
        Path defaultDir = Path.of(BQ_Settings.defaultDir == null || BQ_Settings.defaultDir.isBlank()
            ? "config/betterquesting/" : BQ_Settings.defaultDir);

        switch (action) {
            case "help" -> {
                for (String key : List.of("load", "json", "backup", "archive", "save", "named_save", "set", "exportlang")) {
                    send(sender, "betterquesting.cmd.default.help." + key);
                }
            }
            case "save" -> {
                if (name != null) {
                    QuestDefaultsIo.NameError err = QuestDefaultsIo.validateBackupName(name, true);
                    if (err != QuestDefaultsIo.NameError.NONE) {
                        sendNameError(sender, err);
                        return;
                    }
                }
                Path saved = QuestDefaultsIo.save(
                    defaultDir, name, QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE, QuestSettings.INSTANCE);
                if (name == null) send(sender, "betterquesting.cmd.default.save");
                else send(sender, "betterquesting.cmd.default.save2", saved.getFileName().toString());
            }
            case "load" -> {
                if (name != null && !"json".equalsIgnoreCase(name)) {
                    QuestDefaultsIo.NameError err = QuestDefaultsIo.validateBackupName(name, false);
                    if (err != QuestDefaultsIo.NameError.NONE) {
                        sendNameError(sender, err);
                        return;
                    }
                }
                Path loaded = QuestDefaultsIo.load(
                    defaultDir, name, QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE, QuestSettings.INSTANCE);
                if (loaded == null) {
                    send(sender, "betterquesting.cmd.default.none");
                    return;
                }
                saveSettings(server);
                CommonBootstrap.onQuestWorldSave(server, false);
                SettingSyncServerWiring.broadcast(server);
                QuestSyncServerWiring.sendAll(server);
                if (name == null) send(sender, "betterquesting.cmd.default.load");
                else send(sender, "betterquesting.cmd.default.load2", loaded.getFileName().toString());
            }
            case "set" -> {
                if (name == null) {
                    throw new WrongUsageException(ROUTER.rootUsage());
                }
                QuestDefaultsIo.NameError err = QuestDefaultsIo.validateBackupName(name, true);
                if (err != QuestDefaultsIo.NameError.NONE) {
                    sendNameError(sender, err);
                    return;
                }
                QuestDefaultsIo.setDefault(defaultDir, name);
                send(sender, "betterquesting.cmd.default.set", name);
            }
            case "exportlang" -> {
                if (name != null) {
                    QuestDefaultsIo.NameError err = QuestDefaultsIo.validateBackupName(name, true);
                    if (err != QuestDefaultsIo.NameError.NONE) {
                        sendNameError(sender, err);
                        return;
                    }
                }
                Path exported = QuestDefaultsIo.exportLang(
                    defaultDir, name, QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE);
                if (name == null) send(sender, "betterquesting.cmd.default.exportlang");
                else send(sender, "betterquesting.cmd.default.exportlang2", exported.toString());
            }
            default -> throw new WrongUsageException(ROUTER.rootUsage());
        }
    }

    private static void sendNameError(ICommandSender sender, QuestDefaultsIo.NameError err) {
        switch (err) {
            case ARCHIVE -> send(sender, "betterquesting.cmd.default.archivename");
            case RESERVED -> send(sender, "betterquesting.cmd.default.reservedname");
            default -> send(sender, "betterquesting.cmd.default.invalidname");
        }
    }

    static LivesAdminCommand.Target buildSelfTarget(UUID id, String name) {
        return id == null ? null : new LivesAdminCommand.Target(id, name);
    }

    private static void handleLives(ICommandSender sender, MinecraftServer server, String[] args) throws IOException {
        if (server == null || server.getConfigurationManager() == null) {
            throw new CommandException("betterquesting.lives.save_failed");
        }
        LifeDatabaseLifecycle lives = CommonBootstrap.writableLifeDatabase(server);
        if (lives == null) throw new CommandException("betterquesting.lives.save_failed");

        List<ServerPlayer> players = new ArrayList<>();
        List<LivesAdminCommand.Target> online = new ArrayList<>();
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player) {
                UUID id = MiteHardcoreLives.playerId(server, player.getEntityName());
                if (id != null) {
                    players.add(player);
                    online.add(new LivesAdminCommand.Target(id, player.getEntityName()));
                }
            }
        }
        LivesAdminCommand.Target self = sender instanceof ServerPlayer p
            ? buildSelfTarget(MiteHardcoreLives.playerId(server, p.getEntityName()), p.getEntityName())
            : null;
        LivesAdminCommand.Result result = LivesAdminCommand.execute(args, lives, CommonBootstrap.questSettings(server),
            self, online, text -> {
                UUID id = resolvePlayerId(server, text);
                return id == null ? null : new LivesAdminCommand.Target(id, NameCache.INSTANCE.getName(id));
            });
        send(sender, result.message().key(), result.message().args());
        for (int i = 0; i < online.size(); i++) {
            if (result.changed().contains(online.get(i).id())) {
                MiteHardcoreLives.onAdminLifeChange(players.get(i));
            }
        }
    }

    private static void handlePurgeHidden(ICommandSender sender, MinecraftServer server) {
        int removed = purgeHiddenQuests(QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE);
        CommonBootstrap.onQuestWorldSave(server, false);
        QuestSyncServerWiring.sendAll(server);
        send(sender, "betterquesting.cmd.purge_hidden", removed);
    }

    static int purgeHiddenQuests(QuestDatabase quests, QuestLineDatabase lines) {
        Set<UUID> referenced = new HashSet<>();
        for (IQuestLine line : lines.values()) {
            if (line == null) continue;
            for (UUID id : line.keySet()) {
                referenced.add(id);
            }
        }
        List<UUID> hidden = new ArrayList<>();
        for (UUID id : quests.keySet()) {
            if (!referenced.contains(id)) {
                hidden.add(id);
            }
        }
        for (UUID id : hidden) {
            quests.remove(id);
        }
        return hidden.size();
    }

    private static void handleCheck(ICommandSender sender, MinecraftServer server, String[] args) {
        UUID playerId = resolvePlayerId(server, args[1]);
        if (playerId == null) throw new CommandException("betterquesting.cmd.lives.unknown_player", args[1]);
        UUID questId = parseUuidOrNull(args[2]);
        IQuest quest = questId == null ? null : QuestDatabase.INSTANCE.get(questId);
        if (quest == null) throw new WrongUsageException(ROUTER.rootUsage());
        String qName = quest.getProperty(NativeProps.NAME);
        send(sender, quest.isComplete(playerId) ? "betterquesting.cmd.check.true" : "betterquesting.cmd.check.false",
            displayName(playerId, args[1]), qName);
    }

    private static void handleCheckAll(ICommandSender sender, MinecraftServer server, String[] args) {
        UUID playerId = resolvePlayerId(server, args[1]);
        if (playerId == null) throw new CommandException("betterquesting.cmd.lives.unknown_player", args[1]);
        send(sender, "betterquesting.cmd.check_all", displayName(playerId, args[1]));
        for (Map.Entry<UUID, IQuest> entry : QuestDatabase.INSTANCE.entrySet()) {
            IQuest quest = entry.getValue();
            if (quest != null && quest.isComplete(playerId)) {
                send(sender, "betterquesting.cmd.check_all.line",
                    entry.getKey().toString(), quest.getProperty(NativeProps.NAME));
            }
        }
    }

    private static void handleCleanupQuestLine(ICommandSender sender, MinecraftServer server) {
        boolean confirmed;
        synchronized (CLEANUP_CONFIRMATIONS) {
            confirmed = CLEANUP_CONFIRMATIONS.remove(sender);
            if (!confirmed) {
                CLEANUP_CONFIRMATIONS.add(sender);
            }
        }
        if (!confirmed) {
            send(sender, "betterquesting.cmd.cleanup_questline.confirm");
            return;
        }
        int removed = cleanupQuestLines(QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE);
        CommonBootstrap.onQuestWorldSave(server, false);
        QuestSyncServerWiring.sendAll(server);
        send(sender, "betterquesting.cmd.cleanup_questline.completed", removed);
    }

    static int cleanupQuestLines(QuestDatabase quests, QuestLineDatabase lines) {
        int removed = 0;
        for (IQuestLine line : lines.values()) {
            if (line == null) continue;
            List<UUID> missing = new ArrayList<>();
            for (Map.Entry<UUID, IQuestLineEntry> entry : line.entrySet()) {
                if (quests.get(entry.getKey()) == null) {
                    missing.add(entry.getKey());
                }
            }
            for (UUID id : missing) {
                line.remove(id);
                removed++;
            }
        }
        return removed;
    }

    private static void handleMigrateProgress(ICommandSender sender, MinecraftServer server) {
        send(sender, "betterquesting.cmd.migrateprogress.unsupported");
    }

    private static void handleRetryGlobalProgress(ICommandSender sender, MinecraftServer server) {
        boolean ready = CommonBootstrap.writableQuestProgress(server) != null;
        send(sender, ready ? "betterquesting.cmd.retryglobalprogress.ready"
            : "betterquesting.cmd.retryglobalprogress.failed");
    }

    private static void saveSettings(MinecraftServer server) throws IOException {
        QuestSettingsLifecycle lifecycle = CommonBootstrap.questSettings(server);
        if (lifecycle != null) {
            lifecycle.onWorldSave();
        }
    }

    private static void syncProgressToAffected(MinecraftServer server, UUID targetId, Set<UUID> questIds) {
        if (server == null || server.getConfigurationManager() == null || questIds.isEmpty()) return;
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player) {
                if (targetId == null || targetId.equals(MiteHardcoreLives.playerId(server, player.getEntityName()))) {
                    QuestSyncServerWiring.sendProgress(player, questIds);
                }
            }
        }
    }

    private static UUID parseUuidOrNull(String value) {
        if (value == null) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static UUID resolvePlayerId(MinecraftServer server, String input) {
        UUID parsed = parseUuidOrNull(input);
        if (parsed != null && parsed.toString().equalsIgnoreCase(input)) return parsed;
        UUID online = MiteHardcoreLives.playerId(server, input);
        return online != null ? online : NameCache.INSTANCE.getUUID(input);
    }

    private static String displayName(UUID id, String fallback) {
        String name = NameCache.INSTANCE.getName(id);
        return name != null && !name.isBlank() ? name : (fallback != null ? fallback : id.toString());
    }

    private static String[] onlineNames(ICommandSender sender) {
        MinecraftServer server = sender instanceof ServerPlayer p ? p.mcServer : MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) return new String[0];
        List<String> names = new ArrayList<>();
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer p && p.getEntityName() != null) {
                names.add(p.getEntityName());
            }
        }
        return names.toArray(new String[0]);
    }

    private static void send(ICommandSender sender, String key, Object... args) {
        if (sender instanceof ServerPlayer) {
            sender.sendChatToPlayer(ChatMessageComponent.createFromTranslationWithSubstitutions(key, args));
        } else {
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(consoleText(key, args)));
        }
    }

    private static CommandException commandException(ICommandSender sender, CommandException failure) {
        if (sender instanceof ServerPlayer) return failure;
        String text = consoleText(failure.getMessage(), failure.getErrorOjbects());
        return failure instanceof WrongUsageException ? new WrongUsageException(text) : new CommandException(text);
    }

    private static String consoleText(String key, Object... args) {
        String fmt = CONSOLE_LANG.getProperty(key, key);
        try {
            return String.format(Locale.ROOT, fmt, args);
        } catch (RuntimeException ignored) {
            return fmt;
        }
    }

    private static Properties loadConsoleLang() {
        Properties lang = new Properties();
        try (var stream = BqAdminCommand.class.getResourceAsStream("/assets/betterquesting/lang/en_US.lang")) {
            if (stream != null) {
                lang.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
        } catch (IOException failure) {
            BetterQuestingMod.LOGGER.error("Could not load BetterQuesting console language", failure);
        }
        return lang;
    }
}
