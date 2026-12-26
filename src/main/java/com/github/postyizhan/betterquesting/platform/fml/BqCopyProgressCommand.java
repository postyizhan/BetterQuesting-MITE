package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter;
import com.github.postyizhan.betterquesting.questing.commands.QuestProgressCopier;
import com.github.postyizhan.betterquesting.storage.NameCache;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /bq_copyquests <toPlayer> | /bq_copyquests <fromPlayer> <toPlayer>} ported from
 * upstream {@code betterquesting.commands.BQ_CopyProgress}.
 */
final class BqCopyProgressCommand extends CommandBase {
    @Override
    public String getCommandName() {
        return "bq_copyquests";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bq_copyquests <toPlayer> | /bq_copyquests <fromPlayer> <toPlayer>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return QuestCommandRouter.ADMIN_PERMISSION_LEVEL;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (!canCommandSenderUseCommand(sender)) {
            throw new CommandException("commands.generic.permission");
        }
        if (args.length != 1 && args.length != 2) {
            throw new WrongUsageException(getCommandUsage(sender));
        }

        MinecraftServer server = sender instanceof ServerPlayer player ? player.mcServer : MinecraftServer.getServer();
        String fromArg = args.length == 2 ? args[0] : (sender instanceof ServerPlayer p ? p.getEntityName() : null);
        String toArg = args.length == 2 ? args[1] : args[0];
        if (fromArg == null) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        UUID fromId = resolveUuid(server, fromArg);
        UUID toId = resolveUuid(server, toArg);
        if (fromId == null || toId == null) {
            throw new CommandException("betterquesting.cmd.lives.unknown_player", fromId == null ? fromArg : toArg);
        }

        Map<UUID, QuestInstance> instances = new LinkedHashMap<>();
        for (var entry : QuestDatabase.INSTANCE.entrySet()) {
            if (entry.getValue() instanceof QuestInstance qi) {
                instances.put(entry.getKey(), qi);
            }
        }
        var result = QuestProgressCopier.copy(instances, fromId, toId, System.currentTimeMillis());
        if (server != null && server.getConfigurationManager() != null && !result.copiedQuestIds().isEmpty()) {
            ServerPlayer online = server.getConfigurationManager().getPlayerForUsername(toArg);
            if (online == null) {
                String name = NameCache.INSTANCE.getName(toId);
                online = server.getConfigurationManager().getPlayerForUsername(name);
            }
            if (online != null) {
                QuestSyncServerWiring.sendProgress(online, new HashSet<>(result.copiedQuestIds()));
            }
        }
        sender.sendChatToPlayer(ChatMessageComponent.createFromText(
            "Completed " + result.count() + " quests for " + toId));
    }

    private static UUID resolveUuid(MinecraftServer server, String input) {
        try {
            UUID parsed = UUID.fromString(input);
            if (parsed.toString().equalsIgnoreCase(input)) return parsed;
        } catch (IllegalArgumentException ignored) {
        }
        UUID online = MiteHardcoreLives.playerId(server, input);
        return online != null ? online : NameCache.INSTANCE.getUUID(input);
    }
}
