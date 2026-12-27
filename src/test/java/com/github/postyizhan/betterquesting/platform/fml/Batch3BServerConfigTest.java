package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimDispatcher;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimExecution;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncPayload;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Batch3BServerConfigTest {
    private static final UUID PLAYER = new UUID(0, 101);
    private static final UUID QUEST_ID = new UUID(0, 202);
    private static final UUID TARGET_QUEST_ID = new UUID(0, 203);
    private static final UUID LINE_ID = new UUID(0, 303);

    @TempDir
    Path tempDir;

    @AfterEach
    void restoreServerSettings() {
        BQ_Settings.noRewards = false;
        BQ_Settings.loadDefaultsOnStartup = true;
    }

    @Test
    void helperClassifiesAllRewardTypesByNoRewardsAndIgnoreDisabled() {
        RewardItem item = new RewardItem();
        RewardChoice choice = new RewardChoice();
        RewardXP xp = new RewardXP();
        RewardLootGroup loot = new RewardLootGroup(1, 1);
        RewardCommand command = new RewardCommand();
        RewardScoreboard scoreboard = new RewardScoreboard();
        RewardQuestCompletion completion = new RewardQuestCompletion();

        BQ_Settings.noRewards = false;
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(item));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(choice));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(xp));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(loot));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(command));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(scoreboard));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(completion));

        BQ_Settings.noRewards = true;
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(item));
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(choice));
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(xp));
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(loot));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(command));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(scoreboard));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(completion));

        command.ignoreDisabled = false;
        scoreboard.ignoreDisabled = false;
        completion.ignoreDisabled = false;
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(command));
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(scoreboard));
        assertTrue(RewardClaimExecution.isRewardDisabledByServerConfig(completion));

        item.ignoreDisabled = true;
        choice.ignoreDisabled = true;
        xp.ignoreDisabled = true;
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(item));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(choice));
        assertFalse(RewardClaimExecution.isRewardDisabledByServerConfig(xp));
    }

    @Test
    void noRewardsSkipsDisabledRewardsAndAllowsIgnoreDisabledRewardsToRun() {
        BQ_Settings.noRewards = true;

        QuestInstance quest = new QuestInstance();
        RewardItem item = new RewardItem();
        item.items.add(spec("minecraft:apple", 3));
        RewardXP xp = new RewardXP();
        xp.amount = 10;
        RewardChoice choice = new RewardChoice();
        // Intentionally empty choices to prove disabled choice validation is skipped too.
        RewardLootGroup loot = new RewardLootGroup(99, 2);

        RewardCommand enabledCmd = new RewardCommand();
        enabledCmd.command = "say enabled";
        enabledCmd.ignoreDisabled = true;

        RewardCommand disabledCmd = new RewardCommand();
        disabledCmd.command = "say disabled";
        disabledCmd.ignoreDisabled = false;

        RewardScoreboard enabledScore = new RewardScoreboard();
        enabledScore.score = "rep";
        enabledScore.value = 5;
        enabledScore.ignoreDisabled = true;

        RewardScoreboard disabledScore = new RewardScoreboard();
        disabledScore.score = "blocked_rep";
        disabledScore.value = 99;
        disabledScore.ignoreDisabled = false;

        RewardQuestCompletion enabledComplete = new RewardQuestCompletion();
        enabledComplete.questNum = TARGET_QUEST_ID;
        enabledComplete.ignoreDisabled = true;

        RewardQuestCompletion disabledComplete = new RewardQuestCompletion();
        disabledComplete.questNum = new UUID(0, 299);
        disabledComplete.ignoreDisabled = false;

        quest.getRewards().add(1, item);
        quest.getRewards().add(2, xp);
        quest.getRewards().add(3, choice);
        quest.getRewards().add(4, loot);
        quest.getRewards().add(5, enabledCmd);
        quest.getRewards().add(6, disabledCmd);
        quest.getRewards().add(7, enabledScore);
        quest.getRewards().add(8, disabledScore);
        quest.getRewards().add(9, enabledComplete);
        quest.getRewards().add(10, disabledComplete);
        quest.setComplete(PLAYER, 100L);

        RecordingTarget target = new RecordingTarget(PLAYER);
        QuestClaimPersistence claims = new QuestClaimPersistence(new DirectoryWorldStorage(tempDir.resolve("world")));

        RewardClaimStatus status = RewardClaimDispatcher.claimSharedReward(
            QUEST_ID, quest, target, claims, new LootRegistry());

        assertEquals(RewardClaimStatus.CLAIMED, status);
        assertTrue(quest.hasClaimed(PLAYER));
        assertTrue(target.items.isEmpty(), "RewardItem must be skipped when noRewards=true");
        assertTrue(target.xpGrants.isEmpty(), "RewardXP must be skipped when noRewards=true");
        assertEquals(List.of("say enabled"), target.commands);
        assertEquals(List.of("rep=5"), target.scores);
        assertEquals(List.of(TARGET_QUEST_ID), target.completedQuests);
    }

    @Test
    void noRewardsSkipsDisabledCommandPermissionCheckAndNonEmptyChoice() {
        BQ_Settings.noRewards = true;

        QuestInstance quest = new QuestInstance();
        RewardChoice choice = new RewardChoice();
        choice.choices.add(spec("minecraft:dirt", 1));
        RewardCommand disabledCmd = new RewardCommand();
        disabledCmd.command = "forbidden";
        disabledCmd.ignoreDisabled = false;

        quest.getRewards().add(1, choice);
        quest.getRewards().add(2, disabledCmd);
        quest.setComplete(PLAYER, 100L);

        RecordingTarget target = new RecordingTarget(PLAYER) {
            @Override
            public boolean canRunCommand(String command, UUID questId) {
                return false;
            }
        };
        QuestClaimPersistence claims = new QuestClaimPersistence(new DirectoryWorldStorage(tempDir.resolve("world2")));

        RewardClaimStatus status = RewardClaimDispatcher.claimSharedReward(
            QUEST_ID, quest, target, claims, null);

        assertEquals(RewardClaimStatus.CLAIMED, status);
        assertTrue(quest.hasClaimed(PLAYER));
        assertTrue(target.items.isEmpty());
        assertTrue(target.commands.isEmpty());
    }

    @Test
    void questSyncStripsRewardsWhenNoRewardsIsEnabledAndRetainsWhenDisabled() {
        QuestDatabase db = new QuestDatabase();
        QuestInstance quest = new QuestInstance();
        RewardItem item = new RewardItem();
        item.items.add(spec("minecraft:emerald", 2));
        quest.getRewards().add(1, item);
        db.put(QUEST_ID, quest);

        QuestDatabaseQuestSyncSource source = new QuestDatabaseQuestSyncSource(db);
        QuestSyncRequest request = new QuestSyncRequest(true, false, List.of(QUEST_ID));

        BQ_Settings.noRewards = false;
        QuestSyncPayload withRewards = source.capture(request, new Object());
        assertNotNull(withRewards);
        NBTTagCompound configWith = withRewards.entries().get(0).config();
        assertTrue(configWith.hasKey("rewards"), "rewards must be retained when noRewards=false");

        BQ_Settings.noRewards = true;
        QuestSyncPayload withoutRewards = source.capture(request, new Object());
        assertNotNull(withoutRewards);
        NBTTagCompound configWithout = withoutRewards.entries().get(0).config();
        assertFalse(configWithout.hasKey("rewards"), "rewards must be stripped when noRewards=true");
    }

    @Test
    void maybeLoadDefaultsOnStartupHandlesAbsentFileAndQuarantinedOutcome() throws IOException {
        Path emptyDefaults = tempDir.resolve("empty_defaults");
        Files.createDirectories(emptyDefaults);

        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.EDIT_MODE, true);

        assertFalse(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.ABSENT, true, emptyDefaults.toString(), quests, lines, settings));
        assertTrue(settings.getProperty(NativeProps.EDIT_MODE));
        assertTrue(quests.isEmpty());

        Path defaultsDir = createSampleDefaults("sample_defaults", "Default Quest");
        assertFalse(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.QUARANTINED, true, defaultsDir.toString(), quests, lines, settings));
        assertTrue(quests.isEmpty());
        assertTrue(settings.getProperty(NativeProps.EDIT_MODE));
    }

    @Test
    void maybeLoadDefaultsOnStartupLoadsOnAbsentAndForcesEditModeOff() throws IOException {
        Path defaultsDir = createSampleDefaults("absent_defaults", "Fresh World Quest");
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.EDIT_MODE, true);

        assertTrue(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.ABSENT, false, defaultsDir.toString(), quests, lines, settings));
        assertNotNull(quests.get(QUEST_ID));
        assertEquals("Fresh World Quest", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
        assertNotNull(lines.get(LINE_ID));
        assertFalse(settings.getProperty(NativeProps.EDIT_MODE),
            "EDIT_MODE must be forced off when loading defaults into an absent world database");
    }

    @Test
    void maybeLoadDefaultsOnStartupRespectsFlagOnLoadedAndPreservesEditModeAndProgress() throws IOException {
        Path defaultsDir = createSampleDefaults("loaded_defaults", "Updated Quest");

        QuestDatabase quests = new QuestDatabase();
        QuestInstance existing = new QuestInstance();
        existing.setProperty(NativeProps.NAME, "Old Quest");
        existing.setComplete(PLAYER, 555L);
        quests.put(QUEST_ID, existing);
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.EDIT_MODE, true);

        assertFalse(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.LOADED, false, defaultsDir.toString(), quests, lines, settings));
        assertEquals("Old Quest", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
        assertTrue(quests.get(QUEST_ID).isComplete(PLAYER));

        assertTrue(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.LOADED, true, defaultsDir.toString(), quests, lines, settings));
        assertEquals("Updated Quest", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
        assertTrue(quests.get(QUEST_ID).isComplete(PLAYER),
            "Existing player progress must survive startup defaults reload");
        assertTrue(settings.getProperty(NativeProps.EDIT_MODE),
            "Existing EDIT_MODE must be preserved on LOADED database");
    }

    @Test
    void maybeLoadDefaultsOnStartupSwallowsCorruptDefaultsWithoutCrashing() throws IOException {
        Path corruptDir = tempDir.resolve("corrupt_defaults");
        Files.createDirectories(corruptDir);
        Files.writeString(corruptDir.resolve(QuestDefaultsIo.DEFAULT_FILE), "{not valid json", StandardCharsets.UTF_8);

        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        assertFalse(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.ABSENT, true, corruptDir.toString(), quests, lines, settings));
        assertTrue(quests.isEmpty());
    }

    @Test
    void buildClaimSelectionsSkipsDisabledChoicesUnderNoRewards() {
        BQ_Settings.noRewards = true;

        QuestInstance quest = new QuestInstance();
        RewardChoice disabledChoice = new RewardChoice();
        disabledChoice.choices.add(spec("minecraft:apple", 1));
        RewardChoice enabledChoice = new RewardChoice();
        enabledChoice.ignoreDisabled = true;
        enabledChoice.choices.add(spec("minecraft:gold_ingot", 1));
        quest.getRewards().add(1, disabledChoice);
        quest.getRewards().add(2, enabledChoice);

        // Enabled choice still needs selection unless forceChoice=true.
        assertEquals(null, QuestActionServerWiring.buildClaimSelections(quest, PLAYER, false));
        assertEquals(Map.of(2, 0), QuestActionServerWiring.buildClaimSelections(quest, PLAYER, true));

        // When only a disabled choice is present, both forceChoice=false and true return empty map.
        QuestInstance onlyDisabled = new QuestInstance();
        onlyDisabled.getRewards().add(1, disabledChoice);
        assertEquals(Map.of(), QuestActionServerWiring.buildClaimSelections(onlyDisabled, PLAYER, false));
        assertEquals(Map.of(), QuestActionServerWiring.buildClaimSelections(onlyDisabled, PLAYER, true));
    }

    @Test
    void placeholderRewardStillFailsClosedUnderNoRewards() {
        BQ_Settings.noRewards = true;

        QuestInstance quest = new QuestInstance();
        RewardPlaceholder placeholder = new RewardPlaceholder();
        RewardCommand enabledCmd = new RewardCommand();
        enabledCmd.command = "say should_not_run";
        enabledCmd.ignoreDisabled = true;
        quest.getRewards().add(1, placeholder);
        quest.getRewards().add(2, enabledCmd);
        quest.setComplete(PLAYER, 100L);

        RecordingTarget target = new RecordingTarget(PLAYER);
        QuestClaimPersistence claims = new QuestClaimPersistence(new DirectoryWorldStorage(tempDir.resolve("world_ph")));

        RewardClaimStatus status = RewardClaimDispatcher.claimSharedReward(
            QUEST_ID, quest, target, claims, null);

        assertEquals(RewardClaimStatus.NOT_CLAIMABLE, status);
        assertFalse(quest.hasClaimed(PLAYER));
        assertTrue(target.commands.isEmpty());
    }

    @Test
    void checkReturnsUnclaimedInsteadOfChoiceRequiredWhenChoiceIsDisabled() throws IOException {
        QuestInstance quest = new QuestInstance();
        RewardChoice choice = new RewardChoice();
        choice.choices.add(spec("minecraft:bread", 1));
        quest.getRewards().add(1, choice);
        quest.setComplete(PLAYER, 100L);

        QuestClaimPersistence claims = new QuestClaimPersistence(new DirectoryWorldStorage(tempDir.resolve("world_chk")));

        BQ_Settings.noRewards = false;
        assertEquals(RewardClaimStatus.CHOICE_REQUIRED,
            RewardClaimDispatcher.claimSharedReward(QUEST_ID, quest, new RecordingTarget(PLAYER), claims, null));
        assertEquals(RewardClaimCheck.State.CHOICE_REQUIRED,
            RewardClaimDispatcher.check(claims, quest, PLAYER, QUEST_ID));

        BQ_Settings.noRewards = true;
        assertEquals(RewardClaimCheck.State.UNCLAIMED,
            RewardClaimDispatcher.check(claims, quest, PLAYER, QUEST_ID));
    }

    @Test
    void unconfiguredDisabledLootGroupDoesNotBlockEnabledCommandUnderNoRewards() {
        BQ_Settings.noRewards = true;

        QuestInstance quest = new QuestInstance();
        // Default groupId=-1 makes RewardLootGroup.canClaim() return false.
        RewardLootGroup unconfiguredLoot = new RewardLootGroup();
        RewardCommand enabledCmd = new RewardCommand();
        enabledCmd.command = "say loot_bypassed";
        enabledCmd.ignoreDisabled = true;
        quest.getRewards().add(1, unconfiguredLoot);
        quest.getRewards().add(2, enabledCmd);
        quest.setComplete(PLAYER, 100L);

        RecordingTarget target = new RecordingTarget(PLAYER);
        QuestClaimPersistence claims = new QuestClaimPersistence(new DirectoryWorldStorage(tempDir.resolve("world_loot")));

        RewardClaimStatus status = RewardClaimDispatcher.claimSharedReward(
            QUEST_ID, quest, target, claims, new LootRegistry());

        assertEquals(RewardClaimStatus.CLAIMED, status);
        assertTrue(quest.hasClaimed(PLAYER));
        assertEquals(List.of("say loot_bypassed"), target.commands);
    }

    @Test
    void maybeLoadDefaultsOnStartupPreservesLoadedStateOnCorruptAndSymlinkedDefaults() throws IOException {
        Path corruptDir = tempDir.resolve("corrupt_loaded");
        Files.createDirectories(corruptDir);
        Files.writeString(corruptDir.resolve(QuestDefaultsIo.DEFAULT_FILE), "{broken", StandardCharsets.UTF_8);

        QuestDatabase quests = new QuestDatabase();
        QuestInstance existing = new QuestInstance();
        existing.setProperty(NativeProps.NAME, "Existing");
        quests.put(QUEST_ID, existing);
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestLine line = new QuestLine();
        line.setProperty(NativeProps.NAME, "Existing Line");
        lines.put(LINE_ID, line);
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.EDIT_MODE, true);

        assertFalse(CommonBootstrap.maybeLoadDefaultsOnStartup(
            JsonDocumentStore.Outcome.LOADED, true, corruptDir.toString(), quests, lines, settings));
        assertEquals("Existing", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
        assertEquals("Existing Line", lines.get(LINE_ID).getProperty(NativeProps.NAME));
        assertTrue(settings.getProperty(NativeProps.EDIT_MODE));

        Path realDir = createSampleDefaults("symlink_target", "Symlink Quest");
        Path symlinkDir = tempDir.resolve("symlink_defaults");
        Files.createDirectories(symlinkDir);
        Path symlinkFile = symlinkDir.resolve(QuestDefaultsIo.DEFAULT_FILE);
        boolean symlinkCreated = false;
        try {
            Files.createSymbolicLink(symlinkFile, realDir.resolve(QuestDefaultsIo.DEFAULT_FILE));
            symlinkCreated = true;
        } catch (UnsupportedOperationException | SecurityException | IOException ignored) {
            // Windows without developer mode or elevated privileges denies symlink creation.
        }
        if (symlinkCreated) {
            assertFalse(CommonBootstrap.maybeLoadDefaultsOnStartup(
                JsonDocumentStore.Outcome.LOADED, true, symlinkDir.toString(), quests, lines, settings));
            assertEquals("Existing", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
            assertEquals("Existing Line", lines.get(LINE_ID).getProperty(NativeProps.NAME));
            assertTrue(settings.getProperty(NativeProps.EDIT_MODE));
        }
    }

    private Path createSampleDefaults(String dirName, String questName) throws IOException {
        Path dir = tempDir.resolve(dirName);
        QuestDatabase sourceQuests = new QuestDatabase();
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NAME, questName);
        sourceQuests.put(QUEST_ID, quest);

        QuestLineDatabase sourceLines = new QuestLineDatabase();
        QuestLine line = new QuestLine();
        line.setProperty(NativeProps.NAME, "Starter");
        line.put(QUEST_ID, new QuestLineEntry(0, 0, 24, 24));
        sourceLines.put(LINE_ID, line);

        QuestSettings sourceSettings = new QuestSettings();
        sourceSettings.setProperty(NativeProps.EDIT_MODE, true);

        QuestDefaultsIo.save(dir, null, sourceQuests, sourceLines, sourceSettings);
        return dir;
    }

    private static ItemTypeSpec spec(String id, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        spec.amount = amount;
        return spec;
    }

    private static class RecordingTarget implements RewardClaimTarget {
        private final UUID playerId;
        final List<String> items = new ArrayList<>();
        final List<Long> xpGrants = new ArrayList<>();
        final List<String> commands = new ArrayList<>();
        final List<String> scores = new ArrayList<>();
        final List<UUID> completedQuests = new ArrayList<>();

        RecordingTarget(UUID playerId) {
            this.playerId = playerId;
        }

        @Override
        public UUID playerId() {
            return playerId;
        }

        @Override
        public String playerName() {
            return "Tester";
        }

        @Override
        public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) {
            items.add(itemId + "x" + amount);
            return true;
        }

        @Override
        public boolean grantXp(long xp) {
            xpGrants.add(xp);
            return true;
        }

        @Override
        public boolean runCommand(String command, boolean asPlayer) {
            commands.add(command);
            return true;
        }

        @Override
        public boolean setScore(String objective, int value, boolean relative) {
            scores.add(objective + "=" + value);
            return true;
        }

        @Override
        public boolean completeQuest(UUID questId, long timestampMillis) {
            completedQuests.add(questId);
            return true;
        }

        @Override
        public long nowMillis() {
            return 12345L;
        }
    }
}
