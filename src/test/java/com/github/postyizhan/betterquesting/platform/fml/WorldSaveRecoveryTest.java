package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.core.storage.StorageRecoveryAssertions.assertIsolated;
import static com.github.postyizhan.betterquesting.core.storage.StorageRecoveryAssertions.isolatedFiles;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.StorageRecoveryReport;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore.Outcome;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocuments;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.LifeDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.NameCachePersistence;
import com.github.postyizhan.betterquesting.storage.PartyManagerPersistence;
import com.github.postyizhan.betterquesting.storage.QuestDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence.LoadStatus;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import com.github.postyizhan.betterquesting.storage.QuestSettingsPersistence;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldSaveRecoveryTest {
    private static final UUID QUEST = new UUID(0, 100);
    private static final UUID SECOND_QUEST = new UUID(0, 101);
    private static final UUID PLAYER = new UUID(0, 200);
    private static final UUID OTHER_PLAYER = new UUID(0, 201);
    private static final String BUILD = "test";

    @TempDir Path root;

    @Test
    void restoresSixProductionSnapshotsWithTheirPreviousRecords() throws IOException {
        DirectoryWorldStorage storage = new DirectoryWorldStorage(root);
        var report = new StorageRecoveryReport();
        var quests = new QuestDatabase();
        var lines = new QuestLineDatabase();
        var parties = new PartyManager();
        var lives = new LifeDatabase();
        var settings = new QuestSettings();
        var names = new NameCache();
        var database = new QuestDatabaseLifecycle(storage, quests, lines, BUILD, report);
        var progress = new QuestProgressLifecycle(storage, quests, report);
        var party = new PartyManagerLifecycle(storage, parties, BUILD, report);
        var life = new LifeDatabaseLifecycle(storage, lives, BUILD, report);
        var config = new QuestSettingsLifecycle(storage, settings, BUILD, report);
        var nameCache = new NameCacheLifecycle(storage, names, BUILD, report);

        assertEquals(LoadStatus.ABSENT, progress.onServerStarted().status());
        quests.createNew(QUEST).setComplete(PLAYER, 10L);
        lines.createNew(QUEST);
        parties.createNew(0).setStatus(PLAYER, EnumPartyStatus.OWNER);
        lives.setLives(PLAYER, 1);
        settings.setProperty(NativeProps.PACK_NAME, "first");
        names.updateName(PLAYER, "First", false);
        database.onWorldSave();
        progress.onWorldSave();
        party.onWorldSave();
        life.onWorldSave();
        config.onWorldSave();
        nameCache.onWorldSave();

        Map<String, byte[]> first = new LinkedHashMap<>();
        for (String path : List.of(QuestDatabasePersistence.PATH, QuestProgressPersistence.pathFor(PLAYER),
            PartyManagerPersistence.PATH, LifeDatabasePersistence.PATH, QuestSettingsPersistence.PATH,
            NameCachePersistence.PATH)) {
            first.put(path, Files.readAllBytes(root.resolve(path)));
        }

        quests.createNew(SECOND_QUEST).setComplete(PLAYER, 20L);
        parties.createNew(1).setStatus(OTHER_PLAYER, EnumPartyStatus.OWNER);
        lives.setLives(PLAYER, 2);
        settings.setProperty(NativeProps.PACK_NAME, "second");
        names.updateName(PLAYER, "Second", false);
        database.onWorldSave();
        progress.onWorldSave();
        party.onWorldSave();
        life.onWorldSave();
        config.onWorldSave();
        nameCache.onWorldSave();

        byte[] broken = "{\"broken\":".getBytes(StandardCharsets.UTF_8);
        for (var entry : first.entrySet()) {
            Path main = root.resolve(entry.getKey());
            assertArrayEquals(entry.getValue(), Files.readAllBytes(backup(main)));
            Files.write(main, broken);
        }

        assertEquals(Outcome.LOADED, database.onServerStarted());
        assertEquals(LoadStatus.LOADED, progress.onServerStarted().status());
        assertEquals(Outcome.LOADED, party.onServerStarted());
        assertEquals(Outcome.LOADED, life.onServerStarted());
        assertEquals(Outcome.LOADED, config.onServerStarted());
        assertEquals(Outcome.LOADED, nameCache.onServerStarted());
        assertEquals(1, quests.size());
        assertEquals(1, lines.size());
        assertEquals(10L, quests.get(QUEST).getCompletionInfo(PLAYER).getLong("timestamp"));
        assertEquals(1, parties.size());
        assertEquals(EnumPartyStatus.OWNER, parties.getValue(0).getStatus(PLAYER));
        assertEquals(1, lives.peekLives(PLAYER));
        assertEquals("first", settings.getProperty(NativeProps.PACK_NAME));
        assertEquals("First", names.getName(PLAYER));
        assertEquals(new StorageRecoveryReport.Summary(6, 6, 0, 6), report.summary());
        assertEquals(1, report.recoveries().get(0).loadedEntries());
        assertEquals(1, report.recoveries().get(1).loadedEntries());
        for (var entry : first.entrySet()) {
            Path main = root.resolve(entry.getKey());
            assertArrayEquals(entry.getValue(), Files.readAllBytes(main));
            assertArrayEquals(entry.getValue(), Files.readAllBytes(backup(main)));
            List<Path> quarantines = isolatedFiles(main);
            assertEquals(1, quarantines.size());
            assertArrayEquals(broken, Files.readAllBytes(quarantines.get(0)));
        }

        assertEquals(LoadStatus.LOADED, new QuestProgressLifecycle(storage, quests, report).onServerStarted().status());
        assertEquals(new StorageRecoveryReport.Summary(6, 6, 0, 6), report.summary());
    }

    @Test
    void doubleCorruptionUsesEmptyDatabaseAndReportsDiscardedRows() throws IOException {
        var storage = new DirectoryWorldStorage(root);
        var report = new StorageRecoveryReport();
        var quests = new QuestDatabase();
        var lines = new QuestLineDatabase();
        var database = new QuestDatabaseLifecycle(storage, quests, lines, BUILD, report);
        String invalid = """
            {
                "questDatabase:9": {"0:10": {"questID:3": 100}, "1:10": {"questID:3": 101}},
                "questLines:8": "invalid"
            }
            """;
        Path main = Files.writeString(root.resolve(QuestDatabasePersistence.PATH), invalid);
        Path backup = Files.writeString(backup(main), "{\"truncated\":");
        quests.createNew(SECOND_QUEST);
        lines.createNew(QUEST);

        assertEquals(Outcome.QUARANTINED, database.onServerStarted());
        assertTrue(quests.isEmpty());
        assertTrue(lines.isEmpty());
        assertEquals(1, isolatedFiles(main).size());
        assertEquals(1, isolatedFiles(backup).size());
        Path mainEvidence = assertIsolated(main, invalid.getBytes(StandardCharsets.UTF_8));
        Path backupEvidence = assertIsolated(backup, "{\"truncated\":".getBytes(StandardCharsets.UTF_8));
        assertTrue(mainEvidence.getFileName().toString().matches("QuestDatabase\\.json\\.corrupt-\\d{8}-\\d{6}-\\d{3}"));
        assertFalse(Files.exists(backup));
        database.onWorldSave();
        assertFalse(Files.exists(main));

        var logger = (Logger) BetterQuestingMod.LOGGER;
        var previousLevel = logger.getLevel();
        List<String> messages = new ArrayList<>();
        var capture = new AbstractAppender("world recovery test", null, null, true, Property.EMPTY_ARRAY) {
            @Override public void append(LogEvent event) {
                messages.add(event.getMessage().getFormattedMessage());
            }
        };
        capture.start();
        logger.setLevel(Level.INFO);
        logger.addAppender(capture);
        try {
            CommonBootstrap.logStorageRecovery(storage, report);
        } finally {
            logger.removeAppender(capture);
            logger.setLevel(previousLevel);
            capture.stop();
        }

        assertTrue(messages.stream().anyMatch(line -> line.contains("used empty/default data")
            && line.contains("discarded entries=2")));
        assertEquals(1, messages.stream().filter(line -> line.contains("storage recovery summary")
            && line.contains("restored files=0, isolated files=2, discarded entries=2")).count());
        var saved = JsonDocuments.parseObject(Files.readString(root.resolve(StorageRecoveryReport.PATH)));
        assertEquals(0, saved.get("restoredFiles").getAsInt());
        assertEquals(2, saved.get("isolatedFiles").getAsInt());
        assertEquals(2, saved.get("discardedEntries").getAsInt());
        var evidence = saved.getAsJsonArray("recoveries").get(0).getAsJsonObject().getAsJsonArray("isolated");
        assertEquals(2, evidence.size());
        assertEquals(backupEvidence.getFileName().toString(), evidence.get(0).getAsString());
        assertEquals(mainEvidence.getFileName().toString(), evidence.get(1).getAsString());
        assertEquals(Outcome.ABSENT, new QuestDatabaseLifecycle(storage, quests, lines, BUILD, report).onServerStarted());
        assertEquals(new StorageRecoveryReport.Summary(0, 2, 2, 0), report.summary());
    }

    @Test
    void healthyPrimaryWinsAndNextWriteReplacesABadBackup() throws IOException {
        var storage = new DirectoryWorldStorage(root);
        var report = new StorageRecoveryReport();
        var lives = new LifeDatabase();
        var lifecycle = new LifeDatabaseLifecycle(storage, lives, BUILD, report);
        lives.setLives(PLAYER, 1);
        lifecycle.onWorldSave();
        Path main = root.resolve(LifeDatabasePersistence.PATH);
        byte[] old = Files.readAllBytes(main);
        Files.writeString(backup(main), "corrupt backup");

        assertEquals(Outcome.LOADED, lifecycle.onServerStarted());
        assertEquals(1, lives.peekLives(PLAYER));
        assertTrue(report.recoveries().isEmpty());
        assertEquals("corrupt backup", Files.readString(backup(main)));
        lives.setLives(PLAYER, 2);
        lifecycle.onWorldSave();
        assertArrayEquals(old, Files.readAllBytes(backup(main)));
    }

    @Test
    void aBackupAloneSurvivesInterruptedRestoreAndExplicitDeletionDoesNotReviveIt() throws IOException {
        var storage = new DirectoryWorldStorage(root);
        var report = new StorageRecoveryReport();
        QuestDatabase quests = new QuestDatabase();
        var quest = quests.createNew(QUEST);
        var progress = new QuestProgressPersistence(quests,
            new JsonDocumentStore(storage, report), storage);
        quest.setComplete(PLAYER, 10L);
        progress.savePlayer(PLAYER);
        Path main = root.resolve(QuestProgressPersistence.pathFor(PLAYER));
        byte[] old = Files.readAllBytes(main);
        Files.move(main, backup(main));
        Files.writeString(main.resolveSibling(main.getFileName() + ".tmp"), "stale staged file");

        assertEquals(LoadStatus.LOADED, progress.load().status());
        assertEquals(10L, quest.getCompletionInfo(PLAYER).getLong("timestamp"));
        assertArrayEquals(old, Files.readAllBytes(main));
        assertEquals(new StorageRecoveryReport.Summary(1, 0, 0, 0), report.summary());
        assertTrue(progress.deletePlayer(PLAYER));
        assertFalse(Files.exists(backup(main)));
        assertEquals(LoadStatus.ABSENT, progress.load().status());
        assertFalse(quest.isComplete(PLAYER));
    }

    private static Path backup(Path path) {
        return path.resolveSibling(path.getFileName() + ".bak");
    }
}
