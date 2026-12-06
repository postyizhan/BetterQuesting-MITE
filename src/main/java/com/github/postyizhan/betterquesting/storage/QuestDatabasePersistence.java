package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.core.storage.json.JsonSchemaFields;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Rejected;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.storage.migration.MigrationReport;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Persistence boundary for the shared world-scoped quest and quest-line document.
 *
 * <p>The upstream document also contains {@code questSettings}. This port does not interpret that
 * root here because {@link QuestSettingsPersistence} owns the active settings lifecycle. When a
 * compatible database document already contains it, this boundary retains an opaque copy and
 * includes that copy in later database saves. It neither creates nor updates embedded settings.
 */
public final class QuestDatabasePersistence {
    public static final String PATH = "QuestDatabase.json";
    private static final String EDIT_REVISION = "miteQuestEditRevision";
    private static final String RETIRED_QUESTS = "miteRetiredQuests";

    private final QuestDatabase quests;
    private final QuestLineDatabase questLines;
    private final JsonDocumentStore store;
    private final MigrationReport migrationReport;
    private NBTBase preservedEmbeddedQuestSettings;
    private Optional<MigrationReport.Update> lastMigrationReport = Optional.empty();
    private boolean writesDisabled;
    private boolean sessionBlocked;
    private long editRevision;

    public QuestDatabasePersistence(
        QuestDatabase quests,
        QuestLineDatabase questLines,
        JsonDocumentStore store
    ) {
        this(quests, questLines, store, null);
    }

    public QuestDatabasePersistence(
        QuestDatabase quests,
        QuestLineDatabase questLines,
        JsonDocumentStore store,
        MigrationReport migrationReport
    ) {
        this.quests = Objects.requireNonNull(quests, "quests");
        this.questLines = Objects.requireNonNull(questLines, "questLines");
        this.store = Objects.requireNonNull(store, "store");
        this.migrationReport = migrationReport;
    }

    /** Loads both databases as one unit, clearing both whenever the document cannot be applied. */
    public JsonDocumentStore.Outcome load() throws IOException {
        return load(stage -> {});
    }

    /** Reports the boundaries of a successful document read and root validation. */
    synchronized JsonDocumentStore.Outcome load(Consumer<LoadStage> onStageComplete) throws IOException {
        writesDisabled = true;
        editRevision = 0;
        if (sessionBlocked) {
            clearDatabases();
            return JsonDocumentStore.Outcome.QUARANTINED;
        }
        preservedEmbeddedQuestSettings = null;
        lastMigrationReport = Optional.empty();
        clearDatabases();
        JsonDocumentStore.LoadResult result;
        try {
            result = store.load(PATH, true);
        } catch (IOException | RuntimeException failure) {
            clearDatabases();
            throw failure;
        }

        if (result.outcome() != JsonDocumentStore.Outcome.LOADED) {
            clearDatabases();
            writesDisabled = result.outcome() != JsonDocumentStore.Outcome.ABSENT;
            if (result.outcome() == JsonDocumentStore.Outcome.ABSENT && migrationReport != null) {
                try {
                    lastMigrationReport = migrationReport.recordUnresolvedTaskFactories(quests);
                    if (lastMigrationReport.isPresent()
                        && lastMigrationReport.orElseThrow().status() == MigrationReport.Status.BLOCKED) {
                        sessionBlocked = true;
                        writesDisabled = true;
                        return JsonDocumentStore.Outcome.QUARANTINED;
                    }
                } catch (IOException | RuntimeException failure) {
                    clearDatabases();
                    writesDisabled = true;
                    throw failure;
                }
            }
            return result.outcome();
        }
        onStageComplete.accept(LoadStage.DOCUMENT_READ);
        if (!JsonSchemaFields.isCompatibleMitePortFormat(result.root())) {
            clearDatabases();
            writesDisabled = true;
            store.quarantine(PATH);
            return JsonDocumentStore.Outcome.QUARANTINED;
        }

        if (!validDatabaseRoot(result.root())) {
            clearDatabases();
            writesDisabled = true;
            store.quarantine(PATH);
            return JsonDocumentStore.Outcome.QUARANTINED;
        }
        onStageComplete.accept(LoadStage.ROOT_VALIDATED);

        QuestDatabase loadedQuests = new QuestDatabase();
        QuestLineDatabase loadedQuestLines = new QuestLineDatabase();
        NBTBase loadedEmbeddedQuestSettings = result.root().hasKey("questSettings")
            ? result.root().getTag("questSettings").copy()
            : null;
        try {
            loadedQuests.readFromNBT(NbtCompat.getListOrEmpty(result.root(), "questDatabase"), false);
            loadedQuestLines.readFromNBT(NbtCompat.getListOrEmpty(result.root(), "questLines"), false);
        } catch (RuntimeException failure) {
            clearDatabases();
            throw failure;
        }
        if (!readRetiredQuests(result.root(), loadedQuests)) {
            store.quarantine(PATH);
            return JsonDocumentStore.Outcome.QUARANTINED;
        }
        if (migrationReport != null) {
            try {
                lastMigrationReport = migrationReport.recordUnresolvedTaskFactories(loadedQuests);
                if (lastMigrationReport.isPresent()
                    && lastMigrationReport.orElseThrow().status() == MigrationReport.Status.BLOCKED) {
                    sessionBlocked = true;
                    clearDatabases();
                    writesDisabled = true;
                    return JsonDocumentStore.Outcome.QUARANTINED;
                }
            } catch (IOException | RuntimeException failure) {
                clearDatabases();
                writesDisabled = true;
                throw failure;
            }
        }
        replaceDatabases(loadedQuests, loadedQuestLines);
        preservedEmbeddedQuestSettings = loadedEmbeddedQuestSettings;
        if (result.root().hasKey(EDIT_REVISION)) editRevision = result.root().getLong(EDIT_REVISION);
        writesDisabled = false;
        return result.outcome();
    }

