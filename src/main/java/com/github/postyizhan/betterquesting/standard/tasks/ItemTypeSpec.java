package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtTagComparison;
import net.minecraft.NBTTagCompound;

/**
 * One item requirement held as pure values, combining the save format of upstream
 * {@code BigItemStack} (BigItemStack.java:155-198) with the match rules of upstream
 * {@code ItemComparison.StackMatch} (ItemComparison.java:30-48) and
 * {@code ItemComparison.OreDictionaryMatch} (ItemComparison.java:178-182).
 *
 * <p>Pure value type: the item is held as its registry name string ({@link #itemId}) rather than
 * an {@code Item} / {@code ItemStack} reference, so this class touches no registry, stack or ore
 * dictionary. Resolving {@link #itemId}, deciding whether the target item is damageable, and
 * evaluating {@link #oreDict} against {@code OreDictionary} are the caller's job; the caller then
 * passes those results into {@link #matches} and {@link #matchesOreDict}.
 *
 * <p>Field defaults are {@code itemId == ""}, {@code meta == 0}, {@code amount == 0},
 * {@code oreDict == ""} and an empty {@link #tags}, which is also what an empty compound reads
 * back as; see {@link #readFromNBT}.
 */
public final class ItemTypeSpec {

    /** {@code OreDictionary.WILDCARD_VALUE}; a {@link #meta} equal to this value means "any damage". */
    public static final int WILDCARD_META = 32767;

    /** Registry name of the required item; compared with exact, case-sensitive equality. */
    public String itemId = "";

    /** Required item damage. {@link #WILDCARD_META} means any damage; every other value is exact. */
    public int meta = 0;

    /** Required stack size. Not consulted by {@link #matches} or {@link #matchesOreDict}. */
    public int amount = 0;

    /** Ore dictionary entry name, or {@code ""} when this spec does not use the ore dictionary. */
    public String oreDict = "";

    /** NBT the candidate item must satisfy when NBT is checked; may be {@code null}, which behaves like empty. */
    public NBTTagCompound tags = new NBTTagCompound();

