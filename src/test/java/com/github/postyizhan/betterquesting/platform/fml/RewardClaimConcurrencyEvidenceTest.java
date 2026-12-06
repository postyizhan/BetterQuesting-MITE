package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus.ALREADY_CLAIMED;
import static com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus.CLAIMED;
import static com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus.INTERRUPTED;
import static com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus.PARTIAL_FAILURE;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimDispatcher;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Phase;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence.LoadReport;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence.LoadStatus;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeoutException;
import java.util.function.LongConsumer;
import java.util.stream.Collectors;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.io.TempDir;

/** Concurrency evidence using the production claim and progress stores over a fresh directory per round. */
class RewardClaimConcurrencyEvidenceTest {
    private static final int ROUNDS = 20;
    private static final int SAME_PLAYER_THREADS = 12;
    private static final int TIMEOUT_SECONDS = 10;
    private static final int XP = 7;
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID QUEST = new UUID(0, 17);

    @TempDir Path directory;

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void simultaneousClaimsForOnePlayerPayOnce() throws Exception {
        var world = openWorld(XP);
        world.quest().setComplete(A, 1000);
        world.progress().onWorldSave();
        var issuing = new CountDownLatch(1);
        var finishGrant = new CountDownLatch(1);
        var player = new SavedXpPlayer(A, world.storage()) {
            @Override
            public boolean grantXp(long amount) {
                issuing.countDown();
                try {
                    assertTrue(finishGrant.await(TIMEOUT_SECONDS, SECONDS), "payout was not released");
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(failure);
                }
                return super.grantXp(amount);
            }
        };

        var statuses = claimTogether(world, Collections.nCopies(SAME_PLAYER_THREADS, player), calls -> {
            try {
                assertTrue(issuing.await(TIMEOUT_SECONDS, SECONDS), "no payout reached the target");
                long deadline = System.nanoTime() + SECONDS.toNanos(TIMEOUT_SECONDS);
                // Keep the first payout open until every other caller has returned or is inside the claim.
                while (!calls.stream().allMatch(ClaimCall::returnedOrWaitingInClaim)) {
                    assertTrue(System.nanoTime() < deadline, "not all attempts reached the claim together");
                    Thread.sleep(1);
                }
            } finally {
                finishGrant.countDown();
            }
        });

        var beforeSave = openWorld(XP);
        assertTrue(beforeSave.quest().isComplete(A));
        assertFalse(beforeSave.quest().hasClaimed(A));
        assertEquals(ALREADY_CLAIMED, beforeSave.claim(new SavedXpPlayer(A, beforeSave.storage())));

        world.progress().onWorldSave();
        var reopened = openWorld(XP);
        assertPaidAndSaved(reopened, A);
        assertEquals(Set.of(A), Set.copyOf(reopened.load().loadedPlayers()));
        assertEquals(Map.of(CLAIMED, 1L, ALREADY_CLAIMED, SAME_PLAYER_THREADS - 1L),
            statuses.stream().collect(Collectors.groupingBy(status -> status, Collectors.counting())));
    }

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void twoPlayersClaimTheSameQuestIndependently() throws Exception {
        var world = openWorld(XP);
        world.quest().setComplete(A, 1000);
        world.quest().setComplete(B, 1000);

        assertEquals(List.of(CLAIMED, CLAIMED), claimTogether(world, overlappingPlayers(world, A, B), calls -> {}));

        world.progress().onWorldSave();
        var reopened = openWorld(XP);
        assertEquals(Set.of(A, B), Set.copyOf(reopened.load().loadedPlayers()));
        assertPaidAndSaved(reopened, A);
        assertPaidAndSaved(reopened, B);
    }

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void sharedCompletionPaysOneShareToEachOfThreePlayers() throws Exception {
        var world = openWorld(XP);
        var parties = new PartyManager();
        var party = parties.createNew(0);
        party.setStatus(A, EnumPartyStatus.OWNER);
        party.setStatus(B, EnumPartyStatus.MEMBER);
        party.setStatus(C, EnumPartyStatus.MEMBER);
        party.getProperties().setProperty(PartyInstance.SHARE_REWARDS, true);

        // B and C are online but temporarily unavailable for automatic payout, so they collect it themselves.
        var distribution = new PartyRewardDistribution(world.quests(), world.progress(), null, () -> Map.of(
            A, Optional.of(new SavedXpPlayer(A, world.storage())), B, Optional.empty(), C, Optional.empty()));
        var events = new QuestEventBridge(world.quests(), parties, world.progress(), changes -> {}, () -> 1000,
            distribution);
        ((TaskCheckbox) world.quest().getTasks().getValue(0)).setComplete(A);
        events.onTaskChanged(A, QUEST);

        world.progress().onWorldSave();
        var eligible = openWorld(XP);
        assertPaidAndSaved(eligible, A);
        for (UUID player : List.of(B, C)) {
            assertTrue(eligible.quest().canClaimAll(player), "saved shared eligibility for " + player);
            assertEquals(List.of(), savedXp(eligible.storage(), player));
        }
        assertEquals(List.of(CLAIMED, CLAIMED),
            claimTogether(eligible, overlappingPlayers(eligible, B, C), calls -> {}));

        eligible.progress().onWorldSave();
        var reopened = openWorld(XP);
        assertEquals(Set.of(A, B, C), Set.copyOf(reopened.load().loadedPlayers()));
        long total = 0;
        for (UUID player : List.of(A, B, C)) {
            assertPaidAndSaved(reopened, player);
            assertEquals(ALREADY_CLAIMED, reopened.claim(new SavedXpPlayer(player, reopened.storage())));
            var payments = savedXp(reopened.storage(), player);
            assertEquals(List.of((long) XP), payments, "XP after replay for " + player);
            total += payments.get(0);
        }
        assertEquals(3L * XP, total);
    }

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void interruptedPayoutResumesFromDiskWithoutGivingAnyStepTwice() throws IOException {
        var world = openWorld(XP, 13, 19);
        world.quest().setComplete(A, 1000);
        world.progress().onWorldSave();
        var interrupted = new SavedXpPlayer(A, world.storage()) {
            @Override
            public boolean grantXp(long amount) {
                super.grantXp(amount);
                if (amount == 13) throw new IllegalStateException("injected interruption after saving the second grant");
                return true;
            }
        };
        assertEquals(PARTIAL_FAILURE, world.claim(interrupted));

        var reopened = openWorld(XP, 13, 19);
        assertEquals(Set.of(A), Set.copyOf(reopened.load().loadedPlayers()));
        assertTrue(reopened.quest().isComplete(A));
        assertFalse(reopened.quest().hasClaimed(A));
        var cursor = reopened.progress().claimPersistence().read(A, QUEST);
        assertNotNull(cursor);
        assertEquals(Phase.ISSUING, cursor.phase());
        assertEquals(1, cursor.next());
        assertEquals(List.of(7L, 13L), savedXp(reopened.storage(), A));
        assertEquals(INTERRUPTED, reopened.claim(new SavedXpPlayer(A, reopened.storage())));
        reopened.progress().onWorldSave();

        var finished = openWorld(XP, 13, 19);
        assertTrue(finished.quest().hasClaimed(A));
        assertEquals(Phase.INTERRUPTED, finished.progress().claimPersistence().read(A, QUEST).phase());
        assertEquals(INTERRUPTED, finished.claim(new SavedXpPlayer(A, finished.storage())));
        assertEquals(List.of(7L, 13L, 19L), savedXp(finished.storage(), A));
    }

