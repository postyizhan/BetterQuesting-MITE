package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.ICommandSender;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.ScoreObjectiveCriteria;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntityCommandBlock;

/** Applies server-configured rewards to the connected player. */
final class MiteRewardClaimTarget implements RewardClaimTarget {
    private static final Pattern CAMEL_CASE = Pattern.compile("([a-z0-9])([A-Z])");

    private final ServerPlayer player;
    private final UUID playerId;
    private final QuestDatabase quests;

    MiteRewardClaimTarget(ServerPlayer player, UUID playerId, QuestDatabase quests) {
        this.player = player;
        this.playerId = playerId;
        this.quests = quests;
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
        Item item = findItem(itemId);
        if (item == null) return false;
        ItemStack stack = new ItemStack(item, amount, meta);
        if (tags != null && !tags.hasNoTags()) stack.setTagCompound((NBTTagCompound) tags.copy());
        player.inventory.addItemStackToInventoryOrDropIt(stack);
        return true;
    }

    private static Item findItem(String itemId) {
        if (itemId == null) return null;
        if (itemId.startsWith("mite:")) {
            try {
                int id = Integer.parseInt(itemId.substring("mite:".length()));
                return id >= 0 && id < Item.itemsList.length ? Item.itemsList[id] : null;
            } catch (NumberFormatException invalid) {
                return null;
            }
        }
        if (!itemId.startsWith("minecraft:")) return null;
        String path = itemId.substring("minecraft:".length());
        Item found = null;
        for (Item item : Item.itemsList) {
            if (item == null) continue;
            String name = item.getUnlocalizedName();
            if (name == null || !(name.startsWith("item.") || name.startsWith("tile."))) continue;
            String key = CAMEL_CASE.matcher(name.substring(5)).replaceAll("$1_$2").toLowerCase(Locale.ROOT);
            if (path.equals(key)) {
                if (found != null) return null;
                found = item;
            }
        }
        return found;
    }

    @Override
    public boolean grantXp(long xp) {
        if (xp < 0 || xp > Integer.MAX_VALUE || player.experience + xp > Integer.MAX_VALUE) return false;
        if (xp > 0) player.addExperience((int) xp);
        return true;
    }

    @Override
    public boolean runCommand(String command, boolean asPlayer) {
        ICommandSender sender = player;
        if (!asPlayer) {
            TileEntityCommandBlock block = new TileEntityCommandBlock();
            var location = player.getPlayerCoordinates();
            block.setWorldObj(player.worldObj);
            block.xCoord = location.posX;
            block.yCoord = location.posY;
            block.zCoord = location.posZ;
            block.setCommandSenderName("BetterQuesting");
            sender = block;
        }
        return player.mcServer.getCommandManager().executeCommand(sender, command, false) > 0;
    }

    @Override
    public boolean setScore(String name, int value, boolean relative) {
        if (name.isEmpty() || name.length() > 16) return false;
        var scoreboard = player.getWorldScoreboard();
        var objective = scoreboard.getObjective(name);
        if (objective == null) objective = scoreboard.func_96535_a(name, ScoreObjectiveCriteria.field_96641_b);
        if (objective.getCriteria().isReadOnly()) return false;
        var score = scoreboard.func_96529_a(playerName(), objective);
        score.func_96647_c(relative ? score.getScorePoints() + value : value);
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
