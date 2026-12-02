package com.github.postyizhan.betterquesting.api.util;

import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

/**
 * Matches a "required" NBT tag against a "sample" tag, ported from upstream
 * {@code betterquesting.api.utils.ItemComparison.CompareNBTTag} (ItemComparison.java:50-172).
 * The required tag describes what a task expects; the sample tag is what an item, block or
 * entity actually carries. This class is pure tag logic and touches no world objects.
 *
 * <p>Branch semantics, each traced to upstream:
 * <ol>
 *   <li>Empty gate (ItemComparison.java:51-56, 169-172). Null, an empty compound and an empty
 *       list are all "empty". Mismatched emptiness fails; two empty tags succeed regardless of
 *       their kinds.</li>
 *   <li>Type gate (ItemComparison.java:57-58). Two numeric tags (ids 1-6) may differ in width;
 *       any other pair must share one id.</li>
 *   <li>Compound (ItemComparison.java:148-167). Every required key must exist in the sample and
 *       match recursively. Extra sample keys are ignored, and {@code partial} plays no role here.</li>
 *   <li>List (ItemComparison.java:62-80). The sample must be at least as long, and exactly as long
 *       when {@code partial} is false. Every required element must match some sample element; order
 *       is irrelevant and one sample element may satisfy several required elements.</li>
 *   <li>Int array and byte array (ItemComparison.java:81-124). Same length gate as lists, but each
 *       sample slot may be consumed once only, so duplicates are counted.</li>
 *   <li>Leaves (ItemComparison.java:125-143). String tags compare by {@code data}; MITE's
 *       {@code NBTBase.equals} folds the tag name in, so using it directly would make equal values
 *       under different key names unequal. Numeric tags compare by the upstream widening rule: if
 *       either side is a float or double tag both sides are read as {@code double}, otherwise as
 *       {@code long}. Every other kind falls back to {@code equals}.</li>
 * </ol>
 *
 * <p>Equivalent rewrites forced by MITE's API, none of which changes observable behaviour:
 * <ul>
 *   <li>{@code NBTTagList.tagAt(int)} replaces {@code getCompoundTagAt(int)}. Both return the raw
 *       element without conversion, which is what the upstream comparison relies on despite the
 *       method name.</li>
 *   <li>{@link NbtCompat#sortedKeys} replaces {@code func_150296_c()} for iterating a compound's
 *       keys; MITE exposes no key set.</li>
 *   <li>{@code NBTTagIntArray.intArray} and {@code NBTTagByteArray.byteArray} replace
 *       {@code func_150302_c()} and {@code func_150292_c()}. MITE's one-argument constructors leave
 *       these fields null, so a null payload is read as an empty array exactly as
 *       {@code NbtJsonCodec} does.</li>
 *   <li>{@link NbtNumbers#readAsNumber} replaces {@code NBTConverter.getNumber}; both return the
 *       value boxed in its own source type.</li>
 * </ul>
 *
 * <p>Instances are not created; both entries are static and hold no state. The tags passed in are
 * read but never modified.
 */
public final class NbtTagComparison {
    private NbtTagComparison() {
    }

    /**
     * Returns whether {@code sample} satisfies {@code required}.
     *
     * @param required the tag a task expects; may be null or empty, in which case {@code sample}
     *                 must be null or empty too: both sides must be empty at the same time or
     *                 non-empty at the same time
     * @param sample the tag actually present; may be null
     * @param partial when true, a sample list or array may be longer than the required one and a
     *                sample compound may carry extra keys; the latter holds regardless of this flag
     */
    public static boolean compare(NBTBase required, NBTBase sample, boolean partial) {
        if (isEmpty(required) != isEmpty(sample)) {
            return false;
        }
        if (isEmpty(required)) {
            return true;
        }
        if (!isNumericPair(required, sample) && required.getId() != sample.getId()) {
            return false;
        }

        if (required instanceof NBTTagCompound && sample instanceof NBTTagCompound) {
            return compareCompounds((NBTTagCompound) required, (NBTTagCompound) sample, partial);
        } else if (required instanceof NBTTagList && sample instanceof NBTTagList) {
            return compareLists((NBTTagList) required, (NBTTagList) sample, partial);
        } else if (required instanceof NBTTagIntArray && sample instanceof NBTTagIntArray) {
            return matchValues(intArrayData((NBTTagIntArray) required), intArrayData((NBTTagIntArray) sample), partial);
        } else if (required instanceof NBTTagByteArray && sample instanceof NBTTagByteArray) {
            return matchValues(byteArrayData((NBTTagByteArray) required), byteArrayData((NBTTagByteArray) sample), partial);
        } else if (required instanceof NBTTagString && sample instanceof NBTTagString) {
            return stringData((NBTTagString) required).equals(stringData((NBTTagString) sample));
        } else if (isNumericPair(required, sample)) {
            return compareNumbers(required, sample);
        }
        return required.equals(sample);
    }

