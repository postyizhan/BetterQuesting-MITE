package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardCommand;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Command reward configuration: a console (or player-issued) command run when the reward is claimed.
 *
 * <p>Only the configuration is persisted here. Upstream {@code RewardCommand.claimReward0}
 * (RewardCommand.java:54-81) substitutes {@code VAR_NAME} / {@code VAR_UUID}, wraps the command in
 * either {@code AdminExecute(player)} when {@code viaPlayer} is set or a {@code RewardCommandSender}
 * otherwise, and schedules it on the server thread; that needs a live player and the server command
 * manager and is deferred with {@code IReward.claimReward} to stages 6/7.
 */
public class RewardCommand implements IReward {

    /** Command line to execute; {@code VAR_NAME} / {@code VAR_UUID} are substituted at claim time. */
    public String command = "";

    /** Whether the command is hidden from the player when it is run. */
    public boolean hideCmd = false;

    /** Whether the command runs with the claiming player as the sender instead of the console. */
    public boolean viaPlayer = false;

    /**
     * Whether this reward ignores the global "rewards disabled" setting.
     *
     * <p>Upstream declares this field on {@code AbstractReward} (AbstractReward.java:14) with the
     * value of {@code getDefaultIgnoreDisabled()}, whose base implementation returns {@code false}
     * (AbstractReward.java:26-28). That base value is what {@code RewardItem} and {@code RewardXP}
     * keep, so they default to {@code false}. Upstream {@code RewardCommand} overrides that method
     * to return {@code true} (RewardCommand.java:49-52), which is why this reward's default is
     * {@code true} and differs from those two. Upstream reads the field as
     * {@code hasKey("ignoreDisabled") ? getBoolean("ignoreDisabled") : getDefaultIgnoreDisabled()}
     * (AbstractReward.java:33-36) and uses it in {@code claimReward} to skip the
     * {@code BQ_Settings.noRewards} gate (AbstractReward.java:17-20). The gate itself belongs to
     * the deferred claim path and is not implemented here.
     */
    public boolean ignoreDisabled = true;

    /**
     * Replaces every field.
     *
     * <p>{@code ignoreDisabled} is read first, like upstream's {@code super.readFromNBT}; an absent
     * key yields {@code true}. MITE's {@code getBoolean} throws on any tag that is not a byte
     * (id 1), so the tag id is checked first and a wrongly typed key also reads as {@code true}.
     *
     * <p>{@code command} is read from the {@code command} key (upstream RewardCommand.java:86); an
     * absent or non-string key reads as {@code ""}, like upstream's {@code getString}.
     *
     * <p>{@code hideCmd} is read from the {@code hideCommand} key and {@code viaPlayer} from the
     * {@code viaPlayer} key (upstream RewardCommand.java:87-88); an absent or wrongly typed key
     * yields {@code false}. An empty compound therefore reads back as {@code command == ""},
     * {@code hideCmd == false}, {@code viaPlayer == false}, {@code ignoreDisabled == true}, which
     * happen to equal the field defaults of this class. That is a coincidence of this class's
     * initial values, not a "defaults come from the fields" rule: {@code readFromNBT} assigns
     * unconditionally and never consults the field defaults.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ignoreDisabled = readBooleanOr(nbt, "ignoreDisabled", true);
        command = NbtCompat.getTagId(nbt, "command") == 8 ? nbt.getString("command") : "";
        hideCmd = readBooleanOr(nbt, "hideCommand", false);
        viaPlayer = readBooleanOr(nbt, "viaPlayer", false);
    }

    /**
     * Writes {@code ignoreDisabled}, {@code command}, {@code hideCommand} and {@code viaPlayer}
     * unconditionally so the compound keeps a stable shape regardless of values (upstream
     * RewardCommand.java:92-98 plus AbstractReward.java:39-42).
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ignoreDisabled", ignoreDisabled);
        nbt.setString("command", command);
        nbt.setBoolean("hideCommand", hideCmd);
        nbt.setBoolean("viaPlayer", viaPlayer);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardCommand.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.command";
    }

    /**
     * Hands {@link #command} to the target through {@link RewardClaimTarget#runCommand}, with
     * {@link #viaPlayer} as the {@code asPlayer} argument. This is the platform-agnostic
     * counterpart of upstream {@code claimReward0} (RewardCommand.java:54-81), which substitutes
     * {@code VAR_NAME} / {@code VAR_UUID} and schedules the command on the server thread.
     *
     * <p><b>Not done here:</b> the {@code VAR_NAME} / {@code VAR_UUID} substitution of upstream
     * (RewardCommand.java:57-61) is left to the platform implementation of {@code runCommand},
     * which is the side that knows the player's name and UUID; {@link #hideCmd} is not consulted
     * because it only controls what the player is shown. Upstream also returns early on the
     * client side (RewardCommand.java:55); that check belongs to the caller.
     *
     * <p>A {@code null} {@code playerId} or {@code target} returns {@code false} without calling
     * the target. {@link #ignoreDisabled} is not consulted here; the global "rewards disabled"
     * switch belongs to the caller.
     *
     * @return the result of {@code runCommand}
     */
    @Override
    public boolean claim(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null) {
            return false;
        }
        return target.runCommand(command, viaPlayer);
    }

    private static boolean readBooleanOr(NBTTagCompound nbt, String key, boolean fallback) {
        return NbtCompat.getTagId(nbt, key) == 1 ? nbt.getBoolean(key) : fallback;
    }
}
