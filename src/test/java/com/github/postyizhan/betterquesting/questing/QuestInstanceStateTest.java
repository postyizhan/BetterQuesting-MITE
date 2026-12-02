package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestInstance#canClaimBasically(UUID)} to upstream
 * {@code betterquesting.questing.QuestInstance.canClaimBasically(EntityPlayer)} (QuestInstance.java:235-240) and
 * {@link QuestInstance#getState(UUID, Predicate)} to upstream
 * {@code betterquesting.questing.QuestInstance.getState(EntityPlayer)} (QuestInstance.java:401-415), with the
 * prerequisite completion lookup injected by the caller instead of the QuestDatabase singleton.
 * <p>
 * The {@link CanClaimBasically} and {@link State} groups deliberately do <em>not</em> attach any reward to the
 * quest. Upstream {@code hasClaimed} returns {@code true} whenever {@code rewards.size() <= 0}, so with no reward
 * {@code canClaimBasically} is always {@code false} and a completed quest is always {@code COMPLETED}, never
 * {@code UNCLAIMED} or {@code REPEATABLE}. That was verified by executing the code before the expectations below
 * were written. The reward-bearing branches ({@code UNCLAIMED} / {@code REPEATABLE}) are locked by
 * {@link StateWithRewards}.
 */
class QuestInstanceStateTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final UUID BOB = UUID.nameUUIDFromBytes("bob".getBytes());
    private static final UUID PREREQ_A = UUID.nameUUIDFromBytes("prereq-a".getBytes());
    private static final UUID PREREQ_B = UUID.nameUUIDFromBytes("prereq-b".getBytes());

    private static Predicate<UUID> completed(UUID... ids) {
        List<UUID> done = Arrays.asList(ids);
        return id -> done.contains(id);
    }

    @Nested
    class CanClaimBasically {
        @Test
        void freshQuestHasNoCompletionEntry() {
            QuestInstance quest = new QuestInstance();

            assertFalse(quest.canClaimBasically(ALICE));
        }

        @Test
        void completedQuestWithoutRewardsIsNotClaimable() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);

            assertTrue(quest.isComplete(ALICE));
            // Actual behaviour: no reward => hasClaimed is true => canClaimBasically is false. An earlier draft
            // expected true here (and UNCLAIMED in getState) and failed; that expectation was wrong.
            assertTrue(quest.hasClaimed(ALICE));
            assertFalse(quest.canSubmit(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
        }

        @Test
        void completedRepeatableQuestWithoutRewardsIsNotClaimable() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.setComplete(ALICE, 10L);

            assertTrue(quest.canSubmit(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
        }

        @Test
        void explicitlyClaimedEntryIsNotClaimable() {
            QuestInstance quest = new QuestInstance();
            quest.setClaimed(ALICE, 10L);

            assertTrue(quest.isComplete(ALICE));
            assertTrue(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
            assertFalse(quest.canClaimBasically(ALICE));
        }

        @Test
        void nullUuidIsNotClaimable() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);

            assertFalse(quest.canClaimBasically(null));
        }

        @Test
        void otherPlayersCompletionDoesNotLeak() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(BOB, 10L);

            assertTrue(quest.isComplete(BOB));
            assertFalse(quest.isComplete(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
        }
    }

    @Nested
    class State {
        @Test
        void freshQuestWithoutRequirementsIsUnlocked() {
            QuestInstance quest = new QuestInstance();

            assertEquals(EnumQuestState.UNLOCKED, quest.getState(ALICE, completed()));
        }

        @Test
        void freshQuestWithUnsatisfiedRequirementsIsLocked() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));

            assertEquals(EnumQuestState.LOCKED, quest.getState(ALICE, completed()));
        }

        @Test
        void freshQuestWithSatisfiedRequirementsIsUnlocked() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));

            assertEquals(EnumQuestState.UNLOCKED, quest.getState(ALICE, completed(PREREQ_A)));
        }

        @Test
        void orRequirementsNeedOnlyOneSatisfied() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.LOGIC_QUEST, EnumLogic.OR);
            quest.setRequirements(Arrays.asList(PREREQ_A, PREREQ_B));

            assertEquals(EnumQuestState.LOCKED, quest.getState(ALICE, completed()));
            assertEquals(EnumQuestState.UNLOCKED, quest.getState(ALICE, completed(PREREQ_B)));
        }

        @Test
        void completedQuestWithoutRewardsIsCompletedNotUnclaimed() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);

            // An earlier draft expected UNCLAIMED here and failed. Actual: no reward => hasClaimed is true
            // => canClaimBasically is false and the REPEATABLE branch is skipped too => COMPLETED.
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void completedRepeatableQuestWithoutRewardsIsStillCompleted() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.setComplete(ALICE, 10L);

            // An earlier draft expected REPEATABLE here and failed, for the same reason: hasClaimed is true
            // without a reward, so "REPEAT_TIME > -1 && !hasClaimed" is false => COMPLETED.
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void claimedEntryWithoutRewardsIsCompleted() {
            QuestInstance quest = new QuestInstance();
            quest.setClaimed(ALICE, 10L);

            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void completedQuestIgnoresPrerequisites() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));
            quest.setComplete(ALICE, 10L);
            AtomicInteger calls = new AtomicInteger();

            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, id -> {
                calls.incrementAndGet();
                return false;
            }));
            assertEquals(0, calls.get());
        }

        @Test
        void stateIsPerPlayer() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));
            quest.setComplete(BOB, 10L);

            assertEquals(EnumQuestState.COMPLETED, quest.getState(BOB, completed()));
            assertEquals(EnumQuestState.LOCKED, quest.getState(ALICE, completed()));
            assertEquals(EnumQuestState.UNLOCKED, quest.getState(ALICE, completed(PREREQ_A)));
        }

        @Test
        void nullUuidWithoutRequirementsIsUnlocked() {
            QuestInstance quest = new QuestInstance();

            assertEquals(EnumQuestState.UNLOCKED, quest.getState(null, completed()));
        }

        @Test
        void nullUuidIsLockedByRequirements() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));

            assertEquals(EnumQuestState.LOCKED, quest.getState(null, completed()));
        }

        @Test
        void nullPredicateIsAlwaysAProgrammingErrorEvenWithoutRequirements() {
            QuestInstance quest = new QuestInstance();

            // An earlier draft expected UNLOCKED here (no throw) and failed. Actual: isUnlocked null-checks the
            // predicate before its empty-prerequisites early return (QuestInstance isUnlocked), so a fresh quest
            // (not complete => the unlocked branch is taken) propagates the IllegalArgumentException.
            assertThrows(IllegalArgumentException.class, () -> quest.getState(ALICE, null));
        }

        @Test
        void nullPredicateOnCompletedQuestIsNeverConsulted() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);

            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, null));
        }

        @Test
        void nullPredicateOnQuestWithRequirementsIsAProgrammingError() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));

            assertThrows(IllegalArgumentException.class, () -> quest.getState(ALICE, null));
        }

        @Test
        void unfinishedQuestNeverBecomesCompleteByAsking() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));

            assertEquals(EnumQuestState.UNLOCKED, quest.getState(ALICE, completed(PREREQ_A)));
            assertFalse(quest.isComplete(ALICE));
            assertEquals(EnumQuestState.UNLOCKED, quest.getState(ALICE, completed(PREREQ_A)));
        }
    }

    /**
     * The reward-bearing branches. With at least one {@link IReward}, {@code hasClaimed} reads the
     * {@code claimed} flag of the completion entry, so {@code canClaimBasically} can become {@code true} and
     * {@code getState} can return {@code UNCLAIMED} or {@code REPEATABLE}.
     * <p>
     * All expectations in this group were confirmed by executing the code before they were written. The decision
     * table for a complete, unclaimed quest ({@code setComplete(ALICE, 10L)}):
     * <pre>
     *   REPEAT_TIME  tasks                    canSubmit  canClaimBasically  state
     *   -1           any (even none)          false       true               UNCLAIMED
     *    0           none or not satisfied    true        false              REPEATABLE
     *    0           all satisfied            false       true               UNCLAIMED
     * </pre>
     * {@code canSubmit} only looks at tasks when {@code !claimed && REPEAT_TIME >= 0}; for the default
     * {@code REPEAT_TIME == -1} it returns {@code false} regardless of the task list, so no task is needed to
     * reach {@code UNCLAIMED}.
     */
    @Nested
    class StateWithRewards {
        @Test
        void unclaimedNonRepeatableQuestWithRewardIsUnclaimed() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);

            assertEquals(-1, quest.getProperty(NativeProps.REPEAT_TIME));
            assertTrue(quest.isComplete(ALICE));
            assertFalse(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
            assertFalse(quest.hasClaimed(ALICE));
            // Not submittable because REPEAT_TIME < 0, not because of the tasks.
            assertFalse(quest.canSubmit(ALICE));
            assertTrue(quest.canClaimBasically(ALICE));
            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));
        }

        @Test
        void unclaimedNonRepeatableQuestWithRewardAndUnfinishedTaskIsUnclaimed() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            StubTask task = new StubTask();
            quest.getTasks().add(0, task);
            quest.setComplete(ALICE, 10L);

            assertFalse(task.isComplete(ALICE));
            assertFalse(quest.canSubmit(ALICE));
            assertTrue(quest.canClaimBasically(ALICE));
            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));
        }

        @Test
        void unclaimedRepeatableQuestWithRewardAndUnfinishedTaskIsRepeatable() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            StubTask task = new StubTask();
            quest.getTasks().add(0, task);
            quest.setComplete(ALICE, 10L);

            assertFalse(quest.hasClaimed(ALICE));
            // done = 0 of 1 -> AND not satisfied -> negated => submittable (reset path open)
            assertTrue(quest.canSubmit(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
            assertEquals(EnumQuestState.REPEATABLE, quest.getState(ALICE, completed()));
        }

        @Test
        void unclaimedRepeatableQuestWithRewardAndNoTasksIsRepeatable() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);

            // tasks.size() <= 0 short-circuits canSubmit to true
            assertTrue(quest.canSubmit(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
            assertEquals(EnumQuestState.REPEATABLE, quest.getState(ALICE, completed()));
        }

        @Test
        void unclaimedRepeatableQuestWithRewardAndSatisfiedTasksIsUnclaimedNotRepeatable() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            StubTask task = new StubTask();
            quest.getTasks().add(0, task);
            quest.setComplete(ALICE, 10L);
            task.setComplete(ALICE);

            assertTrue(task.isComplete(ALICE));
            assertFalse(quest.hasClaimed(ALICE));
            // done = 1 of 1 -> AND satisfied -> negated => not submittable, so the claim branch wins over
            // "REPEAT_TIME > -1 && !hasClaimed".
            assertFalse(quest.canSubmit(ALICE));
            assertTrue(quest.canClaimBasically(ALICE));
            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));
        }

        @Test
        void repeatTimeAboveZeroBehavesLikeZero() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 600);
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);

            assertTrue(quest.canSubmit(ALICE));
            assertEquals(EnumQuestState.REPEATABLE, quest.getState(ALICE, completed()));
        }

        @Test
        void claimedEntryWithRewardIsCompletedEvenWhenRepeatable() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setClaimed(ALICE, 20L);

            assertTrue(quest.isComplete(ALICE));
            assertTrue(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
            assertEquals(20L, quest.getCompletionInfo(ALICE).getLong("timestamp"));
            assertTrue(quest.hasClaimed(ALICE));
            assertFalse(quest.canSubmit(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void claimedEntryWithRewardIsCompletedWhenNotRepeatable() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setClaimed(ALICE, 20L);

            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void claimingTransitionsUnclaimedToCompleted() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);
            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));

            quest.setClaimed(ALICE, 20L);

            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void unclaimingARepeatableQuestTransitionsCompletedToRepeatable() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.REPEAT_TIME, 0);
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setClaimed(ALICE, 20L);
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));

            quest.resetUser(ALICE, false);

            assertFalse(quest.hasClaimed(ALICE));
            assertTrue(quest.isComplete(ALICE));
            assertEquals(EnumQuestState.REPEATABLE, quest.getState(ALICE, completed()));
        }

        @Test
        void rewardStateIsPerPlayer() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setClaimed(ALICE, 20L);
            quest.setComplete(BOB, 10L);

            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(BOB, completed()));
        }

        @Test
        void nullUuidWithRewardIsNotCompleteAndUnclaimed() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());

            assertFalse(quest.hasClaimed(null));
            assertFalse(quest.canClaimBasically(null));
            assertEquals(EnumQuestState.UNLOCKED, quest.getState(null, completed()));
        }

        @Test
        void removingTheLastRewardCollapsesUnclaimedBackToCompleted() {
            QuestInstance quest = new QuestInstance();
            int rewardId = quest.getRewards().nextID();
            quest.getRewards().add(rewardId, new StubReward());
            quest.setComplete(ALICE, 10L);
            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));

            assertTrue(quest.getRewards().removeID(rewardId));

            assertEquals(0, quest.getRewards().size());
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
        }

        @Test
        void rewardBearingStateIgnoresPrerequisitesOnceComplete() {
            QuestInstance quest = new QuestInstance();
            quest.setRequirements(Arrays.asList(PREREQ_A));
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);

            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));
            assertEquals(EnumQuestState.LOCKED, quest.getState(BOB, completed()));
        }

        @Test
        void predicateIsNeverConsultedForCompletedRewardBearingQuest() {
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);
            AtomicInteger calls = new AtomicInteger();

            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, id -> {
                calls.incrementAndGet();
                return true;
            }));
            assertEquals(0, calls.get());
        }

        @Test
        void globalUnsharedQuestTreatsAnyClaimedEntryAsClaimed() {
            QuestInstance quest = new QuestInstance();
            quest.setProperty(NativeProps.GLOBAL, true);
            assertFalse(quest.getProperty(NativeProps.GLOBAL_SHARE));
            quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
            quest.setComplete(ALICE, 10L);

            assertEquals(EnumQuestState.UNCLAIMED, quest.getState(ALICE, completed()));
            // isComplete is quest-wide for GLOBAL quests (any entry), but canClaimBasically still requires the
            // player's own completion entry and the REPEATABLE branch needs REPEAT_TIME > -1, so BOB falls
            // through to COMPLETED. An earlier draft expected UNCLAIMED for BOB and failed.
            assertFalse(quest.hasClaimed(BOB));
            assertEquals(EnumQuestState.COMPLETED, quest.getState(BOB, completed()));

            quest.setClaimed(ALICE, 20L);

            // GLOBAL && !GLOBAL_SHARE: anyone's claimed flag counts for everyone
            assertTrue(quest.hasClaimed(BOB));
            assertEquals(EnumQuestState.COMPLETED, quest.getState(ALICE, completed()));
            assertEquals(EnumQuestState.COMPLETED, quest.getState(BOB, completed()));
        }
    }

    private static final class StubTask implements ITask {
        final Set<UUID> complete = new HashSet<>();

        public String getUnlocalisedName() { return "test.state.task"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "state_task"); }
        public boolean isComplete(UUID uuid) { return uuid != null && complete.contains(uuid); }
        public void setComplete(UUID uuid) { if (uuid != null) complete.add(uuid); }
        public void resetUser(UUID uuid) { complete.remove(uuid); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
        public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) { return nbt; }
        public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) { }
    }

    private static final class StubReward implements IReward {
        public String getUnlocalisedName() { return "test.state.reward"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "state_reward"); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
    }
}
