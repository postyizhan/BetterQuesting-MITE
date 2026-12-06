package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.questing.QuestInstance.COMMAND_PROGRESS_COMPLETE;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.io.IOException;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import moddedmite.rustedironcore.api.event.Handlers;
import net.minecraft.BlockCommandBlock;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntityCommandBlock;
import net.minecraft.WorldServer;
import net.minecraft.server.MinecraftServer;
import net.xiaoyu233.fml.FishModLoader;

/** Applies command-driven quest progress on the owning server thread. */
final class CommandBlockProgressCommand extends CommandBase {
    private static final String NAME = "bq_cb";
    private static final String USAGE = "/bq_cb progress <add|set> <online player> <quest UUID> <0..100>"
        + " or /bq_cb complete <online player> <quest UUID>";
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    static void register() {
        if (!Boolean.parseBoolean(System.getProperty("bq.compat.commandBlock", "true"))
            || FishModLoader.getModContainer("rusted_iron_core").isEmpty()) return;
        Handlers.Command.register(event -> {
            try {
                event.register(new CommandBlockProgressCommand());
            } catch (RuntimeException | LinkageError failure) {
                BetterQuestingMod.LOGGER.warn("Could not register /bq_cb", failure);
            }
        });
    }

    @Override
    public String getCommandName() {
        return NAME;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return USAGE;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return authorizedSource(sender) != null;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        Source source = authorizedSource(sender);
        if (source == null) throw new CommandException(new Result(Status.NO_PERMISSION).response());
        var server = source.server();
        var result = execute(args, QuestDatabase.INSTANCE, CommonBootstrap.writableQuestProgress(server),
            MiteQuestEvents.stationBridge(server), name -> onlinePlayerId(server, name), System::currentTimeMillis);
        String response = result.response();
        BetterQuestingMod.LOGGER.info("bq_cb {} {} {}", source.audit(), result.request(), response);
        // The native TileEntity discards chat. Failure still needs to return a zero comparator signal.
        if (result.status().success) sender.sendChatToPlayer(ChatMessageComponent.createFromText(response));
        else throw new CommandException(response);
    }

    private static Source authorizedSource(ICommandSender sender) {
        if (sender instanceof TileEntityCommandBlock block && block.getWorldObj() instanceof WorldServer world) {
            var server = world.getMinecraftServer();
            int x = block.xCoord;
            int y = block.yCoord;
            int z = block.zCoord;
            if (server != null && !world.isRemote && server.isCommandBlockEnabled()
                && world.getBlock(x, y, z) instanceof BlockCommandBlock && world.getBlockTileEntity(x, y, z) == block) {
                return new Source(server, "source=command_block dimension=" + world.provider.dimensionId
                    + " x=" + x + " y=" + y + " z=" + z);
            }
        } else if (sender instanceof ServerPlayer player && player.mcServer != null) {
            var server = player.mcServer;
            var manager = server.getConfigurationManager();
            String name = player.getEntityName();
            if (manager != null && manager.isPlayerOpped(name) && onlinePlayer(server, name) == player) {
                return new Source(server, "source=operator name=" + name);
            }
        }
        return null;
    }

    private static UUID onlinePlayerId(MinecraftServer server, String name) {
        return QuestSyncServerWiring.resolveViewer(onlinePlayer(server, name));
    }

    private static ServerPlayer onlinePlayer(MinecraftServer server, String name) {
        var manager = server.getConfigurationManager();
        var player = manager == null ? null : manager.getPlayerForUsername(name);
        var handler = player == null ? null : player.playerNetServerHandler;
        return handler != null && player.mcServer == server && handler.playerEntity == player
            && !handler.isConnectionClosed() ? player : null;
    }

