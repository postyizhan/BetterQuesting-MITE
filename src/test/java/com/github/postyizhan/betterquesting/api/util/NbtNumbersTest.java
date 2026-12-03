package com.github.postyizhan.betterquesting.api.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks down the numeric narrowing table of {@link NbtNumbers}.
 *
 * <p>This table mirrors the accessor semantics of upstream 1.7.10 {@code NBTPrimitive}:
 * integral narrowing is mask truncation (no sign extension), float-to-int conversion goes
 * through {@code Math.floor}, out-of-range values saturate per the Java language spec,
 * and double-to-float narrowing loses precision. Any change to the implementation must
 * be accompanied by a matching change to these tests.</p>
 */
class NbtNumbersTest {

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static NBTTagByte byteTag(byte v) {
        return new NBTTagByte("", v);
    }

    private static NBTTagShort shortTag(short v) {
        return new NBTTagShort("", v);
    }

    private static NBTTagInt intTag(int v) {
        return new NBTTagInt("", v);
    }

    private static NBTTagLong longTag(long v) {
        return new NBTTagLong("", v);
    }

    private static NBTTagFloat floatTag(float v) {
        return new NBTTagFloat("", v);
    }

    private static NBTTagDouble doubleTag(double v) {
        return new NBTTagDouble("", v);
    }

    // ------------------------------------------------------------------
    // readAsNumber / isNumeric
    // ------------------------------------------------------------------

    @Nested
    class Numbers {

        @Test
        void readAsNumberReturnsBoxedNaturalTypeForEachTag() {
            assertEquals(Byte.valueOf((byte) -1), NbtNumbers.readAsNumber(byteTag((byte) -1)));
            assertEquals(Short.valueOf((short) 4660), NbtNumbers.readAsNumber(shortTag((short) 4660)));
            assertEquals(Integer.valueOf(305419896), NbtNumbers.readAsNumber(intTag(305419896)));
            assertEquals(Long.valueOf(0x123456789ABCDEF0L), NbtNumbers.readAsNumber(longTag(0x123456789ABCDEF0L)));
            assertEquals(Float.valueOf(1.9f), NbtNumbers.readAsNumber(floatTag(1.9f)));
            assertEquals(Double.valueOf(1.9d), NbtNumbers.readAsNumber(doubleTag(1.9d)));
        }

        @Test
        void readAsNumberPreservesExactBoxedTypes() {
            assertEquals(Byte.class, NbtNumbers.readAsNumber(byteTag((byte) 0)).getClass());
            assertEquals(Short.class, NbtNumbers.readAsNumber(shortTag((short) 0)).getClass());
            assertEquals(Integer.class, NbtNumbers.readAsNumber(intTag(0)).getClass());
            assertEquals(Long.class, NbtNumbers.readAsNumber(longTag(0L)).getClass());
            assertEquals(Float.class, NbtNumbers.readAsNumber(floatTag(0f)).getClass());
            assertEquals(Double.class, NbtNumbers.readAsNumber(doubleTag(0d)).getClass());
        }

        @Test
        void isNumericRejectsNullAndNonNumericTags() {
            assertFalse(NbtNumbers.isNumeric(null));
            assertFalse(NbtNumbers.isNumeric(new NBTTagString("", "x")));
        }

        @Test
        void isNumericAcceptsAllSixNumericTagTypes() {
            assertTrue(NbtNumbers.isNumeric(byteTag((byte) 0)));
            assertTrue(NbtNumbers.isNumeric(shortTag((short) 0)));
            assertTrue(NbtNumbers.isNumeric(intTag(0)));
            assertTrue(NbtNumbers.isNumeric(longTag(0L)));
            assertTrue(NbtNumbers.isNumeric(floatTag(0f)));
            assertTrue(NbtNumbers.isNumeric(doubleTag(0d)));
        }
    }

    // ------------------------------------------------------------------
    // Integral narrowing
    // ------------------------------------------------------------------

    @Nested
    class IntegralNarrowing {

        @Test
        void byteTagIsPassedThrough() {
            assertEquals((byte) -1, NbtNumbers.readAsByte(byteTag((byte) -1)));
            assertEquals(-1, NbtNumbers.readAsInt(byteTag((byte) -1)));
            assertEquals(-1.0f, NbtNumbers.readAsFloat(byteTag((byte) -1)));
            assertEquals(-1.0d, NbtNumbers.readAsDouble(byteTag((byte) -1)));
        }

        @Test
        void shortNarrowsToByteViaMaskTruncationNotSignExtension() {
            // 0x1234 & 0xFF = 0x34 = 52
            assertEquals((byte) 52, NbtNumbers.readAsByte(shortTag((short) 4660)));
            assertEquals(4660, NbtNumbers.readAsInt(shortTag((short) 4660)));
            assertEquals(4660.0f, NbtNumbers.readAsFloat(shortTag((short) 4660)));
            assertEquals(4660.0d, NbtNumbers.readAsDouble(shortTag((short) 4660)));
        }

