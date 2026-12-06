package com.github.postyizhan.betterquesting.platform.fml;

import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;

/** Starts or resumes an authorized payout for an online player. */
final class RewardClaimForCommand extends CommandBase {
    @Override
    public String getCommandName() {
        return "bq_claim_for";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bq_claim_for <online player> <quest UUID>";
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return sender instanceof ServerPlayer;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length != 2) throw new WrongUsageException(getCommandUsage(sender));
        UUID quest;
        try {
            quest = UUID.fromString(args[1]);
            if (!quest.toString().equalsIgnoreCase(args[1])) throw new IllegalArgumentException();
        } catch (IllegalArgumentException invalid) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        var status = RewardClaimServerWiring.claimFor(getCommandSenderAsPlayer(sender), args[0], quest);
        sender.sendChatToPlayer(ChatMessageComponent.createFromText("[BetterQuesting] Claim result " + status));
    }
}