    private TestWorld openWorld(int... rewards) throws IOException {
        var storage = new DirectoryWorldStorage(directory);
        var quests = new QuestDatabase();
        var quest = (QuestInstance) quests.createNew(QUEST);
        quest.getTasks().add(0, new TaskCheckbox());
        for (int slot = 0; slot < rewards.length; slot++) {
            var reward = new RewardXP();
            reward.levels = false;
            reward.amount = rewards[slot];
            quest.getRewards().add(slot, reward);
        }
        var progress = new QuestProgressLifecycle(storage, quests);
        return new TestWorld(storage, quests, quest, progress, progress.onServerStarted());
    }

    private static void assertPaidAndSaved(TestWorld world, UUID player) throws IOException {
        assertEquals(LoadStatus.LOADED, world.load().status(), () -> world.load().issues().toString());
        assertTrue(world.quest().isComplete(player), "saved completion for " + player);
        assertTrue(world.quest().hasClaimed(player), "saved claim progress for " + player);
        var claim = world.progress().claimPersistence().read(player, QUEST);
        assertNotNull(claim, "saved claim record for " + player);
        assertEquals(Phase.CLAIMED, claim.phase());
        assertEquals(List.of((long) XP), savedXp(world.storage(), player), "saved XP for " + player);
    }

