package com.github.postyizhan.betterquesting.storage;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.core.storage.json.MalformedJsonDocumentException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestLootGroupsTest {
    @TempDir Path world;

    @Test
    void readsThePreservedWorldSnapshotWithoutWritingTheSource() throws IOException {
        String saved = """
            {"groups:9":{"0:10":{"ID:3":7,"name:8":"Orchard","weight:3":1,"rewards:9":{
              "0:10":{"ID:3":0,"weight:3":1,"items:9":{
                "0:10":{"id:8":"mite:260","Count:3":2,"Damage:2":0}
              }}
            }}}}
            """;
        Path source = world.resolve(QuestLootPersistence.PATH);
        Files.writeString(source, saved);
        QuestLootPersistence persistence = new QuestLootPersistence(world);
        Path backup = persistence.analyze().backupPath().orElseThrow();
        assertEquals(saved, Files.readString(backup));
        assertEquals(saved, Files.readString(source));
        Files.writeString(source, "{}");

        var group = persistence.loadGroups().orElseThrow().getValue(7);
        assertEquals("Orchard", group.name);
        assertEquals(2, group.getRandomReward(0).get(0).amount);
        assertEquals("{}", Files.readString(source));
    }

    @Test
    void rejectsMalformedRewardLists() throws IOException {
        Files.writeString(world.resolve(QuestLootPersistence.PATH),
            "{\"groups:9\":{\"0:10\":{\"rewards:8\":\"bad\"}}}");
        assertThrows(MalformedJsonDocumentException.class, new QuestLootPersistence(world)::loadGroups);
    }

    @Test
    void neverInterpretsAnUnknownFormatVersion() throws IOException {
        Files.writeString(world.resolve(QuestLootPersistence.PATH),
            "{\"mitePortFormat:8\":\"2\",\"groups:9\":{}}");
        assertTrue(new QuestLootPersistence(world).loadGroups().isEmpty());
    }
}
