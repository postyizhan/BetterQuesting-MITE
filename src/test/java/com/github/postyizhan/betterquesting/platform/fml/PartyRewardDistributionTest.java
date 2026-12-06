package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck.State;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockBreak;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockPosition;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockSample;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Phase;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PartyRewardDistributionTest {
    private static final UUID OWNER = new UUID(0, 1);
    private static final UUID TEAMMATE = new UUID(0, 2);
    private static final UUID OFFLINE = new UUID(0, 3);
    private static final UUID LOCKED = new UUID(0, 4);
    private static final UUID QUEST = new UUID(0, 17);
    private static final UUID PREREQUISITE = new UUID(0, 18);

    @TempDir Path directory;
    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final ClaimAttemptLimiter limiter = new ClaimAttemptLimiter(40, 20, 8);
    private final Map<UUID, Optional<RewardClaimTarget>> online = new HashMap<>();
    private final Player owner = new Player(OWNER);
    private final Player teammate = new Player(TEAMMATE);
    private final Player locked = new Player(LOCKED);
    private QuestProgressLifecycle progress;
    private QuestInstance quest;
    private IParty party;
    private QuestEventBridge events;

    @BeforeEach
    void setUp() throws IOException {
        quest = (QuestInstance) quests.createNew(QUEST);
        var breakTask = new TaskBlockBreak();
        var block = new BlockTypeSpec();
        block.blockId = "minecraft:dirt";
        block.amount = 1;
        breakTask.blockTypes.clear();
        breakTask.blockTypes.add(block);
        quest.getTasks().add(0, breakTask);
        var xp = new RewardXP();
        xp.amount = 7;
        xp.levels = false;
        quest.getRewards().add(0, xp);

        party = parties.createNew(0);
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        party.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
        party.setStatus(OFFLINE, EnumPartyStatus.MEMBER);
        party.setStatus(LOCKED, EnumPartyStatus.MEMBER);
        online.put(OWNER, Optional.of(owner));
        online.put(TEAMMATE, Optional.of(teammate));
        online.put(LOCKED, Optional.of(locked));
        reloadProgress();
        events = new QuestEventBridge(quests, parties, progress, changes -> {}, () -> 1700,
            new PartyRewardDistribution(quests, progress, null, () -> online));
    }

    @Test
    void defaultLetsOnlyTheCompleterClaimEvenAfterSharedProgressReloads() throws IOException {
        completeByBreakingBlock(1);
        assertTrue(quest.isComplete(TEAMMATE));
        assertEquals(0, owner.xp);
        assertEquals(0, teammate.xp);
        assertEquals(RewardClaimStatus.CLAIMED, claim(owner, 1));
        progress.onWorldSave();
        reloadProgress();

        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, claim(teammate, 2));
        assertEquals(State.UNAVAILABLE, RewardClaimServerWiring.check(quests, progress, limiter, TEAMMATE, QUEST, 30));
        assertEquals(7, owner.xp);
        assertEquals(0, teammate.xp);
    }

    @Test
    void sharedModePaysEveryOnlineMemberWhoMeetsThePrerequisite() throws IOException {
        enableSharingWithPrerequisite();
        party.readFromNBT(party.writeToNBT(new NBTTagCompound()));
        completeByBreakingBlock(1);
        assertEquals(7, owner.xp);
        assertEquals(7, teammate.xp);
        assertEquals(0, locked.xp);
        assertFalse(progress.claimPersistence().exists(LOCKED, QUEST));
        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, claim(locked, 2));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, claim(teammate, 2));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, claim(owner, 2));
        assertEquals(7, teammate.xp);
        assertEquals(7, owner.xp);
    }

    @Test
    void sharedEligibilityDoesNotRequireEachMemberToSubmitTheTask() {
        enableSharingWithPrerequisite();
        quest.getTasks().reset();
        var checkbox = new TaskCheckbox();
        quest.getTasks().add(0, checkbox);
        checkbox.setComplete(OWNER);
        events.onTaskChanged(OWNER, QUEST);

        assertFalse(checkbox.isComplete(TEAMMATE));
        assertEquals(7, teammate.xp);
        assertEquals(0, locked.xp);
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, claim(teammate, 2));
    }

    @Test
    void copiedProgressCannotConsumeTheFirstGlobalCompletion() {
        quest.setProperty(NativeProps.GLOBAL, true);
        var task = (TaskBlockBreak) quest.getTasks().getValue(0);
        task.blockTypes.get(0).amount = 2;
        assertTrue(task.applyBlockBreak(TEAMMATE, "minecraft:dirt", 0, false, null));
        completeByBreakingBlock(1);
        assertTrue(quest.isComplete(TEAMMATE));
        assertFalse(quest.isComplete(OWNER));

        completeByBreakingBlock(2);
        assertEquals(RewardClaimStatus.CLAIMED, claim(owner, 1));
        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, claim(teammate, 1));
    }

    @Test
    void offlineMemberIsLoggedOnceAndCannotClaimAfterJoining() throws IOException {
        enableSharingWithPrerequisite();
        var messages = new ArrayList<String>();
        var logger = (Logger) BetterQuestingMod.LOGGER;
        var level = logger.getLevel();
        var appender = new AbstractAppender("offline reward capture", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                messages.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.setLevel(Level.INFO);
        logger.addAppender(appender);
        try {
            completeByBreakingBlock(1);
            completeByBreakingBlock(2);
            var late = new Player(OFFLINE);
            online.put(OFFLINE, Optional.of(late));
            assertEquals(RewardClaimStatus.NOT_CLAIMABLE, claim(late, 3));
            assertTrue(quest.isComplete(OFFLINE));
            assertFalse(progress.claimPersistence().exists(OFFLINE, QUEST));
            assertEquals(0, late.xp);
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(level);
            appender.stop();
        }
        assertEquals(List.of("BetterQuesting skipped shared reward player=" + OFFLINE + " quest=" + QUEST + " reason=offline"),
            messages.stream().filter(message -> message.contains("reason=offline")).toList());
    }

    @Test
    void sharedGlobalQuestKeepsEachPlayersChoiceAndClaimIndependent() throws IOException {
        enableSharingWithPrerequisite();
        quest.setProperty(NativeProps.GLOBAL, true);
        var choice = new RewardChoice();
        choice.choices.add(item("minecraft:apple"));
        choice.choices.add(item("minecraft:stick"));
        quest.getRewards().add(1, choice);
        completeByBreakingBlock(1);
        assertEquals(Phase.READY, progress.claimPersistence().read(TEAMMATE, QUEST).phase());

        // Leave progress unwritten between claims to exercise the durable choice and payout records.
        assertEquals(RewardClaimStatus.CLAIMED, claim(owner, 1, Map.of(1, 0)));
        reloadProgress();
        assertEquals(RewardClaimStatus.CLAIMED, claim(teammate, 1, Map.of(1, 1)));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, claim(teammate, 30));
        assertEquals(List.of("minecraft:apple"), owner.items);
        assertEquals(List.of("minecraft:stick"), teammate.items);
    }

    @Test
    void interruptedRecipientDoesNotHoldOtherRecipientsCursor() throws IOException {
        enableSharingWithPrerequisite();
        var failingOwner = new Player(OWNER) {
            @Override
            public boolean grantXp(long amount) {
                super.grantXp(amount);
                throw new IllegalStateException("test interruption during grant");
            }
        };
        online.put(OWNER, Optional.of(failingOwner));
        completeByBreakingBlock(1);
        assertEquals(Phase.ISSUING, progress.claimPersistence().read(OWNER, QUEST).phase());
        assertEquals(Phase.CLAIMED, progress.claimPersistence().read(TEAMMATE, QUEST).phase());
        assertEquals(7, teammate.xp);

        reloadProgress();
        assertEquals(RewardClaimStatus.INTERRUPTED, claim(failingOwner, 1));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, claim(teammate, 1));
        assertEquals(7, failingOwner.xp);
        assertEquals(7, teammate.xp);
    }

    private void completeByBreakingBlock(int tick) {
        events.onBlockBreak(new BlockBreak(new Actor(OWNER, true, false, false), tick,
            new BlockPosition(0, 20, 64, 20), new BlockSample("minecraft:dirt", 0, null)), true);
    }

    private void enableSharingWithPrerequisite() {
        party.getProperties().setProperty(PartyInstance.SHARE_REWARDS, true);
        var prerequisite = quests.createNew(PREREQUISITE);
        quest.setRequirements(List.of(PREREQUISITE));
        for (UUID member : List.of(OWNER, TEAMMATE, OFFLINE)) prerequisite.setComplete(member, 1);
    }

    private void reloadProgress() throws IOException {
        progress = new QuestProgressLifecycle(new DirectoryWorldStorage(directory), quests);
        progress.onServerStarted();
    }

    private RewardClaimStatus claim(Player player, long tick) {
        return claim(player, tick, Map.of());
    }

    private RewardClaimStatus claim(Player player, long tick, Map<Integer, Integer> selections) {
        byte[] frame = RewardClaimCodec.encodeRequest(new RewardClaimRequest(QUEST, selections));
        return RewardClaimServerWiring.handle(frame, player.id, player, quests, progress, limiter, tick)
            .flatMap(RewardClaimCodec::decodeResult).orElseThrow().status();
    }

    private static ItemTypeSpec item(String id) {
        var item = new ItemTypeSpec();
        item.itemId = id;
        item.amount = 1;
        return item;
    }

    private static class Player implements RewardClaimTarget {
        private final UUID id;
        private final List<String> items = new ArrayList<>();
        int xp;

        Player(UUID id) {
            this.id = id;
        }

        @Override
        public UUID playerId() {
            return id;
        }

        @Override
        public boolean grantXp(long amount) {
            xp += Math.toIntExact(amount);
            return true;
        }

        @Override
        public boolean giveItem(String id, int meta, int amount, NBTTagCompound tags) {
            items.add(id);
            return true;
        }
    }
}
