package com.github.postyizhan.betterquesting.api.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

class NbtTagComparisonTest {
    // ------------------------------------------------ MITE facts the assertions rely on

    @Test
    void stringTagTwoArgConstructorSetsData() {
        assertEquals("value", new NBTTagString("", "value").data);
    }

    @Test
    void byteArrayTagTwoArgConstructorKeepsPayload() {
        NBTTagByteArray tag = new NBTTagByteArray("", new byte[] {1, 2});
        assertEquals(2, tag.byteArray.length);
        assertEquals(1, tag.byteArray[0]);
    }

    @Test
    void intArrayTagTwoArgConstructorKeepsPayload() {
        NBTTagIntArray tag = new NBTTagIntArray("", new int[] {1, 2});
        assertEquals(2, tag.intArray.length);
        assertEquals(1, tag.intArray[0]);
    }

    // ------------------------------------------------ empty gate

    @Test
    void bothNullMatches() {
        assertTrue(NbtTagComparison.compare(null, null, true));
        assertTrue(NbtTagComparison.compare(null, null, false));
    }

    @Test
    void nullIsEquivalentToEmptyCompoundAndList() {
        assertTrue(NbtTagComparison.compare(null, new NBTTagCompound(), true));
        assertTrue(NbtTagComparison.compare(new NBTTagCompound(), null, false));
        assertTrue(NbtTagComparison.compare(null, new NBTTagList(""), true));
        assertTrue(NbtTagComparison.compare(new NBTTagList(""), null, false));
    }

    @Test
    void nullDoesNotMatchNonEmptyCompound() {
        assertFalse(NbtTagComparison.compare(null, compound("a", 1), true));
        assertFalse(NbtTagComparison.compare(compound("a", 1), null, true));
    }

    // ------------------------------------------------ compound

    @Test
    void compoundRequiredSubsetMatchesWithExtraSampleKeys() {
        NBTTagCompound sample = compound("a", 1);
        sample.setString("extra", "x");
        assertTrue(NbtTagComparison.compare(compound("a", 1), sample, false));
        assertTrue(NbtTagComparison.compare(compound("a", 1), sample, true));
    }

    @Test
    void compoundMissingKeyFails() {
        assertFalse(NbtTagComparison.compare(compound("a", 1), compound("b", 1), true));
        assertFalse(NbtTagComparison.compare(compound("a", 1), new NBTTagCompound(), true));
    }

    @Test
    void compoundNestedCompoundRecurses() {
        NBTTagCompound required = new NBTTagCompound();
        required.setTag("inner", compound("x", 1));

        NBTTagCompound matching = new NBTTagCompound();
        matching.setTag("inner", compound("x", 1));
        assertTrue(NbtTagComparison.compare(required, matching, false));

        NBTTagCompound differing = new NBTTagCompound();
        differing.setTag("inner", compound("x", 2));
        assertFalse(NbtTagComparison.compare(required, differing, false));
    }

    @Test
    void compoundThreeLevelsDeepRequiredSubsetMatches() {
        NBTTagCompound level1 = new NBTTagCompound();
        level1.setTag("l2", compound("leaf", 7));
        NBTTagCompound required = new NBTTagCompound();
        required.setTag("l1", level1);

        NBTTagCompound sampleLevel1 = new NBTTagCompound();
        sampleLevel1.setTag("l2", compound("leaf", 7));
        sampleLevel1.setString("extra", "x");
        NBTTagCompound sample = new NBTTagCompound();
        sample.setTag("l1", sampleLevel1);
        sample.setString("extra", "x");

        assertTrue(NbtTagComparison.compare(required, sample, false));
    }

    // ------------------------------------------------ type gate

    @Test
    void emptyTagsMatchRegardlessOfKind() {
        assertTrue(NbtTagComparison.compare(new NBTTagCompound(), new NBTTagList(""), true));
    }

