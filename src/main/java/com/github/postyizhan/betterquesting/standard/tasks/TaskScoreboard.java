package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskScoreboard;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Scoreboard task configuration plus the pure value rule upstream applies in {@code detect}
 * (TaskScoreboard.java:122).
 *
 * <p>The polling bridge compares native readings against the connection baseline and supplies
 * the changed score to {@link #applyScore}.
 *
 * <p>Upstream extends {@code TaskBase} directly, not {@code TaskProgressableBase}: the only
 * per-player state is the completion flag and progress is never stored, so this port does the
 * same.
 */
public class TaskScoreboard extends TaskBase {

    /** Objective id, as used in {@code Scoreboard.getObjective}. Spaces are replaced on read. */
    public String scoreName = "Score";

    /** Display name given to the objective when the task has to create it. */
    public String scoreDisp = "Score";

    /** Criteria name looked up in {@code IScoreObjectiveCriteria.field_96643_a}. */
    public String type = "dummy";

    /** Score the player must reach under {@link #operation}. */
    public int target = 1;

    /** Display-only unit conversion; {@link #isSatisfied} never applies it. */
    public float conversion = 1F;

    /** Display-only unit suffix. */
    public String suffix = "";

    /** Comparison between the raw score and {@link #target}. */
    public ScoreOperation operation = ScoreOperation.MORE_OR_EQUAL;

    /**
     * Reads the upstream key names verbatim (TaskScoreboard.java:46-60).
     *
     * <p>{@code scoreName} is read with {@code getString} and every space is then replaced by an
     * underscore, exactly like upstream's {@code replaceAll(" ", "_")}. {@code scoreDisp} and
     * {@code unitSuffix} are read with {@code getString}.
     *
     * <p>{@code type} and {@code operation} are only read when they hold a string tag (upstream
     * guards both with {@code hasKey(key, TAG_STRING)}); otherwise {@code type} falls back to
     * {@code "dummy"} and {@code operation} to {@link ScoreOperation#MORE_OR_EQUAL} through
     * {@link ScoreOperation#parseOrDefault}{@code (null)}. An unparsable {@code operation}
     * string also falls back to {@link ScoreOperation#MORE_OR_EQUAL}, mirroring upstream's
     * {@code try/catch}.
     *
     * <p>{@code target} is read through {@link NbtCompat#isNumeric} plus
     * {@link NbtNumbers#readAsInt}, reproducing upstream's {@code getInteger} for every numeric
     * tag id while avoiding MITE's {@code getInteger}, which throws on byte / short tags.
     *
     * <p>{@code unitConversion} is read through {@link NbtCompat#isNumeric} plus
     * {@link NbtNumbers#readAsFloat}, accepting every numeric tag id ({@code 1..6}) while avoiding
     * MITE's {@code getFloat}, which javap on the loom intermediate jar shows does an unchecked
     * {@code checkcast NBTTagFloat} and wraps the resulting {@code ClassCastException} in a
     * {@code ReportedException}. Non-numeric or absent tags yield {@code 0F}; the field default of
     * {@code 1F} is <em>not</em> restored, matching upstream's absent-key {@code 0F}.
     *
     * <p><b>A freshly created task and a task read from an empty compound differ.</b> An empty
     * compound reads back as {@code scoreName == ""}, {@code scoreDisp == ""}, {@code type ==
     * "dummy"}, {@code target == 0}, {@code conversion == 0F}, {@code suffix == ""} and
     * {@code operation == MORE_OR_EQUAL}. Only {@code type} and {@code operation} keep their
     * field defaults; upstream behaves the same way.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        scoreName = NbtCompat.getTagId(nbt, "scoreName") == 8 ? nbt.getString("scoreName") : "";
        scoreName = scoreName.replaceAll(" ", "_");
        scoreDisp = NbtCompat.getTagId(nbt, "scoreDisp") == 8 ? nbt.getString("scoreDisp") : "";
        type = NbtCompat.getTagId(nbt, "type") == 8 ? nbt.getString("type") : "dummy";
        target = NbtCompat.isNumeric(nbt, "target") ? NbtNumbers.readAsInt(nbt.getTag("target")) : 0;
        conversion = NbtCompat.isNumeric(nbt, "unitConversion")
            ? NbtNumbers.readAsFloat(nbt.getTag("unitConversion"))
            : 0F;
        suffix = NbtCompat.getTagId(nbt, "unitSuffix") == 8 ? nbt.getString("unitSuffix") : "";
        operation = ScoreOperation.parseOrDefault(NbtCompat.getTagId(nbt, "operation") == 8 ? nbt.getString("operation") : null);
    }

    /**
     * Writes all seven keys unconditionally so the compound keeps a stable shape (TaskScoreboard.java:63-73).
     * {@code operation} is stored as its constant name and {@code conversion} as a float tag.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("scoreName", scoreName);
        nbt.setString("scoreDisp", scoreDisp);
        nbt.setString("type", type);
        nbt.setInteger("target", target);
        nbt.setFloat("unitConversion", conversion);
        nbt.setString("unitSuffix", suffix);
        nbt.setString("operation", operation.name());
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskScoreboard.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.scoreboard";
    }

    /**
     * Returns whether a raw score of {@code points} satisfies this task, i.e.
     * {@code operation.checkValues(points, target)} as upstream's {@code detect} does
     * (TaskScoreboard.java:122). {@link #conversion} is display-only and deliberately not
     * applied here.
     */
    public boolean isSatisfied(int points) {
        return operation.checkValues(points, target);
    }

    /**
     * Applies an already-read score of {@code points} to {@code player}: when
     * {@link #isSatisfied}{@code (points)} holds, the player is marked complete. This is the pure
     * part of upstream {@code detect} (TaskScoreboard.java:122-125) that follows the world
     * lookup, "score obtained → compare → set complete", for a single player instead of a whole
     * party.
     *
     * <p>The platform layer is responsible for obtaining the score: resolving or creating the
     * objective on the live scoreboard and reading the player's score points are not done here.
     * This task stores no per-player progress, so nothing but the completion flag is written.
     *
     * <p>Returns {@code true} when the player was newly completed, {@code false} otherwise. Nothing
     * is written when {@code player} is {@code null}, the player is already complete (a completed
     * task is never granted again) or the score does not satisfy {@link #operation} /
     * {@link #target}.
     */
    public boolean applyScore(UUID player, int points) {
        if (player == null || isComplete(player) || !isSatisfied(points)) {
            return false;
        }
        setComplete(player);
        return true;
    }
}