        @Test
        void negativeShortNarrowsCorrectly() {
            assertEquals((byte) -2, NbtNumbers.readAsByte(shortTag((short) -2)));
            assertEquals(-2, NbtNumbers.readAsInt(shortTag((short) -2)));
            assertEquals(-2.0f, NbtNumbers.readAsFloat(shortTag((short) -2)));
            assertEquals(-2.0d, NbtNumbers.readAsDouble(shortTag((short) -2)));
        }

        @Test
        void intNarrowsToByteViaMaskTruncation() {
            // 0x12345678 & 0xFF = 0x78 = 120
            assertEquals((byte) 120, NbtNumbers.readAsByte(intTag(0x12345678)));
            assertEquals(305419896, NbtNumbers.readAsInt(intTag(0x12345678)));
            assertEquals(3.05419896E8f, NbtNumbers.readAsFloat(intTag(0x12345678)));
            assertEquals(3.05419896E8d, NbtNumbers.readAsDouble(intTag(0x12345678)));
        }

        @Test
        void negativeIntNarrowsCorrectly() {
            assertEquals((byte) -1, NbtNumbers.readAsByte(intTag(-1)));
            assertEquals(-1, NbtNumbers.readAsInt(intTag(-1)));
            assertEquals(-1.0f, NbtNumbers.readAsFloat(intTag(-1)));
            assertEquals(-1.0d, NbtNumbers.readAsDouble(intTag(-1)));
        }

        @Test
        void longNarrowsToByteAndIntViaLowBits() {
            // 0x123456789ABCDEF0 & 0xFF = 0xF0 = -16 as byte
            assertEquals((byte) -16, NbtNumbers.readAsByte(longTag(0x123456789ABCDEF0L)));
            // Low 32 bits 0x9ABCDEF0 reinterpreted as a two's-complement int = -1698898192
            assertEquals(-1698898192, NbtNumbers.readAsInt(longTag(0x123456789ABCDEF0L)));
            assertEquals((float) 1311768467463790320L, NbtNumbers.readAsFloat(longTag(0x123456789ABCDEF0L)));
            assertEquals((double) 1311768467463790320L, NbtNumbers.readAsDouble(longTag(0x123456789ABCDEF0L)));
        }

        @Test
        void negativeLongNarrowsCorrectly() {
            assertEquals((byte) -2, NbtNumbers.readAsByte(longTag(-2L)));
            assertEquals(-2, NbtNumbers.readAsInt(longTag(-2L)));
            assertEquals(-2.0f, NbtNumbers.readAsFloat(longTag(-2L)));
            assertEquals(-2.0d, NbtNumbers.readAsDouble(longTag(-2L)));
        }
    }

    // ------------------------------------------------------------------
    // Floating point narrowing
    // ------------------------------------------------------------------

    @Nested
    class FloatingPointNarrowing {

        @Test
        void floatTruncatesTowardsNegativeInfinityViaFloor() {
            // Math.floor(1.9f) = 1.0 -> 1
            assertEquals((byte) 1, NbtNumbers.readAsByte(floatTag(1.9f)));
            assertEquals(1, NbtNumbers.readAsInt(floatTag(1.9f)));
            assertEquals(1.9f, NbtNumbers.readAsFloat(floatTag(1.9f)));
            assertEquals((double) 1.9f, NbtNumbers.readAsDouble(floatTag(1.9f)));
        }

        @Test
        void negativeFloatFloorsDownNotTowardsZero() {
            // Math.floor(-1.5f) = -2.0 -> -2 (not -1)
            assertEquals((byte) -2, NbtNumbers.readAsByte(floatTag(-1.5f)));
            assertEquals(-2, NbtNumbers.readAsInt(floatTag(-1.5f)));
            assertEquals(-1.5f, NbtNumbers.readAsFloat(floatTag(-1.5f)));
            assertEquals(-1.5d, NbtNumbers.readAsDouble(floatTag(-1.5f)));
        }

        @Test
        void floatBeyondIntRangeSaturatesToMaxValueAndMasksByte() {
            // (int) Math.floor(1.0e10f) saturates to Integer.MAX_VALUE = 0x7FFFFFFF,
            // then & 0xFF = 0xFF -> byte -1
            assertEquals((byte) -1, NbtNumbers.readAsByte(floatTag(1.0e10f)));
            assertEquals(Integer.MAX_VALUE, NbtNumbers.readAsInt(floatTag(1.0e10f)));
            assertEquals(1.0e10f, NbtNumbers.readAsFloat(floatTag(1.0e10f)));
            assertEquals(1.0e10d, NbtNumbers.readAsDouble(floatTag(1.0e10f)));
        }

