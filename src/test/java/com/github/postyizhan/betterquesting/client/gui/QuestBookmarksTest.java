package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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

class QuestBookmarksTest {
    private static final String WORLD = "world:Adventure";
    private static final String SERVER = "server:example.test:25565";
    private static final QuestBookmarks.Entry FIRST =
        new QuestBookmarks.Entry(new UUID(0, 1), null, QuestLineSource.ALL_QUESTS_TITLE, "找铁");
    private static final QuestBookmarks.Entry SECOND =
        new QuestBookmarks.Entry(new UUID(0, 2), new UUID(1, 2), "Caves", "Find gold");
    private static final String FIRST_ENTRY = "\"00000000-0000-0000-0000-000000000001\"";
    private static final String VALID =
        "{\"alice\":{\"world:Adventure\":{" + FIRST_ENTRY + ":{\"line\":null,\"lineName\":\"All\",\"title\":\"First\"}}}}";

    @TempDir
    Path directory;
    private final List<String> warnings = new ArrayList<>();
    private final Logger logger = (Logger) LogManager.getLogger(QuestBookmarks.class);
    private final AbstractAppender capture = new AbstractAppender("bookmark warnings", null, null, true, Property.EMPTY_ARRAY) {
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

    @Test
    void savesByPlayerAndLocationAndPreservesOrderAcrossRestarts() {
        Path file = directory.resolve("config").resolve(QuestBookmarks.FILE_NAME);
        var store = new QuestBookmarks(file);
        var aliceWorld = store.profile("Alice", WORLD);
        assertFalse(Files.exists(file));
        assertTrue(warnings.isEmpty());
        assertTrue(aliceWorld.toggle(FIRST));
        assertTrue(store.profile("ALICE", WORLD).toggle(SECOND));
        assertTrue(store.profile("Bob", WORLD).toggle(SECOND));
        assertTrue(store.profile("Alice", SERVER).toggle(FIRST));

        var restarted = new QuestBookmarks(file);
        assertEquals(List.of(FIRST, SECOND), restarted.profile("alice", WORLD).entries());
        assertEquals(List.of(SECOND), restarted.profile("bob", WORLD).entries());
        assertEquals(List.of(FIRST), restarted.profile("alice", SERVER).entries());
        assertTrue(restarted.profile("bob", SERVER).entries().isEmpty());
        assertTrue(restarted.profile("aLiCe", WORLD).removeAll(Set.of(FIRST.questId(), SECOND.questId())));
        assertTrue(warnings.isEmpty());

        var reloaded = new QuestBookmarks(file);
        assertTrue(reloaded.profile("alice", WORLD).entries().isEmpty());
        assertEquals(List.of(SECOND), reloaded.profile("bob", WORLD).entries());
        assertEquals(List.of(FIRST), reloaded.profile("alice", SERVER).entries());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "{", "[]", "{\"alice\":[]}", VALID + " true",
        "{\"alice\":{\"world:Adventure\":{\"0-0-0-0-1\":{\"line\":null,\"lineName\":\"All\",\"title\":\"First\"}}}}",
        "{\"alice\":{\"world:Adventure\":{" + FIRST_ENTRY +
            ":{\"line\":null,\"lineName\":\"All\",\"title\":\"First\"}," +
            "\"00000000-0000-0000-0000-000000000002\":{\"line\":null,\"lineName\":\"All\",\"title\":12}}}}"
    })
    void corruptedConfigFallsBackToAnEmptyListAndWarnsOnce(String contents) throws IOException {
        Path file = directory.resolve(QuestBookmarks.FILE_NAME);
        Files.writeString(file, contents);
        var store = new QuestBookmarks(file);
        assertTrue(store.profile("alice", WORLD).entries().isEmpty());
        assertTrue(store.profile("alice", WORLD).entries().isEmpty());
        assertTrue(store.profile("bob", SERVER).entries().isEmpty());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("using an empty list"));
        assertEquals(contents, Files.readString(file));
        assertTrue(store.profile("alice", WORLD).toggle(FIRST));
        assertEquals(List.of(FIRST), new QuestBookmarks(file).profile("alice", WORLD).entries());
        assertEquals(1, warnings.size());
    }

    @Test
    void failedSaveKeepsThePreviousSelection() throws IOException {
        Path file = directory.resolve(QuestBookmarks.FILE_NAME);
        var profile = new QuestBookmarks(file).profile("alice", WORLD);
        assertTrue(profile.toggle(FIRST));
        Path original = Files.move(file, directory.resolve("original.json"));
        Files.createDirectory(file);
        Files.createFile(file.resolve("keep"));

        assertFalse(profile.toggle(SECOND));
        assertEquals(List.of(FIRST), profile.entries());
        assertEquals(List.of(FIRST), new QuestBookmarks(original).profile("alice", WORLD).entries());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("Could not save quest bookmarks"));
    }
}
