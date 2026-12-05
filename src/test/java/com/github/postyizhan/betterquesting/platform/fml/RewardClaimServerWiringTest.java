package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck.State;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RewardClaimServerWiringTest {
    private static final String CHANNEL = "betterquesting:claim";
    private static final UUID QUEST = new UUID(0, 11);
    private static final UUID OTHER_QUEST = new UUID(0, 12);
    private static final UUID OWNER = new UUID(0, 21);
    private static final UUID OTHER_PLAYER = new UUID(0, 22);
    private static final byte[] REQUEST = request(QUEST, RewardClaimRequest.NO_CHOICE);

    @TempDir
    Path directory;

    @Test
    void productionReaderIsRegisteredUnderTheClaimChannel() {
        PacketSupplier previous = PacketReader.serverReaders.remove(CHANNEL);
        try {
            RewardClaimServerWiring.registerReader();
            assertNotNull(PacketReader.serverReaders.get(CHANNEL));
        } finally {
            restoreReader(previous);
        }
    }

    @Test
    void registeredReaderPaysTheSenderOnceAndPersistsBeforeGrantingXp() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OWNER, 1);
        world.quest.setComplete(OTHER_PLAYER, 2);
        Target target = new Target(OWNER) {
            @Override
            public boolean grantXp(long xp) {
                assertTrue(exists(world, OWNER, QUEST), "the replay marker must exist before payout");
                return super.grantXp(xp);
            }
        };
        var replies = new ArrayList<RewardClaimResult>();
        PacketSupplier previous = PacketReader.serverReaders.get(CHANNEL);
        try {
            RewardClaimTransportPackets.registerServer((player, bytes) ->
                RewardClaimServerWiring.handle(bytes, OWNER, target, world.quests, world.progress, world.limiter, 1)
                    .flatMap(RewardClaimCodec::decodeResult).ifPresent(replies::add));
            deliver(new byte[0]);
            deliver(RewardClaimCodec.encodeResult(new RewardClaimResult(QUEST, RewardClaimStatus.CLAIMED)));
            deliver(Arrays.copyOf(REQUEST, REQUEST.length + 1));
            deliver(REQUEST);
            deliver(REQUEST);
        } finally {
            restoreReader(previous);
        }
        assertEquals(List.of(new RewardClaimResult(QUEST, RewardClaimStatus.CLAIMED),
            new RewardClaimResult(QUEST, RewardClaimStatus.ALREADY_CLAIMED)), replies);
        assertEquals(List.of(7L), target.grants);
        assertTrue(world.quest.hasClaimed(OWNER));
        assertFalse(world.quest.hasClaimed(OTHER_PLAYER));
        assertFalse(exists(world, OTHER_PLAYER, QUEST));
    }

    @Test
    void reservationSurvivesReloadWithoutSavingTaskProgress() throws IOException {
        var storage = new DirectoryWorldStorage(directory);
        var world = world(storage);
        world.quest.getTasks().add(0, new TaskCheckbox());
        world.quest.setComplete(OWNER, 1);
        var target = new Target(OWNER);
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 1));
        assertFalse(storage.exists(QuestProgressPersistence.pathFor(OWNER)));
        assertEquals(List.of(7L), target.grants);

        var restarted = world(new DirectoryWorldStorage(directory));
        assertFalse(restarted.quest.hasClaimed(OWNER));
        restarted.quest.setComplete(OWNER, 2);
        var newTarget = new Target(OWNER);
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(restarted, REQUEST, OWNER, newTarget, 1));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(restarted, REQUEST, OWNER, newTarget, 1));
        assertEquals(List.of(), newTarget.grants);
    }

    @Test
    void legacyClaimedProgressStillBlocksTheFirstNetworkRequest() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setClaimed(OWNER, 42);
        world.progress.onWorldSave();
        var restarted = world(new DirectoryWorldStorage(directory));
        var target = new Target(OWNER);

        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(restarted, REQUEST, OWNER, target, 1));
        assertEquals(List.of(), target.grants);
        assertFalse(exists(restarted, OWNER, QUEST));
    }

    @Test
    void partialPayoutCannotReissueTheSuccessfulReward() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, xpReward(9));
        world.quest.setComplete(OWNER, 1);
        Target target = new Target(OWNER) {
            @Override
            public boolean grantXp(long xp) {
                return xp != 9 && super.grantXp(xp);
            }
        };

        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, target, 1));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of(7L), target.grants);
    }

    @Test
    void persistenceFailureLeavesCompletionUnchangedAndAllowsALaterRetry() throws IOException {
        Path blockedDirectory = Files.writeString(directory.resolve("QuestClaims"), "not a directory");
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OWNER, 15);
        var target = new Target(OWNER);

        assertEquals(RewardClaimStatus.REJECTED, send(world, REQUEST, OWNER, target, 1));
        assertFalse(world.quest.hasClaimed(OWNER));
        assertEquals(15, world.quest.getCompletionInfo(OWNER).getLong("timestamp"));
        assertEquals(List.of(), target.grants);
        Files.delete(blockedDirectory);
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 21));
        assertEquals(List.of(7L), target.grants);
    }

    @Test
    void targetMustMatchTheSenderEvenWhenTheSenderCanClaim() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OWNER, 1);
        var target = new Target(OTHER_PLAYER);
        assertEquals(RewardClaimStatus.REJECTED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of(), target.grants);
        assertFalse(world.quest.hasClaimed(OWNER));
    }

    @Test
    void completionAndReplayAreScopedToTheSenderAndQuest() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OWNER, 1);
        var owner = new Target(OWNER);
        var other = new Target(OTHER_PLAYER);
        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, send(world, REQUEST, OTHER_PLAYER, other, 1));
        assertEquals(List.of(), other.grants);
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, owner, 1));

        var second = (QuestInstance) world.quests.createNew(OTHER_QUEST);
        second.getRewards().add(0, xpReward(3));
        second.setComplete(OWNER, 1);
        world.quest.setComplete(OTHER_PLAYER, 2);
        assertEquals(RewardClaimStatus.CLAIMED,
            send(world, request(OTHER_QUEST, RewardClaimRequest.NO_CHOICE), OWNER, owner, 1));
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OTHER_PLAYER, other, 21));
        assertEquals(List.of(7L, 3L), owner.grants);
        assertEquals(List.of(7L), other.grants);
    }

    @Test
    void missingDatabaseOrQuestAndUnsupportedChoiceFailClosed() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OWNER, 1);
        var target = new Target(OWNER);
        var missingDatabase = RewardClaimServerWiring.handle(
            REQUEST, OWNER, target, null, world.progress, world.limiter, 1);
        assertEquals(RewardClaimStatus.REJECTED, missingDatabase.flatMap(RewardClaimCodec::decodeResult)
            .orElseThrow().status());
        var missingProgress = RewardClaimServerWiring.handle(
            REQUEST, OWNER, target, world.quests, null, world.limiter, 21);
        assertEquals(RewardClaimStatus.REJECTED, missingProgress.flatMap(RewardClaimCodec::decodeResult)
            .orElseThrow().status());
        assertEquals(RewardClaimStatus.REJECTED,
            send(world, request(OTHER_QUEST, RewardClaimRequest.NO_CHOICE), OWNER, target, 21));
        assertEquals(RewardClaimStatus.REJECTED, send(world, request(QUEST, 0), OWNER, target, 21));
        assertFalse(world.quest.hasClaimed(OWNER));
        assertEquals(List.of(), target.grants);
    }

    @Test
    void unresolvedRewardDoesNotReserveTheClaimOrIssueTheOtherRewards() throws IOException {
        for (IReward reward : List.of(new RewardChoice(), new RewardPlaceholder())) {
            var world = world(new DirectoryWorldStorage(directory));
            world.quest.getRewards().add(1, reward);
            world.quest.setComplete(OWNER, 1);
            var target = new Target(OWNER);
            assertEquals(RewardClaimStatus.NOT_CLAIMABLE, send(world, REQUEST, OWNER, target, 1));
            assertEquals(List.of(), target.grants);
            assertFalse(exists(world, OWNER, QUEST));
        }
    }

    @Test
    void statusCheckReadsDurableClaimsWithoutChangingProgressOrSpendingClaimAttempts() throws IOException {
        var storage = new DirectoryWorldStorage(directory);
        var world = world(storage);
        world.progress.claimPersistence().record(OWNER, QUEST);
        var reloaded = world(storage);
        var checks = new ClaimAttemptLimiter(20, 5, 8);

        assertFalse(reloaded.quest.hasClaimed(OWNER));
        assertEquals(State.CLAIMED, RewardClaimServerWiring.check(reloaded.quests, reloaded.progress,
            checks, OWNER, QUEST, 1));
        assertEquals(State.UNAVAILABLE, RewardClaimServerWiring.check(reloaded.quests, reloaded.progress,
            checks, OWNER, QUEST, 2));
        assertFalse(reloaded.quest.hasClaimed(OWNER));
        assertTrue(reloaded.progress.dirtyPlayersSnapshot().isEmpty());
        assertEquals(State.INCOMPLETE, RewardClaimServerWiring.check(reloaded.quests, reloaded.progress,
            checks, OTHER_PLAYER, QUEST, 1));
        assertFalse(exists(reloaded, OTHER_PLAYER, QUEST));

        reloaded.quest.setComplete(OTHER_PLAYER, 3);
        assertEquals(State.UNCLAIMED, RewardClaimServerWiring.check(reloaded.quests, reloaded.progress,
            checks, OTHER_PLAYER, QUEST, 6));
        assertFalse(exists(reloaded, OTHER_PLAYER, QUEST));
        assertEquals(RewardClaimStatus.CLAIMED, send(reloaded, REQUEST, OTHER_PLAYER, new Target(OTHER_PLAYER), 6));
    }

    @Test
    void statusCheckAlsoUsesAlreadyClaimedProgressFromOlderSaves() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setClaimed(OWNER, 1);
        assertFalse(exists(world, OWNER, QUEST));
        assertEquals(State.CLAIMED, RewardClaimServerWiring.check(world.quests, world.progress,
            new ClaimAttemptLimiter(20, 5, 8), OWNER, QUEST, 2));
    }

    private static World world(DirectoryWorldStorage storage) throws IOException {
        var quests = new QuestDatabase();
        var quest = (QuestInstance) quests.createNew(QUEST);
        quest.getRewards().add(0, xpReward(7));
        var progress = new QuestProgressLifecycle(storage, quests);
        progress.onServerStarted();
        return new World(quests, quest, progress, new ClaimAttemptLimiter(20, 20, 8));
    }

    private static RewardXP xpReward(int amount) {
        var config = new NBTTagCompound();
        config.setInteger("amount", amount);
        var reward = new RewardXP();
        reward.readFromNBT(config);
        return reward;
    }

    private static byte[] request(UUID quest, int choice) {
        return RewardClaimTransportPackets.request(new RewardClaimRequest(quest, choice)).toVanilla().data;
    }

    private static RewardClaimStatus send(World world, byte[] request, UUID sender, Target target, long tick) {
        return RewardClaimServerWiring.handle(request, sender, target, world.quests, world.progress,
            world.limiter, tick).flatMap(RewardClaimCodec::decodeResult).orElseThrow().status();
    }

    private static boolean exists(World world, UUID player, UUID quest) {
        try {
            return world.progress.claimPersistence().exists(player, quest);
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void deliver(byte[] bytes) {
        PacketReader.serverReaders.get(CHANNEL)
            .readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(bytes)))).apply(null);
    }

    private static void restoreReader(PacketSupplier previous) {
        if (previous == null) PacketReader.serverReaders.remove(CHANNEL);
        else PacketReader.serverReaders.put(CHANNEL, previous);
    }

    private record World(QuestDatabase quests, QuestInstance quest, QuestProgressLifecycle progress,
                         ClaimAttemptLimiter limiter) {}

    private static class Target implements RewardClaimTarget {
        private final UUID playerId;
        private final List<Long> grants = new ArrayList<>();

        private Target(UUID playerId) {
            this.playerId = playerId;
        }

        @Override
        public UUID playerId() {
            return playerId;
        }

        @Override
        public boolean grantXp(long xp) {
            grants.add(xp);
            return true;
        }
    }
}
