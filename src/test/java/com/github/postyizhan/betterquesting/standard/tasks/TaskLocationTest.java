package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskLocation;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskLocationTest {
    private static final double EPSILON = 1e-9;
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test
    void newTaskHasUpstreamDefaults() {
        TaskLocation task = new TaskLocation();

        assertEquals(TaskLocation.DEFAULT_NAME, task.name);
        assertEquals("New Location", TaskLocation.DEFAULT_NAME);
        assertEquals("", task.structure);
        assertEquals(-1, task.biome);
        assertEquals(0, task.x);
        assertEquals(0, task.y);
        assertEquals(0, task.z);
        assertEquals(0, task.dim);
        assertEquals(-1, task.range);
        assertFalse(task.visible);
        assertFalse(task.hideInfo);
        assertFalse(task.invert);
        assertFalse(task.taxiCab);
    }

    @Test
    void allFieldsRoundTripThroughNbt() {
        TaskLocation source = new TaskLocation();
        source.name = "Stronghold Entrance";
        source.structure = "village";
        source.biome = 3;
        source.x = -317;
        source.y = -47;
        source.z = 2208;
        source.dim = -1;
        source.range = 16;
        source.visible = true;
        source.hideInfo = true;
        source.invert = true;
        source.taxiCab = true;

        TaskLocation loaded = new TaskLocation();
        loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

        assertEquals("Stronghold Entrance", loaded.name);
        assertEquals("village", loaded.structure);
        assertEquals(3, loaded.biome);
        assertEquals(-317, loaded.x);
        assertEquals(-47, loaded.y);
        assertEquals(2208, loaded.z);
        assertEquals(-1, loaded.dim);
        assertEquals(16, loaded.range);
        assertTrue(loaded.visible);
        assertTrue(loaded.hideInfo);
        assertTrue(loaded.invert);
        assertTrue(loaded.taxiCab);
    }

    /**
     * Mirrors upstream {@code TaskLocation.readFromNBT}, which reads every key unconditionally.
     * MITE's {@code getString} returns {@code ""} and {@code getInteger} returns {@code 0} for absent
     * keys, so an empty compound overwrites the field defaults. This is the upstream contract, not a
     * bug, and the editor relies on it when loading freshly created tasks.
     */
    @Test
    void readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults() {
        TaskLocation task = new TaskLocation();

        task.readFromNBT(new NBTTagCompound());

        assertEquals("", task.name);
        assertEquals("", task.structure);
        assertEquals(-1, task.biome);
        assertEquals(0, task.x);
        assertEquals(0, task.y);
        assertEquals(0, task.z);
        assertEquals(0, task.dim);
        assertEquals(0, task.range);
        assertFalse(task.visible);
        assertFalse(task.hideInfo);
        assertFalse(task.invert);
        assertFalse(task.taxiCab);
    }

    @Test
    void legacyInvertDistanceKeyStillEnablesInvert() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setBoolean("invertDistance", true);
        TaskLocation task = new TaskLocation();

        task.readFromNBT(nbt);

        assertTrue(task.invert);
    }

    @Test
    void invertKeyEnablesInvert() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setBoolean("invert", true);
        TaskLocation task = new TaskLocation();

        task.readFromNBT(nbt);

        assertTrue(task.invert);
    }

    @Test
    void eitherInvertKeyBeingTrueEnablesInvert() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setBoolean("invert", true);
        nbt.setBoolean("invertDistance", true);
        TaskLocation task = new TaskLocation();

        task.readFromNBT(nbt);

        assertTrue(task.invert);
    }

    @Test
    void invertStaysFalseWhenNeitherKeyIsPresent() {
        TaskLocation task = new TaskLocation();

        task.readFromNBT(new NBTTagCompound());

        assertFalse(task.invert);
    }

    @Test
    void nonNumericBiomeIsTreatedAsUnset() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("biome", "plains");
        TaskLocation task = new TaskLocation();

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertEquals(-1, task.biome);
    }

    @Test
    void numericBiomeOfAnyNumericTagTypeIsRead() {
        NBTTagCompound byteTag = new NBTTagCompound();
        byteTag.setByte("biome", (byte) 3);
        TaskLocation fromByte = new TaskLocation();

        fromByte.readFromNBT(byteTag);

        assertEquals(3, fromByte.biome);

        NBTTagCompound shortTag = new NBTTagCompound();
        shortTag.setShort("biome", (short) 3);
        TaskLocation fromShort = new TaskLocation();

        fromShort.readFromNBT(shortTag);

        assertEquals(3, fromShort.biome);

        NBTTagCompound intTag = new NBTTagCompound();
        intTag.setInteger("biome", 3);
        TaskLocation fromInt = new TaskLocation();

        fromInt.readFromNBT(intTag);

        assertEquals(3, fromInt.biome);
    }

    @Test
    void writeToNbtAlwaysWritesEveryKeyAndReturnsSameCompound() {
        TaskLocation task = new TaskLocation();
        NBTTagCompound nbt = new NBTTagCompound();

        assertSame(nbt, task.writeToNBT(nbt));

        for (String key : new String[] {"name", "structure", "biome", "posX", "posY", "posZ", "dimension", "range",
            "visible", "hideInfo", "invert", "taxiCabDist"}) {
            assertTrue(nbt.hasKey(key), "missing key: " + key);
        }
        assertFalse(nbt.hasKey("invertDistance"));
        assertEquals(-1, nbt.getInteger("biome"));
        assertFalse(nbt.getBoolean("visible"));
        assertFalse(nbt.getBoolean("hideInfo"));
        assertFalse(nbt.getBoolean("invert"));
        assertFalse(nbt.getBoolean("taxiCabDist"));
    }

    @Test
    void distanceToIsEuclideanByDefault() {
        TaskLocation task = new TaskLocation();

        assertEquals(5.0, task.distanceTo(3, 4, 0), EPSILON);
    }

    @Test
    void distanceToIsManhattanWhenTaxiCab() {
        TaskLocation task = new TaskLocation();
        task.taxiCab = true;

        assertEquals(7.0, task.distanceTo(3, 4, 0), EPSILON);
    }

    @Test
    void nonPositiveRangeMatchesAnyDistanceInSameDimension() {
        TaskLocation unlimited = new TaskLocation();
        unlimited.range = -1;
        TaskLocation zero = new TaskLocation();
        zero.range = 0;

        assertTrue(unlimited.isWithinRange(0, 30000000, 0, -30000000));
        assertTrue(zero.isWithinRange(0, 30000000, 0, -30000000));
    }

    @Test
    void rangeBoundaryIsInclusive() {
        TaskLocation task = new TaskLocation();
        task.range = 5;

        assertTrue(task.isWithinRange(0, 3, 4, 0));
    }

    @Test
    void distanceJustBeyondRangeIsRejected() {
        TaskLocation task = new TaskLocation();
        task.range = 4;

        assertFalse(task.isWithinRange(0, 3, 4, 0));
    }

    @Test
    void differentDimensionIsRejectedEvenWithUnlimitedRange() {
        TaskLocation task = new TaskLocation();
        task.dim = 0;
        task.range = -1;

        assertFalse(task.isWithinRange(-1, 0, 0, 0));
        assertFalse(task.isWithinRange(1, 0, 0, 0));
    }

    @Test
    void taxiCabRangeUsesManhattanDistance() {
        TaskLocation task = new TaskLocation();
        task.taxiCab = true;
        task.range = 6;

        assertFalse(task.isWithinRange(0, 3, 4, 0));
        task.range = 7;
        assertTrue(task.isWithinRange(0, 3, 4, 0));
    }

    @Test
    void registrationIsIdempotent() {
        StandardTaskFactories.register();

        assertDoesNotThrow(() -> StandardTaskFactories.register());

        assertEquals(1, countRegistrations("bq_standard:location"));
        assertEquals(1, countRegistrations("bq_standard:checkbox"));
    }

    @Test
    void factoryExposesLocationRegistryName() {
        assertEquals("bq_standard:location", FactoryTaskLocation.INSTANCE.getRegistryName().toString());
    }

    @Test
    void factoryCreatesLocationTasks() {
        assertTrue(FactoryTaskLocation.INSTANCE.createNew() instanceof TaskLocation);
    }

    @Test
    void factoryLoadsLocationTasksFromEmptyData() {
        TaskLocation task = assertDoesNotThrow(
            () -> FactoryTaskLocation.INSTANCE.loadFromData(new NBTTagCompound()));

        assertTrue(task instanceof TaskLocation);
        assertEquals("", task.name);
    }

    @Test
    void taskReportsFactoryIdAndName() {
        TaskLocation task = new TaskLocation();

        assertEquals(ResourceKey.parse("bq_standard:location"), task.getFactoryID());
        assertEquals("bq_standard.task.location", task.getUnlocalisedName());
    }

    @Nested
    class Apply {

        private TaskLocation locationTask(int dim, int range) {
            TaskLocation task = new TaskLocation();
            task.dim = dim;
            task.range = range;
            return task;
        }

        @Test
        void sameDimensionWithinRangeCompletesOnce() {
            TaskLocation task = locationTask(0, 8);

            assertTrue(task.applyPosition(PLAYER_A, 0, 3, 4, 0));

            assertTrue(task.isComplete(PLAYER_A));
            assertFalse(task.applyPosition(PLAYER_A, 0, 3, 4, 0));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void differentDimensionIsRejected() {
            TaskLocation task = locationTask(0, 8);

            assertFalse(task.applyPosition(PLAYER_A, -1, 3, 4, 0));
            assertFalse(task.applyPosition(PLAYER_A, 1, 3, 4, 0));

            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void outsideRangeIsRejected() {
            TaskLocation task = locationTask(0, 4);

            assertFalse(task.applyPosition(PLAYER_A, 0, 3, 4, 0));

            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void invertedTaskCompletesOutsideRange() {
            TaskLocation task = locationTask(0, 4);
            task.invert = true;

            assertTrue(task.applyPosition(PLAYER_A, 0, 3, 4, 0));

            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void invertedTaskRejectsWithinRange() {
            TaskLocation task = locationTask(0, 8);
            task.invert = true;

            assertFalse(task.applyPosition(PLAYER_A, 0, 3, 4, 0));

            assertFalse(task.isComplete(PLAYER_A));
        }

        /**
         * Upstream leaves {@code flag} at {@code false} for another dimension and then tests
         * {@code flag != invert} (TaskLocation.java:144-175), so an inverted task is completed by
         * being in another dimension.
         */
        @Test
        void invertedTaskCompletesInDifferentDimension() {
            TaskLocation task = locationTask(0, 4);
            task.invert = true;

            assertTrue(task.applyPosition(PLAYER_A, -1, 3, 4, 0));

            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void nullPlayerIsRejected() {
            TaskLocation task = locationTask(0, 8);

            assertFalse(task.applyPosition(null, 0, 3, 4, 0));

            assertFalse(task.isComplete(null));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void completedPlayerIsRejectedButOtherPlayerStillCompletes() {
            TaskLocation task = locationTask(0, 8);
            task.setComplete(PLAYER_A);

            assertFalse(task.applyPosition(PLAYER_A, 0, 3, 4, 0));
            assertTrue(task.applyPosition(PLAYER_B, 0, 3, 4, 0));

            assertTrue(task.isComplete(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_B));
        }

        @Test
        void nonPositiveRangeMatchesAnyPointInSameDimension() {
            TaskLocation unlimited = locationTask(0, -1);

            assertTrue(unlimited.applyPosition(PLAYER_A, 0, 30000000, 0, -30000000));

            assertTrue(unlimited.isComplete(PLAYER_A));

            TaskLocation zero = locationTask(0, 0);

            assertTrue(zero.applyPosition(PLAYER_B, 0, 30000000, 0, -30000000));

            assertTrue(zero.isComplete(PLAYER_B));
        }
    }

    private static long countRegistrations(String id) {
        ResourceKey key = ResourceKey.parse(id);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> key.equals(factory.getRegistryName()))
            .count();
    }
}
