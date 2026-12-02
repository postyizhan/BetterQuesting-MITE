package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtTagComparison;
import net.minecraft.NBTTagCompound;

/**
 * One block requirement of a {@link TaskBlockBreak}, ported from upstream {@code NbtBlockType}.
 *
 * <p>Pure value type: the block is held as its registry name string ({@link #blockId}) rather than
 * a {@code Block} reference, so this class touches no world object. Resolving the string against
 * the block registry and evaluating {@link #oreDict} against {@code OreDictionary} are the caller's
 * job.
 *
 * <p>Field defaults are {@code blockId == ""}, {@code meta == -1}, {@code amount == 1},
 * {@code oreDict == ""} and an empty {@link #tags}. They are <em>not</em> what an empty compound
 * reads back as; see {@link #readFromNBT}.
 */
public class BlockTypeSpec {

    /** {@code OreDictionary.WILDCARD_VALUE}; a {@link #meta} that is negative or equal to this value means "any"; 0..32766 are exact. */
    public static final int WILDCARD_META = 32767;

    public String blockId = "";
    public int meta = -1;
    public int amount = 1;
    public String oreDict = "";
    public NBTTagCompound tags = new NBTTagCompound();

    /**
     * Writes {@code blockID}, {@code meta}, {@code nbt}, {@code amount} and {@code oreDict}, all
     * unconditionally, exactly like upstream {@code NbtBlockType.writeToNBT}. A {@code null}
     * {@link #tags} / {@link #oreDict} / {@link #blockId} is written as an empty compound / string
     * rather than thrown.
     */
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("blockID", blockId == null ? "" : blockId);
        nbt.setInteger("meta", meta);
        nbt.setTag("nbt", tags != null ? tags : new NBTTagCompound());
        nbt.setInteger("amount", amount);
        nbt.setString("oreDict", oreDict == null ? "" : oreDict);
        return nbt;
    }

    /**
     * Reads the same keys upstream {@code NbtBlockType.readFromNBT} reads.
     *
     * <p><b>Field defaults differ from what an empty compound yields.</b> Upstream uses
     * {@code getString} / {@code getInteger} / {@code getCompoundTag}, whose absent-key defaults are
     * {@code ""} / {@code 0} / empty compound. Reading an empty (or missing-key) compound therefore
     * produces {@code blockId == ""}, {@code meta == 0}, {@code amount == 0}, {@code oreDict == ""}
     * and an empty {@link #tags}; in particular {@code meta} becomes {@code 0} (an exact meta
     * requirement), <em>not</em> the {@code -1} wildcard, and {@code amount} becomes {@code 0}.
     * This mirrors upstream and is relied on by the editor when loading freshly created tasks.
     *
     * <p>Integers are read through {@link NbtCompat#isNumeric} + {@link NbtNumbers#readAsInt}
     * because MITE's {@code getInteger} throws on byte / short tags; a non-numeric value reads as
     * {@code 0}, the same default {@code getInteger} gives for an absent key. A {@code nbt} key that
     * is missing or not a compound leaves {@link #tags} as an empty compound, never {@code null}.
     */
    public void readFromNBT(NBTTagCompound nbt) {
        blockId = readStringOrEmpty(nbt, "blockID");
        meta = readNumericOrZero(nbt, "meta");
        tags = NbtCompat.getTagId(nbt, "nbt") == 10 ? nbt.getCompoundTag("nbt") : new NBTTagCompound();
        amount = readNumericOrZero(nbt, "amount");
        oreDict = readStringOrEmpty(nbt, "oreDict");
    }

    /**
     * Returns whether a broken block satisfies this requirement, reproducing the condition of
     * upstream {@code TaskBlockBreak.onBlockBreak} (TaskBlockBreak.java:170-178).
     *
     * <p>Meta: {@code meta < 0 || meta == 32767} means "any meta"; otherwise {@code candidateMeta}
     * must equal {@link #meta}. Note that upstream compares the candidate against the spec with
     * {@code meta == targetBlock.m} only on the id path; the ore dictionary path does not look at
     * meta at all, which is why the meta gate is folded into the id branch below.
     *
     * <p>Body: either {@code candidateOreDictMatch && !oreDict.isEmpty()} (the caller has already
     * decided the block is in the named ore entry; this class only insists that the spec really
     * declares an {@link #oreDict}, so an undeclared spec never consumes an ore match) or
     * {@code blockId.equals(candidateBlockId)} with the meta condition holding.
     *
     * <p>NBT: both paths must additionally pass
     * {@link NbtTagComparison#compareCompounds(tags, candidateTags, true)}, as upstream applies
     * {@code ItemComparison.CompareNBTTag(targetBlock.tags, tags, true)} to both.
     *
     * @param candidateBlockId registry name of the broken block; {@code null} never matches the id
     *                         path and does not throw
     * @param candidateTags tile entity NBT of the broken block, or {@code null} for none; never
     *                     throws
     */
    public boolean matches(String candidateBlockId, int candidateMeta, boolean candidateOreDictMatch, NBTTagCompound candidateTags) {
        boolean metaMatches = meta < 0 || meta == WILDCARD_META || meta == candidateMeta;
        boolean idMatches = candidateBlockId != null && blockId != null && blockId.equals(candidateBlockId) && metaMatches;
        boolean oreMatches = candidateOreDictMatch && oreDict != null && !oreDict.isEmpty();
        if (!oreMatches && !idMatches) {
            return false;
        }
        return NbtTagComparison.compareCompounds(tags, candidateTags, true);
    }

    private static String readStringOrEmpty(NBTTagCompound nbt, String key) {
        return NbtCompat.getTagId(nbt, key) == 8 ? nbt.getString(key) : "";
    }

    private static int readNumericOrZero(NBTTagCompound nbt, String key) {
        return NbtCompat.isNumeric(nbt, key) ? NbtNumbers.readAsInt(nbt.getTag(key)) : 0;
    }
}
