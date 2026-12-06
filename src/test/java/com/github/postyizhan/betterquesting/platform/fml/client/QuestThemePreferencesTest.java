package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class QuestThemePreferencesTest {
    private static final Set<String> THEMES = Set.of("default", "dark_blue");

    @TempDir
    Path directory;
    private final List<String> warnings = new ArrayList<>();
    private final Logger logger = (Logger) LogManager.getLogger(QuestThemePreferences.class);
    private final AbstractAppender capture = new AbstractAppender("theme warnings", null, null, true, Property.EMPTY_ARRAY) {
        @Override
        public void append(LogEvent event) {
            if (event.getLevel() == Level.WARN) warnings.add(event.getMessage().getFormattedMessage());
        }
    };

    @BeforeEach
    void captureWarnings() {
        capture.start();
        logger.addAppender(capture);
    }

    @AfterEach
    void stopCapturingWarnings() {
        logger.removeAppender(capture);
        capture.stop();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "{", "[]", "{}", "{\"theme\":123}", "{\"theme\":\"../dark_blue\"}",
        "{\"theme\":\"dark_blue\",\"theme\":\"default\"}", "{\"theme\":\"dark_blue\"} true"
    })
    void corruptedConfigFallsBackToDefaultAndWarnsOnlyOnce(String contents) throws IOException {
        Path file = directory.resolve(QuestThemePreferences.FILE_NAME);
        Files.writeString(file, contents);

        var preferences = new QuestThemePreferences(file);

        assertEquals("default", preferences.selectedTheme(THEMES));
        assertEquals("default", preferences.selectedTheme(THEMES));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("using default"));
        assertEquals(contents, Files.readString(file));
    }

    @Test
    void absentConfigDefaultsSilentlyUntilTheFirstApply() {
        Path file = directory.resolve("config").resolve(QuestThemePreferences.FILE_NAME);
        var preferences = new QuestThemePreferences(file);

        assertEquals("default", preferences.selectedTheme(THEMES));
        assertTrue(warnings.isEmpty());
        assertFalse(Files.exists(file));
    }

    @Test
    void unavailableSavedIdShowsDefaultAndWarnsOnceWhileThePackIsAbsent() throws IOException {
        Path file = directory.resolve(QuestThemePreferences.FILE_NAME);
        Files.writeString(file, "{\"theme\":\"removed_pack\"}");
        var preferences = new QuestThemePreferences(file);

        assertEquals("default", preferences.selectedTheme(THEMES));
        assertEquals("default", preferences.selectedTheme(THEMES));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("removed_pack"));
        assertEquals("removed_pack", preferences.selectedTheme(Set.of("default", "removed_pack")));
    }
}
