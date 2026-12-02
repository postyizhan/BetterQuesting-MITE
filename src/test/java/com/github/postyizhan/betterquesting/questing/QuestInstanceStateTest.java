package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestInstance#canClaimBasically(UUID)} to upstream
 * {@code betterquesting.questing.QuestInstance.canClaimBasically(EntityPlayer)} (QuestInstance.java:235-240) and
 * {@link QuestInstance#getState(UUID, Predicate)} to upstream
 * {@code betterquesting.questing.QuestInstance.getState(EntityPlayer)} (QuestInstance.java:401-415), with the
 * prerequisite completion lookup injected by the caller instead of the QuestDatabase singleton.
 * <p>
 * These tests deliberately do <em>not</em> attach any reward to the quest. Upstream {@code hasClaimed} returns
 * {@code true} whenever {@code rewards.size() <= 0}, so with no reward {@code canClaimBasically} is always
 * {@code false} and a completed quest is always {@code COMPLETED}, never {@code UNCLAIMED} or
 * {@code REPEATABLE}. That was verified by executing the code before the expectations below were written.
 * The reward-bearing branches ({@code UNCLAIMED} / {@code REPEATABLE}) are therefore not covered here and
 * need a real {@code IReward} implementation to lock.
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
}