        @Test
        void doubleTruncatesTowardsNegativeInfinityViaFloor() {
            // Math.floor(1.9d) = 1.0 -> 1
            assertEquals((byte) 1, NbtNumbers.readAsByte(doubleTag(1.9d)));
            assertEquals(1, NbtNumbers.readAsInt(doubleTag(1.9d)));
            // double -> float loses precision: 1.9d becomes (float) 1.9d == 1.9f
            assertEquals(1.9f, NbtNumbers.readAsFloat(doubleTag(1.9d)));
            assertEquals(1.9d, NbtNumbers.readAsDouble(doubleTag(1.9d)));
        }

        @Test
        void negativeDoubleFloorsDownNotTowardsZero() {
            assertEquals((byte) -2, NbtNumbers.readAsByte(doubleTag(-1.5d)));
            assertEquals(-2, NbtNumbers.readAsInt(doubleTag(-1.5d)));
            assertEquals(-1.5f, NbtNumbers.readAsFloat(doubleTag(-1.5d)));
            assertEquals(-1.5d, NbtNumbers.readAsDouble(doubleTag(-1.5d)));
        }

        @Test
        void doubleBeyondIntRangeSaturatesToMaxValueAndMasksByte() {
            // (int) Math.floor(3.0e10d) saturates to Integer.MAX_VALUE = 0x7FFFFFFF,
            // then & 0xFF = 0xFF -> byte -1
            assertEquals((byte) -1, NbtNumbers.readAsByte(doubleTag(3.0e10d)));
            assertEquals(Integer.MAX_VALUE, NbtNumbers.readAsInt(doubleTag(3.0e10d)));
            assertEquals((float) 3.0e10d, NbtNumbers.readAsFloat(doubleTag(3.0e10d)));
            assertEquals(3.0e10d, NbtNumbers.readAsDouble(doubleTag(3.0e10d)));
        }

        @Test
        void negativeOverflowSaturatesToMinValueAndMasksByteToZero() {
            // (int) Math.floor(-1.0e10f) saturates to Integer.MIN_VALUE = 0x80000000,
            // then & 0xFF = 0x00 -> byte 0
            assertEquals((byte) 0, NbtNumbers.readAsByte(floatTag(-1.0e10f)));
            assertEquals(Integer.MIN_VALUE, NbtNumbers.readAsInt(floatTag(-1.0e10f)));
            assertEquals(-1.0e10f, NbtNumbers.readAsFloat(floatTag(-1.0e10f)));
            assertEquals(-1.0e10d, NbtNumbers.readAsDouble(floatTag(-1.0e10f)));

            assertEquals((byte) 0, NbtNumbers.readAsByte(doubleTag(-1.0e10d)));
            assertEquals(Integer.MIN_VALUE, NbtNumbers.readAsInt(doubleTag(-1.0e10d)));
        }

        @Test
        void nanFloorsToZeroAndInfinitySaturates() {
            // (int) Math.floor(Float.NaN) is 0 (Java narrows NaN to 0 on the int cast).
            assertEquals((byte) 0, NbtNumbers.readAsByte(floatTag(Float.NaN)));
            assertEquals(0, NbtNumbers.readAsInt(floatTag(Float.NaN)));
            assertTrue(Float.isNaN(NbtNumbers.readAsFloat(floatTag(Float.NaN))));

            // Double.MAX_VALUE does not fit in a float, so readAsFloat overflows to +infinity.
            assertTrue(Float.isInfinite(NbtNumbers.readAsFloat(doubleTag(Double.MAX_VALUE))));
            assertEquals(Integer.MAX_VALUE, NbtNumbers.readAsInt(doubleTag(Double.MAX_VALUE)));
            assertEquals((byte) -1, NbtNumbers.readAsByte(doubleTag(Double.MAX_VALUE)));
        }
    }

    // ------------------------------------------------------------------
    // Rejections
    // ------------------------------------------------------------------

    @Nested
    class Rejections {

        @Test
        void nonNumericTagsAreRejectedByAllReaders() {
            NBTTagString stringTag = new NBTTagString("", "x");
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsNumber(stringTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsByte(stringTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsInt(stringTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsFloat(stringTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsDouble(stringTag));
        }

        @Test
        void listTagsAreRejectedByAllReaders() {
            NBTTagList listTag = new NBTTagList();
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsNumber(listTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsByte(listTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsInt(listTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsFloat(listTag));
            assertThrows(IllegalArgumentException.class, () -> NbtNumbers.readAsDouble(listTag));
        }

        @Test
        void nullTagFailsWithNullPointerExceptionOnAllReaders() {
            // The readers dereference nbt.getId() first, so null yields NPE, not IAE.
            assertThrows(NullPointerException.class, () -> NbtNumbers.readAsNumber(null));
            assertThrows(NullPointerException.class, () -> NbtNumbers.readAsByte(null));
            assertThrows(NullPointerException.class, () -> NbtNumbers.readAsInt(null));
            assertThrows(NullPointerException.class, () -> NbtNumbers.readAsFloat(null));
            assertThrows(NullPointerException.class, () -> NbtNumbers.readAsDouble(null));
        }
    }
}
