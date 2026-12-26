package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.storage.QuestDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class QuestDatabaseTest {
    @Test
    void uuidRoundTrips() {
        QuestDatabase source = new QuestDatabase();
        UUID id = UUID.randomUUID();
        source.createNew(id);
        QuestDatabase loaded = new QuestDatabase();
        loaded.readFromNBT(source.writeToNBT(new NBTTagList(), null), false);
        assertNotNull(loaded.get(id));
    }

    @Test
    void readsLegacyQuestId() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("questID", 42);
        tag.setTag("properties", new NBTTagCompound());
        tag.setTag("tasks", new NBTTagList());
        tag.setTag("rewards", new NBTTagList());
        NBTTagList list = new NBTTagList();
        list.appendTag(tag);
        QuestDatabase database = new QuestDatabase();
        database.readFromNBT(list, false);
        assertNotNull(database.get(UuidConverter.convertLegacyId(42)));
    }

    static Stream<Arguments> wrongLegacyQuestIdTypes() {
        return Stream.of(
            Arguments.of("byte", new NBTTagByte("questID", (byte) 42)),
            Arguments.of("short", new NBTTagShort("questID", (short) 42)),
            Arguments.of("long", new NBTTagLong("questID", 42L)),
            Arguments.of("double", new NBTTagDouble("questID", 42D))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("wrongLegacyQuestIdTypes")
    void wrongNumericLegacyQuestIdTypesAreIgnoredWithoutReaderCrash(String ignored, NBTBase questId) {
        NBTTagCompound definition = new NBTTagCompound();
        definition.setTag("questID", questId);
        NBTTagList definitions = new NBTTagList();
        definitions.appendTag(definition);
        QuestDatabase database = new QuestDatabase();

        assertDoesNotThrow(() -> database.readFromNBT(definitions, false));
        assertTrue(database.isEmpty());

        NBTTagCompound progress = new NBTTagCompound();
        progress.setTag("questID", questId.copy());
        NBTTagList progressEntries = new NBTTagList();
        progressEntries.appendTag(progress);
        assertDoesNotThrow(() -> database.readProgressFromNBT(progressEntries, false));
        assertTrue(database.isEmpty());
    }

    @Test
    void removalCleansOtherRequirements() {
        QuestDatabase database = new QuestDatabase();
        UUID removedId = UUID.randomUUID();
        UUID dependentId = UUID.randomUUID();
        IQuest removed = database.createNew(removedId);
        IQuest dependent = database.createNew(dependentId);
        dependent.getRequirements().add(removedId);
        assertSame(removed, database.remove(removedId));
        assertFalse(dependent.getRequirements().contains(removedId));
    }

    @Test
    void removeValueAlsoCleansOtherRequirements() {
        Set<UUID> dirtyPlayers = new HashSet<>();
        QuestDatabase database = new QuestDatabase(dirtyPlayers::add);
        UUID removedId = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        IQuest removed = database.createNew(removedId);
        IQuest dependent = database.createNew(UUID.randomUUID());
        dependent.getRequirements().add(removedId);
        removed.setComplete(player, 1L);
        dirtyPlayers.clear();
        assertEquals(removedId, database.removeValue(removed));
        assertFalse(dependent.getRequirements().contains(removedId));
        assertEquals(Set.of(player), dirtyPlayers);
    }

    @Test
    void removalApisNotifyDirtySinkAfterReleasingDatabaseMonitor() {
        AtomicReference<QuestDatabase> databaseRef = new AtomicReference<>();
        AtomicBoolean databaseLockHeld = new AtomicBoolean();
        Set<UUID> dirtyPlayers = new HashSet<>();
        QuestDatabase database = new QuestDatabase(player -> {
            databaseLockHeld.set(Thread.holdsLock(databaseRef.get()));
            dirtyPlayers.add(player);
        });
        databaseRef.set(database);
        UUID questId = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        database.createNew(questId).setComplete(player, 1L);
        dirtyPlayers.clear();

        database.remove(questId);

        assertFalse(databaseLockHeld.get());
        assertEquals(Set.of(player), dirtyPlayers);

        UUID secondPlayer = UUID.randomUUID();
        IQuest secondQuest = database.createNew(UUID.randomUUID());
        secondQuest.setComplete(secondPlayer, 2L);
        databaseLockHeld.set(false);
        dirtyPlayers.clear();

        database.removeValue(secondQuest);

        assertFalse(databaseLockHeld.get());
        assertEquals(Set.of(secondPlayer), dirtyPlayers);
    }

    @Test
    void nullQuestIsSkippedByConfigAndProgressPersistence() {
        QuestDatabase database = new QuestDatabase();
        UUID nullId = UUID.randomUUID();
        database.put(nullId, null);
        assertDoesNotThrow(() -> database.writeToNBT(new NBTTagList(), null));
        assertDoesNotThrow(() -> database.writeProgressToNBT(new NBTTagList(), null));
        assertEquals(0, database.writeToNBT(new NBTTagList(), null).tagCount());
        assertEquals(0, database.writeProgressToNBT(new NBTTagList(), null).tagCount());

        NBTTagCompound progress = com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType.QUEST.writeId(nullId);
        NBTTagList progressList = new NBTTagList();
        progressList.appendTag(progress);
        assertDoesNotThrow(() -> database.readProgressFromNBT(progressList, false));
    }

    @Test
    void perPlayerProgressOmitsQuestWithoutCompletionOrTaskData() {
        QuestDatabase database = new QuestDatabase();
        UUID completed = UUID.randomUUID();
        database.createNew(completed).setComplete(UUID.fromString("00000000-0000-0000-0000-000000000001"), 1L);
        database.createNew(UUID.randomUUID());

        NBTTagList progress = database.writeProgressToNBT(new NBTTagList(),
            java.util.List.of(UUID.fromString("00000000-0000-0000-0000-000000000001")));

        assertEquals(1, progress.tagCount());
    }

    @Test
    void partialTaskProgressUsersAreRetiredAndMarkedDirtyOnRemoveAndReload(@TempDir Path dir) throws IOException {
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000099");
        UUID deletedByRemove = UUID.fromString("00000000-0000-0000-0000-000000000101");
        UUID deletedByReplace = UUID.fromString("00000000-0000-0000-0000-000000000102");
        UUID keptQuest = UUID.fromString("00000000-0000-0000-0000-000000000103");
        UUID optionalPlayer = UUID.fromString("00000000-0000-0000-0000-000000000098");
        UUID placeholderPlayer = UUID.fromString("00000000-0000-0000-0000-000000000097");

        Set<UUID> dirty = new HashSet<>();
        QuestDatabase quests = new QuestDatabase(dirty::add);
        QuestLineDatabase lines = new QuestLineDatabase();

        // Quest with ONLY partial TaskHunt progress (never completed).
        QuestInstance q1 = (QuestInstance) quests.createNew(deletedByRemove);
        TaskHunt hunt = new TaskHunt();
        hunt.required = 5;
        NBTTagCompound huntProg = new NBTTagCompound();
        NBTTagList up = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", player.toString());
        entry.setInteger("value", 2);
        up.appendTag(entry);
        huntProg.setTag("userProgress", up);
        hunt.readProgressFromNBT(huntProg, false);
        q1.getTasks().add(0, hunt);

        // Quest with ONLY TaskOptionalRetrieval.skippedUsers and a separate TaskPlaceholder quest.
        QuestInstance q2 = (QuestInstance) quests.createNew(deletedByReplace);
        TaskOptionalRetrieval opt = new TaskOptionalRetrieval();
        opt.skip(optionalPlayer);
        q2.getTasks().add(0, opt);

        quests.createNew(keptQuest);

        DirectoryWorldStorage storage = new DirectoryWorldStorage(dir);
        JsonDocumentStore store = new JsonDocumentStore(storage);
        QuestDatabasePersistence dbPersistence = new QuestDatabasePersistence(quests, lines, store);
        QuestProgressPersistence progressPersistence = new QuestProgressPersistence(quests, store, storage);

        // Save progress BEFORE deletion so the on-disk file still references deletedByRemove.
        progressPersistence.savePlayer(player);

        // Attach placeholder progress after snapshotPlayer (which intentionally rejects placeholder saves).
        TaskPlaceholder placeholder = new TaskPlaceholder();
        NBTTagCompound rawProg = new NBTTagCompound();
        NBTTagList completed = new NBTTagList();
        completed.appendTag(new NBTTagString("", placeholderPlayer.toString()));
        rawProg.setTag("completeUsers", completed);
        placeholder.setTaskProgressData(rawProg);
        q2.getTasks().add(1, placeholder);

        // 1. remove() retires ID and marks player with partial task progress dirty.
        dirty.clear();
        assertNotNull(quests.remove(deletedByRemove));
        assertTrue(quests.isQuestRetired(deletedByRemove));
        assertTrue(dirty.contains(player));

        // 2. replaceDefinitionsAndMarkDirty() retires absent IDs and marks optional/placeholder users dirty.
        dirty.clear();
        QuestDatabase staged = new QuestDatabase();
        staged.createNew(keptQuest);
        quests.replaceDefinitionsAndMarkDirty(staged);
        assertTrue(quests.isQuestRetired(deletedByRemove));
        assertTrue(quests.isQuestRetired(deletedByReplace));
        assertTrue(dirty.contains(optionalPlayer));
        assertTrue(dirty.contains(placeholderPlayer));

        // Save DB with retired IDs and reload progress into a fresh DB: must NOT be BLOCKED.
        dbPersistence.save("test");
        QuestDatabase reloaded = new QuestDatabase();
        QuestLineDatabase reloadedLines = new QuestLineDatabase();
        QuestDatabasePersistence reloadedDb = new QuestDatabasePersistence(reloaded, reloadedLines, store);
        assertEquals(JsonDocumentStore.Outcome.LOADED, reloadedDb.load());
        assertTrue(reloaded.isQuestRetired(deletedByRemove));
        assertTrue(reloaded.isQuestRetired(deletedByReplace));

        QuestProgressPersistence reloadedProgress = new QuestProgressPersistence(reloaded, store, storage);
        QuestProgressPersistence.LoadReport report = reloadedProgress.load();
        assertNotEquals(QuestProgressPersistence.LoadStatus.BLOCKED, report.status());

        // 3. Re-adding a previously retired ID via replaceDefinitions removes it from retiredQuestIds.
        QuestDatabase restored = new QuestDatabase();
        restored.createNew(deletedByRemove);
        restored.createNew(keptQuest);
        reloaded.replaceDefinitions(restored);
        assertFalse(reloaded.isQuestRetired(deletedByRemove));
        assertTrue(reloaded.isQuestRetired(deletedByReplace));

        // 4. retireAllAndClear() retires remaining IDs and marks their partial-progress users dirty.
        UUID finalPlayer = UUID.fromString("00000000-0000-0000-0000-000000000096");
        Set<UUID> allDirty = new HashSet<>();
        QuestDatabase dbAll = new QuestDatabase(allDirty::add);
        QuestInstance qAll = (QuestInstance) dbAll.createNew(keptQuest);
        TaskOptionalRetrieval optAll = new TaskOptionalRetrieval();
        optAll.skip(finalPlayer);
        qAll.getTasks().add(0, optAll);
        dbAll.retireAllAndClear();
        assertTrue(dbAll.isEmpty());
        assertTrue(dbAll.isQuestRetired(keptQuest));
        assertEquals(Set.of(finalPlayer), allDirty);
    }
}
