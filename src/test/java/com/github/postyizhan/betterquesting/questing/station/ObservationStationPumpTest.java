package com.github.postyizhan.betterquesting.questing.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ObservationStationPumpTest {

    /** Everything healthy: owner recorded, no edit mode, world present, server side. */
    private static boolean scanAt(long worldTime) {
        return ObservationStationPump.shouldScan(true, false, true, false, worldTime);
    }

    private static boolean scan(boolean owner, boolean editMode, boolean world, boolean client, long worldTime) {
        return ObservationStationPump.shouldScan(owner, editMode, world, client, worldTime);
    }

    @Nested
    class ShouldScan {

        @Test
        void intervalIsTwentyTicks() {
            assertEquals(20L, ObservationStationPump.TICK_INTERVAL);
        }

        @Test
        void allConditionsMetScansOnlyOnMultiplesOfTwenty() {
            for (long t = 0L; t <= 200L; t++) {
                assertEquals(t % 20 == 0, scanAt(t), "world time " + t);
            }
        }

        @Test
        void zeroTwentyAndMinusTwentyScan() {
            assertTrue(scanAt(0L));
            assertTrue(scanAt(20L));
            assertTrue(scanAt(-20L));
        }

        @Test
        void minusThirtyAndTwentyOneDoNotScan() {
            assertFalse(scanAt(-30L));
            assertFalse(scanAt(21L));
        }

        @Test
        void missingOwnerRejects() {
            assertFalse(scan(false, false, true, false, 20L));
        }

        @Test
        void editModeRejects() {
            assertFalse(scan(true, true, true, false, 20L));
        }

        @Test
        void missingWorldRejects() {
            assertFalse(scan(true, false, false, false, 20L));
        }

        @Test
        void clientSideRejects() {
            assertFalse(scan(true, false, true, true, 20L));
        }

        @Test
        void offBoundaryRejectsEvenWhenEverythingElsePasses() {
            assertFalse(scanAt(21L));
            assertFalse(scanAt(1L));
            assertFalse(scanAt(-30L));
        }

        @Test
        void eachSingleFailingConditionRejectsOnEveryBoundary() {
            for (long t : new long[] { 0L, 20L, 40L, -20L }) {
                assertFalse(scan(false, false, true, false, t), "no owner at " + t);
                assertFalse(scan(true, true, true, false, t), "edit mode at " + t);
                assertFalse(scan(true, false, false, false, t), "no world at " + t);
                assertFalse(scan(true, false, true, true, t), "client side at " + t);
                assertTrue(scan(true, false, true, false, t), "all healthy at " + t);
            }
        }

        @Test
        void rejectsUnlessAllFiveConditionsHold() {
            for (int mask = 0; mask < 16; mask++) {
                boolean owner = (mask & 1) != 0;
                boolean editMode = (mask & 2) != 0;
                boolean world = (mask & 4) != 0;
                boolean client = (mask & 8) != 0;
                boolean allHealthy = owner && !editMode && world && !client;

                assertEquals(allHealthy, scan(owner, editMode, world, client, 20L), "mask " + mask + " on boundary");
                assertFalse(scan(owner, editMode, world, client, 21L), "mask " + mask + " off boundary");
            }
        }

        @Test
        void negativeWorldTimeUsesPlainJavaModulo() {
            for (long t = -100L; t < 0L; t++) {
                assertEquals(t % 20 == 0, scanAt(t), "world time " + t);
            }
        }
    }

    @Nested
    class ShouldDispatch {

        @Test
        void itemsOnlyDispatches() {
            assertTrue(ObservationStationPump.shouldDispatch(true, false));
        }

        @Test
        void fluidsOnlyDispatches() {
            assertTrue(ObservationStationPump.shouldDispatch(false, true));
        }

        @Test
        void bothPresentDispatches() {
            assertTrue(ObservationStationPump.shouldDispatch(true, true));
        }

        @Test
        void neitherPresentDoesNotDispatch() {
            assertFalse(ObservationStationPump.shouldDispatch(false, false));
        }

        @Test
        void isTheNegationOfBothEmpty() {
            for (boolean items : new boolean[] { false, true }) {
                for (boolean fluids : new boolean[] { false, true }) {
                    boolean bothEmpty = !items && !fluids;
                    assertEquals(!bothEmpty, ObservationStationPump.shouldDispatch(items, fluids));
                }
            }
        }
    }

    @Nested
    class DispatchItemTasks {

        @Test
        void itemsPresentDispatches() {
            assertTrue(ObservationStationPump.dispatchItemTasks(true));
        }

        @Test
        void noItemsDoesNotDispatch() {
            assertFalse(ObservationStationPump.dispatchItemTasks(false));
        }
    }

    @Nested
    class DispatchFluidTasks {

        @Test
        void fluidsPresentDispatches() {
            assertTrue(ObservationStationPump.dispatchFluidTasks(true));
        }

        @Test
        void noFluidsDoesNotDispatch() {
            assertFalse(ObservationStationPump.dispatchFluidTasks(false));
        }
    }

    @Nested
    class Independence {

        @Test
        void eachDependsOnlyOnItsOwnList() {
            for (boolean items : new boolean[] { false, true }) {
                for (boolean fluids : new boolean[] { false, true }) {
                    assertEquals(items, ObservationStationPump.dispatchItemTasks(items), "items=" + items);
                    assertEquals(fluids, ObservationStationPump.dispatchFluidTasks(fluids), "fluids=" + fluids);
                }
            }
        }

        @Test
        void bothTrueWhenBothListsAreNonEmpty() {
            assertTrue(ObservationStationPump.dispatchItemTasks(true));
            assertTrue(ObservationStationPump.dispatchFluidTasks(true));
        }

        @Test
        void dispatchHappensWhenEitherListIsNonEmpty() {
            for (boolean items : new boolean[] { false, true }) {
                for (boolean fluids : new boolean[] { false, true }) {
                    boolean any = ObservationStationPump.dispatchItemTasks(items)
                        || ObservationStationPump.dispatchFluidTasks(fluids);
                    assertEquals(any, ObservationStationPump.shouldDispatch(items, fluids));
                }
            }
        }

        @Test
        void upstreamInstanceOfAndNonEmptyCondition() {
            boolean itemTask = true;
            boolean fluidTask = false;
            for (boolean items : new boolean[] { false, true }) {
                for (boolean fluids : new boolean[] { false, true }) {
                    boolean upstreamItem = itemTask && items;
                    boolean upstreamFluid = fluidTask && fluids;

                    assertEquals(upstreamItem, itemTask && ObservationStationPump.dispatchItemTasks(items));
                    assertEquals(upstreamFluid, fluidTask && ObservationStationPump.dispatchFluidTasks(fluids));
                }
            }
        }
    }
}
