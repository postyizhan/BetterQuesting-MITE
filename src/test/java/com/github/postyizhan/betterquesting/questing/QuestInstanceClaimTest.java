package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestInstance#canClaimAll(UUID)} to upstream
 * {@code betterquesting.questing.QuestInstance.canClaim(EntityPlayer, boolean)} (QuestInstance.java:243-253) and
 * {@link QuestInstance#claimRewards(UUID, RewardClaimTarget)} as the claim-side counterpart of upstream
 * {@code betterquesting.questing.QuestInstance.claimReward(EntityPlayer, boolean)} (QuestInstance.java:256-293).
 * <p>
 * A quest becomes claimable through {@code setComplete} plus at least one reward: the default
 * {@code REPEAT_TIME == -1} makes {@code canSubmit} {@code false} regardless of the task list, so no task is
 * needed for {@code canClaimBasically} to hold.
 */
class QuestInstanceClaimTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final long TARGET_NOW = 1_700_000_000_000L;

    private static QuestInstance completedQuest(IReward... rewards) {
        QuestInstance quest = new QuestInstance();
        for (IReward reward : rewards) {
            quest.getRewards().add(quest.getRewards().nextID(), reward);
        }
        quest.setComplete(ALICE, 10L);
        return quest;
    }

    @Nested
    class NoRewards {
        @Test
        void canClaimAllIsFalseAndNothingIsCalled() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertEquals(0, quest.getRewards().size());
            assertTrue(quest.hasClaimed(ALICE));
            assertFalse(quest.canClaimBasically(ALICE));
            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));
            assertEquals(0, target.nowCalls);
            assertFalse(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
        }

        @Test
        void nullUuidIsNotClaimable() {
            QuestInstance quest = completedQuest(new StubReward());

            assertFalse(quest.canClaimAll(null));
            assertFalse(quest.claimRewards(null, new RecordingClaimTarget()));
        }
    }

    @Nested
    class Claimable {
        @Test
        void claimRewardsHandsOutEverythingAndMarksClaimed() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            QuestInstance quest = completedQuest(first, second);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertEquals(2, quest.getRewards().size());
            assertFalse(quest.canSubmit(ALICE));
            assertTrue(quest.canClaimBasically(ALICE));
            assertTrue(quest.canClaimAll(ALICE));

            assertTrue(quest.claimRewards(ALICE, target));

            assertEquals(1, first.claims);
            assertEquals(1, second.claims);
            assertEquals(ALICE, first.lastPlayer);
            assertEquals(ALICE, second.lastPlayer);
            assertSame(target, first.lastTarget);
            assertSame(target, second.lastTarget);
            assertTrue(quest.hasClaimed(ALICE));
            assertTrue(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
            assertEquals(TARGET_NOW, quest.getCompletionInfo(ALICE).getLong("timestamp"));
            assertEquals(1, target.nowCalls);
        }

        @Test
        void canClaimAllDoesNotClaim() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertTrue(quest.canClaimAll(ALICE));

            assertEquals(0, reward.claims);
            assertFalse(quest.hasClaimed(ALICE));
            assertEquals(0, target.nowCalls);
        }

        @Test
        void secondClaimAfterSuccessIsRefusedWithoutNewCalls() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertTrue(quest.claimRewards(ALICE, target));
            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(1, reward.claims);
            assertEquals(1, target.nowCalls);
        }

        @Test
        void incompleteQuestIsRefusedWithoutCalls() {
            StubReward reward = new StubReward();
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), reward);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertFalse(quest.isComplete(ALICE));
            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(0, reward.claims);
            assertEquals(0, target.nowCalls);
        }
    }

    @Nested
    class RewardRefuses {
        @Test
        void rewardCanClaimFalseBlocksEverything() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            second.canClaimResult = false;
            QuestInstance quest = completedQuest(first, second);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertTrue(quest.canClaimBasically(ALICE));
            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(0, first.claims);
            assertEquals(0, second.claims);
            assertEquals(0, target.nowCalls);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void firstRewardCanClaimFalseAlsoBlocks() {
            StubReward first = new StubReward();
            first.canClaimResult = false;
            StubReward second = new StubReward();
            QuestInstance quest = completedQuest(first, second);

            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, new RecordingClaimTarget()));

            assertEquals(0, first.claims);
            assertEquals(0, second.claims);
        }
    }

    @Nested
    class PartialFailure {
        @Test
        void laterFailureDoesNotStopEarlierPayoutAndQuestStaysUnclaimed() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            second.claimResult = false;
            QuestInstance quest = completedQuest(first, second);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertTrue(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(1, first.claims);
            assertEquals(1, second.claims);
            assertFalse(quest.hasClaimed(ALICE));
            assertFalse(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
            assertEquals(10L, quest.getCompletionInfo(ALICE).getLong("timestamp"));
            assertEquals(0, target.nowCalls);
        }

        @Test
        void earlierFailureDoesNotStopLaterPayout() {
            StubReward first = new StubReward();
            first.claimResult = false;
            StubReward second = new StubReward();
            QuestInstance quest = completedQuest(first, second);

            assertFalse(quest.claimRewards(ALICE, new RecordingClaimTarget()));

            assertEquals(1, first.claims);
            assertEquals(1, second.claims);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void allFailingStillCallsEveryReward() {
            StubReward first = new StubReward();
            first.claimResult = false;
            StubReward second = new StubReward();
            second.claimResult = false;
            QuestInstance quest = completedQuest(first, second);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(1, first.claims);
            assertEquals(1, second.claims);
            assertEquals(0, target.nowCalls);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void retryAfterPartialFailureCallsEveryRewardAgain() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            second.claimResult = false;
            QuestInstance quest = completedQuest(first, second);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertFalse(quest.claimRewards(ALICE, target));

            second.claimResult = true;
            assertTrue(quest.canClaimAll(ALICE));
            assertTrue(quest.claimRewards(ALICE, target));

            assertEquals(2, first.claims);
            assertEquals(2, second.claims);
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(TARGET_NOW, quest.getCompletionInfo(ALICE).getLong("timestamp"));
            assertEquals(1, target.nowCalls);
        }
    }

    @Nested
    class AlreadyClaimed {
        @Test
        void claimedEntryIsRefusedWithoutNewCalls() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            QuestInstance quest = completedQuest(first, second);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertTrue(quest.claimRewards(ALICE, target));
            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(1, first.claims);
            assertEquals(1, second.claims);
            assertEquals(1, target.nowCalls);
        }

        @Test
        void setClaimedDirectlyAlsoRefuses() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            quest.setClaimed(ALICE, 20L);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertTrue(quest.hasClaimed(ALICE));
            assertFalse(quest.canClaimAll(ALICE));
            assertFalse(quest.claimRewards(ALICE, target));

            assertEquals(0, reward.claims);
            assertEquals(0, target.nowCalls);
            assertEquals(20L, quest.getCompletionInfo(ALICE).getLong("timestamp"));
        }
    }

    @Nested
    class NullArguments {
        @Test
        void nullPlayerIsRefused() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertFalse(quest.claimRewards(null, target));

            assertEquals(0, reward.claims);
            assertEquals(0, target.nowCalls);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void nullTargetIsRefused() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);

            assertFalse(quest.claimRewards(ALICE, null));

            assertEquals(0, reward.claims);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void bothNullIsRefused() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);

            assertFalse(quest.claimRewards(null, null));

            assertEquals(0, reward.claims);
        }
    }

    @Test
    void rewardsAreClaimedInStorageOrder() {
        List<String> order = new ArrayList<>();
        QuestInstance quest = completedQuest(
                new StubReward(order, "a"), new StubReward(order, "b"), new StubReward(order, "c"));

        assertTrue(quest.claimRewards(ALICE, new RecordingClaimTarget()));

        assertEquals(List.of("a", "b", "c"), order);
    }

    @Test
    void claimStateIsPerPlayer() {
        StubReward reward = new StubReward();
        QuestInstance quest = completedQuest(reward);
        UUID bob = UUID.nameUUIDFromBytes("bob".getBytes());
        RecordingClaimTarget target = new RecordingClaimTarget();

        assertFalse(quest.claimRewards(bob, target));

        assertEquals(0, reward.claims);
        assertFalse(quest.hasClaimed(bob));
        assertTrue(quest.canClaimAll(ALICE));
    }

    private static final class StubReward implements IReward {
        private final List<String> order;
        private final String name;
        boolean canClaimResult = true;
        boolean claimResult = true;
        int claims;
        UUID lastPlayer;
        RewardClaimTarget lastTarget;

        StubReward() {
            this(null, null);
        }

        StubReward(List<String> order, String name) {
            this.order = order;
            this.name = name;
        }

        @Override
        public boolean canClaim(UUID playerId) {
            return canClaimResult;
        }

        @Override
        public boolean claim(UUID playerId, RewardClaimTarget target) {
            claims++;
            lastPlayer = playerId;
            lastTarget = target;
            if (order != null) order.add(name);
            return claimResult;
        }

        public String getUnlocalisedName() { return "test.claim.reward"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "claim_reward"); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
    }

    private static final class RecordingClaimTarget implements RewardClaimTarget {
        int nowCalls;

        @Override
        public long nowMillis() {
            nowCalls++;
            return TARGET_NOW;
        }
    }
}
