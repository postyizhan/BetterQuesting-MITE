package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumChatFormatting;
import net.minecraft.ServerPlayer;
import net.minecraft.World;
import net.minecraft.server.MinecraftServer;

/**
 * Server-authoritative action runner for the 4 CB4BQ redstone blocks
 * ({@code BlockDLB}, {@code BlockDSB}, {@code BlockHSB}, {@code BlockREB}).
 *
 * <p>Unlike upstream {@code lokko12.CB4BQ} (which extended {@code BlockCommandBlock} and bypassed
 * permission checks on right-click), this runner enforces admin authorization on player activation
 * and requires {@link MinecraftServer#isCommandBlockEnabled()} for redstone triggers.</p>
 */
final class Cb4BqActions {
    static final double RESET_REDSTONE_RADIUS = 8.0D;

    enum Action {
        DEFAULT_LOAD,
        DEFAULT_SAVE,
        HARDCORE_TOGGLE,
        RESET_SELF
    }

    record Result(
        boolean executed,
        String messageKey,
        boolean error,
        Set<UUID> touchedQuests,
        String arg,
        boolean argIsTranslationKey
    ) {
        static Result noop() {
            return new Result(false, null, false, Set.of(), null, false);
        }

        static Result denied() {
            return new Result(false, "commands.generic.permission", true, Set.of(), null, false);
        }

        static Result failed() {
            return new Result(false, "betterquesting.cmd.error", true, Set.of(), null, false);
        }
    }

    private Cb4BqActions() {
    }

