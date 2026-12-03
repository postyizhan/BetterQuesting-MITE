package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link AutoClaimSelector}, the pure part of upstream auto-claiming:
 * candidate collection in {@code QuestCache.updateCache} (QuestCache.java:157-161) and the claim loop in
 * {@code EventHandler.onLivingUpdate} (EventHandler.java:292-305).
 * <p>
 * A quest becomes claimable through {@code setComplete} plus at least one reward, as in
 * {@code QuestInstanceClaimTest}.
 */
class AutoClaimSelectorTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final long TARGET_NOW = 1_700_000_000_000L;

    private static final AutoClaimSelector.AutoClaimFlag QUEST_PROPERTY =
        quest -> quest.getProperty(NativeProps.AUTO_CLAIM);

    private static QuestInstance claimableQuest(boolean autoClaim) {
        QuestInstance quest = new QuestInstance();
        quest.getRewards().add(quest.getRewards().nextID(), new StubReward());
        quest.setProperty(NativeProps.AUTO_CLAIM, autoClaim);
        quest.setComplete(ALICE, 10L);
        return quest;
    }

    @Nested
    class Select {
        @Test
        void keepsOnlyClaimableAutoClaimQuestsInInputOrder() {
            QuestInstance claimableAuto = claimableQuest(true);
            QuestInstance claimableManual = claimableQuest(false);
            QuestInstance incompleteAuto = new QuestInstance();
            incompleteAuto.getRewards().add(incompleteAuto.getRewards().nextID(), new StubReward());
            incompleteAuto.setProperty(NativeProps.AUTO_CLAIM, true);
            List<QuestInstance> input = Arrays.asList(claimableManual, incompleteAuto, claimableAuto);

            List<QuestInstance> selected = AutoClaimSelector.select(input, ALICE, QUEST_PROPERTY);

            assertEquals(List.of(claimableAuto), selected);
            assertSame(claimableAuto, selected.get(0));
        }

        @Test
        void preservesInputOrderOfSeveralMatches() {
            QuestInstance first = claimableQuest(true);
            QuestInstance second = claimableQuest(true);
            QuestInstance third = claimableQuest(true);

            List<QuestInstance> selected = AutoClaimSelector.select(
                Arrays.asList(third, first, second), ALICE, QUEST_PROPERTY);

            assertEquals(Arrays.asList(third, first, second), selected);
        }

        @Test
        void skipsNullElements() {
            QuestInstance claimableAuto = claimableQuest(true);
            QuestInstance claimableManual = claimableQuest(false);

            List<QuestInstance> selected = AutoClaimSelector.select(
                Arrays.asList(null, claimableManual, null, claimableAuto, null), ALICE, QUEST_PROPERTY);

            assertEquals(List.of(claimableAuto), selected);
        }

        @Test
        void nullQuestsYieldsEmptyList() {
            List<QuestInstance> selected = AutoClaimSelector.select(null, ALICE, QUEST_PROPERTY);

            assertNotNull(selected);
            assertTrue(selected.isEmpty());
        }

        @Test
        void nullPlayerYieldsEmptyList() {
            List<QuestInstance> selected = AutoClaimSelector.select(
                List.of(claimableQuest(true)), null, QUEST_PROPERTY);

            assertNotNull(selected);
            assertTrue(selected.isEmpty());
        }

        @Test
        void nullFlagYieldsEmptyList() {
            List<QuestInstance> selected = AutoClaimSelector.select(List.of(claimableQuest(true)), ALICE, null);

            assertNotNull(selected);
            assertTrue(selected.isEmpty());
        }

        @Test
        void emptyCollectionYieldsEmptyList() {
            List<QuestInstance> selected = AutoClaimSelector.select(Collections.emptyList(), ALICE, QUEST_PROPERTY);

            assertNotNull(selected);
            assertTrue(selected.isEmpty());
        }

        @Test
        void flagIsTheOnlyAutoClaimSource() {
            QuestInstance questPropertyOff = claimableQuest(false);

            List<QuestInstance> byProperty = AutoClaimSelector.select(List.of(questPropertyOff), ALICE, QUEST_PROPERTY);
            List<QuestInstance> byInjectedFlag = AutoClaimSelector.select(
                List.of(questPropertyOff), ALICE, candidate -> true);

            assertTrue(byProperty.isEmpty());
            assertEquals(List.of(questPropertyOff), byInjectedFlag);
        }

        @Test
        void selectDoesNotClaim() {
            StubReward reward = new StubReward();
            QuestInstance quest = new QuestInstance();
            quest.getRewards().add(quest.getRewards().nextID(), reward);
            quest.setProperty(NativeProps.AUTO_CLAIM, true);
            quest.setComplete(ALICE, 10L);

            AutoClaimSelector.select(List.of(quest), ALICE, QUEST_PROPERTY);

            assertEquals(0, reward.claims);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void alreadyClaimedQuestIsNotSelected() {
            QuestInstance quest = claimableQuest(true);
            assertTrue(quest.claimRewards(ALICE, new RecordingClaimTarget()));
            assertTrue(quest.hasClaimed(ALICE));

            List<QuestInstance> selected = AutoClaimSelector.select(List.of(quest), ALICE, QUEST_PROPERTY);

            assertTrue(selected.isEmpty());
        }

        @Test
        void questClaimedByAnotherPlayerIsStillSelected() {
            UUID bob = UUID.nameUUIDFromBytes("bob".getBytes());
            QuestInstance quest = claimableQuest(true);
            quest.setComplete(bob, 20L);
            assertTrue(quest.claimRewards(bob, new RecordingClaimTarget()));
            assertTrue(quest.hasClaimed(bob));
            assertFalse(quest.hasClaimed(ALICE));

            List<QuestInstance> selected = AutoClaimSelector.select(List.of(quest), ALICE, QUEST_PROPERTY);

            assertEquals(List.of(quest), selected);
        }
    }

    @Nested
    class ClaimAll {
        @Test
        void claimsEverySelectedQuest() {
            QuestInstance first = claimableQuest(true);
            QuestInstance second = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();

            int claimed = AutoClaimSelector.claimAll(List.of(first, second), ALICE, target);

            assertEquals(2, claimed);
            assertTrue(first.hasClaimed(ALICE));
            assertTrue(second.hasClaimed(ALICE));
            assertEquals(1, ((StubReward) first.getRewards().getValue(0)).claims);
            assertEquals(1, ((StubReward) second.getRewards().getValue(0)).claims);
            assertEquals(TARGET_NOW, first.getCompletionInfo(ALICE).getLong("timestamp"));
            assertEquals(TARGET_NOW, second.getCompletionInfo(ALICE).getLong("timestamp"));
        }

        @Test
        void throwingQuestIsSkippedAndLaterQuestsAreStillClaimed() {
            QuestInstance throwing = claimableQuest(true);
            QuestInstance later = claimableQuest(true);
            StubReward throwingReward = (StubReward) throwing.getRewards().getValue(0);
            StubReward laterReward = (StubReward) later.getRewards().getValue(0);
            RecordingClaimTarget target = new RecordingClaimTarget();
            target.throwOnCall = 1;

            int claimed = AutoClaimSelector.claimAll(List.of(throwing, later), ALICE, target);

            assertEquals(1, claimed);
            assertTrue(later.hasClaimed(ALICE));
            assertEquals(TARGET_NOW, later.getCompletionInfo(ALICE).getLong("timestamp"));
            assertEquals(1, laterReward.claims);
            assertEquals(1, throwingReward.claims);
            assertFalse(throwing.hasClaimed(ALICE));
            assertEquals(10L, throwing.getCompletionInfo(ALICE).getLong("timestamp"));
            assertEquals(2, target.nowCalls);
        }

        @Test
        void throwingQuestBetweenOthersOnlyCostsItself() {
            QuestInstance before = claimableQuest(true);
            QuestInstance throwing = claimableQuest(true);
            QuestInstance after = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();
            target.throwOnCall = 2;

            int claimed = AutoClaimSelector.claimAll(List.of(before, throwing, after), ALICE, target);

            assertEquals(2, claimed);
            assertTrue(before.hasClaimed(ALICE));
            assertFalse(throwing.hasClaimed(ALICE));
            assertTrue(after.hasClaimed(ALICE));
        }

        @Test
        void exceptionFromTheRewardItselfIsAlsoSkipped() {
            QuestInstance throwing = new QuestInstance();
            throwing.getRewards().add(throwing.getRewards().nextID(), new ThrowingReward());
            throwing.setComplete(ALICE, 10L);
            QuestInstance later = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();

            int claimed = AutoClaimSelector.claimAll(List.of(throwing, later), ALICE, target);

            assertEquals(1, claimed);
            assertFalse(throwing.hasClaimed(ALICE));
            assertTrue(later.hasClaimed(ALICE));
        }

        @Test
        void unclaimableQuestIsNotCountedAndDoesNotStopTheRest() {
            QuestInstance alreadyClaimed = claimableQuest(true);
            alreadyClaimed.setClaimed(ALICE, 20L);
            QuestInstance claimable = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();

            int claimed = AutoClaimSelector.claimAll(List.of(alreadyClaimed, claimable), ALICE, target);

            assertEquals(1, claimed);
            assertEquals(0, ((StubReward) alreadyClaimed.getRewards().getValue(0)).claims);
            assertTrue(claimable.hasClaimed(ALICE));
        }

        @Test
        void skippedQuestIsSelectedAgainAfterTheFailure() {
            QuestInstance throwing = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();
            target.throwOnCall = 1;

            assertEquals(0, AutoClaimSelector.claimAll(List.of(throwing), ALICE, target));
            assertEquals(List.of(throwing), AutoClaimSelector.select(List.of(throwing), ALICE, QUEST_PROPERTY));

            assertEquals(1, AutoClaimSelector.claimAll(List.of(throwing), ALICE, target));
            assertEquals(2, ((StubReward) throwing.getRewards().getValue(0)).claims);
            assertTrue(throwing.hasClaimed(ALICE));
        }

        @Test
        void nullSelectedYieldsZero() {
            assertEquals(0, AutoClaimSelector.claimAll(null, ALICE, new RecordingClaimTarget()));
        }

        @Test
        void nullPlayerYieldsZero() {
            QuestInstance quest = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertEquals(0, AutoClaimSelector.claimAll(List.of(quest), null, target));

            assertEquals(0, ((StubReward) quest.getRewards().getValue(0)).claims);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void nullTargetYieldsZero() {
            QuestInstance quest = claimableQuest(true);

            assertEquals(0, AutoClaimSelector.claimAll(List.of(quest), ALICE, null));

            assertEquals(0, ((StubReward) quest.getRewards().getValue(0)).claims);
            assertFalse(quest.hasClaimed(ALICE));
        }

        @Test
        void nullElementsAreSkipped() {
            QuestInstance quest = claimableQuest(true);
            RecordingClaimTarget target = new RecordingClaimTarget();

            int claimed = AutoClaimSelector.claimAll(Arrays.asList(null, quest, null), ALICE, target);

            assertEquals(1, claimed);
            assertTrue(quest.hasClaimed(ALICE));
        }

        @Test
        void emptyListYieldsZero() {
            RecordingClaimTarget target = new RecordingClaimTarget();

            assertEquals(0, AutoClaimSelector.claimAll(Collections.emptyList(), ALICE, target));
            assertEquals(0, target.nowCalls);
        }
    }

    private static final class StubReward implements IReward {
        int claims;
        UUID lastPlayer;
        RewardClaimTarget lastTarget;

        @Override
        public boolean canClaim(UUID playerId) {
            return true;
        }

        @Override
        public boolean claim(UUID playerId, RewardClaimTarget target) {
            claims++;
            lastPlayer = playerId;
            lastTarget = target;
            return true;
        }

        public String getUnlocalisedName() { return "test.autoclaim.reward"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "autoClaim_reward"); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
    }

    private static final class ThrowingReward implements IReward {
        @Override
        public boolean canClaim(UUID playerId) {
            return true;
        }

        @Override
        public boolean claim(UUID playerId, RewardClaimTarget target) {
            throw new IllegalStateException("reward payout failed");
        }

        public String getUnlocalisedName() { return "test.autoclaim.throwing"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "autoClaim_throwing"); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
    }

    /** {@link RewardClaimTarget#nowMillis()} throws on the {@code throwOnCall}-th call (1-based); {@code 0} never throws. */
    private static final class RecordingClaimTarget implements RewardClaimTarget {
        int nowCalls;
        int throwOnCall;

        @Override
        public long nowMillis() {
            nowCalls++;
            if (nowCalls == throwOnCall) throw new IllegalStateException("clock failed");
            return TARGET_NOW;
        }
    }
}
