package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.questing.party.PartyQuestSync;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /bq_user} command with all 4 upstream subcommands
 * ({@code BetterQuesting/src/main/java/betterquesting/commands/BQ_CommandUser.java:25-28}).
 */
final class BqUserCommand extends CommandBase {
    static final QuestCommandRouter ROUTER = new QuestCommandRouter(QuestCommandRouter.Root.USER, List.of(
        new QuestCommandRouter.SubCommand("help", "", args -> args.length == 1),
        new QuestCommandRouter.SubCommand("refresh", "", args -> args.length == 1),
        new QuestCommandRouter.SubCommand("recover", "", args -> args.length == 1),
        new QuestCommandRouter.SubCommand("hardcore", "", args -> args.length == 1)));

    @Override
    public String getCommandName() {
        return QuestCommandRouter.USER_ROOT;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return ROUTER.rootUsage();
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "help", "refresh", "recover", "hardcore");
        }
        return null;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        QuestCommandRouter.Route route = ROUTER.route(args, true, false);
        if (route.status() == QuestCommandRouter.Status.WRONG_USAGE) {
            throw new WrongUsageException(route.usage());
        }
        if (!(sender instanceof ServerPlayer player)) {
            throw new CommandException("commands.generic.permission");
        }

        MinecraftServer server = player.mcServer;
        switch (route.subCommand().name()) {
            case "help" -> handleHelp(player);
            case "refresh" -> handleRefresh(player, server);
            case "recover" -> handleRecover(player, server);
            case "hardcore" -> handleHardcore(player, server);
            default -> throw new WrongUsageException(route.usage());
        }
    }

    private static void handleHelp(ServerPlayer player) {
        Item guide = MiteStandardItems.registeredGuideBook();
        if (guide != null) {
            player.inventory.addItemStackToInventoryOrDropIt(new ItemStack(guide, 1, 0));
            if (player.inventoryContainer != null) {
                player.inventoryContainer.detectAndSendChanges();
            }
        }
    }

    private static void handleRefresh(ServerPlayer player, MinecraftServer server) {
        UUID playerId = MiteHardcoreLives.playerId(server, player.getEntityName());
        if (playerId != null) {
            boolean op = server.getConfigurationManager() != null
                && server.getConfigurationManager().isPlayerOpped(player.getCommandSenderName());
            NameCache.INSTANCE.updateName(playerId, player.getEntityName(), op);
        }
        SettingSyncServerWiring.sendOnLogin(player);
        QuestSyncServerWiring.sendProgress(player, new HashSet<>(QuestDatabase.INSTANCE.keySet()));
        player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("betterquesting.cmd.refresh"));
    }

    enum RecoverResult {
        BLOCKED,
        EMPTY,
        RECOVERED
    }

    static record RecoverOutcome(RecoverResult result, int count) {
    }

    static RecoverOutcome recoverPlayerProgress(
        QuestProgressLifecycle progress,
        UUID playerId,
        List<UUID> partyMembers,
        List<QuestInstance> quests
    ) {
        if (progress == null || playerId == null) {
            return new RecoverOutcome(RecoverResult.BLOCKED, 0);
        }
        Map<UUID, Integer> recovered = PartyQuestSync.apply(
            quests, partyMembers, List.of(playerId), true);
        int count = recovered.getOrDefault(playerId, 0);
        if (count <= 0) {
            return new RecoverOutcome(RecoverResult.EMPTY, 0);
        }
        progress.markDirty(playerId);
        return new RecoverOutcome(RecoverResult.RECOVERED, count);
    }

    private static void handleRecover(ServerPlayer player, MinecraftServer server) {
        QuestProgressLifecycle progress = CommonBootstrap.writableQuestProgress(server);
        if (progress == null) {
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("betterquesting.cmd.recover.error"));
            return;
        }
        UUID playerId = MiteHardcoreLives.playerId(server, player.getEntityName());
        if (playerId == null) {
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("betterquesting.cmd.recover.error"));
            return;
        }
        DBEntry<IParty> entry = PartyManager.INSTANCE.getParty(playerId);
        if (entry == null) {
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("betterquesting.cmd.recover.no_source"));
            return;
        }
        List<QuestInstance> quests = new ArrayList<>();
        for (IQuest q : QuestDatabase.INSTANCE.values()) {
            if (q instanceof QuestInstance qi) quests.add(qi);
        }
        RecoverOutcome outcome = recoverPlayerProgress(progress, playerId, entry.getValue().getMembers(), quests);
        if (outcome.result() == RecoverResult.BLOCKED) {
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("betterquesting.cmd.recover.error"));
        } else if (outcome.result() == RecoverResult.EMPTY) {
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("betterquesting.cmd.recover.empty"));
        } else {
            CommonBootstrap.onQuestWorldSave(server, false);
            QuestSyncServerWiring.sendProgress(player, new HashSet<>(QuestDatabase.INSTANCE.keySet()));
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationWithSubstitutions(
                "betterquesting.cmd.recover.done", outcome.count()));
        }
    }

    private static void handleHardcore(ServerPlayer player, MinecraftServer server) {
        if (!server.isSinglePlayer()
            || server.getServerOwner() == null
            || !player.getCommandSenderName().equalsIgnoreCase(server.getServerOwner())) {
            throw new CommandException("commands.generic.permission");
        }
        QuestSettings.INSTANCE.setProperty(NativeProps.HARDCORE, true);
        QuestSettingsLifecycle lifecycle = CommonBootstrap.questSettings(server);
        if (lifecycle != null) {
            try {
                lifecycle.onWorldSave();
            } catch (IOException ignored) {
            }
        }
        SettingSyncServerWiring.broadcast(server);
        player.sendChatToPlayer(ChatMessageComponent.createFromTranslationWithSubstitutions(
            "betterquesting.cmd.hardcore", ChatMessageComponent.createFromTranslationKey("options.on")));
    }
}
