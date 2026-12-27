package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.platform.fml.BqUserCommand.RecoverOutcome;
import com.github.postyizhan.betterquesting.platform.fml.BqUserCommand.RecoverResult;
import com.github.postyizhan.betterquesting.platform.fml.QuestDefaultsIo.NameError;
import com.github.postyizhan.betterquesting.platform.fml.client.BqClientCommandHandler;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class M3Batch3CommandsTest {
    @TempDir
    Path tempDir;

    @Test
    void adminRouterCoversAll13SubcommandsAndRespectsUnrestrict() {
        String[] subs = {
            "edit", "hardcore", "reset", "complete", "delete", "default",
            "lives", "purge_hidden_quests", "check", "check_all",
            "cleanup_questline", "migrateprogress", "retryglobalprogress"
        };
        for (String sub : subs) {
            String[] args = switch (sub) {
                case "reset", "delete" -> new String[] { sub, "all" };
                case "complete" -> new String[] { sub, "all" };
                case "check" -> new String[] { sub, "Steve", UUID.randomUUID().toString() };
                case "check_all" -> new String[] { sub, "Steve" };
                default -> new String[] { sub };
            };
            assertEquals(QuestCommandRouter.Status.NO_PERMISSION,
                BqAdminCommand.ROUTER.route(args, false, false).status(), sub);
            assertEquals(QuestCommandRouter.Status.DISPATCH,
                BqAdminCommand.ROUTER.route(args, false, true).status(), sub);
            assertEquals(QuestCommandRouter.Status.DISPATCH,
                BqAdminCommand.ROUTER.route(args, true, false).status(), sub);
        }
        assertEquals(QuestCommandRouter.Status.WRONG_USAGE,
            BqAdminCommand.ROUTER.route(new String[] { "reset" }, true, false).status());
        assertEquals(QuestCommandRouter.Status.WRONG_USAGE,
            BqAdminCommand.ROUTER.route(new String[] { "delete" }, true, false).status());
        assertNull(BqAdminCommand.buildSelfTarget(null, "Steve"));
        assertNotNull(BqAdminCommand.buildSelfTarget(new UUID(1, 2), "Steve"));
    }

    @Test
    void userRouterCoversAll4Subcommands() {
        for (String sub : new String[] { "help", "refresh", "recover", "hardcore" }) {
            assertEquals(QuestCommandRouter.Status.DISPATCH,
                BqUserCommand.ROUTER.route(new String[] { sub }, false, false).status(), sub);
        }
        assertEquals(QuestCommandRouter.Status.WRONG_USAGE,
            BqUserCommand.ROUTER.route(new String[] { "unknown" }, true, false).status());
    }

    @Test
    void defaultsIoRejectsPathTraversalAndRoundTripsPreservingProgress() throws IOException {
        assertEquals(NameError.INVALID, QuestDefaultsIo.validateBackupName("../evil", true));
        assertEquals(NameError.INVALID, QuestDefaultsIo.validateBackupName("a/b", true));
        assertEquals(NameError.INVALID, QuestDefaultsIo.validateBackupName("a\\b", true));
        assertEquals(NameError.INVALID, QuestDefaultsIo.validateBackupName(".hidden", true));
        assertEquals(NameError.ARCHIVE, QuestDefaultsIo.validateBackupName("pack.json.gz", true));
        assertEquals(NameError.RESERVED, QuestDefaultsIo.validateBackupName("json", true));
        assertEquals(NameError.NONE, QuestDefaultsIo.validateBackupName("my_pack-1", true));
        assertThrows(IOException.class, () -> QuestDefaultsIo.resolveTarget(tempDir, "../escape", true));

        UUID player = new UUID(1, 1);
        UUID qId = new UUID(2, 1);
        UUID lId = new UUID(3, 1);
        QuestDatabase quests = new QuestDatabase();
        QuestInstance q = (QuestInstance) quests.createNew(qId);
        q.setProperty(NativeProps.NAME, "First Quest");
        q.setProperty(NativeProps.DESC, "Line1\nLine2");
        q.setComplete(player, 1234L);

        QuestLineDatabase lines = new QuestLineDatabase();
        QuestLine line = (QuestLine) lines.createNew(lId);
        line.setProperty(NativeProps.NAME, "Chapter 1");
        line.put(qId, new QuestLineEntry(0, 0, 24, 24));

        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.EDIT_MODE, true);
        settings.setProperty(NativeProps.HARDCORE, true);

        Path saved = QuestDefaultsIo.save(tempDir, "backup1", quests, lines, settings);
        assertTrue(Files.isRegularFile(saved));

        // Verify saved file stripped EDIT_MODE
        String jsonText = Files.readString(saved);
        assertFalse(jsonText.contains("\"edit_mode:1\": 1"));

        // Promote backup to DefaultQuests.json
        Path promoted = QuestDefaultsIo.setDefault(tempDir, "backup1");
        assertTrue(Files.isRegularFile(promoted));
        assertThrows(IOException.class, () -> QuestDefaultsIo.setDefault(tempDir, "DefaultQuests"));

        // Mutate quest name & keep EDIT_MODE/HARDCORE/progress; reload must preserve them!
        q.setProperty(NativeProps.NAME, "Temporary");
        q.setProperty(NativeProps.DESC, "50% done\nNext");
        Path loaded = QuestDefaultsIo.load(tempDir, null, quests, lines, settings);
        assertNotNull(loaded);
        assertEquals("First Quest", quests.get(qId).getProperty(NativeProps.NAME));
        assertTrue(quests.get(qId).isComplete(player));
        assertTrue(settings.getProperty(NativeProps.EDIT_MODE));
        assertTrue(settings.getProperty(NativeProps.HARDCORE));

        // Malformed questLines NBT must fail before mutating live state or wiping progress!
        Path badDefaults = tempDir.resolve(QuestDefaultsIo.DEFAULT_FILE);
        Files.writeString(badDefaults, """
            {
              "questDatabase:9": {},
              "questLines:8": "not-a-list"
            }
            """);
        assertThrows(IOException.class, () -> QuestDefaultsIo.load(tempDir, null, quests, lines, settings));
        assertEquals("First Quest", quests.get(qId).getProperty(NativeProps.NAME));
        assertTrue(quests.get(qId).isComplete(player));
        assertNotNull(lines.get(lId));

        // Export template.lang (must escape '%' -> '%%' and '\n' -> '%n')
        quests.get(qId).setProperty(NativeProps.DESC, "50% done\nNext");
        Path langFile = QuestDefaultsIo.exportLang(tempDir, null, quests, lines);
        String langText = Files.readString(langFile);
        assertTrue(langText.contains("quest." + qId + ".name=First Quest"));
        assertTrue(langText.contains("quest." + qId + ".desc=50%% done%nNext"));
        assertTrue(langText.contains("questline." + lId + ".name=Chapter 1"));
    }

    @Test
    void purgeHiddenQuestsAndCleanupQuestLinesWorkCorrectly() {
        UUID visible = new UUID(10, 1);
        UUID hidden = new UUID(10, 2);
        UUID dangling = new UUID(10, 3);
        UUID lineId = new UUID(11, 1);

        QuestDatabase quests = new QuestDatabase();
        quests.createNew(visible);
        quests.createNew(hidden);
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestLine line = (QuestLine) lines.createNew(lineId);
        line.put(visible, new QuestLineEntry(0, 0, 24, 24));
        line.put(dangling, new QuestLineEntry(30, 0, 24, 24));

        assertEquals(1, BqAdminCommand.purgeHiddenQuests(quests, lines));
        assertNotNull(quests.get(visible));
        assertNull(quests.get(hidden));

        assertEquals(1, BqAdminCommand.cleanupQuestLines(quests, lines));
        assertNotNull(line.get(visible));
        assertNull(line.get(dangling));
    }

    @Test
    void bqsLootDefaultSaveAndLoadRoundTrip() throws IOException {
        Path file = tempDir.resolve(BqsLootCommand.DEFAULT_LOOT_FILE);
        LootRegistry reg = new LootRegistry();
        LootGroup group = reg.createNew(1);
        group.name = "Common";
        group.weight = 10;
        BqsLootCommand.saveDefaultLoot(file, reg);

        LootRegistry loaded = new LootRegistry();
        assertEquals(1, BqsLootCommand.loadDefaultLoot(file, loaded));
        assertEquals("Common", loaded.getValue(1).name);
        assertEquals(10, loaded.getValue(1).weight);
    }

    @Test
    void clientCommandParserMatchesShowUuidOnly() {
        UUID id = UUID.randomUUID();
        assertEquals(id, BqClientCommandHandler.parseShowQuestId("/bq_client show " + id));
        assertEquals(id, BqClientCommandHandler.parseShowQuestId("  /BQ_CLIENT   SHOW   " + id + "  "));
        assertNull(BqClientCommandHandler.parseShowQuestId("/bq_client show not-a-uuid"));
        assertNull(BqClientCommandHandler.parseShowQuestId("/bq_client other " + id));
        assertNull(BqClientCommandHandler.parseShowQuestId("/say hello"));
        assertFalse(BqClientCommandHandler.tryHandle("/say hello"));
        assertTrue(BqClientCommandHandler.tryHandle("/bq_client show invalid"));
    }

    @Test
    void parseToggleHandlesCommonBooleanWords() {
        assertTrue(BqAdminCommand.parseToggle("true", false));
        assertTrue(BqAdminCommand.parseToggle("on", false));
        assertTrue(BqAdminCommand.parseToggle("1", false));
        assertFalse(BqAdminCommand.parseToggle("false", true));
        assertFalse(BqAdminCommand.parseToggle("off", true));
        assertFalse(BqAdminCommand.parseToggle("0", true));
        assertTrue(BqAdminCommand.parseToggle("invalid", true));
    }

    @Test
    void recoverProgressRefusesWhenBlockedAndMarksClaimedWhenWritable() throws IOException {
        UUID donor = new UUID(100, 1);
        UUID player = new UUID(100, 2);
        UUID questId = new UUID(200, 1);
        QuestDatabase quests = new QuestDatabase();
        QuestInstance quest = (QuestInstance) quests.createNew(questId);
        quest.getRewards().add(0, new RewardItem());
        quest.setComplete(donor, 4242L);
        List<QuestInstance> questList = List.of(quest);
        List<UUID> members = List.of(donor, player);

        // Blocked / null progress lifecycle MUST refuse and leave live quest untouched.
        RecoverOutcome blocked = BqUserCommand.recoverPlayerProgress(null, player, members, questList);
        assertEquals(RecoverResult.BLOCKED, blocked.result());
        assertEquals(0, blocked.count());
        assertFalse(quest.isComplete(player));
        assertFalse(quest.hasClaimed(player));

        // Writable lifecycle recovers completion, marks reward claimed, and marks player dirty.
        QuestProgressLifecycle lifecycle = new QuestProgressLifecycle(new DirectoryWorldStorage(tempDir), quests);
        lifecycle.onServerStarted();
        quest.setComplete(donor, 4242L);
        RecoverOutcome recovered = BqUserCommand.recoverPlayerProgress(lifecycle, player, members, questList);
        assertEquals(RecoverResult.RECOVERED, recovered.result());
        assertEquals(1, recovered.count());
        assertTrue(quest.isComplete(player));
        assertTrue(quest.hasClaimed(player));
        assertTrue(lifecycle.dirtyPlayersSnapshot().contains(player));

        // Running recover again finds nothing left to restore.
        RecoverOutcome empty = BqUserCommand.recoverPlayerProgress(lifecycle, player, members, questList);
        assertEquals(RecoverResult.EMPTY, empty.result());
        assertEquals(0, empty.count());
    }
}
