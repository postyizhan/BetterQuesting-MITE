package com.github.postyizhan.betterquesting.platform.fml;

import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;

final class OptionalRetrievalSkipCommand extends CommandBase {
    @Override
    public String getCommandName() {
        return "bq_skip";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bq_skip <quest UUID> <task index>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return sender instanceof ServerPlayer;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        ServerPlayer player = getCommandSenderAsPlayer(sender);
        if (args.length != 2) throw new WrongUsageException(getCommandUsage(sender));
        UUID quest;
        try {
            quest = UUID.fromString(args[0]);
            if (!quest.toString().equalsIgnoreCase(args[0])) throw new IllegalArgumentException();
        } catch (IllegalArgumentException invalidQuestId) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        int task = parseIntWithMin(sender, args[1], 0);
        boolean skipped = MiteQuestEvents.skipOptional(player, quest, task);
        player.sendChatToPlayer(ChatMessageComponent.createFromText(skipped
            ? "[BetterQuesting] Optional submission skipped."
            : "[BetterQuesting] This optional submission could not be skipped."));
    }
}
