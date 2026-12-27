package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskScoreboard;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskScoreboardTest {

    @Nested
    class Configuration {

        @Test
        void newTaskHasUpstreamDefaults() {
            TaskScoreboard task = new TaskScoreboard();

            assertEquals("Score", task.scoreName);
            assertEquals("Score", task.scoreDisp);
            assertEquals("dummy", task.type);
            assertEquals(1, task.target);
            assertEquals(1F, task.conversion);
            assertEquals("", task.suffix);
            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            TaskScoreboard source = new TaskScoreboard();
            source.scoreName = "deaths";
            source.scoreDisp = "Deaths";
            source.type = "stat.killEntity.Zombie";
            source.target = 7;
            source.conversion = 2.5F;
            source.suffix = "kg";
            source.operation = ScoreOperation.LESS_THAN;

            NBTTagCompound written = source.writeToNBT(new NBTTagCompound());
            TaskScoreboard loaded = new TaskScoreboard();
            loaded.readFromNBT(written);

            assertEquals("deaths", loaded.scoreName);
            assertEquals("Deaths", loaded.scoreDisp);
            assertEquals("stat.killEntity.Zombie", loaded.type);
            assertEquals(7, loaded.target);
            assertEquals(2.5F, loaded.conversion);
            assertEquals("kg", loaded.suffix);
            assertEquals(ScoreOperation.LESS_THAN, loaded.operation);
        }

        @Test
        void writeToNbtAlwaysWritesEveryKeyWithExpectedTagIds() {
            TaskScoreboard task = new TaskScoreboard();

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals(8, NbtCompat.getTagId(written, "scoreName"));
            assertEquals(8, NbtCompat.getTagId(written, "scoreDisp"));
            assertEquals(8, NbtCompat.getTagId(written, "type"));
            assertEquals(3, NbtCompat.getTagId(written, "target"));
            assertEquals(5, NbtCompat.getTagId(written, "unitConversion"));
            assertEquals(8, NbtCompat.getTagId(written, "unitSuffix"));
            assertEquals(8, NbtCompat.getTagId(written, "operation"));
            assertEquals(1F, written.getFloat("unitConversion"));
            assertEquals("MORE_OR_EQUAL", written.getString("operation"));
        }

        @Test
        void writeToNbtOverwritesStaleValuesInDestinationCompound() {
            NBTTagCompound destination = new TaskScoreboard().writeToNBT(new NBTTagCompound());
            TaskScoreboard task = new TaskScoreboard();
            task.scoreName = "kills";
            task.scoreDisp = "Kills";
            task.type = "playerKillCount";
            task.target = 3;
            task.conversion = 0.5F;
            task.suffix = "x";
            task.operation = ScoreOperation.NOT;

            NBTTagCompound written = task.writeToNBT(destination);

            TaskScoreboard loaded = new TaskScoreboard();
            loaded.readFromNBT(written);
            assertEquals("kills", loaded.scoreName);
            assertEquals("Kills", loaded.scoreDisp);
            assertEquals("playerKillCount", loaded.type);
            assertEquals(3, loaded.target);
            assertEquals(0.5F, loaded.conversion);
            assertEquals("x", loaded.suffix);
            assertEquals(ScoreOperation.NOT, loaded.operation);
        }

        /**
         * Mirrors upstream {@code TaskScoreboard.readFromNBT}, which reads every key through its
         * default-yielding accessor. An empty compound therefore blanks the strings, zeroes the
         * numbers and falls back to {@code MORE_OR_EQUAL} instead of keeping the field defaults.
         * This is the upstream contract, not a bug.
         */
        @Test
        void readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults() {
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(new NBTTagCompound());

            assertEquals("", task.scoreName);
            assertEquals("", task.scoreDisp);
            assertEquals("dummy", task.type);
            assertEquals(0, task.target);
            assertEquals(0F, task.conversion);
            assertEquals("", task.suffix);
            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void emptyCompoundDoesNotSatisfyUntilScoreReachesZero() {
            TaskScoreboard task = new TaskScoreboard();
            task.readFromNBT(new NBTTagCompound());

            assertTrue(task.isSatisfied(0));
            assertFalse(task.isSatisfied(-1));
        }

        @Test
        void spacesInScoreNameAreReplacedWithUnderscores() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("scoreName", "my score");
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals("my_score", task.scoreName);
        }

        @Test
        void everySpaceInScoreNameIsReplaced() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("scoreName", "a b c");
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals("a_b_c", task.scoreName);
        }

        @Test
        void scoreDispKeepsItsSpaces() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("scoreDisp", "My Score");
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals("My Score", task.scoreDisp);
        }

        @Test
        void nonStringTypeTagFallsBackToDummy() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("type", 5);
            TaskScoreboard task = new TaskScoreboard();
            task.type = "playerKillCount";

            task.readFromNBT(nbt);

            assertEquals("dummy", task.type);
        }

        @Test
        void absentTypeTagFallsBackToDummy() {
            TaskScoreboard task = new TaskScoreboard();
            task.type = "playerKillCount";

            task.readFromNBT(new NBTTagCompound());

            assertEquals("dummy", task.type);
        }

        @Test
        void byteTargetTagReadsAsCorrectInteger() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setByte("target", (byte) 9);
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals(9, task.target);
        }

        @Test
        void shortAndLongTargetTagsReadAsCorrectIntegers() {
            NBTTagCompound shortTag = new NBTTagCompound();
            shortTag.setShort("target", (short) 300);
            NBTTagCompound longTag = new NBTTagCompound();
            longTag.setLong("target", 70000L);
            TaskScoreboard fromShort = new TaskScoreboard();
            TaskScoreboard fromLong = new TaskScoreboard();

            fromShort.readFromNBT(shortTag);
            fromLong.readFromNBT(longTag);

            assertEquals(300, fromShort.target);
            assertEquals(70000, fromLong.target);
        }

        @Test
        void nonNumericTargetTagReadsAsZero() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("target", "5");
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals(0, task.target);
        }

        @Test
        void floatTargetTagIsFlooredLikeUpstreamGetInteger() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setFloat("target", 7.9F);
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals(7, task.target);
        }

        /**
         * MITE's {@code getFloat} throws {@code ReportedException} on any tag that is not a
         * float (id 5), so the reader routes every numeric tag through
         * {@link com.github.postyizhan.betterquesting.api.util.NbtNumbers#readAsFloat}, matching
         * MC 1.7.10's {@code NBTPrimitive} conversion semantics.
         */
        @Test
        void intUnitConversionTagConvertsToFloat() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("unitConversion", 3);
            TaskScoreboard task = new TaskScoreboard();
            task.conversion = 2.5F;

            task.readFromNBT(nbt);

            assertEquals(3F, task.conversion);
        }

        @Test
        void doubleUnitConversionTagConvertsToFloat() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setDouble("unitConversion", 3.5);
            TaskScoreboard task = new TaskScoreboard();
            task.conversion = 2.5F;

            task.readFromNBT(nbt);

            assertEquals(3.5F, task.conversion);
        }

        @Test
        void floatUnitConversionTagIsReadVerbatim() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setFloat("unitConversion", 0.25F);
            TaskScoreboard task = new TaskScoreboard();

            task.readFromNBT(nbt);

            assertEquals(0.25F, task.conversion);
        }

        @Test
        void unknownOperationStringFallsBackToMoreOrEqual() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("operation", "bogus");
            TaskScoreboard task = new TaskScoreboard();
            task.operation = ScoreOperation.EQUAL;

            task.readFromNBT(nbt);

            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void emptyOperationStringFallsBackToMoreOrEqual() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("operation", "");
            TaskScoreboard task = new TaskScoreboard();
            task.operation = ScoreOperation.EQUAL;

            task.readFromNBT(nbt);

            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void lowerCaseOperationStringFallsBackToMoreOrEqual() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("operation", "equal");
            TaskScoreboard task = new TaskScoreboard();
            task.operation = ScoreOperation.EQUAL;

            task.readFromNBT(nbt);

            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void intOperationTagFallsBackToMoreOrEqual() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("operation", 1);
            TaskScoreboard task = new TaskScoreboard();
            task.operation = ScoreOperation.EQUAL;

            task.readFromNBT(nbt);

            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void everyOperationRoundTripsByConstantName() {
            for (ScoreOperation operation : ScoreOperation.values()) {
                TaskScoreboard source = new TaskScoreboard();
                source.operation = operation;
                TaskScoreboard loaded = new TaskScoreboard();

                loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

                assertEquals(operation, loaded.operation, "round trip of " + operation);
            }
        }
    }

    @Nested
    class CheckValues {

        @Test
        void equal() {
            assertTrue(ScoreOperation.EQUAL.checkValues(3, 3));
            assertFalse(ScoreOperation.EQUAL.checkValues(3, 4));
        }

        @Test
        void lessThan() {
            assertTrue(ScoreOperation.LESS_THAN.checkValues(3, 4));
            assertFalse(ScoreOperation.LESS_THAN.checkValues(4, 3));
        }

        @Test
        void moreThan() {
            assertTrue(ScoreOperation.MORE_THAN.checkValues(4, 3));
            assertFalse(ScoreOperation.MORE_THAN.checkValues(3, 4));
        }

        @Test
        void lessOrEqualIsInclusive() {
            assertTrue(ScoreOperation.LESS_OR_EQUAL.checkValues(3, 3));
            assertFalse(ScoreOperation.LESS_OR_EQUAL.checkValues(4, 3));
        }

        @Test
        void moreOrEqualIsInclusive() {
            assertTrue(ScoreOperation.MORE_OR_EQUAL.checkValues(3, 3));
            assertFalse(ScoreOperation.MORE_OR_EQUAL.checkValues(2, 3));
        }

        @Test
        void not() {
            assertTrue(ScoreOperation.NOT.checkValues(3, 4));
            assertFalse(ScoreOperation.NOT.checkValues(3, 3));
        }

        @Test
        void strictOperatorsRejectEqualOperands() {
            assertFalse(ScoreOperation.LESS_THAN.checkValues(3, 3));
            assertFalse(ScoreOperation.MORE_THAN.checkValues(3, 3));
        }

        @Test
        void symbolTextMatchesUpstream() {
            assertEquals("=", ScoreOperation.EQUAL.getText());
            assertEquals("<", ScoreOperation.LESS_THAN.getText());
            assertEquals(">", ScoreOperation.MORE_THAN.getText());
            assertEquals("<=", ScoreOperation.LESS_OR_EQUAL.getText());
            assertEquals(">=", ScoreOperation.MORE_OR_EQUAL.getText());
            assertEquals("=/=", ScoreOperation.NOT.getText());
        }
    }

    @Nested
    class ParseOrDefault {

        @Test
        void exactNameIsResolved() {
            assertEquals(ScoreOperation.EQUAL, ScoreOperation.parseOrDefault("EQUAL"));
        }

        @Test
        void lowerCaseNameFallsBackBecauseValueOfIsCaseSensitive() {
            assertEquals(ScoreOperation.MORE_OR_EQUAL, ScoreOperation.parseOrDefault("equal"));
        }

        @Test
        void nullNameFallsBack() {
            assertEquals(ScoreOperation.MORE_OR_EQUAL, ScoreOperation.parseOrDefault(null));
        }

        @Test
        void unknownNameFallsBack() {
            assertEquals(ScoreOperation.MORE_OR_EQUAL, ScoreOperation.parseOrDefault("bogus"));
        }

        @Test
        void emptyNameFallsBack() {
            assertEquals(ScoreOperation.MORE_OR_EQUAL, ScoreOperation.parseOrDefault(""));
        }

        @Test
        void moreOrEqualNameResolvesToItself() {
            assertEquals(ScoreOperation.MORE_OR_EQUAL, ScoreOperation.parseOrDefault("MORE_OR_EQUAL"));
        }
    }

    @Nested
    class IsSatisfied {

        @Test
        void moreOrEqualWithTargetFiveIsInclusive() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.MORE_OR_EQUAL;

            assertFalse(task.isSatisfied(4));
            assertTrue(task.isSatisfied(5));
            assertTrue(task.isSatisfied(6));
        }

        @Test
        void equalWithTargetFive() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.EQUAL;

            assertTrue(task.isSatisfied(5));
            assertFalse(task.isSatisfied(6));
        }

        @Test
        void lessThanWithTargetFive() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.LESS_THAN;

            assertTrue(task.isSatisfied(4));
            assertFalse(task.isSatisfied(5));
        }

        @Test
        void conversionIsNotAppliedToTheComparison() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.conversion = 100F;
            task.operation = ScoreOperation.MORE_OR_EQUAL;

            assertFalse(task.isSatisfied(4));
            assertTrue(task.isSatisfied(5));
        }

        @Test
        void negativeScoresAreComparedAsIs() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 0;
            task.operation = ScoreOperation.LESS_THAN;

            assertTrue(task.isSatisfied(-1));
            assertFalse(task.isSatisfied(0));
        }
    }

    @Nested
    class Apply {

        private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-00000000000a");

        @Test
        void moreOrEqualCompletesOnlyAtTargetAndOnlyOnce() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.MORE_OR_EQUAL;

            assertFalse(task.applyScore(PLAYER, 4));
            assertFalse(task.isComplete(PLAYER));

            assertTrue(task.applyScore(PLAYER, 5));
            assertTrue(task.isComplete(PLAYER));

            assertFalse(task.applyScore(PLAYER, 5));
            assertTrue(task.isComplete(PLAYER));
        }

        @Test
        void equalRejectsScoreAboveTarget() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.EQUAL;

            assertFalse(task.applyScore(PLAYER, 6));
            assertFalse(task.isComplete(PLAYER));
        }

        @Test
        void lessThanCompletesBelowTarget() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.LESS_THAN;

            assertTrue(task.applyScore(PLAYER, 4));
            assertTrue(task.isComplete(PLAYER));
        }

        @Test
        void nullPlayerIsIgnored() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;

            assertFalse(task.applyScore(null, 10));
        }

        @Test
        void completedPlayerIsIgnored() {
            TaskScoreboard task = new TaskScoreboard();
            task.target = 5;
            task.operation = ScoreOperation.MORE_OR_EQUAL;
            assertTrue(task.applyScore(PLAYER, 5));

            assertFalse(task.applyScore(PLAYER, 7));
            assertTrue(task.isComplete(PLAYER));
        }
    }

    @Nested
    class Factory {

        @Test
        void factoryExposesScoreboardRegistryName() {
            assertEquals("bq_standard:scoreboard", FactoryTaskScoreboard.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesScoreboardTasks() {
            assertTrue(FactoryTaskScoreboard.INSTANCE.createNew() instanceof TaskScoreboard);
        }

        @Test
        void factoryLoadsScoreboardTasksFromEmptyData() {
            TaskScoreboard task = assertDoesNotThrow(() -> FactoryTaskScoreboard.INSTANCE.loadFromData(new NBTTagCompound()));

            assertTrue(task instanceof TaskScoreboard);
            assertEquals("", task.scoreName);
            assertEquals("dummy", task.type);
            assertEquals(0, task.target);
            assertEquals(ScoreOperation.MORE_OR_EQUAL, task.operation);
        }

        @Test
        void loadFromDataRebuildsConfiguration() {
            TaskScoreboard source = new TaskScoreboard();
            source.scoreName = "mined_diamond";
            source.scoreDisp = "Diamonds Mined";
            source.type = "stat.mineBlock.diamondOre";
            source.target = 12;
            source.conversion = 0.5F;
            source.suffix = "blocks";
            source.operation = ScoreOperation.NOT;

            TaskScoreboard loaded = FactoryTaskScoreboard.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertEquals("mined_diamond", loaded.scoreName);
            assertEquals("Diamonds Mined", loaded.scoreDisp);
            assertEquals("stat.mineBlock.diamondOre", loaded.type);
            assertEquals(12, loaded.target);
            assertEquals(0.5F, loaded.conversion);
            assertEquals("blocks", loaded.suffix);
            assertEquals(ScoreOperation.NOT, loaded.operation);
            assertFalse(loaded.isSatisfied(12));
            assertTrue(loaded.isSatisfied(13));
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskScoreboard task = new TaskScoreboard();

            assertEquals(ResourceKey.parse("bq_standard:scoreboard"), task.getFactoryID());
            assertEquals("bq_standard.task.scoreboard", task.getUnlocalisedName());
        }

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));

            assertDoesNotThrow(() -> StandardTaskFactories.register());

            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:checkbox"));
        }

        @Test
        void registeredFactoryIsTheScoreboardFactory() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskScoreboard.INSTANCE, TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:scoreboard")));
        }

        private static long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return TaskRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
        }
    }
}