    /**
     * Writes {@code id}, {@code Count}, {@code Damage}, {@code OreDict} and {@code tag}, all
     * unconditionally, into {@code nbt} and returns it.
     *
     * <p>Upstream semantics (BigItemStack.java:191-198): the key names and the string type of
     * {@code id} and {@code OreDict} are taken as is, including the upper-case {@code Count} /
     * {@code Damage} / {@code OreDict} spelling that upstream inherits from the vanilla stack
     * format.
     *
     * <p>MITE equivalent rewrites, none of which changes what a reader observes:
     * <ul>
     *   <li>{@code Count} and {@code Damage} are written as int tags instead of upstream's
     *       byte / short, so a count above 127 survives; {@link #readFromNBT} accepts both
     *       widths.</li>
     *   <li>{@code tag} is always written, even when {@link #tags} is empty or {@code null}
     *       (an empty compound is written for {@code null}). Upstream lets
     *       {@code ItemStack.writeToNBT} omit {@code tag} for a stack without NBT.</li>
     *   <li>A {@code null} {@link #itemId} / {@link #oreDict} is written as an empty string rather
     *       than thrown. Upstream writes {@code "minecraft:air"} when the item has no registry
     *       name; this class has no item to look up, so the empty string stands in for it.</li>
     *   <li>{@link #tags} is written as a deep copy. Vanilla {@code NBTTagCompound#setTag}
     *       stores the reference, which would make the returned compound alias the spec; this
     *       class is a pure value type, and every caller in this repository previously had to
     *       take its own defensive copy, so read and write both detach the tree instead.</li>
     *   </ul>
     */
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setString("id", itemId == null ? "" : itemId);
        nbt.setInteger("Count", amount);
        nbt.setInteger("Damage", meta);
        nbt.setString("OreDict", oreDict == null ? "" : oreDict);
        nbt.setTag("tag", tags != null ? (NBTTagCompound) tags.copy() : new NBTTagCompound());
        return nbt;
    }

    /**
     * Reads {@code id}, {@code Count}, {@code Damage}, {@code OreDict} and {@code tag} from
     * {@code nbt}, replacing every field.
     *
     * <p>Reading an empty compound yields {@code itemId == ""}, {@code meta == 0},
     * {@code amount == 0}, {@code oreDict == ""} and an empty {@link #tags}, which are also the
     * field defaults.
     *
     * <p>Upstream semantics (BigItemStack.java:155-179): upstream {@code loadItemStackFromNBT}
     * accepts {@code id} both as a registry name string and as a numeric id, so both are read
     * here. A numeric {@code id} (tag id 1..6) is converted to its decimal string through
     * {@link NbtNumbers#readAsInt}, e.g. an int tag {@code 5} reads as {@code "5"}; it is
     * <em>not</em> translated to a registry name, because this class must not touch the item
     * registry. A string {@code id} is kept verbatim, numeric or not.
     *
     * <p>MITE equivalent rewrites:
     * <ul>
     *   <li>{@code Count} and {@code Damage} are read through {@link NbtCompat#isNumeric} +
     *       {@link NbtNumbers#readAsInt} because MITE's {@code getInteger} throws on byte / short
     *       tags, which is what numeric ids and vanilla stacks carry. A missing or non-numeric
     *       value reads as {@code 0}, the default {@code getInteger} gives for an absent key.</li>
     *   <li>{@code id} is read only when it is a string (tag id 8) or a numeric tag (1..6); any
     *       other type reads as {@code ""}.</li>
     *   <li>{@code tag} is read only when it is a compound (tag id 10); otherwise {@link #tags}
     *       becomes an empty compound, never {@code null}.</li>
     *   <li>{@code OreDict} is read only when it is a string (tag id 8); any other type reads
     *       as {@code ""}. This is a defensive rewrite: upstream reads it with
     *       {@code getString} unconditionally (BigItemStack.java:176).</li>
     *   <li>The {@code tag} compound is stored as a deep copy. Vanilla
     *       {@code NBTTagCompound#getCompoundTag} hands out the stored child by reference, which
     *       would make the spec alias the source NBT; this class is a pure value type, and every
     *       caller in this repository previously had to take its own defensive copy, so read and
     *       write both detach the tree instead.</li>
     * </ul>
     *
     * <p>Like upstream (BigItemStack.java:177), a negative {@code Damage} is normalised on read
     * to {@link #WILDCARD_META} (32767); writing the spec back then stores 32767, not the
     * negative value that was read.
     */
    public void readFromNBT(NBTTagCompound nbt) {
        int idType = NbtCompat.getTagId(nbt, "id");
        if (idType == 8) {
            itemId = nbt.getString("id");
        } else if (idType >= 1 && idType <= 6) {
            itemId = String.valueOf(NbtNumbers.readAsInt(nbt.getTag("id")));
        } else {
            itemId = "";
        }
        amount = readNumericOrZero(nbt, "Count");
        meta = readNumericOrZero(nbt, "Damage");
        if (meta < 0) meta = WILDCARD_META;
        oreDict = NbtCompat.getTagId(nbt, "OreDict") == 8 ? nbt.getString("OreDict") : "";
        tags = NbtCompat.getTagId(nbt, "tag") == 10 ? (NBTTagCompound) nbt.getCompoundTag("tag").copy() : new NBTTagCompound();
    }

    /**
     * Returns whether a candidate item satisfies this spec by id, reproducing upstream
     * {@code StackMatch(baseStack, item, !ignoreNbt, partial)} (ItemComparison.java:30-48), where
     * {@code baseStack} is this spec (the target) and {@code item} is the candidate.
     *
     * <p>Upstream semantics, applied in order:
     * <ol>
     *   <li>A {@code null} candidate never matches (upstream {@code stack2 == null}).</li>
     *   <li>The ids must be equal. Upstream compares {@code Item} instances; this class compares
     *       registry names with {@link String#equals}, so the match is exact and case-sensitive,
     *       and a candidate id of {@code null} never matches.</li>
     *   <li>The damage gate is {@code meta == candidateMeta || damageable
     *       || meta == 32767}. Only the target side is inspected: {@code damageable} is
     *       whether the <em>target</em> item (the one this spec names) is damageable, and
     *       {@code meta == 32767} ({@link #WILDCARD_META}) is a target-side wildcard. A candidate
     *       damage of {@code 32767} is not a wildcard here, because it is not one upstream, and a
     *       negative {@link #meta} is not a wildcard either.</li>
     *   <li>With {@code ignoreNbt} the result is true. Otherwise
     *       {@link NbtTagComparison#compareCompounds(tags, candidateTags, partial)} decides, with
     *       this spec's {@link #tags} as the required compound and the candidate's tags as the
     *       sample. {@code partial} is forwarded unchanged; note that it only relaxes nested list
     *       and array lengths, extra candidate keys are always ignored.</li>
     * </ol>
     *
     * <p>MITE equivalent rewrite: upstream compares {@code ItemStack} objects; the three facts
     * it reads from them (registry name, damage, tags) and the {@code Item.isDamageable()} answer
     * are passed in as arguments instead, so no world class is touched. {@code itemId} and
     * {@link #tags} may be {@code null}; {@code null} tags behave like empty ones.
     *
     * @param candidateItemId registry name of the candidate item; {@code null} never matches
     * @param candidateMeta item damage of the candidate item
     * @param damageable whether the <em>target</em> item named by {@link #itemId} is
     *                  damageable, i.e. {@code Item.isDamageable()} of that item
     * @param ignoreNbt when true, {@link #tags} and {@code candidateTags} are not compared
     * @param partial forwarded to the NBT comparison
     * @param candidateTags NBT of the candidate item, or {@code null} for none
     */
    public boolean matches(String candidateItemId, int candidateMeta, boolean damageable, boolean ignoreNbt, boolean partial, NBTTagCompound candidateTags) {
        if (candidateItemId == null || itemId == null || !itemId.equals(candidateItemId)) {
            return false;
        }
        if (!(meta == candidateMeta || damageable || meta == WILDCARD_META)) {
            return false;
        }
        if (ignoreNbt) {
            return true;
        }
        return NbtTagComparison.compareCompounds(tags, candidateTags, partial);
    }

    /**
     * Returns whether a candidate item that the caller found in this spec's {@link #oreDict}
     * entry also satisfies the NBT check, reproducing upstream
     * {@code OreDictionaryMatch(ore, targetTags, stack, nbtCheck, partialNBT)}
     * (ItemComparison.java:178-182) with {@code targetTags} being this spec's {@link #tags} and
     * {@code stack} being the candidate.
     *
     * <p><b>The NBT roles are reversed compared to {@link #matches}.</b> Upstream evaluates
     * {@code CompareNBTTagCompound(stack.getTagCompound(), tags, partialNBT)}, so the
     * <em>candidate's</em> tags are the required compound and this spec's {@link #tags} is the
     * sample. Consequently a candidate carrying extra keys fails when this spec's
     * {@link #tags} is empty, and a candidate without tags fails when this spec's {@link #tags}
     * is non-empty; only an empty candidate against empty spec tags passes. This is upstream's
     * behaviour and is deliberately kept, not corrected.
     *
     * <p>Upstream semantics: {@code ore.apply(stack) && (!nbtCheck || CompareNBTTagCompound(...))}.
     * The ore test itself is the caller's, passed in as {@code candidateOreDictMatch}; this method
     * does not check {@link #oreDict} and behaves the same whether or not it is set. This spec
     * with {@code null} {@link #tags} behaves like one with empty tags.
     *
     * @param candidateOreDictMatch whether the candidate item is in this spec's {@link #oreDict}
     *                              entry, as decided by the caller
     * @param ignoreNbt when true, tags are not compared
     * @param partial forwarded to the NBT comparison
     * @param candidateTags NBT of the candidate item, or {@code null} for none; used as the
     *                      <em>required</em> compound
     */
    public boolean matchesOreDict(boolean candidateOreDictMatch, boolean ignoreNbt, boolean partial, NBTTagCompound candidateTags) {
        return candidateOreDictMatch && (ignoreNbt || NbtTagComparison.compareCompounds(candidateTags, tags, partial));
    }

    /** Returns whether this spec declares an ore dictionary entry, i.e. {@link #oreDict} is non-empty. */
    public boolean hasOreDict() {
        return oreDict != null && !oreDict.isEmpty();
    }

    /** Copies this spec, including its mutable NBT, without applying any save-format defaults. */
    public ItemTypeSpec copy() {
        ItemTypeSpec copy = new ItemTypeSpec();
        copy.itemId = itemId;
        copy.meta = meta;
        copy.amount = amount;
        copy.oreDict = oreDict;
        copy.tags = tags == null ? null : (NBTTagCompound) tags.copy();
        return copy;
    }

    private static int readNumericOrZero(NBTTagCompound nbt, String key) {
        return NbtCompat.isNumeric(nbt, key) ? NbtNumbers.readAsInt(nbt.getTag(key)) : 0;
    }
}
