package com.github.postyizhan.betterquesting.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerConfigStorageTest {
    @TempDir
    Path tempDir;

    @AfterEach
    void reset() {
        ServerConfigStorage.resetDefaults();
    }

    @Test
    void missingFileWritesDefaultsAndRoundTripsAllFields() throws Exception {
        Path file = tempDir.resolve(ServerConfigStorage.FILE_NAME);
        assertFalse(Files.exists(file));
        ServerConfigStorage.load(file);
        assertTrue(Files.isRegularFile(file));
        assertTrue(BQ_Settings.loadDefaultsOnStartup);
        assertFalse(BQ_Settings.unrestrictAdminCommands);
        assertFalse(ServerConfigStorage.spawnWithBook);
        assertFalse(ServerConfigStorage.syncQuestRewards);
        assertFalse(ServerConfigStorage.hideUpdates);

        BQ_Settings.loadDefaultsOnStartup = false;
        BQ_Settings.unrestrictAdminCommands = true;
        BQ_Settings.logNullQuests = false;
        BQ_Settings.noRewards = true;
        BQ_Settings.defaultDir = "config/custom_bq/";
        ServerConfigStorage.spawnWithBook = true;
        ServerConfigStorage.syncQuestRewards = true;
        ServerConfigStorage.hideUpdates = true;
        ServerConfigStorage.save();

        ServerConfigStorage.resetDefaults();
        ServerConfigStorage.load(file);
        assertFalse(BQ_Settings.loadDefaultsOnStartup);
        assertTrue(BQ_Settings.unrestrictAdminCommands);
        assertFalse(BQ_Settings.logNullQuests);
        assertTrue(BQ_Settings.noRewards);
        assertEquals("config/custom_bq/", BQ_Settings.defaultDir);
        assertTrue(ServerConfigStorage.spawnWithBook);
        assertTrue(ServerConfigStorage.syncQuestRewards);
        assertTrue(ServerConfigStorage.hideUpdates);
    }

    @Test
    void corruptJsonFallsBackToDefaultsWithoutThrowing() throws Exception {
        Path file = tempDir.resolve(ServerConfigStorage.FILE_NAME);
        Files.writeString(file, "{not valid json", StandardCharsets.UTF_8);
        ServerConfigStorage.load(file);
        assertTrue(BQ_Settings.loadDefaultsOnStartup);
        assertFalse(BQ_Settings.unrestrictAdminCommands);
        assertFalse(ServerConfigStorage.spawnWithBook);
    }

    @Test
    void nonObjectRootBlankDirAndWrongTypesFallBackSafely() throws Exception {
        Path file = tempDir.resolve(ServerConfigStorage.FILE_NAME);
        Files.writeString(file, "[]", StandardCharsets.UTF_8);
        ServerConfigStorage.load(file);
        assertTrue(BQ_Settings.loadDefaultsOnStartup);

        Files.writeString(file, """
            {
              "loadDefaultsOnStartup": "not-a-bool",
              "defaultDir": "   ",
              "spawnWithBook": 123
            }
            """, StandardCharsets.UTF_8);
        ServerConfigStorage.load(file);
        assertTrue(BQ_Settings.loadDefaultsOnStartup);
        assertEquals("config/betterquesting/", BQ_Settings.defaultDir);
        assertFalse(ServerConfigStorage.spawnWithBook);
    }
}
