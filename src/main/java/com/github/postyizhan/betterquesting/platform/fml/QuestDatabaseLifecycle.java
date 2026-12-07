package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.storage.StorageRecoveryReport;
import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Rejected;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.storage.QuestDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestDatabasePersistence.EditResult;
import com.github.postyizhan.betterquesting.storage.migration.MigrationReport;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Server lifecycle for the shared quest and quest-line document. */
public final class QuestDatabaseLifecycle {
    static final String EDITORS_PATH = "QuestEditors.txt";
    private static final int MAX_EDITORS_BYTES = 16 * 1024;
    private final WorldStorage storage;
    private final QuestDatabase quests;
    private final QuestLineDatabase questLines;
    private final QuestDatabasePersistence persistence;
    private final String build;
    private boolean retryOnWorldSave;
    private boolean availableForEdit;
    private Set<UUID> editors = Set.of();

    public QuestDatabaseLifecycle(
        WorldStorage storage,
        QuestDatabase quests,
        QuestLineDatabase questLines,
        String build
    ) {
        this(storage, quests, questLines, build, new StorageRecoveryReport());
    }

    QuestDatabaseLifecycle(WorldStorage storage, QuestDatabase quests, QuestLineDatabase questLines,
        String build, StorageRecoveryReport recovery) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.quests = Objects.requireNonNull(quests, "quests");
        this.questLines = Objects.requireNonNull(questLines, "questLines");
        this.persistence = new QuestDatabasePersistence(
            quests,
            questLines,
            new JsonDocumentStore(storage, recovery),
            new MigrationReport(storage, build));
        this.build = build;
    }

    public JsonDocumentStore.Outcome onServerStarted() throws IOException {
        availableForEdit = false;
        editors = Set.of();
        JsonDocumentStore.Outcome outcome = persistence.load();
        if (outcome != JsonDocumentStore.Outcome.QUARANTINED) {
            try {
                editors = storage.read(EDITORS_PATH, input -> {
                    byte[] raw = input.readNBytes(MAX_EDITORS_BYTES + 1);
                    if (raw.length > MAX_EDITORS_BYTES) throw new IOException("Editor list exceeds byte limit");
                    return parseEditors(new String(raw, StandardCharsets.UTF_8));
                }).orElseGet(Set::of);
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn("Could not load BetterQuesting {}", EDITORS_PATH, failure);
            }
            availableForEdit = true;
        }
        return outcome;
    }

    private static Set<UUID> parseEditors(String text) throws IOException {
        Set<UUID> ids = new HashSet<>();
        for (String source : text.split("\\R")) {
            String line = source.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            try {
                UUID id = UUID.fromString(line);
                if (!id.toString().equals(line)) throw new IllegalArgumentException();
                ids.add(id);
            } catch (IllegalArgumentException malformed) {
                throw new IOException("Editor list requires one canonical lowercase UUID per line", malformed);
            }
        }
        return Set.copyOf(ids);
    }

    boolean isQuestEditor(UUID playerId) {
        return availableForEdit && playerId != null && editors.contains(playerId);
    }

    EditResult editQuests(long expectedRevision, QuestEditPayload edit) throws IOException, Rejected {
        if (!availableForEdit) throw new Rejected(Reason.DATABASE_UNAVAILABLE);
        return persistence.edit(expectedRevision, edit, build);
    }

    EditResult editLines(QuestLineEditRequest edit) throws IOException, Rejected {
        if (!availableForEdit) throw new Rejected(Reason.DATABASE_UNAVAILABLE);
        return persistence.edit(edit, build);
    }

    QuestLineCatalog editLineCatalog() throws Rejected {
        if (!availableForEdit) throw new Rejected(Reason.DATABASE_UNAVAILABLE);
        return persistence.lineCatalog();
    }

    long editRevision() {
        return persistence.editRevision();
    }

    /** Reads the definition fields and revision on the same server tick as the edit or inspection. */
    Snapshot editSnapshot(UUID id) {
        synchronized (persistence) {
            var quest = id == null || !availableForEdit ? null : quests.get(id);
            return quest == null ? null : Snapshot.capture(editRevision(), quest.getProperty(NativeProps.NAME),
                quest.getProperty(NativeProps.DESC), quest);
        }
    }

    /** Captures the order and dependencies on the same server tick as the revision. */
    QuestTreeSnapshot editTreeSnapshot(UUID lineId) throws Rejected {
        if (!availableForEdit) throw new Rejected(Reason.DATABASE_UNAVAILABLE);
        long revision = editRevision();
        synchronized (quests) {
            synchronized (questLines) {
                var line = lineId == null ? null : questLines.get(lineId);
                if (lineId != null && line == null) throw new Rejected(Reason.UNKNOWN_LINE);
                Map<UUID, QuestTreeSnapshot.Node> graph = new HashMap<>();
                quests.forEach((id, quest) -> {
                    if (quest == null) return;
                    Map<UUID, RequirementType> parents = new HashMap<>();
                    for (UUID parent : quest.getRequirements()) parents.put(parent, quest.getRequirementType(parent));
                    graph.put(id, new QuestTreeSnapshot.Node(quest.getProperty(NativeProps.NAME), parents));
                });
                var order = line == null ? graph.keySet().stream().sorted().toList()
                    : line.orderedEntries().map(Map.Entry::getKey).filter(graph::containsKey).toList();
                int ranked = line instanceof QuestLine concrete
                    ? (int) order.stream().filter(concrete::hasExplicitOrder).count() : 0;
                return new QuestTreeSnapshot(revision, lineId, order, ranked, graph);
            }
        }
    }

    public void onWorldSave() throws IOException {
        onWorldSave(false);
    }

    public void onWorldSave(boolean worldBeingDeleted) throws IOException {
        if (worldBeingDeleted) {
            availableForEdit = false;
            retryOnWorldSave = false;
            persistence.clearDatabases();
            return;
        }
        if (!retryOnWorldSave) {
            persistence.save(build);
            return;
        }

        try {
            persistence.save(build);
        } finally {
            retryOnWorldSave = false;
            persistence.clearDatabases();
        }
    }

    public void onServerStopping() throws IOException {
        onServerStopping(false);
    }

    public void onServerStopping(boolean worldBeingDeleted) throws IOException {
        availableForEdit = false;
        if (worldBeingDeleted || persistence.isWritesDisabled()) {
            retryOnWorldSave = false;
            persistence.clearDatabases();
            return;
        }

        try {
            persistence.save(build);
        } catch (IOException | RuntimeException failure) {
            retryOnWorldSave = true;
            throw failure;
        }

        try {
            storage.flush();
        } finally {
            retryOnWorldSave = false;
            persistence.clearDatabases();
        }
    }

    public boolean isRetryOnWorldSave() {
        return retryOnWorldSave;
    }

    public boolean isWritesDisabled() {
        return persistence.isWritesDisabled();
    }

    public Optional<MigrationReport.Update> lastMigrationReport() {
        return persistence.lastMigrationReport();
    }

    public boolean isSessionBlocked() {
        return persistence.isSessionBlocked();
    }
}