    enum LoadStage { DOCUMENT_READ, ROOT_VALIDATED }

    /** Saves both database roots through one atomic, readback-validated replacement. */
    public synchronized void save(String build) throws IOException {
        if (writesDisabled) {
            return;
        }
        save(build, editRevision);
    }

    /** Shares the writer and lock used by world saves. A failed save leaves the edit revision reusable. */
    public synchronized EditResult edit(long expectedRevision, QuestEditPayload edit, String build)
        throws IOException, Rejected {
        return edit(expectedRevision, build, save -> QuestEditTransaction.apply(quests, questLines, edit, save));
    }

    public synchronized EditResult edit(QuestLineEditRequest edit, String build) throws IOException, Rejected {
        return edit(edit.revision(), build, save -> QuestEditTransaction.apply(quests, questLines, edit, save));
    }

    private EditResult edit(long expectedRevision, String build, DefinitionEdit edit) throws IOException, Rejected {
        if (writesDisabled || editRevision == Long.MAX_VALUE) throw new Rejected(Reason.DATABASE_UNAVAILABLE);
        if (expectedRevision != editRevision) throw new Rejected(Reason.STALE_REVISION);
        long nextRevision = editRevision + 1;
        List<UUID> createdIds = edit.apply(() -> {
            save(build, nextRevision);
            editRevision = nextRevision;
        });
        return new EditResult(nextRevision, createdIds);
    }

    public synchronized long editRevision() {
        return editRevision;
    }

    public synchronized QuestLineCatalog lineCatalog() {
        return QuestLineCatalog.capture(editRevision, questLines);
    }

    public record EditResult(long revision, List<UUID> createdIds) {}

    @FunctionalInterface
    private interface DefinitionEdit {
        List<UUID> apply(QuestEditTransaction.Save save) throws IOException, Rejected;
    }

    private void save(String build, long revision) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        synchronized (quests) {
            synchronized (questLines) {
                root.setTag("questDatabase", quests.writeToNBT(new NBTTagList(), null));
                root.setTag("questLines", questLines.writeToNBT(new NBTTagList(), null));
                var retired = quests.retiredQuestIds();
                if (!retired.isEmpty()) {
                    root.setTag(RETIRED_QUESTS, UuidValueType.QUEST.writeIds(retired.stream().sorted().toList()));
                }
            }
        }
        if (preservedEmbeddedQuestSettings != null) {
            root.setTag("questSettings", preservedEmbeddedQuestSettings.copy());
        }
        if (revision > 0) root.setLong(EDIT_REVISION, revision);
        JsonSchemaFields.stamp(root, build);
        store.save(PATH, root, true);
    }

    public synchronized boolean isWritesDisabled() {
        return writesDisabled;
    }

    public synchronized Optional<MigrationReport.Update> lastMigrationReport() {
        return lastMigrationReport;
    }

    public synchronized boolean isSessionBlocked() {
        return sessionBlocked;
    }

    public void clearDatabases() {
        synchronized (quests) {
            synchronized (questLines) {
                quests.clear();
                questLines.clear();
            }
        }
    }

    private boolean validDatabaseRoot(NBTTagCompound root) {
        return root.hasKey("questDatabase")
            && root.hasKey("questLines")
            && NbtCompat.getTagId(root, "questDatabase") == 9
            && NbtCompat.getTagId(root, "questLines") == 9
            && (!root.hasKey(RETIRED_QUESTS) || NbtCompat.getTagId(root, RETIRED_QUESTS) == 9)
            && (!root.hasKey(EDIT_REVISION)
                || (NbtCompat.getTagId(root, EDIT_REVISION) == 4 && root.getLong(EDIT_REVISION) >= 0));
    }

    private boolean readRetiredQuests(NBTTagCompound root, QuestDatabase database) {
        NBTTagList retired = NbtCompat.getListOrEmpty(root, RETIRED_QUESTS);
        for (int index = 0; index < retired.tagCount(); index++) {
            UUID id = UuidValueType.QUEST.tryReadLongId(NbtCompat.getCompoundAt(retired, index)).orElse(null);
            if (id == null || database.containsKey(id) || database.isQuestRetired(id)) return false;
            database.retireQuest(id);
        }
        return true;
    }

    private void replaceDatabases(QuestDatabase loadedQuests, QuestLineDatabase loadedQuestLines) {
        synchronized (quests) {
            synchronized (questLines) {
                quests.replaceDefinitions(loadedQuests);
                questLines.setOrderedEntries(loadedQuestLines.getOrderedEntries());
            }
        }
    }
}