    @Test
    void differentTypesNeverMatch() {
        assertFalse(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagString("", "1"), true));
        assertFalse(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagList(""), true));
        assertFalse(NbtTagComparison.compare(compound("a", 1), list(new NBTTagInt("", 1)), true));
    }

    // ------------------------------------------------ list

    @Test
    void listPartialAllowsLongerSample() {
        NBTTagList sample = list(new NBTTagInt("", 1), new NBTTagInt("", 2));
        assertTrue(NbtTagComparison.compare(list(new NBTTagInt("", 1)), sample, true));
        assertFalse(NbtTagComparison.compare(list(new NBTTagInt("", 1)), sample, false));
    }

    @Test
    void listSampleNeverShorterThanRequired() {
        NBTTagList required = list(new NBTTagInt("", 1), new NBTTagInt("", 2));
        NBTTagList sample = list(new NBTTagInt("", 1));
        assertFalse(NbtTagComparison.compare(required, sample, true));
        assertFalse(NbtTagComparison.compare(required, sample, false));
    }

    @Test
    void listOrderIsIrrelevant() {
        NBTTagList required = list(new NBTTagInt("", 2), new NBTTagInt("", 1));
        NBTTagList sample = list(new NBTTagInt("", 1), new NBTTagInt("", 2));
        assertTrue(NbtTagComparison.compare(required, sample, true));
        assertTrue(NbtTagComparison.compare(required, sample, false));
    }

    @Test
    void listOneSampleElementMaySatisfySeveralRequiredEntries() {
        NBTTagList required = list(new NBTTagInt("", 1), new NBTTagInt("", 1));
        NBTTagList sample = list(new NBTTagInt("", 1), new NBTTagInt("", 2));
        assertTrue(NbtTagComparison.compare(required, sample, false));
        assertTrue(NbtTagComparison.compare(required, sample, true));
    }

    // ------------------------------------------------ int array

    @Test
    void intArrayLengthGate() {
        assertFalse(NbtTagComparison.compare(intArray(1, 2), intArray(1), true));
        assertFalse(NbtTagComparison.compare(intArray(1), intArray(1, 2), false));
        assertTrue(NbtTagComparison.compare(intArray(1), intArray(1, 2), true));
    }

    @Test
    void intArrayCountsDuplicates() {
        assertFalse(NbtTagComparison.compare(intArray(1, 1), intArray(1), true));
        assertTrue(NbtTagComparison.compare(intArray(1, 2), intArray(2, 1), false));
    }

    @Test
    void intArrayMissingValueFails() {
        assertFalse(NbtTagComparison.compare(intArray(3), intArray(1, 2), true));
    }

    @Test
    void intArraySlotIsConsumedOnce() {
        // sample 只有一个 1，两个 required 1 需要两个槽位
        assertFalse(NbtTagComparison.compare(intArray(1, 1), intArray(1, 2), true));
        assertTrue(NbtTagComparison.compare(intArray(1, 1), intArray(1, 1, 2), true));
        assertFalse(NbtTagComparison.compare(intArray(1, 1), intArray(1), true));
        assertFalse(NbtTagComparison.compare(intArray(1, 1, 1), intArray(1, 1, 2), true));
    }

    // ------------------------------------------------ byte array

    @Test
    void byteArrayLengthGate() {
        assertFalse(NbtTagComparison.compare(byteArray((byte) 1, (byte) 2), byteArray((byte) 1), true));
        assertFalse(NbtTagComparison.compare(byteArray((byte) 1), byteArray((byte) 1, (byte) 2), false));
        assertTrue(NbtTagComparison.compare(byteArray((byte) 1), byteArray((byte) 1, (byte) 2), true));
    }

    @Test
    void byteArrayHitAndMiss() {
        assertTrue(NbtTagComparison.compare(byteArray((byte) 2, (byte) 1), byteArray((byte) 1, (byte) 2), false));
        assertFalse(NbtTagComparison.compare(byteArray((byte) 1, (byte) 1), byteArray((byte) 1), true));
        assertFalse(NbtTagComparison.compare(byteArray((byte) 3), byteArray((byte) 1, (byte) 2), true));
    }

    @Test
    void byteArraySlotIsConsumedOnce() {
        // sample 只有一个 1，两个 required 1 需要两个槽位
        assertFalse(NbtTagComparison.compare(byteArray((byte) 1, (byte) 1), byteArray((byte) 1, (byte) 2), true));
        assertTrue(NbtTagComparison.compare(byteArray((byte) 1, (byte) 1), byteArray((byte) 1, (byte) 1, (byte) 2), true));
        assertFalse(NbtTagComparison.compare(byteArray((byte) 1, (byte) 1), byteArray((byte) 1), true));
        assertFalse(NbtTagComparison.compare(byteArray((byte) 1, (byte) 1, (byte) 1), byteArray((byte) 1, (byte) 1, (byte) 2), true));
    }

    // ------------------------------------------------ leaves

    @Test
    void numericLeafSameWidthSameValueMatches() {
        assertTrue(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagInt("", 1), false));
        assertFalse(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagInt("", 2), false));
    }

    @Test
    void numericLeafIntegralWidthsWidenToLong() {
        assertTrue(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagByte("", (byte) 1), false));
        assertTrue(NbtTagComparison.compare(new NBTTagByte("", (byte) 1), new NBTTagInt("", 1), false));
        assertTrue(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagLong("", 1L), false));
        assertTrue(NbtTagComparison.compare(new NBTTagShort("", (short) 1), new NBTTagInt("", 1), false));
    }

    @Test
    void numericLeafFloatSideWidensToDouble() {
        assertTrue(NbtTagComparison.compare(new NBTTagFloat("", 1.0f), new NBTTagInt("", 1), false));
        assertTrue(NbtTagComparison.compare(new NBTTagDouble("", 1.0), new NBTTagFloat("", 1.0f), false));
        assertFalse(NbtTagComparison.compare(new NBTTagInt("", 1), new NBTTagDouble("", 1.5), false));
    }

    @Test
    void numericLeafDoubleSideLosesLongPrecisionAndStillMatches() {
        // Upstream semantics, not a defect: a double side forces both sides to double, and
        // (double) 9007199254740993L rounds to 9007199254740992d, so the two leaves compare equal.
        assertTrue(NbtTagComparison.compare(new NBTTagLong("", 9007199254740993L), new NBTTagDouble("", 9007199254740992d), false));
    }

    @Test
    void stringLeafComparesData() {
        assertTrue(NbtTagComparison.compare(new NBTTagString("", "a"), new NBTTagString("", "a"), false));
        assertFalse(NbtTagComparison.compare(new NBTTagString("", "a"), new NBTTagString("", "b"), false));
        assertTrue(NbtTagComparison.compare(new NBTTagString(""), new NBTTagString("", ""), false));
    }

    @Test
    void stringLeafComparesDataIgnoringNames() {
        assertTrue(NbtTagComparison.compare(new NBTTagString("left", "v"), new NBTTagString("right", "v"), false));
        assertFalse(NbtTagComparison.compare(new NBTTagString("", "v"), new NBTTagString("", "w"), false));
    }

    // ------------------------------------------------ null payload

    @Test
    void nullPayloadArraysAreEmpty() {
        assertTrue(NbtTagComparison.compare(new NBTTagIntArray("", null), new NBTTagIntArray("", new int[0]), false));
        assertTrue(NbtTagComparison.compare(new NBTTagByteArray("", null), new NBTTagByteArray("", new byte[0]), false));
    }

    // ------------------------------------------------ compareCompounds

    @Test
    void compareCompoundsTreatsNullAsEmpty() {
        assertTrue(NbtTagComparison.compareCompounds(null, null, true));
        assertTrue(NbtTagComparison.compareCompounds(null, new NBTTagCompound(), true));
        assertTrue(NbtTagComparison.compareCompounds(new NBTTagCompound(), null, false));
        assertTrue(NbtTagComparison.compareCompounds(new NBTTagCompound(), new NBTTagCompound(), false));
        assertFalse(NbtTagComparison.compareCompounds(null, compound("a", 1), true));
        assertFalse(NbtTagComparison.compareCompounds(new NBTTagCompound(), compound("a", 1), true));
        assertFalse(NbtTagComparison.compareCompounds(compound("a", 1), null, true));
        assertFalse(NbtTagComparison.compareCompounds(compound("a", 1), new NBTTagCompound(), true));
    }

    // ------------------------------------------------ helpers

    private static NBTTagCompound compound(String key, int value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(key, value);
        return tag;
    }

    private static NBTTagList list(NBTBase... elements) {
        NBTTagList list = new NBTTagList("");
        for (NBTBase element : elements) {
            list.appendTag(element);
        }
        return list;
    }

    private static NBTTagIntArray intArray(int... values) {
        return new NBTTagIntArray("", values);
    }

    private static NBTTagByteArray byteArray(byte... values) {
        return new NBTTagByteArray("", values);
    }
}