    /**
     * Compound-only entry mirroring upstream {@code CompareNBTTagCompound}
     * (ItemComparison.java:148-167), which upstream callers such as {@code AllMatch} and
     * {@code OreDictionaryMatch} use directly with possibly-null stack tag compounds.
     *
     * <p>Both arguments may be null; a null argument is treated like an empty compound. An empty
     * (or null) required compound matches only an empty or null sample, and vice versa; a
     * non-empty required compound never matches an empty sample.
     *
     * @param required the compound a task expects; may be null
     * @param sample the compound actually present; may be null
     * @param partial forwarded to nested list and array comparisons; it does not affect how extra
     *                sample keys are treated
     */
    public static boolean compareCompounds(NBTTagCompound required, NBTTagCompound sample, boolean partial) {
        if (isEmpty(required) != isEmpty(sample)) {
            return false;
        }
        if (isEmpty(required)) {
            return true;
        }

        for (String key : NbtCompat.sortedKeys(required)) {
            if (!sample.hasKey(key) || !compare(required.getTag(key), sample.getTag(key), partial)) {
                return false;
            }
        }
        return true;
    }

    private static boolean compareLists(NBTTagList required, NBTTagList sample, boolean partial) {
        int requiredCount = required.tagCount();
        int sampleCount = sample.tagCount();
        if (requiredCount > sampleCount || (!partial && requiredCount != sampleCount)) {
            return false;
        }

        for (int i = 0; i < requiredCount; i++) {
            NBTBase requiredElement = required.tagAt(i);
            boolean found = false;
            for (int j = 0; j < sampleCount; j++) {
                if (compare(requiredElement, sample.tagAt(j), partial)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * Length gate plus one-to-one value matching for int and byte arrays. Unlike lists, a sample
     * slot that has already satisfied a required value is skipped, so {@code [1, 1]} does not match
     * {@code [1]} (ItemComparison.java:90-101 and 113-124).
     */
    private static boolean matchValues(int[] required, int[] sample, boolean partial) {
        if (required.length > sample.length || (!partial && required.length != sample.length)) {
            return false;
        }

        boolean[] used = new boolean[sample.length];
        for (int value : required) {
            boolean found = false;
            for (int j = 0; j < sample.length; j++) {
                if (!used[j] && value == sample[j]) {
                    used[j] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchValues(byte[] required, byte[] sample, boolean partial) {
        if (required.length > sample.length || (!partial && required.length != sample.length)) {
            return false;
        }

        boolean[] used = new boolean[sample.length];
        for (byte value : required) {
            boolean found = false;
            for (int j = 0; j < sample.length; j++) {
                if (!used[j] && value == sample[j]) {
                    used[j] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * Upstream numeric leaf rule (ItemComparison.java:133-140): numeric tags are widened before
     * comparing so the tag width does not matter, letting an int 1 match a byte 1 or a long 1.
     * When either side is a float or double tag both sides are compared as {@code double}, so a
     * float 1.0 matches an int 1; otherwise both are compared as {@code long}.
     */
    private static boolean compareNumbers(NBTBase required, NBTBase sample) {
        Number requiredNumber = NbtNumbers.readAsNumber(required);
        Number sampleNumber = NbtNumbers.readAsNumber(sample);
        if (required.getId() == 5 || required.getId() == 6 || sample.getId() == 5 || sample.getId() == 6) {
            return requiredNumber.doubleValue() == sampleNumber.doubleValue();
        }
        return requiredNumber.longValue() == sampleNumber.longValue();
    }

    /**
     * Upstream {@code isEmptyNBT} (ItemComparison.java:169-172). Only compounds and lists can be
     * empty; an array tag with a zero-length or null payload is not empty and is compared by the
     * array branch instead.
     */
    private static boolean isEmpty(NBTBase tag) {
        return tag == null || (tag instanceof NBTTagCompound && ((NBTTagCompound) tag).hasNoTags())
            || (tag instanceof NBTTagList && ((NBTTagList) tag).tagCount() == 0);
    }

    /** Upstream's {@code instanceof NBTPrimitive} pair test; ids 1-6 are the numeric tags on MITE. */
    private static boolean isNumericPair(NBTBase required, NBTBase sample) {
        return NbtNumbers.isNumeric(required) && NbtNumbers.isNumeric(sample);
    }

    /** Null-safe read of {@code NBTTagString.data}; MITE's one-argument constructor leaves it null. */
    private static String stringData(NBTTagString tag) {
        return tag.data == null ? "" : tag.data;
    }

    /** Null-safe read of {@code NBTTagIntArray.intArray}; same MITE null-payload rule as {@link #stringData}. */
    private static int[] intArrayData(NBTTagIntArray tag) {
        return tag.intArray == null ? new int[0] : tag.intArray;
    }

    /** Null-safe read of {@code NBTTagByteArray.byteArray}; same MITE null-payload rule as {@link #stringData}. */
    private static byte[] byteArrayData(NBTTagByteArray tag) {
        return tag.byteArray == null ? new byte[0] : tag.byteArray;
    }
}