    static Result execute(String[] args, QuestDatabase quests, QuestProgressLifecycle progress, QuestEventBridge events,
                          Function<String, UUID> onlinePlayers, LongSupplier clock) {
        Action action;
        int targetIndex;
        if (args.length == 3 && "complete".equals(args[0])) {
            action = Action.COMPLETE;
            targetIndex = 1;
        } else if (args.length == 5 && "progress".equals(args[0])) {
            action = switch (args[1]) {
                case "add" -> Action.ADD;
                case "set" -> Action.SET;
                default -> null;
            };
            targetIndex = 2;
        } else {
            return new Result(Status.WRONG_USAGE);
        }
        String target = args[targetIndex];
        if (action == null || !PLAYER_NAME.matcher(target).matches()) return new Result(Status.WRONG_USAGE);
        UUID questId;
        try {
            String id = args[targetIndex + 1];
            questId = UUID.fromString(id);
            if (!questId.toString().equalsIgnoreCase(id)) return new Result(Status.INVALID_QUEST_ID);
        } catch (IllegalArgumentException invalidId) {
            return new Result(Status.INVALID_QUEST_ID);
        }
        int value = COMMAND_PROGRESS_COMPLETE;
        if (action != Action.COMPLETE) {
            try {
                value = Integer.parseInt(args[4]);
            } catch (NumberFormatException invalidValue) {
                return new Result(Status.INVALID_VALUE);
            }
            if (value < 0 || value > COMMAND_PROGRESS_COMPLETE) return new Result(Status.INVALID_VALUE);
        }
        var request = new Request(action, target, questId, value);
        if (progress == null || events == null) return new Result(Status.UNAVAILABLE, request, -1);
        UUID player = onlinePlayers.apply(target);
        if (player == null) return new Result(Status.PLAYER_OFFLINE, request, -1);
        if (!(quests.get(questId) instanceof QuestInstance quest)) return new Result(Status.QUEST_NOT_FOUND, request, -1);
        if (quest.getCompletionInfo(player) != null) return new Result(Status.UNCHANGED, request, COMMAND_PROGRESS_COMPLETE);

        int previous = quest.getCommandProgress(player);
        int next = action == Action.ADD ? previous + value : value;
        if (next > COMMAND_PROGRESS_COMPLETE) return new Result(Status.INVALID_VALUE, request, -1);
        if (next == previous) return new Result(Status.UNCHANGED, request, next);

        boolean completed = next == COMMAND_PROGRESS_COMPLETE;
        Throwable pending;
        try {
            pending = progress.commitQuestProgress(player, quest, () -> {
                if (completed) quest.setComplete(player, clock.getAsLong());
                else quest.setCommandProgress(player, next);
            });
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Could not commit bq_cb progress player={} quest={}", player, questId, failure);
            return new Result(Status.SAVE_FAILED, request, -1);
        }
        try {
            events.onQuestProgressCommitted(player, questId, completed && quest.getProperty(NativeProps.GLOBAL));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Could not sync committed bq_cb progress player={} quest={}", player, questId, failure);
        }
        if (pending != null) {
            BetterQuestingMod.LOGGER.warn("bq_cb progress manifest pending player={} quest={}", player, questId, pending);
        }
        return new Result(pending == null ? Status.APPLIED : Status.SAVE_PENDING, request, next);
    }

    enum Status {
        APPLIED(true, "Progress saved"),
        UNCHANGED(true, "Progress unchanged"),
        SAVE_PENDING(true, "Progress saved. The migration manifest will be refreshed on world save"),
        NO_PERMISSION(false, "Only a placed command block or an operator may use /bq_cb"),
        WRONG_USAGE(false, USAGE),
        INVALID_QUEST_ID(false, "Quest ID must be a full UUID"),
        INVALID_VALUE(false, "Value and resulting progress must be integers in 0..100"),
        PLAYER_OFFLINE(false, "No online player with a resolved identity matches that name"),
        QUEST_NOT_FOUND(false, "That quest UUID does not exist"),
        UNAVAILABLE(false, "Quest progress is unavailable"),
        SAVE_FAILED(false, "Quest progress could not be saved");

        private final boolean success;
        private final String message;

        Status(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }

    record Result(Status status, Request request, int value) {
        Result(Status status) {
            this(status, null, -1);
        }

        String response() {
            return status + " " + status.message + (value < 0 ? "" : " progress=" + value);
        }
    }

    enum Action { ADD, SET, COMPLETE }

    record Request(Action action, String player, UUID quest, int value) {}

    private record Source(MinecraftServer server, String audit) {}
}