    private static List<SavedXpPlayer> overlappingPlayers(TestWorld world, UUID first, UUID second) {
        // Both beneficiaries must reach the actual grant callback before either can finish its claim.
        var issuing = new CyclicBarrier(2);
        return List.of(first, second).stream().map(player -> new SavedXpPlayer(player, world.storage(), amount -> {
            try {
                issuing.await(TIMEOUT_SECONDS, SECONDS);
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw new AssertionError(failure);
            } catch (BrokenBarrierException | TimeoutException failure) {
                throw new AssertionError("distinct claims did not overlap at payout", failure);
            }
        })).toList();
    }

    private static List<RewardClaimStatus> claimTogether(TestWorld world, List<SavedXpPlayer> players,
                                                         InFlightCheck check) throws Exception {
        var start = new CyclicBarrier(players.size());
        var calls = players.stream().map(player -> {
            var result = new FutureTask<>(() -> {
                start.await(TIMEOUT_SECONDS, SECONDS);
                return world.claim(player);
            });
            var thread = new Thread(result, "claim-evidence-" + player.playerId());
            thread.setDaemon(true);
            return new ClaimCall(thread, result);
        }).toList();
        try {
            for (var call : calls) call.thread().start();
            check.run(calls);
            var results = new RewardClaimStatus[calls.size()];
            for (int index = 0; index < calls.size(); index++) {
                results[index] = calls.get(index).result().get(TIMEOUT_SECONDS, SECONDS);
            }
            return List.of(results);
        } finally {
            for (var call : calls) call.thread().interrupt();
            for (var call : calls) call.thread().join(SECONDS.toMillis(TIMEOUT_SECONDS));
        }
    }

    @FunctionalInterface
    private interface InFlightCheck {
        void run(List<ClaimCall> calls) throws InterruptedException;
    }

    private record ClaimCall(Thread thread, FutureTask<RewardClaimStatus> result) {
        boolean returnedOrWaitingInClaim() {
            if (result.isDone()) return true;
            Thread.State state = thread.getState();
            if (state != Thread.State.WAITING && state != Thread.State.TIMED_WAITING && state != Thread.State.BLOCKED) {
                return false;
            }
            return Arrays.stream(thread.getStackTrace()).anyMatch(frame ->
                frame.getClassName().equals(RewardClaimDispatcher.class.getName())
                    && frame.getMethodName().equals("claimSharedReward"));
        }
    }

    private record TestWorld(DirectoryWorldStorage storage, QuestDatabase quests, QuestInstance quest,
                             QuestProgressLifecycle progress, LoadReport load) {
        RewardClaimStatus claim(SavedXpPlayer target) {
            return RewardClaimDispatcher.claimSharedReward(QUEST, quest, target, progress.claimPersistence(), null);
        }
    }

    private static List<Long> savedXp(DirectoryWorldStorage storage, UUID player) throws IOException {
        return storage.readLines(xpPath(player)).stream().map(Long::parseLong).toList();
    }

    private static String xpPath(UUID player) {
        return "TestPlayerXp/" + player + ".xp";
    }

    /** Headless player boundary. Every XP credit is stored durably and counted from the file. */
    private static class SavedXpPlayer implements RewardClaimTarget {
        private final UUID id;
        private final DirectoryWorldStorage storage;
        private final LongConsumer beforeCredit;

        SavedXpPlayer(UUID id, DirectoryWorldStorage storage) {
            this(id, storage, amount -> {});
        }

        SavedXpPlayer(UUID id, DirectoryWorldStorage storage, LongConsumer beforeCredit) {
            this.id = id;
            this.storage = storage;
            this.beforeCredit = beforeCredit;
        }

        @Override public UUID playerId() { return id; }
        @Override public long nowMillis() { return 2000; }

        @Override
        public boolean grantXp(long amount) {
            beforeCredit.accept(amount);
            synchronized (this) {
                try {
                    storage.appendLine(xpPath(id), Long.toString(amount));
                } catch (IOException failure) {
                    throw new AssertionError("could not save XP for " + id, failure);
                }
            }
            return true;
        }
    }
}
