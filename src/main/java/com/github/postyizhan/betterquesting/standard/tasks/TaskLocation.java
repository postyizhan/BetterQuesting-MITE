package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskLocation;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Location task configuration plus pure geometry.
 *
 * The polling bridge supplies the player's dimension and coordinates and checks biome and
 * visibility conditions. The structure condition requires a structure membership lookup.
 */
public class TaskLocation extends TaskBase {

    public static final String DEFAULT_NAME = "New Location";

    public String name = DEFAULT_NAME;
    public String structure = "";
    public int biome = -1;
    public int x = 0;
    public int y = 0;
    public int z = 0;
    public int dim = 0;
    public int range = -1;
    public boolean visible = false;
    public boolean hideInfo = false;
    public boolean invert = false;
    public boolean taxiCab = false;

    /**
     * Reads the upstream key names verbatim. Absent keys fall back to MITE's {@code getString} /
     * {@code getInteger} / {@code getBoolean} defaults rather than the field defaults, matching
     * upstream: an empty compound yields {@code name == ""} and {@code range == 0}, not
     * {@code "New Location"} and {@code -1}.
     *
     * <p>{@code invertDistance} is a legacy alias of {@code invert}; either one being set counts as
     * inverted. {@code biome} is only read when the key holds a numeric tag, because upstream guards
     * it with {@code hasKey("biome", TAG_ANY_NUMERIC)} and a non-numeric value must mean "unset".
     * MITE's {@code getInteger} does not accept byte/short tags, so the numeric read goes through
     * {@link NbtNumbers#readAsInt}, which agrees with the tag ids 1..6 that {@link NbtCompat#isNumeric}
     * accepts.
     *
     * <p>Downstream consequence of an empty or partial compound: a missing {@code range} key reads
     * as {@code 0}, and {@link #isWithinRange} treats {@code range <= 0} as unlimited, so such a
     * task matches any distance within its dimension rather than being an exact point of radius
     * {@code 0}. For the same reason "unlimited" must always be tested as {@code range <= 0}, never
     * as {@code range == -1}: that check would disagree with the {@code 0} an empty compound yields.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        name = NbtCompat.getTagId(nbt, "name") == 8 ? nbt.getString("name") : "";
        x = NbtCompat.isNumeric(nbt, "posX") ? NbtNumbers.readAsInt(nbt.getTag("posX")) : 0;
        y = NbtCompat.isNumeric(nbt, "posY") ? NbtNumbers.readAsInt(nbt.getTag("posY")) : 0;
        z = NbtCompat.isNumeric(nbt, "posZ") ? NbtNumbers.readAsInt(nbt.getTag("posZ")) : 0;
        dim = NbtCompat.isNumeric(nbt, "dimension") ? NbtNumbers.readAsInt(nbt.getTag("dimension")) : 0;
        biome = NbtCompat.isNumeric(nbt, "biome") ? NbtNumbers.readAsInt(nbt.getTag("biome")) : -1;
        structure = NbtCompat.getTagId(nbt, "structure") == 8 ? nbt.getString("structure") : "";
        range = NbtCompat.isNumeric(nbt, "range") ? NbtNumbers.readAsInt(nbt.getTag("range")) : 0;
        visible = NbtCompat.getTagId(nbt, "visible") == 1 && nbt.getBoolean("visible");
        hideInfo = NbtCompat.getTagId(nbt, "hideInfo") == 1 && nbt.getBoolean("hideInfo");
        invert = (NbtCompat.getTagId(nbt, "invert") == 1 && nbt.getBoolean("invert"))
            || (NbtCompat.getTagId(nbt, "invertDistance") == 1 && nbt.getBoolean("invertDistance"));
        taxiCab = NbtCompat.getTagId(nbt, "taxiCabDist") == 1 && nbt.getBoolean("taxiCabDist");
    }

    /**
     * Writes every key unconditionally so the compound keeps a stable shape regardless of values:
     * {@code biome} is written even when {@code -1} and booleans even when {@code false}. The
     * {@code invertDistance} alias is not written back; {@code invert} is the canonical key.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("name", name);
        nbt.setInteger("posX", x);
        nbt.setInteger("posY", y);
        nbt.setInteger("posZ", z);
        nbt.setInteger("dimension", dim);
        nbt.setInteger("biome", biome);
        nbt.setString("structure", structure);
        nbt.setInteger("range", range);
        nbt.setBoolean("visible", visible);
        nbt.setBoolean("hideInfo", hideInfo);
        nbt.setBoolean("invert", invert);
        nbt.setBoolean("taxiCabDist", taxiCab);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskLocation.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.location";
    }

    /**
     * Returns the distance from the given position to this task's target. Euclidean unless
     * {@link #taxiCab} is set, in which case it is {@code |dx| + |dy| + |dz|}.
     */
    public double distanceTo(double playerX, double playerY, double playerZ) {
        if (!taxiCab) {
            double dx = playerX - x;
            double dy = playerY - y;
            double dz = playerZ - z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return Math.abs(playerX - x) + Math.abs(playerY - y) + Math.abs(playerZ - z);
    }

    /**
     * Returns whether the given position satisfies the <em>position</em> condition of upstream's
     * {@code internalDetect}: same dimension, and either {@code range <= 0} (unlimited) or within
     * {@link #range} of the target (boundary inclusive).
     *
     * <p>This is only that one check, with no {@code invert} negation applied. Biome matching,
     * structure lookup and the {@code visible} line-of-sight ray trace are all unimplemented, and
     * detection is not yet connected to the game loop, so a {@code true} result here does
     * <em>not</em> mean the task can currently be completed in game. See {@link #applyPosition}
     * for the variant that applies {@code invert} and grants completion.
     */
    public boolean isWithinRange(int playerDimension, double playerX, double playerY, double playerZ) {
        if (playerDimension != dim) {
            return false;
        }
        return range <= 0 || distanceTo(playerX, playerY, playerZ) <= range;
    }

    /**
     * Applies one already-collected player position to {@code player}: marks the player complete
     * when the position satisfies this task's position condition. This is the part of upstream
     * {@code internalDetect} (TaskLocation.java:139-179) that remains after dropping the
     * {@code visible} line-of-sight ray trace and the biome / structure checks, followed by its
     * completion pass, for a single player instead of a whole party.
     *
     * <p>The platform layer is responsible for collecting the position: {@code playerDimension} is
     * the player's dimension id and {@code playerX} / {@code playerY} / {@code playerZ} the
     * player's coordinates. Whether the player is alive is also left to the caller, as upstream
     * returns early for a dead player.
     *
     * <p>The position condition is {@link #isWithinRange}, negated when {@link #invert} is set:
     * upstream keeps {@code flag} at {@code false} for a position in another dimension and ends
     * with {@code if (flag != invert)} (TaskLocation.java:144-175), so an inverted task is
     * completed by being outside the range <em>or in another dimension</em>.
     *
     * <p>The {@code visible} ray trace is not performed here. Upstream runs it only when the
     * position is otherwise acceptable and {@code range > 0}; the caller may apply it as an
     * additional gate before calling this method.
     *
     * <p>Returns {@code true} when the player was marked complete by this call, {@code false}
     * otherwise. Nothing is written when {@code player} is {@code null}, the player is already
     * complete (a completed task is never granted again) or the position condition does not hold.
     */
    public boolean applyPosition(UUID player, int playerDimension, double playerX, double playerY, double playerZ) {
        return applyPosition(player, isWithinRange(playerDimension, playerX, playerY, playerZ));
    }

    /** Applies the positional test combined with any supported world predicates. */
    public boolean applyPosition(UUID player, boolean matchesPosition) {
        if (player == null || isComplete(player) || matchesPosition == invert) return false;
        setComplete(player);
        return true;
    }
}