    static boolean isAdminAuthorized(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null) {
            return false;
        }
        if (BQ_Settings.unrestrictAdminCommands) {
            return true;
        }
        String username = player.getEntityName();
        if (username == null || username.isBlank()) {
            return false;
        }
        var configuration = server.getConfigurationManager();
        boolean operator = configuration != null && configuration.isPlayerOpped(username);
        String owner = server.isDedicatedServer() ? null : server.getServerOwner();
        return operator || (owner != null && owner.equalsIgnoreCase(username));
    }

    static boolean isWritable(Action action, MinecraftServer server) {
        if (action == null || server == null) {
            return false;
        }
        return switch (action) {
            case DEFAULT_LOAD -> {
                QuestSettingsLifecycle settingsLifecycle = CommonBootstrap.questSettings(server);
                yield settingsLifecycle != null
                    && !settingsLifecycle.isWritesDisabled()
                    && CommonBootstrap.writableQuestDatabase(server) != null;
            }
            case HARDCORE_TOGGLE -> {
                QuestSettingsLifecycle settingsLifecycle = CommonBootstrap.questSettings(server);
                yield settingsLifecycle != null && !settingsLifecycle.isWritesDisabled();
            }
            case RESET_SELF -> CommonBootstrap.writableQuestProgress(server) != null;
            case DEFAULT_SAVE -> true;
        };
    }

    static Result execute(
        Action action,
        MinecraftServer server,
        ServerPlayer actor,
        UUID actorId,
        boolean redstoneTrigger,
        QuestDatabase quests,
        QuestLineDatabase lines,
        QuestSettings settings,
        Path defaultDir
    ) {
        boolean commandBlocksEnabled = server == null || server.isCommandBlockEnabled();
        boolean adminAuthorized = !redstoneTrigger && isAdminAuthorized(server, actor);
        boolean writable = isWritable(action, server);
        String actorName = resolveActorName(actor, actorId);
        return execute(
            action,
            adminAuthorized,
            commandBlocksEnabled,
            writable,
            actorId,
            actorName,
            redstoneTrigger,
            quests,
            lines,
            settings,
            defaultDir
        );
    }

    static Result execute(
        Action action,
        boolean adminAuthorized,
        boolean commandBlocksEnabled,
        boolean writable,
        UUID actorId,
        String actorName,
        boolean redstoneTrigger,
        QuestDatabase quests,
        QuestLineDatabase lines,
        QuestSettings settings,
        Path defaultDir
    ) {
        if (action == null || quests == null || lines == null || settings == null || defaultDir == null) {
            return Result.failed();
        }
        if (redstoneTrigger && !commandBlocksEnabled) {
            return Result.noop();
        }
        boolean requiresAdmin = action != Action.RESET_SELF;
        if (requiresAdmin && !redstoneTrigger && !adminAuthorized) {
            return Result.denied();
        }
        if (!writable) {
            return Result.failed();
        }
        try {
            return switch (action) {
                case DEFAULT_LOAD -> {
                    Path loaded = QuestDefaultsIo.load(defaultDir, null, quests, lines, settings);
                    if (loaded == null) {
                        yield new Result(false, "betterquesting.cmd.default.none", false, Set.of(), null, false);
                    }
                    yield new Result(true, "betterquesting.cmd.default.load", false, Set.of(), null, false);
                }
                case DEFAULT_SAVE -> {
                    QuestDefaultsIo.save(defaultDir, null, quests, lines, settings);
                    yield new Result(true, "betterquesting.cmd.default.save", false, Set.of(), null, false);
                }
                case HARDCORE_TOGGLE -> {
                    boolean next = !Boolean.TRUE.equals(settings.getProperty(NativeProps.HARDCORE));
                    settings.setProperty(NativeProps.HARDCORE, next);
                    yield new Result(
                        true,
                        "betterquesting.cmd.hardcore",
                        false,
                        Set.of(),
                        next ? "options.on" : "options.off",
                        true
                    );
                }
                case RESET_SELF -> {
                    if (actorId == null) {
                        yield Result.noop();
                    }
                    Set<UUID> touched = new LinkedHashSet<>();
                    for (Map.Entry<UUID, IQuest> entry : quests.entrySet()) {
                        if (entry.getValue() instanceof QuestInstance qi) {
                            qi.resetUser(actorId, true);
                            touched.add(entry.getKey());
                        }
                    }
                    String display = actorName != null && !actorName.isBlank() ? actorName : actorId.toString();
                    yield new Result(
                        true,
                        "betterquesting.cmd.reset.player_all",
                        false,
                        Set.copyOf(touched),
                        display,
                        false
                    );
                }
            };
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Failed executing CB4BQ action {}", action, failure);
            return Result.failed();
        }
    }

    static Result onPlayerActivate(Action action, World world, int x, int y, int z, ServerPlayer player) {
        if (world == null || world.isRemote || player == null || player.mcServer == null) {
            return Result.noop();
        }
        MinecraftServer server = player.mcServer;
        UUID actorId = action == Action.RESET_SELF
            ? MiteHardcoreLives.playerId(server, player.getEntityName())
            : null;
        if (action == Action.RESET_SELF && actorId == null) {
            BetterQuestingMod.LOGGER.warn(
                "Skipped CB4BQ RESET_SELF for unresolved player '{}'", player.getEntityName());
            Result failed = Result.failed();
            sendResult(player, failed);
            return failed;
        }
        Result result = execute(
            action,
            server,
            player,
            actorId,
            false,
            QuestDatabase.INSTANCE,
            QuestLineDatabase.INSTANCE,
            QuestSettings.INSTANCE,
            defaultDir()
        );
        result = applySideEffects(action, server, player, result);
        sendResult(player, result);
        return result;
    }

    static Result onRedstoneTrigger(Action action, World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return Result.noop();
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || !server.isCommandBlockEnabled()) {
            return Result.noop();
        }
        ServerPlayer target = null;
        UUID actorId = null;
        if (action == Action.RESET_SELF) {
            EntityPlayer nearest = world.getClosestPlayer(
                x + 0.5D, y + 0.5D, z + 0.5D, RESET_REDSTONE_RADIUS, true);
            if (!(nearest instanceof ServerPlayer sp)) {
                return Result.noop();
            }
            target = sp;
            actorId = MiteHardcoreLives.playerId(server, sp.getEntityName());
            if (actorId == null) {
                BetterQuestingMod.LOGGER.warn(
                    "Skipped CB4BQ redstone RESET_SELF for unresolved player '{}'", sp.getEntityName());
                return Result.noop();
            }
        }
        Result result = execute(
            action,
            server,
            target,
            actorId,
            true,
            QuestDatabase.INSTANCE,
            QuestLineDatabase.INSTANCE,
            QuestSettings.INSTANCE,
            defaultDir()
        );
        result = applySideEffects(action, server, target, result);
        if (target != null) {
            sendResult(target, result);
        }
        return result;
    }

    private static Result applySideEffects(Action action, MinecraftServer server, ServerPlayer actor, Result result) {
        if (!result.executed()) {
            return result;
        }
        try {
            switch (action) {
                case DEFAULT_LOAD -> {
                    saveSettings(server);
                    CommonBootstrap.onQuestWorldSave(server, false);
                    SettingSyncServerWiring.broadcast(server);
                    QuestSyncServerWiring.sendAll(server);
                    EditorChapterServerWiring.broadcastSync(server);
                }
                case HARDCORE_TOGGLE -> {
                    saveSettings(server);
                    SettingSyncServerWiring.broadcast(server);
                }
                case RESET_SELF -> {
                    CommonBootstrap.onQuestWorldSave(server, false);
                    if (actor != null && !result.touchedQuests().isEmpty()) {
                        QuestSyncServerWiring.sendProgress(actor, result.touchedQuests());
                    }
                }
                case DEFAULT_SAVE -> {
                    // File already saved by QuestDefaultsIo.save.
                }
            }
            return result;
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Failed persisting/broadcasting CB4BQ action {}", action, failure);
            return Result.failed();
        }
    }

    private static void saveSettings(MinecraftServer server) throws IOException {
        QuestSettingsLifecycle lifecycle = CommonBootstrap.questSettings(server);
        if (lifecycle != null) {
            lifecycle.onWorldSave();
        }
    }

    private static void sendResult(ServerPlayer player, Result result) {
        if (player == null || result.messageKey() == null) {
            return;
        }
        ChatMessageComponent message;
        if (result.arg() == null) {
            message = ChatMessageComponent.createFromTranslationKey(result.messageKey());
        } else if (result.argIsTranslationKey()) {
            message = ChatMessageComponent.createFromTranslationWithSubstitutions(
                result.messageKey(),
                ChatMessageComponent.createFromTranslationKey(result.arg())
            );
        } else {
            message = ChatMessageComponent.createFromTranslationWithSubstitutions(
                result.messageKey(), result.arg());
        }
        if (result.error()) {
            message.setColor(EnumChatFormatting.RED);
        }
        player.sendChatToPlayer(message);
    }

    private static String resolveActorName(ServerPlayer actor, UUID actorId) {
        if (actor != null && actor.getEntityName() != null && !actor.getEntityName().isBlank()) {
            return actor.getEntityName();
        }
        if (actorId != null) {
            String cached = NameCache.INSTANCE.getName(actorId);
            if (cached != null && !cached.isBlank()) {
                return cached;
            }
            return actorId.toString();
        }
        return null;
    }

    private static Path defaultDir() {
        String configured = BQ_Settings.defaultDir;
        return Path.of(configured == null || configured.isBlank() ? "config/betterquesting/" : configured);
    }
}
