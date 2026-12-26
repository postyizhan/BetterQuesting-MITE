package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.LongPredicate;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ChunkCoordinates;
import net.minecraft.EntityPlayer;
import net.minecraft.ICommand;
import net.minecraft.ICommandManager;
import net.minecraft.ICommandSender;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.PlayerSelector;
import net.minecraft.Score;
import net.minecraft.ScoreObjectiveCriteria;
import net.minecraft.Scoreboard;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntityCommandBlock;
import net.minecraft.World;

/** Applies server-configured rewards to the connected player. */
final class MiteRewardClaimTarget implements RewardClaimTarget {
    private final ServerPlayer player;
    private final UUID playerId;
    private final QuestDatabase quests;
    private final MiteRewardCommands commands;

    MiteRewardClaimTarget(ServerPlayer player, UUID playerId, QuestDatabase quests) {
        this.player = player;
        this.playerId = playerId;
        this.quests = quests;
        this.commands = new MiteRewardCommands(System.getProperty(MiteRewardCommands.ALLOWLIST_PROPERTY, ""));
    }

    @Override
    public UUID playerId() {
        return playerId;
    }

    @Override
    public String playerName() {
        return player.getCommandSenderName();
    }

    @Override
    public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) {
        if (amount < 0 || meta < 0) return false;
        if (amount == 0) return true;
        Item item = MiteItemLookup.findLegacyItem(itemId);
        if (item == null) return false;
        ItemStack stack = new ItemStack(item, amount, meta);
        if (tags != null && !tags.hasNoTags()) stack.setTagCompound((NBTTagCompound) tags.copy());
        player.inventory.addItemStackToInventoryOrDropIt(stack);
        return true;
    }
    @Override
    public boolean grantXp(long xp) {
        return grantXp(xp, player.experience, player.getScore(), player::addExperience);
    }

    static boolean grantXp(long xp, int experience, int score, IntConsumer grant) {
        // MITE uses MAX_VALUE as the upper sentinel in its level search and also adds XP to score.
        if (xp < 0 || xp >= Integer.MAX_VALUE || experience + xp >= Integer.MAX_VALUE
            || score + xp > Integer.MAX_VALUE) return false;
        if (xp > 0) grant.accept((int) xp);
        return true;
    }

    @Override
    public boolean grantXpLevels(int levels, long portableXp) {
        return grantXpLevels(levels, this::grantXp);
    }

    static boolean grantXpLevels(int levels, LongPredicate grant) {
        return levels >= 0 && levels <= EntityPlayer.getHighestPossibleLevel()
            && grant.test(EntityPlayer.getExperienceRequired(levels));
    }

    @Override
    public boolean canRunCommand(String command, UUID questId) {
        return commands.allows(command, playerName(), playerId, questId);
    }

    @Override
    public boolean runCommand(String command, boolean asPlayer) {
        return commands.run(command, playerName(), playerId, cmd -> executeCommand(cmd, asPlayer));
    }

    private int executeCommand(String command, boolean asPlayer) {
        return dispatchCommand(player.mcServer.getCommandManager(), rewardSender(player, asPlayer), command);
    }

    /**
     * Dispatches a reward command directly through {@link ICommandManager#getCommands()} to avoid
     * MITE's {@code CommandHandler.executeCommand} NPE when the sender is a non-player command block.
     */
    static int dispatchCommand(ICommandManager manager, ICommandSender sender, String command) {
        if (manager == null || sender == null || command == null) return 0;
        String trimmed = command.trim();
        if (trimmed.startsWith("/")) trimmed = trimmed.substring(1).trim();
        if (trimmed.isEmpty()) return 0;

        String[] parts = trimmed.split(" +");
        String verb = parts[0];
        String[] args = Arrays.copyOfRange(parts, 1, parts.length);

        Map<?, ?> map = manager.getCommands();
        Object raw = map == null ? null : map.get(verb);
        if (!(raw instanceof ICommand cmd)) return 0;
        if (!cmd.canCommandSenderUseCommand(sender)) return 0;

        int selectorIdx = -1;
        for (int i = 0; i < args.length; i++) {
            if (cmd.isUsernameIndex(args, i) && PlayerSelector.hasArguments(args[i])) {
                selectorIdx = i;
                break;
            }
        }

        int count = 0;
        if (selectorIdx >= 0) {
            ServerPlayer[] matched;
            try {
                matched = PlayerSelector.matchPlayers(sender, args[selectorIdx]);
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn("BetterQuesting reward command '{}' selector failed: {}",
                    verb, failure.getMessage());
                return 0;
            }
            if (matched == null || matched.length == 0) return 0;
            for (ServerPlayer target : matched) {
                if (target == null) continue;
                String[] runArgs = args.clone();
                runArgs[selectorIdx] = target.getEntityName();
                try {
                    cmd.processCommand(sender, runArgs);
                    count++;
                } catch (RuntimeException failure) {
                    BetterQuestingMod.LOGGER.warn("BetterQuesting reward command '{}' failed for '{}': {}",
                        verb, target.getEntityName(), failure.getMessage());
                }
            }
        } else {
            try {
                cmd.processCommand(sender, args);
                count = 1;
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn("BetterQuesting reward command '{}' failed: {}",
                    verb, failure.getMessage());
            }
        }
        return count;
    }

    static ICommandSender rewardSender(ServerPlayer player, boolean asPlayer) {
        if (asPlayer) return new AdminExecuteSender(player);
        var sender = new TileEntityCommandBlock();
        var location = player.getPlayerCoordinates();
        sender.setWorldObj(player.worldObj);
        sender.xCoord = location.posX;
        sender.yCoord = location.posY;
        sender.zCoord = location.posZ;
        sender.setCommandSenderName("BetterQuesting");
        return sender;
    }

    /** Elevates the player's command sender permission check for viaPlayer quest rewards. */
    static final class AdminExecuteSender implements ICommandSender {
        private final ICommandSender player;

        AdminExecuteSender(ICommandSender player) {
            this.player = player;
        }

        @Override
        public String getCommandSenderName() {
            return player.getCommandSenderName();
        }

        @Override
        public void sendChatToPlayer(ChatMessageComponent message) {
            player.sendChatToPlayer(message);
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            // Cap at command-block level (2) to prevent server-admin (3-4) escalation.
            return level <= 2;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return player.getPlayerCoordinates();
        }

        @Override
        public World getEntityWorld() {
            return player.getEntityWorld();
        }
    }

    @Override
    public boolean setScore(String name, int value, boolean relative) {
        return setScore(player.getWorldScoreboard(), playerName(), name, value, relative);
    }

    static boolean setScore(Scoreboard scoreboard, String playerName, String name, int value, boolean relative) {
        if (name == null || name.isBlank() || name.length() > 16 || playerName.length() > 16) return false;
        var objective = scoreboard.getObjective(name);
        if (objective != null && objective.getCriteria().isReadOnly()) return false;
        var existing = objective == null ? null : (Score) scoreboard.func_96510_d(playerName).get(objective);
        long points = relative && existing != null ? (long) existing.getScorePoints() + value : value;
        if (points < Integer.MIN_VALUE || points > Integer.MAX_VALUE) return false;
        if (objective == null) objective = scoreboard.func_96535_a(name, ScoreObjectiveCriteria.field_96641_b);
        scoreboard.func_96529_a(playerName, objective).func_96647_c((int) points);
        return true;
    }

    @Override
    public boolean completeQuest(UUID questId, long timestamp) {
        var quest = quests.get(questId);
        if (quest == null) return false;
        if (quest.getCompletionInfo(playerId) == null) quest.setComplete(playerId, timestamp);
        return true;
    }

    @Override
    public long nowMillis() {
        return System.currentTimeMillis();
    }
}
