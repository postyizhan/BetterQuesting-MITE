package com.github.postyizhan.betterquesting.network.claim;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimDispatcher.QuestLookup;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks the gate order of {@link RewardClaimDispatcher#dispatch}: status, quest id, claim state
 * and the number of reward / target calls for every branch.
 */
class RewardClaimDispatcherTest {
    private static final UUID QUEST_ID = UUID.nameUUIDFromBytes("quest".getBytes(StandardCharsets.UTF_8));
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes(StandardCharsets.UTF_8));
    private static final int NO_CHOICE = RewardClaimRequest.NO_CHOICE;

    private static QuestInstance completedQuest(IReward... rewards) {
        QuestInstance quest = new QuestInstance();
        for (IReward reward : rewards) {
            quest.getRewards().add(quest.getRewards().nextID(), reward);
        }
        quest.setComplete(ALICE, 10L);
        return quest;
    }

    private static RewardClaimResult dispatch(RewardClaimRequest request, UUID playerId, QuestLookup lookup,
                                              RewardClaimTarget target) {
        return RewardClaimDispatcher.dispatch(request, playerId, lookup, target);
    }

    @Nested
    class Claimed {
        @Test
        void claimableQuestWithSuccessfulRewardIsClaimed() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.CLAIMED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(1, reward.claims);
            assertEquals(ALICE, reward.lastPlayer);
            assertSame(target, reward.lastTarget);
            assertEquals(1, target.totalCalls());
            assertEquals(1, target.nowCalls);
        }

        @Test
        void choiceIndexIsForwardedButNotInterpreted() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, 3), ALICE, new CountingLookup(quest), new RecordingTarget());

            assertEquals(RewardClaimStatus.CLAIMED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(1, reward.claims);
        }
    }

    @Nested
    class AlreadyClaimed {
        @Test
        void setClaimedQuestIsRefusedWithoutAnyClaimCall() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            quest.setClaimed(ALICE, 20L);
            RecordingTarget target = new RecordingTarget();

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.ALREADY_CLAIMED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
            assertTrue(quest.hasClaimed(ALICE));
        }

        @Test
        void alreadyClaimedWinsOverNotClaimable() {
            StubReward reward = new StubReward();
            reward.canClaimResult = false;
            QuestInstance quest = completedQuest(reward);
            quest.setClaimed(ALICE, 20L);
            RecordingTarget target = new RecordingTarget();

            assertFalse(quest.canClaimAll(ALICE));

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.ALREADY_CLAIMED, result.status());
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
        }

        @Test
        void secondDispatchAfterASuccessfulClaimReportsAlreadyClaimed() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            RewardClaimRequest request = new RewardClaimRequest(QUEST_ID, NO_CHOICE);

            assertEquals(RewardClaimStatus.CLAIMED, dispatch(request, ALICE, new CountingLookup(quest), target).status());
            RewardClaimResult second = dispatch(request, ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.ALREADY_CLAIMED, second.status());
            assertEquals(QUEST_ID, second.questId());
            assertEquals(1, reward.claims);
            assertEquals(1, target.totalCalls());
        }
    }

    @Nested
    class NotClaimable {
        @Test
        void rewardRefusingCanClaimBlocksWithoutClaimCalls() {
            StubReward reward = new StubReward();
            reward.canClaimResult = false;
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.NOT_CLAIMABLE, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void incompleteQuestIsNotClaimable() {
            StubReward reward = new StubReward();
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), reward);
            RecordingTarget target = new RecordingTarget();

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.NOT_CLAIMABLE, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
        }

        @Test
        void questWithoutRewardsReportsAlreadyClaimedBecauseHasClaimedIsAlwaysTrue() {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);
            RecordingTarget target = new RecordingTarget();

            assertTrue(quest.hasClaimed(ALICE));
            assertFalse(quest.canClaimAll(ALICE));

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.ALREADY_CLAIMED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, target.totalCalls());
        }

        @Test
        void otherPlayerWhoDidNotCompleteIsNotClaimable() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            UUID bob = UUID.nameUUIDFromBytes("bob".getBytes(StandardCharsets.UTF_8));
            RecordingTarget target = new RecordingTarget();

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), bob, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.NOT_CLAIMABLE, result.status());
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
            assertFalse(quest.hasClaimed(bob));
        }
    }

    @Nested
    class PartialFailure {
        @Test
        void secondRewardFailingLeavesTheQuestUnclaimed() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            second.claimResult = false;
            QuestInstance quest = completedQuest(first, second);
            RecordingTarget target = new RecordingTarget();

            assertTrue(quest.canClaimAll(ALICE));

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.PARTIAL_FAILURE, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(1, first.claims);
            assertEquals(1, second.claims);
            assertFalse(quest.hasClaimed(ALICE));
            assertEquals(0, target.nowCalls);
        }

        @Test
        void retryAfterPartialFailureCanStillSucceed() {
            StubReward first = new StubReward();
            StubReward second = new StubReward();
            second.claimResult = false;
            QuestInstance quest = completedQuest(first, second);
            RecordingTarget target = new RecordingTarget();
            RewardClaimRequest request = new RewardClaimRequest(QUEST_ID, NO_CHOICE);

            assertEquals(RewardClaimStatus.PARTIAL_FAILURE, dispatch(request, ALICE, new CountingLookup(quest), target).status());

            second.claimResult = true;
            RewardClaimResult retry = dispatch(request, ALICE, new CountingLookup(quest), target);

            assertEquals(RewardClaimStatus.CLAIMED, retry.status());
            assertEquals(QUEST_ID, retry.questId());
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(2, first.claims);
            assertEquals(2, second.claims);
            assertEquals(1, target.nowCalls);
        }
    }

    @Nested
    class Rejected {
        @Test
        void unknownQuestIdIsRejectedWithoutTouchingTheTarget() {
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(null);

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, lookup, target);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(1, lookup.calls);
            assertEquals(QUEST_ID, lookup.lastQuestId);
            assertEquals(0, target.totalCalls());
        }

        @Test
        void throwingLookupIsRejectedWithoutTouchingTheTarget() {
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(null);
            lookup.failure = new IllegalStateException("storage is reloading");

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, lookup, target);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(1, lookup.calls);
            assertEquals(0, target.totalCalls());
        }

        @Test
        void nullPlayerIdIsRejectedBeforeTheLookupRuns() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), null, lookup, target);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, lookup.calls);
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void nullLookupIsRejectedWithoutTouchingTheTarget() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, null, target);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
        }

        @Test
        void nullTargetIsRejectedWithoutClaiming() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            CountingLookup lookup = new CountingLookup(quest);

            RewardClaimResult result = dispatch(new RewardClaimRequest(QUEST_ID, NO_CHOICE), ALICE, lookup, null);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertEquals(0, lookup.calls);
            assertEquals(0, reward.claims);
            assertFalse(quest.hasClaimed(ALICE));
        }
    }

    @Nested
    class NullRequest {
        @Test
        void nullRequestIsRejectedWithTheZeroUuid() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);

            RewardClaimResult result = dispatch(null, ALICE, lookup, target);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(new UUID(0L, 0L), result.questId());
            assertEquals(RewardClaimDispatcher.NO_QUEST_UUID, result.questId());
            assertEquals(0, lookup.calls);
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
        }

        @Test
        void nullRequestWinsOverEveryOtherNullArgument() {
            RewardClaimResult result = dispatch(null, null, null, null);

            assertEquals(RewardClaimStatus.REJECTED, result.status());
            assertEquals(new UUID(0L, 0L), result.questId());
        }
    }

    private static final class StubReward implements IReward {
        boolean canClaimResult = true;
        boolean claimResult = true;
        int claims;
        UUID lastPlayer;
        RewardClaimTarget lastTarget;

        @Override
        public boolean canClaim(UUID playerId) {
            return canClaimResult;
        }

        @Override
        public boolean claim(UUID playerId, RewardClaimTarget target) {
            claims++;
            lastPlayer = playerId;
            lastTarget = target;
            return claimResult;
        }

        public String getUnlocalisedName() { return "test.dispatcher.reward"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "dispatcher_reward"); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
    }

    private static final class CountingLookup implements QuestLookup {
        private final QuestInstance quest;
        RuntimeException failure;
        int calls;
        UUID lastQuestId;

        CountingLookup(QuestInstance quest) {
            this.quest = quest;
        }

        @Override
        public QuestInstance find(UUID questId) {
            calls++;
            lastQuestId = questId;
            if (failure != null) throw failure;
            return quest;
        }
    }

    private static final class RecordingTarget implements RewardClaimTarget {
        int nowCalls;
        int giveItemCalls;
        int grantXpCalls;
        int runCommandCalls;
        int setScoreCalls;
        int completeQuestCalls;

        int totalCalls() {
            return nowCalls + giveItemCalls + grantXpCalls + runCommandCalls + setScoreCalls + completeQuestCalls;
        }

        @Override
        public UUID playerId() { return ALICE; }

        @Override
        public long nowMillis() {
            nowCalls++;
            return 1_700_000_000_000L;
        }

        @Override
        public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) {
            giveItemCalls++;
            return true;
        }

        @Override
        public boolean grantXp(long xp) {
            grantXpCalls++;
            return true;
        }

        @Override
        public boolean runCommand(String command, boolean asPlayer) {
            runCommandCalls++;
            return true;
        }

        @Override
        public boolean setScore(String scoreName, int value, boolean relative) {
            setScoreCalls++;
            return true;
        }

        @Override
        public boolean completeQuest(UUID questId, long timestamp) {
            completeQuestCalls++;
            return true;
        }
    }
}
