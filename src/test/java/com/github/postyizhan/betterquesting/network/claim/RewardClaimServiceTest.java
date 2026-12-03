package com.github.postyizhan.betterquesting.network.claim;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimDispatcher.QuestLookup;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks the step order of {@link RewardClaimService#handle} with the real codec, the real
 * {@link ClaimAttemptLimiter} and a real {@link QuestInstance}: which frames are answered, which
 * are dropped, and what each path touches.
 */
class RewardClaimServiceTest {
    private static final UUID QUEST_ID = UUID.nameUUIDFromBytes("quest".getBytes(StandardCharsets.UTF_8));
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes(StandardCharsets.UTF_8));
    private static final int NO_CHOICE = RewardClaimRequest.NO_CHOICE;
    private static final int WINDOW_TICKS = 10;
    private static final int MAX_ATTEMPTS_PER_WINDOW = 1;

    private static QuestInstance completedQuest(IReward... rewards) {
        QuestInstance quest = new QuestInstance();
        for (IReward reward : rewards) {
            quest.getRewards().add(quest.getRewards().nextID(), reward);
        }
        quest.setComplete(ALICE, 10L);
        return quest;
    }

    private static byte[] validFrame() {
        return RewardClaimCodec.encodeRequest(new RewardClaimRequest(QUEST_ID, NO_CHOICE));
    }

    private static RewardClaimResult decode(Optional<byte[]> reply) {
        assertTrue(reply.isPresent(), "expected a reply frame");
        Optional<RewardClaimResult> result = RewardClaimCodec.decodeResult(reply.get());
        assertTrue(result.isPresent(), "reply must decode as a result frame");
        return result.get();
    }

    /** Mutable tick source: {@code tick[0]} is what the service reads as the current tick. */
    private static final class TickSource implements LongSupplier {
        final long[] tick = {0L};
        int calls;

        @Override
        public long getAsLong() {
            calls++;
            return tick[0];
        }
    }

    @Nested
    class Claimed {
        @Test
        void validFrameForAClaimableQuestIsClaimed() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);

            Optional<byte[]> reply = service.handle(ALICE, validFrame());

            RewardClaimResult result = decode(reply);
            assertEquals(RewardClaimStatus.CLAIMED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(1, reward.claims);
            assertEquals(ALICE, reward.lastPlayer);
            assertSame(target, reward.lastTarget);
            assertEquals(1, target.totalCalls());
            assertEquals(1, lookup.calls);
            assertEquals(QUEST_ID, lookup.lastQuestId);
            assertEquals(1, clock.calls);
        }

        @Test
        void replyIsExactlyOneEncodedResultFrame() {
            QuestInstance quest = completedQuest(new StubReward());
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW),
                    new CountingLookup(quest), new RecordingTarget(), new TickSource());

            Optional<byte[]> reply = service.handle(ALICE, validFrame());

            assertTrue(reply.isPresent());
            assertEquals(RewardClaimCodec.MAX_ENCODED_RESULT_BYTES, reply.get().length);
            assertArrayEquals(
                    RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST_ID, RewardClaimStatus.CLAIMED)),
                    reply.get());
        }
    }

    @Nested
    class RateLimited {
        @Test
        void secondIdenticalFrameInTheSameTickIsRejectedWithoutTouchingTheTarget() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);
            byte[] frame = validFrame();

            RewardClaimResult first = decode(service.handle(ALICE, frame));
            RewardClaimResult second = decode(service.handle(ALICE, frame));

            assertEquals(RewardClaimStatus.CLAIMED, first.status());
            assertEquals(QUEST_ID, first.questId());
            assertEquals(RewardClaimStatus.REJECTED, second.status());
            assertEquals(QUEST_ID, second.questId());
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(1, reward.claims);
            assertEquals(1, target.totalCalls());
            assertEquals(1, lookup.calls);
            assertEquals(2, clock.calls);
        }

        @Test
        void throttledReplyIsTheEncodedRejectedResult() {
            QuestInstance quest = completedQuest(new StubReward());
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW),
                    new CountingLookup(quest), new RecordingTarget(), new TickSource());
            byte[] frame = validFrame();
            service.handle(ALICE, frame);

            Optional<byte[]> reply = service.handle(ALICE, frame);

            assertTrue(reply.isPresent());
            assertArrayEquals(
                    RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST_ID, RewardClaimStatus.REJECTED)),
                    reply.get());
        }
    }

    @Nested
    class MalformedFrame {
        @Test
        void nullFrameIsDroppedWithoutBookkeeping() {
            QuestInstance quest = completedQuest(new StubReward());
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);

            Optional<byte[]> reply = service.handle(ALICE, null);

            assertFalse(reply.isPresent());
            assertDroppedWithoutBookkeeping(service, quest, lookup, target, clock);
        }

        @Test
        void emptyFrameIsDroppedWithoutBookkeeping() {
            QuestInstance quest = completedQuest(new StubReward());
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);

            Optional<byte[]> reply = service.handle(ALICE, new byte[0]);

            assertFalse(reply.isPresent());
            assertDroppedWithoutBookkeeping(service, quest, lookup, target, clock);
        }

        @Test
        void frameWithCorruptedMagicIsDroppedWithoutBookkeeping() {
            QuestInstance quest = completedQuest(new StubReward());
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);
            byte[] frame = validFrame();
            frame[0] ^= (byte) 0xFF;

            Optional<byte[]> reply = service.handle(ALICE, frame);

            assertFalse(reply.isPresent());
            assertDroppedWithoutBookkeeping(service, quest, lookup, target, clock);
        }

        @Test
        void resultShapedFrameIsDroppedWithoutBookkeeping() {
            QuestInstance quest = completedQuest(new StubReward());
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);

            Optional<byte[]> reply = service.handle(ALICE,
                    RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST_ID, RewardClaimStatus.CLAIMED)));

            assertFalse(reply.isPresent());
            assertDroppedWithoutBookkeeping(service, quest, lookup, target, clock);
        }

        @Test
        void frameWithFlippedDirectionByteIsDroppedWithoutBookkeeping() {
            QuestInstance quest = completedQuest(new StubReward());
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);
            byte[] frame = validFrame();
            frame[6] = (byte) 1;

            Optional<byte[]> reply = service.handle(ALICE, frame);

            assertFalse(reply.isPresent());
            assertDroppedWithoutBookkeeping(service, quest, lookup, target, clock);
        }

        /**
         * With {@code maxAttemptsPerWindow == 1} a dropped frame that had been counted would use
         * up the player's only attempt, so a following valid frame could only come back as
         * {@code CLAIMED} when the dropped frame left no trace.
         */
        private void assertDroppedWithoutBookkeeping(RewardClaimService service, QuestInstance quest,
                                                    CountingLookup lookup, RecordingTarget target, TickSource clock) {
            assertEquals(0, clock.calls);
            assertEquals(0, lookup.calls);
            assertEquals(0, target.totalCalls());
            assertFalse(quest.hasClaimed(ALICE));

            RewardClaimResult result = decode(service.handle(ALICE, validFrame()));

            assertEquals(RewardClaimStatus.CLAIMED, result.status());
            assertEquals(QUEST_ID, result.questId());
            assertTrue(quest.hasClaimed(ALICE));
            assertEquals(1, lookup.calls);
            assertEquals(1, target.totalCalls());
            assertEquals(1, clock.calls);
        }
    }

    @Nested
    class NullPlayer {
        @Test
        void nullPlayerIsDroppedWithoutBookkeeping() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);

            Optional<byte[]> reply = service.handle(null, validFrame());

            assertFalse(reply.isPresent());
            assertEquals(0, clock.calls);
            assertEquals(0, lookup.calls);
            assertEquals(0, reward.claims);
            assertEquals(0, target.totalCalls());
            assertFalse(quest.hasClaimed(ALICE));

            RewardClaimResult result = decode(service.handle(ALICE, validFrame()));

            assertEquals(RewardClaimStatus.CLAIMED, result.status());
            assertEquals(1, lookup.calls);
            assertEquals(1, target.totalCalls());
            assertEquals(1, clock.calls);
        }

        @Test
        void nullPlayerWinsOverAMalformedFrame() {
            QuestInstance quest = completedQuest(new StubReward());
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW),
                    lookup, new RecordingTarget(), clock);

            assertFalse(service.handle(null, new byte[0]).isPresent());

            assertEquals(0, clock.calls);
            assertEquals(0, lookup.calls);
        }
    }

    @Nested
    class Clock {
        @Test
        void sameFrameIsAdmittedAgainOnceTheInjectedTickHasPassedTheWindow() {
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);
            byte[] frame = validFrame();

            clock.tick[0] = 0L;
            RewardClaimResult first = decode(service.handle(ALICE, frame));
            clock.tick[0] = 9L;
            RewardClaimResult insideWindow = decode(service.handle(ALICE, frame));
            clock.tick[0] = 10L;
            RewardClaimResult atWindowEnd = decode(service.handle(ALICE, frame));

            assertEquals(RewardClaimStatus.CLAIMED, first.status());
            assertEquals(QUEST_ID, first.questId());
            assertEquals(RewardClaimStatus.REJECTED, insideWindow.status());
            assertEquals(QUEST_ID, insideWindow.questId());
            assertEquals(RewardClaimStatus.ALREADY_CLAIMED, atWindowEnd.status());
            assertEquals(QUEST_ID, atWindowEnd.questId());
            assertEquals(3, clock.calls);
            assertEquals(2, lookup.calls);
            assertEquals(1, reward.claims);
            assertEquals(1, target.totalCalls());
        }

        @Test
        void perPlayerBudgetReturnsWithTheWindow() {
            UUID otherQuestId = UUID.nameUUIDFromBytes("other quest".getBytes(StandardCharsets.UTF_8));
            StubReward reward = new StubReward();
            QuestInstance quest = completedQuest(reward);
            RecordingTarget target = new RecordingTarget();
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            RewardClaimService service = new RewardClaimService(
                    new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW), lookup, target, clock);
            byte[] firstFrame = validFrame();
            byte[] secondFrame = RewardClaimCodec.encodeRequest(new RewardClaimRequest(otherQuestId, NO_CHOICE));

            clock.tick[0] = 0L;
            RewardClaimResult first = decode(service.handle(ALICE, firstFrame));
            clock.tick[0] = 9L;
            RewardClaimResult capped = decode(service.handle(ALICE, secondFrame));
            clock.tick[0] = 10L;
            RewardClaimResult afterWindow = decode(service.handle(ALICE, secondFrame));

            assertEquals(RewardClaimStatus.CLAIMED, first.status());
            assertEquals(QUEST_ID, first.questId());
            assertEquals(RewardClaimStatus.REJECTED, capped.status());
            assertEquals(otherQuestId, capped.questId());
            assertEquals(RewardClaimStatus.ALREADY_CLAIMED, afterWindow.status());
            assertEquals(otherQuestId, afterWindow.questId());
            assertEquals(3, clock.calls);
            assertEquals(2, lookup.calls);
            assertEquals(1, reward.claims);
            assertEquals(1, target.totalCalls());
        }

        @Test
        void everyAttemptIsPricedAgainstTheTickAtCallTime() {
            QuestInstance quest = completedQuest(new StubReward());
            CountingLookup lookup = new CountingLookup(quest);
            TickSource clock = new TickSource();
            ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW);
            RewardClaimService service = new RewardClaimService(limiter, lookup, new RecordingTarget(), clock);

            assertFalse(service.handle(ALICE, new byte[0]).isPresent());
            assertEquals(0, limiter.trackedPlayers());
            service.handle(ALICE, validFrame());
            assertEquals(1, limiter.trackedPlayers());
        }
    }

    @Nested
    class Constructor {
        @Test
        void nullLimiterIsRejected() {
            QuestInstance quest = completedQuest(new StubReward());

            NullPointerException failure = assertThrows(NullPointerException.class,
                    () -> new RewardClaimService(null, new CountingLookup(quest), new RecordingTarget(), new TickSource()));

            assertEquals("limiter", failure.getMessage());
        }

        @Test
        void nullLookupIsRejected() {
            NullPointerException failure = assertThrows(NullPointerException.class,
                    () -> new RewardClaimService(new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW),
                            null, new RecordingTarget(), new TickSource()));

            assertEquals("lookup", failure.getMessage());
        }

        @Test
        void nullTargetIsRejected() {
            QuestInstance quest = completedQuest(new StubReward());

            NullPointerException failure = assertThrows(NullPointerException.class,
                    () -> new RewardClaimService(new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW),
                            new CountingLookup(quest), null, new TickSource()));

            assertEquals("target", failure.getMessage());
        }

        @Test
        void nullClockIsRejected() {
            QuestInstance quest = completedQuest(new StubReward());

            NullPointerException failure = assertThrows(NullPointerException.class,
                    () -> new RewardClaimService(new ClaimAttemptLimiter(4, WINDOW_TICKS, MAX_ATTEMPTS_PER_WINDOW),
                            new CountingLookup(quest), new RecordingTarget(), null));

            assertEquals("clock", failure.getMessage());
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

        public String getUnlocalisedName() { return "test.service.reward"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "service_reward"); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
    }

    private static final class CountingLookup implements QuestLookup {
        private final QuestInstance quest;
        int calls;
        UUID lastQuestId;

        CountingLookup(QuestInstance quest) {
            this.quest = quest;
        }

        @Override
        public QuestInstance find(UUID questId) {
            calls++;
            lastQuestId = questId;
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
