package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.QuestDatabaseClaimLookup;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck.State;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimService;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Phase;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ChunkCoordinates;
import net.minecraft.CommandException;
import net.minecraft.ICommand;
import net.minecraft.ICommandManager;
import net.minecraft.ICommandSender;
import net.minecraft.NBTTagCompound;
import net.minecraft.Score;
import net.minecraft.ScoreObjectiveCriteria;
import net.minecraft.Scoreboard;
import net.minecraft.TileEntityCommandBlock;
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
                assertEquals(Phase.ISSUING, readPhase(world), "the active step must be persisted before payout");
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
        assertEquals(RewardClaimStatus.REJECTED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of(7L), target.grants);
        assertFalse(world.quest.hasClaimed(OWNER));

        var restarted = world(new DirectoryWorldStorage(directory));
        restarted.quest.getRewards().add(1, xpReward(9));
        var resumed = new Target(OWNER);
        assertEquals(RewardClaimStatus.CLAIMED, send(restarted, REQUEST, OWNER, resumed, 1));
        assertEquals(List.of(9L), resumed.grants);
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(restarted, REQUEST, OWNER, resumed, 1));
        assertEquals(List.of(9L), resumed.grants);
    }

    @Test
    void interruptedEffectIsNotRepeatedWhenLaterStepsResume() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, xpReward(9));
        world.quest.getRewards().add(2, xpReward(11));
        world.quest.setComplete(OWNER, 1);
        Target target = new Target(OWNER) {
            @Override
            public boolean grantXp(long xp) {
                super.grantXp(xp);
                if (xp == 9) throw new IllegalStateException("simulated interruption after mutation");
                return true;
            }
        };
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, target, 1));
        assertEquals(Phase.ISSUING, readPhase(world));
        assertEquals(List.of(7L, 9L), target.grants);

        var restarted = world(new DirectoryWorldStorage(directory));
        restarted.quest.getRewards().add(1, xpReward(9));
        restarted.quest.getRewards().add(2, xpReward(11));
        var resumed = new Target(OWNER);
        assertEquals(RewardClaimStatus.INTERRUPTED, send(restarted, REQUEST, OWNER, resumed, 1));
        assertEquals(RewardClaimStatus.INTERRUPTED, send(restarted, REQUEST, OWNER, resumed, 21));
        assertEquals(List.of(11L), resumed.grants);
        assertEquals(State.INTERRUPTED, RewardClaimServerWiring.check(restarted.quests, restarted.progress,
            new ClaimAttemptLimiter(20, 5, 8), OWNER, QUEST, 21));
    }

    @Test
    void reentrantClaimCannotSkipAnEffectStillRunning() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, xpReward(9));
        world.quest.setComplete(OWNER, 1);
        var reentrant = new Target(OWNER);
        Target target = new Target(OWNER) {
            @Override
            public boolean grantXp(long xp) {
                var otherService = new RewardClaimService(new ClaimAttemptLimiter(20, 20, 8),
                    new QuestDatabaseClaimLookup(world.quests), reentrant, () -> 1, world.progress.claimPersistence());
                assertEquals(RewardClaimStatus.REJECTED,
                    otherService.handle(OWNER, REQUEST).flatMap(RewardClaimCodec::decodeResult).orElseThrow().status());
                return super.grantXp(xp);
            }
        };
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of(7L, 9L), target.grants);
        assertEquals(List.of(), reentrant.grants);
    }

    @Test
    void resumedPayoutRefusesToApplyACursorToEditedRewards() throws IOException {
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
        world.quest.getRewards().removeID(0);
        world.quest.getRewards().add(0, xpReward(20));
        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, send(world, REQUEST, OWNER, target, 21));
        assertEquals(List.of(7L), target.grants);
    }

    @Test
    void itemRewardCheckpointsEachStack() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        var reward = new RewardItem();
        reward.items.add(item("minecraft:diamond", 2));
        reward.items.add(item("minecraft:stick", 3));
        world.quest.getRewards().add(1, reward);
        world.quest.setComplete(OWNER, 1);
        var target = new Target(OWNER);
        target.rejectItems = true;
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of("minecraft:diamond:2"), target.items);
        target.rejectItems = false;
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 21));
        assertEquals(List.of(7L), target.grants);
        assertEquals(List.of("minecraft:diamond:2", "minecraft:stick:3"), target.items);
    }

    @Test
    void choiceRequiresPendingClaimAndValidIndicesThenPaysOnlySelectedItems() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        var choice = choice();
        choice.setSelection(OWNER, 0);
        world.quest.getRewards().add(4, choice);
        world.quest.getRewards().add(10, choice());
        world.quest.setComplete(OWNER, 1);
        var target = new Target(OWNER);
        byte[] valid = choices(Map.of(4, 1, 10, 0));
        assertEquals(RewardClaimStatus.REJECTED, send(world, valid, OWNER, target, 1));
        assertFalse(exists(world, OWNER, QUEST));
        assertEquals(RewardClaimStatus.CHOICE_REQUIRED, send(world, REQUEST, OWNER, target, 21));
        assertEquals(RewardClaimStatus.CHOICE_REQUIRED, send(world, REQUEST, OWNER, target, 41));
        assertEquals(List.of(), target.grants);
        assertEquals(List.of(), target.items);
        assertFalse(world.quest.hasClaimed(OWNER));

        var restarted = world(new DirectoryWorldStorage(directory));
        restarted.quest.getRewards().add(4, choice());
        restarted.quest.getRewards().add(10, choice());
        assertEquals(State.CHOICE_REQUIRED, RewardClaimServerWiring.check(restarted.quests, restarted.progress,
            new ClaimAttemptLimiter(20, 5, 8), OWNER, QUEST, 1));
        assertEquals(RewardClaimStatus.REJECTED, send(restarted, choices(Map.of(4, 1, 10, 2)), OWNER, target, 1));
        assertEquals(RewardClaimStatus.REJECTED, send(restarted, choices(Map.of(4, 1, 9, 0)), OWNER, target, 21));
        assertEquals(List.of(), target.grants);
        assertEquals(RewardClaimStatus.CLAIMED, send(restarted, valid, OWNER, target, 41));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(restarted, valid, OWNER, target, 41));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED,
            send(restarted, choices(Map.of(4, 0, 10, 1)), OWNER, target, 61));
        assertEquals(List.of(7L), target.grants);
        assertEquals(List.of("minecraft:stick:3", "minecraft:diamond:2"), target.items);
    }

    @Test
    void recordedChoiceCannotBeSwitchedAfterDeliveryRefuses() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(4, choice());
        world.quest.setComplete(OWNER, 1);
        var target = new Target(OWNER);
        target.rejectItems = true;
        assertEquals(RewardClaimStatus.CHOICE_REQUIRED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, request(QUEST, 1), OWNER, target, 21));
        target.rejectItems = false;
        assertEquals(RewardClaimStatus.REJECTED, send(world, request(QUEST, 0), OWNER, target, 41));
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 61));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(world, request(QUEST, 1), OWNER, target, 61));
        assertEquals(List.of(7L), target.grants);
        assertEquals(List.of("minecraft:stick:3"), target.items);
    }

    @Test
    void proxyRequiresOptInAndAdministratorAndSettlesOnlyBeneficiary() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OTHER_PLAYER, 1);
        var target = new Target(OTHER_PLAYER);
        var service = new RewardClaimService(world.limiter, new QuestDatabaseClaimLookup(world.quests), target,
            () -> 1, world.progress.claimPersistence());
        assertEquals(RewardClaimStatus.REJECTED, service.claimOnBehalfOf(OWNER, true, false, QUEST));
        assertEquals(RewardClaimStatus.REJECTED, service.claimOnBehalfOf(OWNER, false, true, QUEST));
        assertEquals(List.of(), target.grants);
        assertEquals(RewardClaimStatus.CLAIMED, service.claimOnBehalfOf(OWNER, true, true, QUEST));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, service.claimOnBehalfOf(OWNER, true, true, QUEST));
        assertEquals(List.of(7L), target.grants);
        assertFalse(world.quest.hasClaimed(OWNER));
        assertTrue(world.quest.hasClaimed(OTHER_PLAYER));
    }

    @Test
    void nativeXpCapRefusalRollsBackAnUnissuedClaimAndCanRetry() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.setComplete(OWNER, 1);
        var target = new NativeTarget("");
        target.experience = Integer.MAX_VALUE - 7;
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, target, 1));
        assertEquals(Integer.MAX_VALUE - 7, target.experience);
        assertFalse(exists(world, OWNER, QUEST));
        assertFalse(world.quest.hasClaimed(OWNER));

        target.experience = -2; // Native MITE permits experience debt.
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 21));
        assertEquals(5, target.experience);
    }

    @Test
    void negativeXpNeverDeductsAndNativeLevelsUseMitesCurve() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, xpReward(-4));
        var config = new NBTTagCompound();
        config.setInteger("amount", 1);
        config.setBoolean("isLevels", true);
        var levels = new RewardXP();
        levels.readFromNBT(config);
        world.quest.getRewards().add(2, levels);
        world.quest.setComplete(OWNER, 1);
        var target = new NativeTarget("");
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(27, target.experience);
        assertFalse(target.grantXpLevels(201, 0));
        assertFalse(target.grantXp(-1));
        assertEquals(27, target.experience);
    }

    @Test
    void allowlistedCommandExpandsPlayerVariablesBeforeDispatch() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, command("  /say  reward VAR_NAME VAR_UUID "));
        world.quest.setComplete(OWNER, 1);
        var target = new NativeTarget("/say reward");
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of("say reward Owner " + OWNER), target.commands);
        assertEquals(7, target.experience);
    }

    @Test
    void nonAllowlistedCommandLeavesTheWholePayoutAndPlayerUntouched() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, command("/say rewards"));
        world.quest.setComplete(OWNER, 1);
        var target = new NativeTarget("/say reward");
        assertEquals(RewardClaimStatus.REJECTED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(List.of(), target.commands);
        assertEquals(0, target.experience);
        assertFalse(world.quest.hasClaimed(OWNER));
        assertFalse(exists(world, OWNER, QUEST));
    }

    @Test
    void defaultPolicyAllowsSafeCommandsButRejectsDangerousOrChainedCommands() {
        var defaultTarget = new NativeTarget("");
        for (String command : List.of("say hello", "/say VAR_NAME", "  /say  hi ")) {
            assertTrue(defaultTarget.runCommand(command, false), command);
        }
        assertEquals(List.of("say hello", "say Owner", "say hi"), defaultTarget.commands);

        var nullPolicy = new NativeTarget(null);
        assertTrue(nullPolicy.runCommand("say ok", false));
        assertEquals(List.of("say ok"), nullPolicy.commands);

        for (String command : List.of("/op Owner", "/stop", "/execute Owner ~ ~ ~ say hi",
            "/bq_admin reset", "/bq_copyquests", "/bqs_loot",
            "/clear Owner", "/gamemode 1 Owner", "/setidletimeout 1", "/spreadplayers 0 0 1 2 false Owner",
            "/gamerule keepInventory true", "/bq_cb", "/bq_user", "/bq_skip",
            "/say hello\nstop", "say hello; stop", "say hello | stop", "minecraft:say hi")) {
            assertFalse(defaultTarget.runCommand(command, false), command);
        }
        assertEquals(List.of("say hello", "say Owner", "say hi"), defaultTarget.commands);

        var allowlisted = new NativeTarget(
            "say,op,stop,execute,bq_copyquests,bqs_loot,clear,gamemode,setidletimeout,spreadplayers,gamerule,bq_cb,bq_user,bq_skip");
        for (String command : List.of("sayhi", "/say hello\nstop", "say hello; stop",
            "say hello | stop", "/op Owner", "/stop", "/execute Owner ~ ~ ~ say hi",
            "/bq_copyquests", "/bqs_loot", "/clear Owner", "/gamemode 1 Owner",
            "/setidletimeout 1", "/spreadplayers 0 0 1 2 false Owner",
            "/gamerule keepInventory true", "/bq_cb", "/bq_user", "/bq_skip", "minecraft:say hi")) {
            assertFalse(allowlisted.runCommand(command, false), command);
        }
        assertEquals(List.of(), allowlisted.commands);

        var blockedOnly = new NativeTarget("op,stop");
        assertFalse(blockedOnly.runCommand("say hello", false));
        assertEquals(List.of(), blockedOnly.commands);
    }

    @Test
    void editorAllowlistUsesDefaultPolicyAndRespectsSystemProperty() {
        String previous = System.getProperty(MiteRewardCommands.ALLOWLIST_PROPERTY);
        try {
            System.clearProperty(MiteRewardCommands.ALLOWLIST_PROPERTY);
            var defaultPolicy = MiteRewardCommands.editorAllowlist().orElseThrow();
            assertTrue(defaultPolicy.test("say hello"));
            assertFalse(defaultPolicy.test("/op Owner"));
            assertFalse(defaultPolicy.test("say hello; stop"));

            System.setProperty(MiteRewardCommands.ALLOWLIST_PROPERTY, "say reward");
            var configured = MiteRewardCommands.editorAllowlist().orElseThrow();
            assertTrue(configured.test("say reward hello"));
            assertFalse(configured.test("say other"));
            assertFalse(configured.test("/op Owner"));

            System.setProperty(MiteRewardCommands.ALLOWLIST_PROPERTY, "op,stop");
            var blockedOnly = MiteRewardCommands.editorAllowlist().orElseThrow();
            assertFalse(blockedOnly.test("say hello"));
        } finally {
            if (previous == null) System.clearProperty(MiteRewardCommands.ALLOWLIST_PROPERTY);
            else System.setProperty(MiteRewardCommands.ALLOWLIST_PROPERTY, previous);
        }
    }

    @Test
    void adminExecuteSenderElevatesPermissionAndDelegatesToWrappedSender() {
        var coords = new ChunkCoordinates(3, 64, -5);
        var messages = new ArrayList<ChatMessageComponent>();
        var worldCalls = new int[1];
        ICommandSender wrapped = new ICommandSender() {
            @Override
            public String getCommandSenderName() {
                return "Owner";
            }

            @Override
            public void sendChatToPlayer(ChatMessageComponent message) {
                messages.add(message);
            }

            @Override
            public boolean canCommandSenderUseCommand(int level, String command) {
                return false;
            }

            @Override
            public ChunkCoordinates getPlayerCoordinates() {
                return coords;
            }

            @Override
            public net.minecraft.World getEntityWorld() {
                worldCalls[0]++;
                return null;
            }
        };

        var sender = new MiteRewardClaimTarget.AdminExecuteSender(wrapped);
        var chat = ChatMessageComponent.createFromText("reward ok");
        assertTrue(sender.canCommandSenderUseCommand(0, "say"));
        assertTrue(sender.canCommandSenderUseCommand(1, "say"));
        assertTrue(sender.canCommandSenderUseCommand(2, "give"));
        assertFalse(sender.canCommandSenderUseCommand(3, "kick"));
        assertFalse(sender.canCommandSenderUseCommand(4, "op"));
        assertFalse(wrapped.canCommandSenderUseCommand(2, "give"));
        assertEquals("Owner", sender.getCommandSenderName());
        assertSame(coords, sender.getPlayerCoordinates());
        assertNull(sender.getEntityWorld());
        assertEquals(1, worldCalls[0]);
        sender.sendChatToPlayer(chat);
        assertEquals(List.of(chat), messages);
    }

    @Test
    void dispatchCommandSupportsNonPlayerSenderAndEnforcesPermissionAndFailure() {
        var calls = new ArrayList<String[]>();
        var allowed = new boolean[]{true};
        var usernameIdx = new int[]{-1};
        var failure = new RuntimeException[1];
        ICommand echo = new ICommand() {
            @Override public String getCommandName() { return "echo"; }
            @Override public String getCommandUsage(ICommandSender s) { return "/echo"; }
            @Override public List<?> getCommandAliases() { return List.of(); }
            @Override public boolean canCommandSenderUseCommand(ICommandSender s) { return allowed[0]; }
            @Override public List<?> addTabCompletionOptions(ICommandSender s, String[] a) { return List.of(); }
            @Override public boolean isUsernameIndex(String[] a, int i) { return i == usernameIdx[0]; }
            @Override public int compareTo(Object o) { return 0; }
            @Override public void processCommand(ICommandSender s, String[] args) {
                if (failure[0] != null) throw failure[0];
                calls.add(args);
            }
        };
        ICommandManager manager = new ICommandManager() {
            @Override public int executeCommand(ICommandSender s, String c, boolean b) {
                throw new AssertionError("Must not call MITE CommandHandler.executeCommand");
            }
            @Override public List<?> getPossibleCommands(ICommandSender s, String c) { return List.of(); }
            @Override public List<?> getPossibleCommands(ICommandSender s) { return List.of(); }
            @Override public Map<String, ICommand> getCommands() { return Map.of("echo", echo); }
        };
        TileEntityCommandBlock commandBlock = new TileEntityCommandBlock();
        commandBlock.setCommandSenderName("BetterQuesting");

        assertEquals(1, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "  /echo  hello   world "));
        assertEquals(1, calls.size());
        assertEquals(List.of("hello", "world"), Arrays.asList(calls.get(0)));

        // Unknown, empty, null commands return 0 cleanly.
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "unknown arg"));
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "   /  "));
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(null, commandBlock, "echo hi"));
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, null, "echo hi"));

        // Denied permission returns 0 without invoking processCommand.
        allowed[0] = false;
        calls.clear();
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "echo secret"));
        assertTrue(calls.isEmpty());

        // Throwing CommandException or RuntimeException returns 0 so MiteRewardCommands.run fails cleanly.
        allowed[0] = true;
        failure[0] = new CommandException("boom");
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "echo boom"));
        failure[0] = new IllegalStateException("boom2");
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "echo boom2"));

        // PlayerSelector.matchPlayers throws NPE without a running MinecraftServer, caught by dispatchCommand.
        failure[0] = null;
        usernameIdx[0] = 0;
        assertEquals(0, MiteRewardClaimTarget.dispatchCommand(manager, commandBlock, "echo @p"));
        assertTrue(calls.isEmpty());
    }

    @Test
    void scoreboardWritesNativeAbsoluteAndRelativeScoresForTheClaimant() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, score("reputation", 11, false));
        world.quest.getRewards().add(2, score("reputation", -3, true));
        world.quest.setComplete(OWNER, 1);
        var target = new NativeTarget("");
        assertEquals(RewardClaimStatus.CLAIMED, send(world, REQUEST, OWNER, target, 1));
        assertEquals(8, target.score("reputation"));
        assertTrue(target.scoreboard.func_96510_d("Other").isEmpty());
    }

    @Test
    void scoreboardRefusesReadOnlyObjectivesAndRelativeOverflowWithoutChangingScores() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().add(1, score("health", 3, true));
        world.quest.setComplete(OWNER, 1);
        var target = new NativeTarget("");
        target.scoreboard.func_96535_a("health", ScoreObjectiveCriteria.health);
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, target, 1));
        assertTrue(target.scoreboard.func_96510_d("Owner").isEmpty());
        assertFalse(world.quest.hasClaimed(OWNER));

        assertTrue(target.setScore("bank", Integer.MAX_VALUE, false));
        assertFalse(target.setScore("bank", 1, true));
        assertEquals(Integer.MAX_VALUE, target.score("bank"));
        assertFalse(target.setScore("seventeenlettersx", 3, false));
        assertNull(target.scoreboard.getObjective("seventeenlettersx"));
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

    @Test
    void retryAtTheFirstStackUsesPersistedRollsAndCompletedReplayDoesNotDraw() throws IOException {
        var world = lootWorld();
        var group = new CountingLootGroup();
        var loot = new LootRegistry();
        loot.add(2, group);
        var refusing = new Target(OWNER);
        refusing.rejectItems = true;
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, refusing, 1, loot));
        assertEquals(2, group.rolls);
        assertEquals(List.of(), refusing.grants);
        var pending = world.progress.claimPersistence().read(OWNER, QUEST);
        assertEquals(Phase.READY, pending.phase());
        assertEquals(0, pending.next());

        group.getValue(0).items.get(0).amount = 9;
        var restarted = lootWorld();
        var target = new Target(OWNER);
        assertEquals(RewardClaimStatus.CLAIMED, send(restarted, REQUEST, OWNER, target, 1, loot));
        assertEquals(RewardClaimStatus.ALREADY_CLAIMED, send(restarted, REQUEST, OWNER, target, 22, loot));
        assertEquals(2, group.rolls);
        assertEquals(List.of("minecraft:stick:3", "minecraft:stick:3"), target.items);
        assertEquals(List.of(7L), target.grants);
    }

    @Test
    void interruptedLootResumesFromItsSavedStackWithoutACatalog() throws IOException {
        var world = lootWorld();
        var loot = new LootRegistry();
        var group = new CountingLootGroup();
        group.getValue(0).items.get(0).meta = ItemTypeSpec.WILDCARD_META;
        group.getValue(0).items.add(item("minecraft:diamond", 1));
        loot.add(2, group);
        Target target = new Target(OWNER) {
            @Override
            public boolean giveItem(String id, int meta, int amount, NBTTagCompound tags) {
                assertEquals(Phase.ISSUING, readPhase(world));
                assertEquals(0, meta);
                boolean result = super.giveItem(id, meta, amount, tags);
                if (id.equals("minecraft:diamond")) throw new IllegalStateException("ambiguous diamond delivery");
                return result;
            }
        };
        assertEquals(RewardClaimStatus.PARTIAL_FAILURE, send(world, REQUEST, OWNER, target, 1, loot));
        assertEquals(List.of("minecraft:stick:3", "minecraft:diamond:1"), target.items);
        assertEquals(2, group.rolls);

        var restarted = lootWorld();
        var resumed = new Target(OWNER);
        assertEquals(RewardClaimStatus.INTERRUPTED, send(restarted, REQUEST, OWNER, resumed, 1));
        assertEquals(RewardClaimStatus.INTERRUPTED, send(restarted, REQUEST, OWNER, resumed, 22));
        assertEquals(List.of("minecraft:stick:3", "minecraft:diamond:1"), resumed.items);
        assertEquals(List.of(7L), resumed.grants);
    }

    @Test
    void missingLootGroupPreventsAnyPayoutAndLeavesTheClaimRetryable() throws IOException {
        var world = lootWorld();
        var target = new Target(OWNER);
        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, send(world, REQUEST, OWNER, target, 1, new LootRegistry()));
        assertFalse(exists(world, OWNER, QUEST));
        assertTrue(target.grants.isEmpty());
    }

    private World lootWorld() throws IOException {
        var world = world(new DirectoryWorldStorage(directory));
        world.quest.getRewards().removeID(0);
        world.quest.getRewards().add(4, new RewardLootGroup(2, 2));
        world.quest.getRewards().add(8, xpReward(7));
        world.quest.setComplete(OWNER, 1);
        return world;
    }

    private static final class CountingLootGroup extends LootGroup {
        private int rolls;

        CountingLootGroup() {
            var entry = new LootEntry();
            entry.items.add(item("minecraft:stick", 3));
            add(0, entry);
        }

        @Override
        public List<ItemTypeSpec> getRandomReward(float roll) {
            rolls++;
            return super.getRandomReward(roll);
        }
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

    private static RewardCommand command(String line) {
        var reward = new RewardCommand();
        reward.command = line;
        return reward;
    }

    private static RewardScoreboard score(String name, int value, boolean relative) {
        var reward = new RewardScoreboard();
        reward.score = name;
        reward.value = value;
        reward.relative = relative;
        return reward;
    }

    private static byte[] request(UUID quest, int choice) {
        return RewardClaimTransportPackets.request(new RewardClaimRequest(quest, choice)).toVanilla().data;
    }

    private static byte[] choices(Map<Integer, Integer> selection) {
        return RewardClaimTransportPackets.request(new RewardClaimRequest(QUEST, selection)).toVanilla().data;
    }

    private static RewardChoice choice() {
        var choice = new RewardChoice();
        choice.choices.add(item("minecraft:diamond", 2));
        choice.choices.add(item("minecraft:stick", 3));
        return choice;
    }

    private static ItemTypeSpec item(String id, int amount) {
        var item = new ItemTypeSpec();
        item.itemId = id;
        item.amount = amount;
        return item;
    }

    private static Phase readPhase(World world) {
        try {
            var claim = world.progress.claimPersistence().read(OWNER, QUEST);
            return claim == null ? null : claim.phase();
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
    }

    private static RewardClaimStatus send(World world, byte[] request, UUID sender, RewardClaimTarget target, long tick) {
        return send(world, request, sender, target, tick, null);
    }

    private static RewardClaimStatus send(World world, byte[] request, UUID sender, RewardClaimTarget target, long tick,
                                          LootRegistry loot) {
        return RewardClaimServerWiring.handle(request, sender, target, world.quests, world.progress,
            world.limiter, tick, loot).flatMap(RewardClaimCodec::decodeResult).orElseThrow().status();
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

    private static final class NativeTarget extends Target {
        private final MiteRewardCommands policy;
        private final List<String> commands = new ArrayList<>();
        private final Scoreboard scoreboard = new Scoreboard();
        private int experience;

        NativeTarget(String allowlist) {
            super(OWNER);
            policy = new MiteRewardCommands(allowlist);
        }

        @Override
        public boolean grantXp(long xp) {
            return MiteRewardClaimTarget.grantXp(xp, experience, 0, points -> experience += points);
        }

        @Override
        public boolean grantXpLevels(int levels, long portableXp) {
            return MiteRewardClaimTarget.grantXpLevels(levels, this::grantXp);
        }

        @Override
        public boolean canRunCommand(String command, UUID quest) {
            return policy.allows(command, "Owner", OWNER, quest);
        }

        @Override
        public boolean runCommand(String command, boolean asPlayer) {
            return policy.run(command, "Owner", OWNER, line -> commands.add(line) ? 1 : 0);
        }

        @Override
        public boolean setScore(String name, int value, boolean relative) {
            return MiteRewardClaimTarget.setScore(scoreboard, "Owner", name, value, relative);
        }

        int score(String name) {
            return ((Score) scoreboard.func_96510_d("Owner").get(scoreboard.getObjective(name))).getScorePoints();
        }
    }

    private static class Target implements RewardClaimTarget {
        private final UUID playerId;
        private final List<Long> grants = new ArrayList<>();
        private final List<String> items = new ArrayList<>();
        private boolean rejectItems;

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

        @Override
        public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) {
            if (rejectItems && itemId.equals("minecraft:stick")) return false;
            items.add(itemId + ":" + amount);
            return true;
        }
    }
}
