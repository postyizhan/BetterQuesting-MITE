package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import fi.dy.masa.malilib.config.ConfigTab;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigEnum;
import fi.dy.masa.malilib.config.options.ConfigString;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class M3Batch3ManyLibConfigsTest {
    @TempDir
    Path tempDir;

    @AfterEach
    void restore() {
        ClientSettingsStorage.setSyncListener(null);
        ClientSettingsStorage.setPath(null);
        BQ_Settings.curTheme = "betterquesting:light";
        BQ_Settings.useBookmark = true;
        BQ_Settings.notificationStyle = "title";
        BQ_Settings.guiWidth = -1;
        BQ_Settings.guiHeight = -1;
        BQ_Settings.viewModeAllQuestLine = false;
        QuestListHotkeys.syncFromSettings();
    }

    @Test
    void configsExposeThreeTabsAndSyncBidirectionallyWithBqSettings() {
        Path clientFile = tempDir.resolve(ClientSettingsStorage.FILE_NAME);
        ClientSettingsStorage.setPath(clientFile);
        ClientSettingsStorage.setSyncListener(QuestListHotkeys::syncFromSettings);

        QuestListHotkeys.Configs configs = QuestListHotkeys.configs();
        List<ConfigTab> tabs = configs.getConfigTabs();
        assertEquals(3, tabs.size());
        assertEquals("general", tabs.get(0).getUnlocalizedName());
        assertEquals("notifications", tabs.get(1).getUnlocalizedName());
        assertEquals("hotkey", tabs.get(2).getUnlocalizedName());

        // Mutate BQ_Settings -> syncFromSettings -> verify ManyLib option updated
        BQ_Settings.curTheme = "betterquesting:dark";
        BQ_Settings.useBookmark = false;
        BQ_Settings.notificationStyle = "classic";
        BQ_Settings.guiWidth = 800;
        BQ_Settings.guiHeight = 480;
        BQ_Settings.viewModeAllQuestLine = true;
        QuestListHotkeys.syncFromSettings();

        // Simulate ManyLib direct string/enum mutation without callback
        ((ConfigString) configs.getValues().stream()
            .filter(v -> v.getName().equals("betterquesting.curTheme"))
            .findFirst().orElseThrow())
            .setValueFromString("betterquesting:steel");
        ((ConfigBoolean) configs.getValues().stream()
            .filter(v -> v.getName().equals("betterquesting.useBookmark"))
            .findFirst().orElseThrow())
            .setValueFromString("true");
        ((ConfigEnum<?>) configs.getValues().stream()
            .filter(v -> v.getName().equals("betterquesting.notificationStyle"))
            .findFirst().orElseThrow())
            .setValueFromString("OFF");

        // applyToSettings() must overcome ManyLib 2.3.1's missing callbacks and persist to ClientSettingsStorage
        QuestListHotkeys.applyToSettings();
        assertEquals("betterquesting:steel", BQ_Settings.curTheme);
        assertTrue(BQ_Settings.useBookmark);
        assertEquals("off", BQ_Settings.notificationStyle);
        assertEquals(800, BQ_Settings.guiWidth);
        assertEquals(480, BQ_Settings.guiHeight);
        assertTrue(BQ_Settings.viewModeAllQuestLine);

        // Reload ClientSettingsStorage from disk
        BQ_Settings.curTheme = "reset";
        BQ_Settings.guiWidth = -1;
        BQ_Settings.viewModeAllQuestLine = false;
        ClientSettingsStorage.loadFrom(clientFile);
        assertEquals("betterquesting:steel", BQ_Settings.curTheme);
        assertEquals(800, BQ_Settings.guiWidth);
        assertTrue(BQ_Settings.viewModeAllQuestLine);
    }

    @Test
    void notificationStyleEnumMapsAllUpstreamValues() {
        assertEquals(QuestListHotkeys.NotificationStyle.TITLE,
            QuestListHotkeys.NotificationStyle.fromSetting("title"));
        assertEquals(QuestListHotkeys.NotificationStyle.CLASSIC,
            QuestListHotkeys.NotificationStyle.fromSetting("classic"));
        assertEquals(QuestListHotkeys.NotificationStyle.OFF,
            QuestListHotkeys.NotificationStyle.fromSetting("off"));
        assertEquals(QuestListHotkeys.NotificationStyle.TITLE,
            QuestListHotkeys.NotificationStyle.fromSetting(null));
        assertFalse(QuestListHotkeys.configs().getHotkeys().isEmpty());
    }

    @Test
    void loadStartupKeepsClientSettingsAuthoritativeOverStaleManyLibJson() throws Exception {
        Path clientFile = tempDir.resolve(ClientSettingsStorage.FILE_NAME);
        File manyLibFile = tempDir.resolve("betterquesting.json").toFile();

        // Write a stale ManyLib file with old theme + custom hotkey "G"
        String staleManyLib = """
            {
              "HotKeys": {
                "betterquesting.openQuests": {
                  "hotkey": {
                    "keys": "G"
                  }
                }
              },
              "Values": {
                "betterquesting.curTheme": "betterquesting:light",
                "betterquesting.useBookmark": true
              }
            }
            """;
        Files.writeString(manyLibFile.toPath(), staleManyLib, StandardCharsets.UTF_8);

        // Player changed theme & bookmark in BetterQuesting UI (ClientSettingsStorage)
        BQ_Settings.curTheme = "betterquesting:dark";
        BQ_Settings.useBookmark = false;
        ClientSettingsStorage.setPath(clientFile);
        ClientSettingsStorage.setSyncListener(QuestListHotkeys::syncFromSettings);
        ClientSettingsStorage.save();

        // Simulate next startup: load ClientSettingsStorage, then loadStartup(manyLibFile)
        BQ_Settings.curTheme = "betterquesting:light";
        BQ_Settings.useBookmark = true;
        ClientSettingsStorage.loadFrom(clientFile);
        QuestListHotkeys.configs().loadStartup(manyLibFile);

        assertEquals("betterquesting:dark", BQ_Settings.curTheme);
        assertFalse(BQ_Settings.useBookmark);
        String updatedManyLib = Files.readString(manyLibFile.toPath(), StandardCharsets.UTF_8);
        assertTrue(updatedManyLib.contains("betterquesting:dark"));
        assertTrue(updatedManyLib.contains("\"G\""));
        // Restore default keybind for subsequent tests
        QuestListHotkeys.openQuests().getKeybind().setValueFromString(QuestListHotkeys.OPEN_QUESTS_DEFAULT_KEYS);
    }
}
