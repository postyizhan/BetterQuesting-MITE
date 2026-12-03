package com.github.postyizhan.betterquesting.questing.lives;

import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardcoreLifeServiceTest {

    private static final UUID PLAYER = UUID.randomUUID();

    /**
     * Minimal in-memory fake of {@link ILifeDatabase}. Unrecorded players default to 3 lives
     * (which is persisted on read, like the real database's default behavior). Values below 0
     * are clamped to 0 on write. Counts reads and writes so tests can assert "never touched".
     */
    private static final class FakeLifeDatabase implements ILifeDatabase {

        private static final int DEFAULT_LIVES = 3;

        private final Map<UUID, Integer> storage = new HashMap<>();
        private final List<Integer> setValues = new ArrayList<>();

        int getCalls;
        int setCalls;

        @Override
        public int getLives(UUID uuid) {
            getCalls++;
            Integer value = storage.get(uuid);
            if (value == null) {
                value = DEFAULT_LIVES;
                storage.put(uuid, value);
            }
            return value;
        }

        @Override
        public void setLives(UUID uuid, int value) {
            setCalls++;
            setValues.add(value);
            storage.put(uuid, Math.max(0, value));
        }

        @Override
        public void reset() {
            storage.clear();
            setValues.clear();
            getCalls = 0;
            setCalls = 0;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt, List<UUID> uuids) {
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt, boolean flag) {
            // no-op for tests
        }

        void seed(UUID uuid, int lives) {
            storage.put(uuid, lives);
        }
    }

    @Nested
    class Death {

        @Test
        void hardcoreDisabledNeverTouchesDatabase() {
            FakeLifeDatabase db = new FakeLifeDatabase();

            OptionalInt result = HardcoreLifeService.applyDeath(db, PLAYER, false);

            assertTrue(result.isEmpty());
            assertEquals(0, db.getCalls, "no reads expected");
            assertEquals(0, db.setCalls, "no writes expected");
            assertEquals(3, db.getLives(PLAYER), "database must still hold the default value");
        }

        @Test
        void hardcoreEnabledDecrementsFromThree() {
            FakeLifeDatabase db = new FakeLifeDatabase();

            OptionalInt result = HardcoreLifeService.applyDeath(db, PLAYER, true);

            assertEquals(OptionalInt.of(2), result);
            assertEquals(1, db.getCalls, "exactly one read expected");
            assertEquals(1, db.setCalls, "exactly one write expected");
            assertEquals(List.of(2), db.setValues, "must write the decremented value 2");
            assertEquals(2, db.getLives(PLAYER));
        }

        @Test
        void hardcoreEnabledStillWritesWhenAlreadyZero() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 0);

            OptionalInt result = HardcoreLifeService.applyDeath(db, PLAYER, true);

            assertEquals(OptionalInt.of(0), result);
            assertEquals(1, db.setCalls, "upstream always writes, even at 0 lives");
            assertEquals(List.of(0), db.setValues,
                    "HardcoreLives.onDeath already lower-clamps, so the written value is 0");
            assertEquals(0, db.getLives(PLAYER));
        }

        @Test
        void hardcoreEnabledClampsCorruptNegativeDataToZero() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, -2);

            OptionalInt result = HardcoreLifeService.applyDeath(db, PLAYER, true);

            assertEquals(OptionalInt.of(0), result, "negative lives must be clamped to 0");
            assertEquals(1, db.setCalls);
            assertEquals(0, db.getLives(PLAYER));
        }
    }

    @Nested
    class Respawn {

        @Test
        void hardcoreDisabledReturnsEmptyAndNeverTouchesDatabase() {
            FakeLifeDatabase db = new FakeLifeDatabase();

            Optional<HardcoreLifeService.RespawnPlan> plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, false, false, true, true);

            assertTrue(plan.isEmpty());
            assertEquals(0, db.getCalls, "no reads expected");
            assertEquals(0, db.setCalls, "no writes expected");
        }

        @Test
        void conqueredEndReturnsEmptyAndNeverTouchesDatabase() {
            FakeLifeDatabase db = new FakeLifeDatabase();

            Optional<HardcoreLifeService.RespawnPlan> plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, true, true, true, true);

            assertTrue(plan.isEmpty());
            assertEquals(0, db.getCalls, "no reads expected");
            assertEquals(0, db.setCalls, "no writes expected");
        }

        @Test
        void zeroLivesSinglePlayerOwnerDeletesWorldAndKicks() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 0);

            HardcoreLifeService.RespawnPlan plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, true, false, true, true).orElseThrow();

            assertEquals(HardcoreLives.RespawnAction.DELETE_WORLD_AND_KICK, plan.action());
            assertEquals("You have died. Game over, man, it's game over!", plan.message());
            assertTrue(plan.deletesWorld());
            assertFalse(plan.bansPlayer());
            assertTrue(plan.kicksPlayer());
        }

        @Test
        void zeroLivesNotServerOwnerBansAndKicks() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 0);

            HardcoreLifeService.RespawnPlan plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, true, false, false, false).orElseThrow();

            assertEquals(HardcoreLives.RespawnAction.BAN_AND_KICK, plan.action());
            assertEquals("You have died. Game over, man, it's game over!", plan.message());
            assertTrue(plan.bansPlayer());
            assertFalse(plan.deletesWorld());
            assertTrue(plan.kicksPlayer());
        }

        @Test
        void zeroLivesLanGuestOnSinglePlayerServerIsBanned() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 0);

            // singlePlayer == true but the player is not the server owner: only the owner loses the world.
            HardcoreLifeService.RespawnPlan plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, true, false, true, false).orElseThrow();

            assertEquals(HardcoreLives.RespawnAction.BAN_AND_KICK, plan.action());
            assertFalse(plan.deletesWorld());
        }

        @Test
        void oneLifeAnnouncesLastLife() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 1);

            HardcoreLifeService.RespawnPlan plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, true, false, false, false).orElseThrow();

            assertEquals(HardcoreLives.RespawnAction.ANNOUNCE_LAST_LIFE, plan.action());
            assertEquals("This is your last life!", plan.message());
            assertEquals(1, plan.lives());
            assertFalse(plan.kicksPlayer());
            assertFalse(plan.bansPlayer());
            assertFalse(plan.deletesWorld());
        }

        @Test
        void twoLivesAnnouncesRemaining() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 2);

            HardcoreLifeService.RespawnPlan plan =
                    HardcoreLifeService.planRespawn(db, PLAYER, true, false, false, false).orElseThrow();

            assertEquals(HardcoreLives.RespawnAction.ANNOUNCE_REMAINING, plan.action());
            assertEquals("2 lives remaining!", plan.message());
            assertEquals(2, plan.lives());
        }

        @Test
        void planRespawnNeverWritesToDatabase() {
            FakeLifeDatabase db = new FakeLifeDatabase();
            db.seed(PLAYER, 2);

            HardcoreLifeService.planRespawn(db, PLAYER, true, false, false, false).orElseThrow();

            assertEquals(1, db.getCalls, "exactly one read expected");
            assertEquals(0, db.setCalls, "planning must not write to the database");
        }
    }

    @Nested
    class Arguments {

        @Test
        void applyDeathRejectsNullDatabase() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> HardcoreLifeService.applyDeath(null, PLAYER, true));
            assertEquals("lives", ex.getMessage());
        }

        @Test
        void applyDeathRejectsNullPlayerId() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> HardcoreLifeService.applyDeath(new FakeLifeDatabase(), null, true));
            assertEquals("playerId", ex.getMessage());
        }

        @Test
        void planRespawnRejectsNullDatabase() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> HardcoreLifeService.planRespawn(null, PLAYER, true, false, false, false));
            assertEquals("lives", ex.getMessage());
        }

        @Test
        void planRespawnRejectsNullPlayerId() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> HardcoreLifeService.planRespawn(new FakeLifeDatabase(), null, true, false, false, false));
            assertEquals("playerId", ex.getMessage());
        }
    }
}
