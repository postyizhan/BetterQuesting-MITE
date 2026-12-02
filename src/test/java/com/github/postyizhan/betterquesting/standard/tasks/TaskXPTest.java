package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskXP;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskXPTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    private static NBTTagCompound entry(UUID uuid, long value) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setLong("value", value);
        return entry;
    }

    private static NBTTagCompound progressNbt(NBTTagCompound... entries) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound entry : entries) {
            list.appendTag(entry);
        }
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("userProgress", list);
        return nbt;
    }

    private static long storedValue(TaskXP task) {
        NBTTagList list = NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), null), "userProgress");
        assertEquals(1, list.tagCount());
        NBTTagCompound first = NbtCompat.getCompoundAt(list, 0);
        assertNotNull(first);
        assertEquals(4, NbtCompat.getTagId(first, "value"));
        return NbtNumbers.readAsNumber(first.getTag("value")).longValue();
    }

    @Nested
    class Configuration {

        @Test
        void newTaskHasUpstreamDefaults() {
            TaskXP task = new TaskXP();

            assertTrue(task.levels);
            assertEquals(30, task.amount);
            assertTrue(task.consume);
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            TaskXP source = new TaskXP();
            source.amount = 42;
            source.levels = false;
            source.consume = false;

            TaskXP loaded = new TaskXP();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(42, loaded.amount);
            assertFalse(loaded.levels);
            assertFalse(loaded.consume);
        }

        @Test
        void writeToNBTAlwaysWritesEveryKey() {
            TaskXP task = new TaskXP();

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals(3, NbtCompat.getTagId(written, "amount"));
            assertEquals(30, written.getInteger("amount"));
            assertEquals(1, NbtCompat.getTagId(written, "isLevels"));
            assertTrue(written.getBoolean("isLevels"));
            assertEquals(1, NbtCompat.getTagId(written, "consume"));
            assertTrue(written.getBoolean("consume"));
        }

        /**
         * Mirrors upstream {@code TaskXP.readFromNBT}, which reads {@code amount} as
         * {@code hasKey("amount", TAG_ANY_NUMERIC) ? getInteger("amount") : 30}, so an empty
         * compound keeps {@code 30} rather than reading {@code 0} like most other tasks, while the
         * two booleans are read unconditionally and therefore become {@code false}, unlike their
         * field defaults. This is the upstream contract, not a bug.
         */
        @Test
        void readingEmptyCompoundKeepsAmountDefaultButClearsBooleans() {
            TaskXP task = new TaskXP();
            task.amount = 99;

            task.readFromNBT(new NBTTagCompound());

            assertEquals(30, task.amount);
            assertFalse(task.levels);
            assertFalse(task.consume);
        }

        /**
         * MITE's {@code getInteger} throws on byte / short tags, so the reader must go through the
         * numeric-id-agnostic path and read them as values.
         */
        @Test
        void amountAcceptsByteAndShortTags() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("amount", (byte) 42);
            NBTTagCompound shortTag = new NBTTagCompound();
            shortTag.setShort("amount", (short) 300);
            TaskXP fromByte = new TaskXP();
            TaskXP fromShort = new TaskXP();

            assertDoesNotThrow(() -> fromByte.readFromNBT(byteTag));
            assertDoesNotThrow(() -> fromShort.readFromNBT(shortTag));

            assertEquals(42, fromByte.amount);
            assertEquals(300, fromShort.amount);
        }

        @Test
        void amountNarrowsLongTagToInt() {
            NBTTagCompound longTag = new NBTTagCompound();
            longTag.setLong("amount", 4294967338L);
            TaskXP task = new TaskXP();

            task.readFromNBT(longTag);

            assertEquals(42, task.amount);
        }

        @Test
        void stringAmountKeepsDefault() {
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("amount", "42");
            TaskXP task = new TaskXP();
            task.amount = 99;

            task.readFromNBT(stringTag);

            assertEquals(30, task.amount);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must fall back to {@code false} instead of crashing on load.
         */
        @Test
        void nonByteBooleanTagsFallBackToFalse() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("isLevels", 1);
            intTag.setInteger("consume", 1);
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("isLevels", "true");
            stringTag.setString("consume", "true");
            TaskXP fromInt = new TaskXP();
            TaskXP fromString = new TaskXP();

            assertDoesNotThrow(() -> fromInt.readFromNBT(intTag));
            assertDoesNotThrow(() -> fromString.readFromNBT(stringTag));

            assertFalse(fromInt.levels);
            assertFalse(fromInt.consume);
            assertFalse(fromString.levels);
            assertFalse(fromString.consume);
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskXP task = new TaskXP();

            assertEquals(ResourceKey.parse("bq_standard:xp"), task.getFactoryID());
            assertEquals("bq_standard.task.xp", task.getUnlocalisedName());
        }
    }

    @Nested
    class Progress {

        @Test
        void newTaskReportsZeroProgressForEveryone() {
            TaskXP task = new TaskXP();

            assertEquals(0L, task.getUsersProgress(PLAYER_A));
            assertEquals(0L, task.getUsersProgress(PLAYER_B));
            assertEquals(0L, task.getUsersProgress(null));
            assertEquals(0, NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), null), "userProgress").tagCount());
        }

        /**
         * {@code setUserProgress} is {@code protected} and this test is not a subclass, so progress
         * is seeded through the persistence path instead.
         */
        @Test
        void progressIsReadBackPerUserFromNbt() {
            TaskXP task = new TaskXP();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2L), entry(PLAYER_B, 5L)), false);

            assertEquals(2L, task.getUsersProgress(PLAYER_A));
            assertEquals(5L, task.getUsersProgress(PLAYER_B));
            assertEquals(0L, task.getUsersProgress(UUID.fromString("00000000-0000-0000-0000-00000000000c")));
        }

        @Test
        void largeProgressRoundTripsThroughNbt() {
            TaskXP source = new TaskXP();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 1234567890123L)), false);

            TaskXP loaded = new TaskXP();
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertEquals(1234567890123L, loaded.getUsersProgress(PLAYER_A));
        }

        @Test
        void progressExceedingIntRangeIsNotTruncated() {
            TaskXP source = new TaskXP();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 1L << 40)), false);

            assertEquals(1L << 40, storedValue(source));
        }

        @Test
        void writeProgressWithSubsetWritesOnlyThatSubset() {
            TaskXP source = new TaskXP();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2L), entry(PLAYER_B, 5L)), false);

            NBTTagCompound written = source.writeProgressToNBT(new NBTTagCompound(), List.of(PLAYER_B));

            NBTTagList list = NbtCompat.getListOrEmpty(written, "userProgress");
            assertEquals(1, list.tagCount());
            TaskXP loaded = new TaskXP();
            loaded.readProgressFromNBT(written, false);
            assertEquals(0L, loaded.getUsersProgress(PLAYER_A));
            assertEquals(5L, loaded.getUsersProgress(PLAYER_B));
        }

        @Test
        void mergeKeepsOtherPlayersProgress() {
            TaskXP task = new TaskXP();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2L)), false);

            task.readProgressFromNBT(progressNbt(entry(PLAYER_B, 5L)), true);

            assertEquals(2L, task.getUsersProgress(PLAYER_A));
            assertEquals(5L, task.getUsersProgress(PLAYER_B));
        }

        @Test
        void progressValueAcceptsByteShortAndIntTags() {
            NBTTagCompound byteEntry = new NBTTagCompound();
            byteEntry.setString("uuid", PLAYER_A.toString());
            byteEntry.setByte("value", (byte) 3);
            NBTTagCompound shortEntry = new NBTTagCompound();
            shortEntry.setString("uuid", PLAYER_B.toString());
            shortEntry.setShort("value", (short) 7);
            NBTTagCompound intEntry = new NBTTagCompound();
            intEntry.setString("uuid", PLAYER_B.toString());
            intEntry.setInteger("value", 70000);
            TaskXP task = new TaskXP();
            TaskXP fromInt = new TaskXP();

            assertDoesNotThrow(() -> task.readProgressFromNBT(progressNbt(byteEntry, shortEntry), false));
            fromInt.readProgressFromNBT(progressNbt(intEntry), false);

            assertEquals(3L, task.getUsersProgress(PLAYER_A));
            assertEquals(7L, task.getUsersProgress(PLAYER_B));
            assertEquals(70000L, fromInt.getUsersProgress(PLAYER_B));
        }

        @Test
        void progressValueWithNonNumericTagReadsAsZero() {
            NBTTagCompound junkEntry = new NBTTagCompound();
            junkEntry.setString("uuid", PLAYER_A.toString());
            junkEntry.setString("value", "junk");
            TaskXP task = new TaskXP();

            assertDoesNotThrow(() -> task.readProgressFromNBT(progressNbt(junkEntry), false));

            assertEquals(0L, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void progressValueWithMissingKeyReadsAsZero() {
            NBTTagCompound missingEntry = new NBTTagCompound();
            missingEntry.setString("uuid", PLAYER_A.toString());
            TaskXP task = new TaskXP();

            task.readProgressFromNBT(progressNbt(missingEntry), false);

            assertEquals(0L, task.getUsersProgress(PLAYER_A));
        }

        /**
         * Any numeric tag (ids 1..6) is a progress value. Floating tags narrow to {@code long} by
         * truncation toward zero, as upstream's {@code getLong} does: {@code 3.9F} reads as
         * {@code 3L}, {@code -2.7D} as {@code -2L} and {@code 1.0D} as {@code 1L}.
         */
        @Test
        void progressValueWithFloatingTagTruncatesTowardZero() {
            NBTTagCompound floatEntry = new NBTTagCompound();
            floatEntry.setString("uuid", PLAYER_A.toString());
            floatEntry.setFloat("value", 3.9F);
            NBTTagCompound negativeEntry = new NBTTagCompound();
            negativeEntry.setString("uuid", PLAYER_B.toString());
            negativeEntry.setDouble("value", -2.7D);
            NBTTagCompound wholeEntry = new NBTTagCompound();
            wholeEntry.setString("uuid", PLAYER_C.toString());
            wholeEntry.setDouble("value", 1.0D);
            TaskXP task = new TaskXP();

            task.readProgressFromNBT(progressNbt(floatEntry, negativeEntry, wholeEntry), false);

            assertEquals(3L, task.getUsersProgress(PLAYER_A));
            assertEquals(-2L, task.getUsersProgress(PLAYER_B));
            assertEquals(1L, task.getUsersProgress(PLAYER_C));
        }

        /**
         * {@code writeUserProgressToNBT} takes a boxed {@code Long}; a {@code null} reaching it must
         * be written as {@code 0L} rather than failing on unboxing. {@code setUserProgress} drops
         * {@code null} values, so a {@code null} can only reach the write path through a subclass
         * that stores what its reader returns verbatim; that subclass is simulated here.
         */
        @Test
        void writeUserProgressWithNullProgressWritesZero() {
            TaskXP nullValued = new TaskXP() {
                @Override
                public Long readUserProgressFromNBT(NBTTagCompound nbt) {
                    return null;
                }

                @Override
                protected void setUserProgress(UUID uuid, Long progress) {
                    userProgress.put(uuid, progress);
                }
            };
            nullValued.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2L)), false);

            NBTTagCompound written = assertDoesNotThrow(
                () -> nullValued.writeProgressToNBT(new NBTTagCompound(), null));

            NBTTagList list = NbtCompat.getListOrEmpty(written, "userProgress");
            assertEquals(1, list.tagCount());
            NBTTagCompound first = NbtCompat.getCompoundAt(list, 0);
            assertNotNull(first);
            assertEquals(4, NbtCompat.getTagId(first, "value"));
            assertEquals(0L, NbtNumbers.readAsNumber(first.getTag("value")).longValue());
            TaskXP loaded = new TaskXP();
            loaded.readProgressFromNBT(written, false);
            assertEquals(0L, loaded.getUsersProgress(PLAYER_A));
        }

        @Test
        void directProgressValueRoundTrip() {
            TaskXP task = new TaskXP();
            NBTTagCompound nbt = new NBTTagCompound();

            task.writeUserProgressToNBT(nbt, 1234567890123L);

            assertEquals(4, NbtCompat.getTagId(nbt, "value"));
            assertEquals(1234567890123L, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void resetUserClearsProgress() {
            TaskXP task = new TaskXP();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2L), entry(PLAYER_B, 5L)), false);

            task.resetUser(PLAYER_A);
            assertEquals(0L, task.getUsersProgress(PLAYER_A));
            assertEquals(5L, task.getUsersProgress(PLAYER_B));

            task.resetUser(null);
            assertEquals(0L, task.getUsersProgress(PLAYER_B));
        }
    }

    @Nested
    class CostToConsume {

        @Test
        void spendsOnlyWhatThePlayerHas() {
            TaskXP task = new TaskXP();

            assertEquals(40L, task.costToConsume(100L, 0L, 40L));
        }

        @Test
        void capsCostAtRemaining() {
            TaskXP task = new TaskXP();

            assertEquals(100L, task.costToConsume(100L, 0L, 200L));
        }

        @Test
        void fullyProgressedCostsNothing() {
            TaskXP task = new TaskXP();

            assertEquals(0L, task.costToConsume(100L, 100L, 200L));
        }

        @Test
        void zeroAvailableXpCostsNothing() {
            TaskXP task = new TaskXP();

            assertEquals(0L, task.costToConsume(100L, 0L, 0L));
        }

        @Test
        void partialProgressLeavesTheRemainder() {
            TaskXP task = new TaskXP();

            assertEquals(30L, task.costToConsume(100L, 70L, 50L));
        }

        @Test
        void valuesBeyondIntRangeAreNotNarrowed() {
            TaskXP task = new TaskXP();

            assertEquals(1234567890123L, task.costToConsume(1234567890123L + 7L, 7L, Long.MAX_VALUE));
        }

        /**
         * Upstream quirk: {@code remaining = rawXP - progress} goes negative once progress is past
         * the target and {@code Math.min} keeps it, so upstream does {@code progress += -20} and
         * moves progress backwards (while crediting the player with XP). Reproduced verbatim; the
         * caller must guarantee {@code progress <= rawXp} if it wants to avoid this.
         */
        @Test
        void progressPastTargetYieldsNegativeCost() {
            TaskXP task = new TaskXP();

            assertEquals(-20L, task.costToConsume(100L, 120L, 40L));
        }

        @Test
        void negativeCostIsCappedByOvershootNotByAvailableXp() {
            TaskXP task = new TaskXP();

            assertEquals(-20L, task.costToConsume(100L, 120L, 200L));
            assertEquals(-20L, task.costToConsume(100L, 120L, 0L));
        }

        @Test
        void zeroTargetIsSatisfiedWithoutCost() {
            TaskXP task = new TaskXP();

            assertEquals(0L, task.costToConsume(0L, 0L, 40L));
        }
    }

    @Nested
    class AfterConsumingAndSatisfied {

        @Test
        void afterConsumingAddsCost() {
            TaskXP task = new TaskXP();

            assertEquals(50L, task.afterConsuming(10L, 40L));
        }

        @Test
        void afterConsumingIsNotCappedAtTarget() {
            TaskXP task = new TaskXP();

            assertEquals(200L, task.afterConsuming(100L, 100L));
        }

        @Test
        void afterConsumingWithNegativeCostMovesBackwards() {
            TaskXP task = new TaskXP();

            assertEquals(100L, task.afterConsuming(120L, -20L));
        }

        @Test
        void costThenAfterMatchesRemaining() {
            TaskXP task = new TaskXP();
            long cost = task.costToConsume(100L, 70L, 50L);

            assertEquals(100L, task.afterConsuming(70L, cost));
            assertTrue(task.isSatisfied(task.afterConsuming(70L, cost), 100L));
        }

        @Test
        void isSatisfiedIsInclusive() {
            TaskXP task = new TaskXP();

            assertTrue(task.isSatisfied(100L, 100L));
            assertFalse(task.isSatisfied(99L, 100L));
        }

        @Test
        void isSatisfiedAcceptsOvershoot() {
            TaskXP task = new TaskXP();

            assertTrue(task.isSatisfied(120L, 100L));
        }

        @Test
        void isSatisfiedWithZeroTarget() {
            TaskXP task = new TaskXP();

            assertTrue(task.isSatisfied(0L, 0L));
            assertFalse(task.isSatisfied(-1L, 0L));
        }
    }

    @Nested
    class SyncedProgress {

        /**
         * In non-consume mode upstream stores the player's current XP as the progress verbatim
         * ({@code setUserProgress(pInfo.UUID, plrXP)}), so this is a pass-through by design.
         */
        @Test
        void returnsPlayerXpVerbatim() {
            TaskXP task = new TaskXP();

            assertEquals(77L, task.syncedProgress(77L));
        }

        @Test
        void returnsZeroAndNegativeVerbatim() {
            TaskXP task = new TaskXP();

            assertEquals(0L, task.syncedProgress(0L));
            assertEquals(1234567890123L, task.syncedProgress(1234567890123L));
        }
    }

    @Nested
    class Apply {

        @Test
        void consumeAccumulatesPlayerXpUntilCompleteAndThenStops() {
            TaskXP task = new TaskXP();
            task.consume = true;

            assertTrue(task.applyPlayerXp(PLAYER_A, 40L, 100L));
            assertEquals(40L, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertTrue(task.applyPlayerXp(PLAYER_A, 100L, 100L));
            assertEquals(100L, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertFalse(task.applyPlayerXp(PLAYER_A, 100L, 100L));
            assertEquals(100L, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void consumeWithZeroCostWritesNothing() {
            TaskXP task = new TaskXP();
            task.consume = true;

            assertFalse(task.applyPlayerXp(PLAYER_A, 0L, 100L));
            assertEquals(0L, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
            assertEquals(0, NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), null), "userProgress").tagCount());
        }

        @Test
        void consumeWhenProgressAlreadyMeetsTargetStillCompletesWithoutWriting() {
            TaskXP task = new TaskXP();
            task.consume = true;
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 100L)), false);

            assertTrue(task.applyPlayerXp(PLAYER_A, 50L, 100L));
            assertEquals(100L, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        /**
         * Upstream quirk: with {@code progress > rawXp} the cost is negative ({@code -20}) and
         * upstream's {@code cost != 0} branch still runs, so the progress is written back to
         * {@code 100} (backwards) and the player would be credited {@code 20} XP by the platform
         * layer. Reproduced verbatim here; {@code costToConsume} is asserted to pin the value.
         */
        @Test
        void consumeWithProgressPastTargetWritesBackNegativeCost() {
            TaskXP task = new TaskXP();
            task.consume = true;
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 120L)), false);
            assertEquals(-20L, task.costToConsume(100L, 120L, 50L));

            assertTrue(task.applyPlayerXp(PLAYER_A, 50L, 100L));
            assertEquals(100L, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void nonConsumeSyncsPlayerXpOnce() {
            TaskXP task = new TaskXP();
            task.consume = false;

            assertTrue(task.applyPlayerXp(PLAYER_A, 77L, 100L));
            assertEquals(77L, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertFalse(task.applyPlayerXp(PLAYER_A, 77L, 100L));
            assertEquals(77L, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void nonConsumeCompletesWhenPlayerXpMeetsTarget() {
            TaskXP task = new TaskXP();
            task.consume = false;

            assertTrue(task.applyPlayerXp(PLAYER_A, 100L, 100L));
            assertEquals(100L, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void nonConsumeCanLowerProgress() {
            TaskXP task = new TaskXP();
            task.consume = false;
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 90L)), false);

            assertTrue(task.applyPlayerXp(PLAYER_A, 30L, 100L));
            assertEquals(30L, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void nullPlayerIsIgnored() {
            TaskXP consuming = new TaskXP();
            TaskXP observing = new TaskXP();
            observing.consume = false;

            assertFalse(consuming.applyPlayerXp(null, 40L, 100L));
            assertFalse(observing.applyPlayerXp(null, 40L, 100L));
            assertEquals(0, NbtCompat.getListOrEmpty(consuming.writeProgressToNBT(new NBTTagCompound(), null), "userProgress").tagCount());
            assertEquals(0, NbtCompat.getListOrEmpty(observing.writeProgressToNBT(new NBTTagCompound(), null), "userProgress").tagCount());
        }

        @Test
        void completedPlayerIsIgnored() {
            TaskXP consuming = new TaskXP();
            assertTrue(consuming.applyPlayerXp(PLAYER_A, 150L, 100L));
            assertEquals(100L, consuming.getUsersProgress(PLAYER_A));
            assertTrue(consuming.isComplete(PLAYER_A));

            TaskXP observing = new TaskXP();
            observing.consume = false;
            assertTrue(observing.applyPlayerXp(PLAYER_A, 100L, 100L));
            assertTrue(observing.isComplete(PLAYER_A));

            assertFalse(consuming.applyPlayerXp(PLAYER_A, 50L, 100L));
            assertFalse(observing.applyPlayerXp(PLAYER_A, 10L, 100L));
            assertEquals(100L, consuming.getUsersProgress(PLAYER_A));
            assertEquals(100L, observing.getUsersProgress(PLAYER_A));
            assertTrue(consuming.isComplete(PLAYER_A));
            assertTrue(observing.isComplete(PLAYER_A));
        }

        @Test
        void otherPlayersAreUntouched() {
            TaskXP task = new TaskXP();
            task.consume = true;

            assertTrue(task.applyPlayerXp(PLAYER_A, 40L, 100L));

            assertEquals(0L, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
        }
    }

    @Nested
    class RequiredXp {

        @Test
        void levelsAreConvertedThroughTheVanillaCurve() {
            TaskXP task = new TaskXP();
            task.levels = true;
            task.amount = 16;

            assertEquals(352L, task.requiredXp());
        }

        @Test
        void rawXpIsReturnedUnchanged() {
            TaskXP task = new TaskXP();
            task.levels = false;
            task.amount = 123;

            assertEquals(123L, task.requiredXp());
        }

        @Test
        void zeroLevelsNeedZeroXp() {
            TaskXP task = new TaskXP();
            task.levels = true;
            task.amount = 0;

            assertEquals(0L, task.requiredXp());
        }

        @Test
        void negativeRawAmountIsClampedToZero() {
            TaskXP task = new TaskXP();
            task.levels = false;
            task.amount = -5;

            assertEquals(0L, task.requiredXp());
        }

        @Test
        void oneLevelTaskCompletesOnceThePlayerHoldsSevenXp() {
            TaskXP task = new TaskXP();
            task.levels = true;
            task.amount = 1;
            long rawXp = task.requiredXp();
            assertEquals(7L, rawXp);
            assertEquals(0L, task.getUsersProgress(PLAYER_A));

            assertTrue(task.applyPlayerXp(PLAYER_A, 10L, rawXp));

            assertEquals(7L, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }
    }

    @Nested
    class Factory {

        @Test
        void factoryExposesXpRegistryName() {
            assertEquals("bq_standard:xp", FactoryTaskXP.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesXpTasks() {
            assertTrue(FactoryTaskXP.INSTANCE.createNew() instanceof TaskXP);
        }

        @Test
        void factoryLoadsXpTasksFromEmptyData() {
            TaskXP task = FactoryTaskXP.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(task instanceof TaskXP);
            assertEquals(30, task.amount);
            assertFalse(task.levels);
            assertFalse(task.consume);
        }

        @Test
        void loadFromDataRebuildsConfiguration() {
            TaskXP source = new TaskXP();
            source.amount = 42;
            source.levels = false;
            source.consume = false;

            TaskXP loaded = FactoryTaskXP.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertEquals(42, loaded.amount);
            assertFalse(loaded.levels);
            assertFalse(loaded.consume);
        }

        @Test
        void loadFromDataRebuildsProgress() {
            TaskXP source = new TaskXP();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 1234567890123L)), false);
            NBTTagCompound nbt = source.writeToNBT(new NBTTagCompound());
            source.writeProgressToNBT(nbt, null);

            TaskXP loaded = FactoryTaskXP.INSTANCE.loadFromData(nbt);
            loaded.readProgressFromNBT(nbt, false);

            assertEquals(1234567890123L, loaded.getUsersProgress(PLAYER_A));
        }

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();
            assertEquals(1, countRegistrations("bq_standard:xp"));

            StandardTaskFactories.register();
            StandardTaskFactories.register();

            assertEquals(1, countRegistrations("bq_standard:xp"));
        }

        @Test
        void registryResolvesTaskFactoryId() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskXP.INSTANCE, TaskRegistry.INSTANCE.getFactory(new TaskXP().getFactoryID()));
        }

        private long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return TaskRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
        }
    }
}
