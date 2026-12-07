package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.core.storage.json.MalformedJsonDocumentException;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.core.storage.json.OversizedJsonDocumentException;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Safe boundary for upstream QuestProgress.json and QuestProgress/&lt;uuid&gt;.json data. */
public final class QuestProgressPersistence {
    public static final String LEGACY_PATH = "QuestProgress.json";
    public static final String DIRECTORY = "QuestProgress";
    public static final long MAX_DOCUMENT_BYTES = 8L * 1024L * 1024L;
    private static final String TASK_PROGRESS_FORMAT = "miteTaskProgressFormat";
    private static final String NATIVE_TASK_PROGRESS_VERSION = "1";
    private static final String COMMAND_PROGRESS_VERSION = "2";
    private static final java.util.regex.Pattern STORAGE_SIDECAR = java.util.regex.Pattern.compile(
        "(\\.bak(\\.tmp)?|\\.tmp|(\\.bak)?\\.corrupt-\\d{8}-\\d{6}-\\d{3}(-\\d+)?)");

    private final QuestDatabase quests;
    private final JsonDocumentStore store;
    private final WorldStorage storage;
    private final NbtJsonCodec codec = new NbtJsonCodec();
    private final LegacyQuestProgressImporter.MigrationIo migrationIo;
    private final Map<UUID, LegacyQuestProgressImporter.ExpectedOutput> legacyManifestDirty =
        new LinkedHashMap<>();
    private boolean legacyMigrationActive;

    public QuestProgressPersistence(QuestDatabase quests, WorldStorage storage) {
        this(quests, new JsonDocumentStore(storage), storage,
            new LegacyQuestProgressImporter.NioMigrationIo());
    }

    QuestProgressPersistence(QuestDatabase quests, WorldStorage storage,
        LegacyQuestProgressImporter.MigrationIo migrationIo) {
        this(quests, new JsonDocumentStore(storage), storage, migrationIo);
    }

    public QuestProgressPersistence(QuestDatabase quests, JsonDocumentStore store, WorldStorage storage) {
        this(quests, store, storage, new LegacyQuestProgressImporter.NioMigrationIo());
    }

    private QuestProgressPersistence(QuestDatabase quests, JsonDocumentStore store,
        WorldStorage storage, LegacyQuestProgressImporter.MigrationIo migrationIo) {
        this.quests = Objects.requireNonNull(quests, "quests");
        this.store = Objects.requireNonNull(store, "store");
        this.storage = Objects.requireNonNull(storage, "storage");
        this.migrationIo = Objects.requireNonNull(migrationIo, "migrationIo");
    }

    /** Loads every canonical per-player file as one transaction. Legacy data is never auto-linked. */
    public synchronized LoadReport load() throws IOException {
        clearProgress();
        legacyMigrationActive = false;
        legacyManifestDirty.clear();
        Optional<LegacyMigrationReport> legacyMigration = Optional.empty();
        Set<UUID> retiredQuests = quests.retiredQuestIds();
        LegacyMigrationReport legacy = recoverLegacyProgress(retiredQuests);
        if (legacy.status() != MigrationStatus.ABSENT) {
            legacyMigration = Optional.of(legacy);
            if (legacy.status() != MigrationStatus.MIGRATED) {
                LoadStatus status = switch (legacy.status()) {
                    case QUARANTINED -> LoadStatus.QUARANTINED;
                    case OVERSIZED -> LoadStatus.OVERSIZED;
                    case BLOCKED -> LoadStatus.BLOCKED;
                    case ABSENT -> LoadStatus.ABSENT;
                    case MIGRATED -> throw new IllegalStateException("handled above");
                };
                return new LoadReport(status, List.of(), legacy.issues(), legacyMigration);
            }
            legacyMigrationActive = true;
        }

        Set<String> files = new TreeSet<>(storage.list(DIRECTORY, ".json"));
        if (!legacyMigrationActive) {
            for (String backup : storage.list(DIRECTORY, ".json.bak")) {
                String file = backup.substring(0, backup.length() - ".bak".length());
                if (parseCanonicalFileUuid(file).isPresent()) files.add(file);
            }
        }
        List<StagedPlayer> staged = new ArrayList<>();
        List<String> issues = new ArrayList<>();
        boolean oversized = false;
        boolean invalid = false;
        boolean blocked = false;
        for (String file : files) {
            Optional<UUID> pathUuid = parseCanonicalFileUuid(file);
            if (pathUuid.isEmpty()) {
                issues.add("invalid player progress filename: " + file);
                invalid = true;
                continue;
            }
            UUID uuid = pathUuid.orElseThrow();
            String path = DIRECTORY + "/" + file;
            try {
                var result = store.loadRecovering(path, Math.toIntExact(MAX_DOCUMENT_BYTES),
                    root -> JsonDocumentStore.countRecords(root, "questProgress"),
                    root -> readPlayerProgress(root, uuid, retiredQuests));
                if (result.outcome() == JsonDocumentStore.Outcome.QUARANTINED) {
                    issues.add(result.issue());
                    invalid = true;
                } else if (result.value() != null) {
                    staged.add(new StagedPlayer(uuid, result.value()));
                }
            } catch (OversizedJsonDocumentException tooLarge) {
                issues.add(path + ": " + tooLarge.getMessage());
                oversized = true;
            } catch (BlockedProgressException unsafe) {
                issues.add(path + ": " + unsafe.getMessage());
                blocked = true;
            }
        }
        if (!issues.isEmpty()) {
            LoadStatus status = oversized ? LoadStatus.OVERSIZED
                : invalid ? LoadStatus.QUARANTINED : blocked ? LoadStatus.BLOCKED : LoadStatus.QUARANTINED;
            return new LoadReport(status,
                List.of(), List.copyOf(issues), legacyMigration);
        }

        NBTTagList snapshot = quests.writeProgressToNBT(new NBTTagList(), null);
        try {
            for (StagedPlayer player : staged) {
                quests.readProgressFromNBT(NbtCompat.getListOrEmpty(player.root(), "questProgress"), true);
            }
        } catch (RuntimeException failure) {
            quests.readProgressFromNBT(snapshot, false);
            throw failure;
        }
        List<UUID> loaded = staged.stream().map(StagedPlayer::uuid).toList();
        return new LoadReport(loaded.isEmpty() ? LoadStatus.ABSENT : LoadStatus.LOADED,
            loaded, List.of(), legacyMigration);
    }

    private NBTTagCompound readPlayerProgress(NBTTagCompound root, UUID uuid, Set<UUID> retiredQuests)
        throws IOException {
        discardRetiredQuestProgress(root, retiredQuests);
        ValidationResult validation = validatePlayerRoot(root, uuid);
        if (validation.status() == ValidationStatus.INVALID) {
            throw new MalformedJsonDocumentException(validation.issue());
        }
        if (validation.status() == ValidationStatus.BLOCKED) {
            throw new BlockedProgressException(validation.issue());
        }
        return root;
    }

    private Optional<LegacyQuestProgressImporter.OutputRecovery> planOutputRecovery(UUID uuid, Set<UUID> retired)
        throws IOException {
        try {
            var plan = store.prepareRecovery(pathFor(uuid), Math.toIntExact(MAX_DOCUMENT_BYTES),
                root -> JsonDocumentStore.countRecords(root, "questProgress"),
                root -> readPlayerProgress(root, uuid, retired));
            if (plan.requiresRecovery()) {
                return Optional.of(new LegacyQuestProgressImporter.OutputRecovery(plan.restoresBackup(),
                    () -> store.applyRecovery(plan)));
            }
            return Optional.empty();
        } catch (BlockedProgressException | OversizedJsonDocumentException unsafe) {
            return Optional.empty();
        }
    }

    private LegacyMigrationReport recoverLegacyProgress(Set<UUID> retiredQuests) throws IOException {
        LegacyQuestProgressImporter.RecoverOutputs outputs = uuid -> planOutputRecovery(uuid, retiredQuests);
        LegacyMigrationReport legacy = importLegacy(true, outputs);
        if (legacy.status() == MigrationStatus.ABSENT) {
            if (!storage.exists(LEGACY_PATH + ".bak") || !storage.list(DIRECTORY, ".json").isEmpty()
                || !storage.list(DIRECTORY, ".json.bak").isEmpty()) {
                return legacy;
            }
        } else if (legacy.status() != MigrationStatus.QUARANTINED) {
            return legacy;
        }

        try {
            var result = store.recoverWithReader(LEGACY_PATH, legacyImporter()::validateRecoverySource);
            if (result.outcome() == JsonDocumentStore.Outcome.QUARANTINED) {
                return new LegacyMigrationReport(MigrationStatus.QUARANTINED, List.of(), Optional.empty(),
                    true, List.of(result.issue()));
            }
        } catch (OversizedJsonDocumentException oversized) {
            return new LegacyMigrationReport(MigrationStatus.OVERSIZED, List.of(), Optional.empty(),
                true, List.of(oversized.getMessage()));
        } catch (LegacyQuestProgressImporter.UnsupportedSource unsafe) {
            return new LegacyMigrationReport(MigrationStatus.BLOCKED, List.of(), Optional.empty(),
                true, List.of(unsafe.getMessage()));
        }
        return importLegacy(true, outputs);
    }

    /** A committed deletion may reach disk before the next player save. Keep all other IDs subject to validation. */
    private static void discardRetiredQuestProgress(NBTTagCompound root, Set<UUID> retiredQuests) {
        if (retiredQuests.isEmpty() || NbtCompat.getTagId(root, "questProgress") != 9) return;
        NBTTagList records = root.getTagList("questProgress");
        NBTTagList remaining = new NBTTagList();
        for (var record : NbtCompat.elements(records)) {
            if (record instanceof NBTTagCompound quest) {
                UUID id = scanQuestId(quest, "questProgress").id();
                if (id != null && retiredQuests.contains(id)) continue;
            }
            remaining.appendTag(record);
        }
        root.setTag("questProgress", remaining);
    }

    /** Saves exactly one player's progress using the upstream root shape and canonical UUID path. */
    public synchronized void savePlayer(UUID uuid) throws IOException {
        NBTTagCompound snapshot;
        try {
            snapshot = snapshotPlayer(uuid);
        } catch (IllegalStateException unsafeSnapshot) {
            throw new IOException(unsafeSnapshot.getMessage(), unsafeSnapshot);
        }
        savePlayer(uuid, snapshot);
    }

    public synchronized NBTTagCompound snapshotPlayer(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList records = quests.writeProgressToNBT(new NBTTagList(), List.of(uuid));
        boolean commandProgress = hasCommandProgress(records);
        if (commandProgress || quests.values().stream().anyMatch(quest -> quest != null && quest.getTasks().getEntries().stream()
                .anyMatch(entry -> savesNativeProgress(entry.getValue())))) {
            records = withoutEmptyTaskRecords(records);
            if (commandProgress) root.setString(TASK_PROGRESS_FORMAT, COMMAND_PROGRESS_VERSION);
            else if (NbtCompat.elements(records).stream().anyMatch(record ->
                    NbtCompat.getListOrEmpty((NBTTagCompound) record, "tasks").tagCount() > 0)) {
                root.setString(TASK_PROGRESS_FORMAT, NATIVE_TASK_PROGRESS_VERSION);
            }
        }
        root.setTag("questProgress", records);
        ValidationResult validation = validatePlayerRoot(root, uuid);
        if (validation.status() != ValidationStatus.ACCEPTED) {
            throw new IllegalStateException("Refusing unsafe player progress snapshot: " + validation.issue());
        }
        return root;
    }

    private static NBTTagList withoutEmptyTaskRecords(NBTTagList records) {
        NBTTagList result = new NBTTagList();
        for (int i = 0; i < records.tagCount(); i++) {
            NBTTagCompound quest = NbtCompat.getCompoundAt(records, i);
            NBTTagList tasks = NbtCompat.getListOrEmpty(quest, "tasks");
            NBTTagList populated = new NBTTagList();
            for (int j = 0; j < tasks.tagCount(); j++) {
                NBTTagCompound task = NbtCompat.getCompoundAt(tasks, j);
                if (!isEmptyTaskRecord(task)) populated.appendTag(task);
            }
            quest.setTag("tasks", populated);
            if (populated.tagCount() > 0 || NbtCompat.getListOrEmpty(quest, "completed").tagCount() > 0
                || quest.hasKey(QuestInstance.COMMAND_PROGRESS_TAG)) {
                result.appendTag(quest);
            }
        }
        return result;
    }

    private static boolean hasCommandProgress(NBTTagList quests) {
        return NbtCompat.elements(quests).stream().anyMatch(record ->
            record instanceof NBTTagCompound quest && quest.hasKey(QuestInstance.COMMAND_PROGRESS_TAG));
    }

    private static boolean isEmptyTaskRecord(NBTTagCompound task) {
        List<String> keys = NbtCompat.sortedKeys(task);
        if (keys.equals(List.of("index", "orig_prog", "taskID"))) {
            return NbtCompat.getTagId(task, "orig_prog") == 10 && task.getCompoundTag("orig_prog").hasNoTags();
        }
        return (keys.equals(List.of("completeUsers", "index", "taskID"))
            || keys.equals(List.of("completeUsers", "index", "taskID", "userProgress")))
            && NbtCompat.getTagId(task, "completeUsers") == 9 && task.getTagList("completeUsers").tagCount() == 0
            && (!task.hasKey("userProgress") || (NbtCompat.getTagId(task, "userProgress") == 9
                && task.getTagList("userProgress").tagCount() == 0));
    }

    public synchronized void savePlayer(UUID uuid, NBTTagCompound root) throws IOException {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(root, "root");
        ValidationResult validation = validatePlayerRoot(root, uuid);
        if (validation.status() != ValidationStatus.ACCEPTED) {
            throw new IOException("Refusing unsafe player progress snapshot: " + validation.issue());
        }
        LegacyQuestProgressImporter importer = null;
        LegacyQuestProgressImporter.ExpectedOutput intendedOutput = null;
        if (legacyMigrationActive) {
            importer = legacyImporter();
            importer.requireRefreshableState(legacyManifestDirty);
            intendedOutput = importer.expectedOutput(root);
        }
        store.save(pathFor(uuid), root, true);
        if (importer != null) {
            legacyManifestDirty.put(uuid, intendedOutput);
            try {
                importer.refreshCompleteMarker(legacyManifestDirty);
            } catch (IOException | RuntimeException failure) {
                throw new ManifestRefreshException(failure);
            }
            legacyManifestDirty.clear();
        }
    }

    /** The player file was replaced and the migration manifest still needs to be refreshed. */
    public static final class ManifestRefreshException extends IOException {
        private ManifestRefreshException(Throwable cause) {
            super("Saved player progress but could not refresh the legacy migration manifest", cause);
        }
    }

    public synchronized boolean deletePlayer(UUID uuid) throws IOException {
        Objects.requireNonNull(uuid, "uuid");
        LegacyQuestProgressImporter importer = null;
        if (legacyMigrationActive) {
            importer = legacyImporter();
            importer.requireRefreshableState(legacyManifestDirty);
        }
        boolean deletedBackup = storage.delete(pathFor(uuid) + ".bak");
        boolean deleted = storage.delete(pathFor(uuid)) || deletedBackup;
        if (importer != null && deleted) legacyManifestDirty.put(uuid,
            LegacyQuestProgressImporter.deletedOutput());
        if (importer != null && !legacyManifestDirty.isEmpty()) {
            importer.refreshCompleteMarker(legacyManifestDirty);
            legacyManifestDirty.clear();
        }
        return deleted;
    }

    /** Clears only progress, retaining the quest definitions for the next world/session. */
    public synchronized void clearProgress() {
        for (IQuest quest : quests.values()) {
            if (quest != null) {
                quest.resetUser(null, true);
            }
        }
    }

    /** Converts completion-only legacy data while retaining UUIDs exactly as stored. */
    public synchronized LegacyMigrationReport migrateLegacy() throws IOException {
        return importLegacy(true, null);
    }

    /** Parses and reports legacy data without attempting conversion or creating a timestamped backup. */
    public synchronized LegacyMigrationReport analyzeLegacy() throws IOException {
        return importLegacy(false, null);
    }

    private LegacyMigrationReport importLegacy(boolean migrate, LegacyQuestProgressImporter.RecoverOutputs recovery)
        throws IOException {
        java.nio.file.Path root = storage.getDataDirectory().orElse(null);
        if (root == null) {
            return new LegacyMigrationReport(MigrationStatus.ABSENT, List.of(), Optional.empty(),
                true, List.of());
        }
        LegacyQuestProgressImporter.Result result = legacyImporter(root).run(migrate, recovery);
        MigrationStatus status = switch (result.status()) {
            case ABSENT -> MigrationStatus.ABSENT;
            case MIGRATED -> MigrationStatus.MIGRATED;
            case BLOCKED -> MigrationStatus.BLOCKED;
            case QUARANTINED -> MigrationStatus.QUARANTINED;
            case OVERSIZED -> MigrationStatus.OVERSIZED;
        };
        if (migrate && status == MigrationStatus.MIGRATED) legacyMigrationActive = true;
        return new LegacyMigrationReport(status, result.users(), result.backupPath(), true,
            result.issues());
    }

    private LegacyQuestProgressImporter legacyImporter() throws IOException {
        java.nio.file.Path root = storage.getDataDirectory()
            .orElseThrow(() -> new IOException("BetterQuesting data directory is unavailable"));
        return legacyImporter(root);
    }

    private LegacyQuestProgressImporter legacyImporter(java.nio.file.Path root) {
        return new LegacyQuestProgressImporter(root, quests, codec, migrationIo);
    }

    public static String pathFor(UUID uuid) {
        return DIRECTORY + "/" + Objects.requireNonNull(uuid, "uuid") + ".json";
    }

    static Optional<UUID> parseCanonicalFileUuid(String file) {
        if (file == null || !file.endsWith(".json")) return Optional.empty();
        String value = file.substring(0, file.length() - ".json".length());
        try {
            UUID uuid = UUID.fromString(value);
            return uuid.toString().equals(value) ? Optional.of(uuid) : Optional.empty();
        } catch (IllegalArgumentException failure) {
            return Optional.empty();
        }
    }

    static boolean isStorageSidecar(String file) {
        int extension = file.indexOf(".json");
        return extension >= 0 && parseCanonicalFileUuid(file.substring(0, extension + 5)).isPresent()
            && STORAGE_SIDECAR.matcher(file.substring(extension + 5)).matches();
    }

    private static ValidationResult validateProgressRoot(NBTTagCompound root) {
        if (root.hasKey("mitePortFormat")) {
            if (NbtCompat.getTagId(root, "mitePortFormat") != 8) {
                return ValidationResult.invalid("mitePortFormat must be a string");
            }
            if (!"1".equals(root.getString("mitePortFormat"))) {
                return ValidationResult.blocked(
                    "unsupported future mitePortFormat: " + root.getString("mitePortFormat"));
            }
        }
        if (!root.hasKey("questProgress") || NbtCompat.getTagId(root, "questProgress") != 9) {
            return ValidationResult.invalid("expected questProgress list at document root");
        }
        return ValidationResult.accepted();
    }

    private ValidationResult validatePlayerRoot(NBTTagCompound root, UUID uuid) {
        ValidationResult rootValidation = validateProgressRoot(root);
        if (rootValidation.status() != ValidationStatus.ACCEPTED) return rootValidation;
        boolean nativeTasks = root.hasKey(TASK_PROGRESS_FORMAT);
        boolean commandProgressVersion = false;
        if (nativeTasks) {
            if (NbtCompat.getTagId(root, TASK_PROGRESS_FORMAT) != 8) {
                return ValidationResult.invalid(TASK_PROGRESS_FORMAT + " must be a string");
            }
            String version = root.getString(TASK_PROGRESS_FORMAT);
            commandProgressVersion = COMMAND_PROGRESS_VERSION.equals(version);
            if (!NATIVE_TASK_PROGRESS_VERSION.equals(version) && !commandProgressVersion) {
                return ValidationResult.blocked("unsupported " + TASK_PROGRESS_FORMAT + ": " + version);
            }
        }
        if (!commandProgressVersion && hasCommandProgress(root.getTagList("questProgress"))) {
            return ValidationResult.blocked("command progress requires " + TASK_PROGRESS_FORMAT + " "
                + COMMAND_PROGRESS_VERSION);
        }
        UserScan users = scanUsers(root);
        if (!users.issues().isEmpty()) return ValidationResult.invalid(users.issues().get(0));
        for (UUID found : nativeTasks ? users.users() : users.completionUsers()) {
            if (!uuid.equals(found)) {
                return ValidationResult.invalid("content UUID " + found + " does not match path UUID " + uuid);
            }
        }
        for (QuestRecordId quest : users.questIds()) {
            if (quests.get(quest.id()) == null) {
                return ValidationResult.blocked(quest.location() + " has unknown quest ID " + quest.id());
            }
        }
        if (nativeTasks) return validateNativeTaskProgress(root, uuid);
        if (users.nonEmptyTaskProgress()) {
            return ValidationResult.blocked("non-empty task progress is unsupported by completion-only persistence");
        }
        if (!users.emptyCompletionRecords().isEmpty()) {
            return ValidationResult.blocked(users.emptyCompletionRecords().get(0)
                + " has no completion record for the path player");
        }
        return ValidationResult.accepted();
    }

    private ValidationResult validateNativeTaskProgress(NBTTagCompound root, UUID uuid) {
        Set<UUID> questIds = new HashSet<>();
        for (var record : NbtCompat.elements(root.getTagList("questProgress"))) {
            // scanUsers already validated quest records, their IDs, and each completeUsers UUID.
            NBTTagCompound tag = (NBTTagCompound) record;
            UUID id = scanQuestId(tag, "questProgress").id();
            if (!questIds.add(id)) return ValidationResult.invalid("duplicate quest progress for " + id);
            IQuest quest = quests.get(id);
            NBTTagList tasks = NbtCompat.getListOrEmpty(tag, "tasks");
            boolean hasCommandProgress = tag.hasKey(QuestInstance.COMMAND_PROGRESS_TAG);
            boolean completed = NbtCompat.getListOrEmpty(tag, "completed").tagCount() > 0;
            if (hasCommandProgress && (completed || !validCommandProgress(tag, uuid))) {
                return ValidationResult.invalid("invalid command progress for " + id + " and path UUID " + uuid);
            }
            if (tasks.tagCount() == 0 && !completed && !hasCommandProgress) {
                return ValidationResult.blocked("empty progress record for " + id);
            }
            Set<Integer> indices = new HashSet<>();
            for (var entry : NbtCompat.elements(tasks)) {
                NBTTagCompound taskTag = (NBTTagCompound) entry;
                if (NbtCompat.getTagId(taskTag, "index") != 3 || NbtCompat.getTagId(taskTag, "taskID") != 8) {
                    return ValidationResult.invalid("task progress requires a task ID and index for " + id);
                }
                int index = taskTag.getInteger("index");
                if (index < 0 || !indices.add(index)) return ValidationResult.invalid("invalid or repeated task index " + index);
                var task = quest.getTasks().getValue(index);
                if (!(task instanceof TaskBase) || !task.getFactoryID().toString().equals(taskTag.getString("taskID"))) {
                    return ValidationResult.blocked("unsupported task progress for " + id + " at " + index);
                }
                ValidationResult validation = validateTaskRecord(taskTag, task, uuid);
                if (validation.status() != ValidationStatus.ACCEPTED) return validation;
            }
        }
        return ValidationResult.accepted();
    }

    private static boolean validCommandProgress(NBTTagCompound quest, UUID uuid) {
        String tag = QuestInstance.COMMAND_PROGRESS_TAG;
        if (NbtCompat.getTagId(quest, tag) != 10) return false;
        NBTTagCompound progress = quest.getCompoundTag(tag);
        String owner = uuid.toString();
        if (!NbtCompat.sortedKeys(progress).equals(List.of(owner)) || NbtCompat.getTagId(progress, owner) != 3) {
            return false;
        }
        int value = progress.getInteger(owner);
        return value > 0 && value < QuestInstance.COMMAND_PROGRESS_COMPLETE;
    }

    private static int counterTag(ITask task) {
        if (task instanceof TaskRetrieval || task instanceof TaskBlockBreak || task instanceof TaskCrafting) return 11;
        if (task instanceof TaskHunt || task instanceof TaskInteractItem) return 3;
        if (task instanceof TaskXP) return 4;
        return 0;
    }

    private static boolean savesNativeProgress(ITask task) {
        return task instanceof TaskCheckbox || task instanceof TaskLocation || task instanceof TaskMeeting
            || task instanceof TaskScoreboard || counterTag(task) != 0;
    }

    private static ValidationResult validateTaskRecord(NBTTagCompound tag, ITask task, UUID uuid) {
        List<String> keys = new ArrayList<>(NbtCompat.sortedKeys(tag));
        if (keys.remove(TaskOptionalRetrieval.SKIPPED_USERS)) {
            if (!(task instanceof TaskOptionalRetrieval)) {
                return ValidationResult.blocked("skipped users are only supported for optional retrieval");
            }
            if (NbtCompat.getTagId(tag, TaskOptionalRetrieval.SKIPPED_USERS) != 9) {
                return ValidationResult.invalid("skipped users must be a list");
            }
            NBTTagList skipped = tag.getTagList(TaskOptionalRetrieval.SKIPPED_USERS);
            if (skipped.tagCount() != 1 || skipped.tagAt(0).getId() != 8
                || !uuid.toString().equals(stringValue(skipped.tagAt(0)))) {
                return ValidationResult.invalid("invalid skipped user for the path UUID " + uuid);
            }
        }
        boolean hasCounters = keys.equals(List.of("completeUsers", "index", "taskID", "userProgress"));
        if (!hasCounters && !keys.equals(List.of("completeUsers", "index", "taskID"))) {
            return ValidationResult.blocked("unsupported task progress fields");
        }
        if (NbtCompat.getTagId(tag, "completeUsers") != 9 || (hasCounters && NbtCompat.getTagId(tag, "userProgress") != 9)) {
            return ValidationResult.invalid("task progress users must be lists");
        }
        NBTTagList completed = tag.getTagList("completeUsers");
        NBTTagList progress = NbtCompat.getListOrEmpty(tag, "userProgress");
        if (completed.tagCount() > 1 || progress.tagCount() > 1) {
            return ValidationResult.invalid("per-player task progress has multiple user entries");
        }
        if (progress.tagCount() == 0) return ValidationResult.accepted();
        String taskId = tag.getString("taskID");
        int counterTag = counterTag(task);
        if (counterTag == 0) return ValidationResult.blocked("task counters are unsupported for " + taskId);
        boolean scalar = counterTag != 11;
        String field = scalar ? "value" : "data";
        List<String> fields = scalar ? List.of("uuid", "value") : List.of("data", "uuid");
        NBTTagCompound counter = NbtCompat.getCompoundAt(progress, 0);
        if (counter == null || !NbtCompat.sortedKeys(counter).equals(fields)
            || NbtCompat.getTagId(counter, "uuid") != 8 || NbtCompat.getTagId(counter, field) != counterTag
            || !uuid.toString().equals(counter.getString("uuid"))) {
            return ValidationResult.invalid("invalid " + taskId + " counter for the path UUID " + uuid);
        }
        if (scalar) {
            if (NbtNumbers.readAsNumber(counter.getTag(field)).longValue() < 0) {
                return ValidationResult.invalid("negative " + taskId + " counter for " + uuid);
            }
        } else {
            for (int count : counter.getIntArray(field)) {
                if (count < 0) return ValidationResult.invalid("negative " + taskId + " counter for " + uuid);
            }
        }
        return ValidationResult.accepted();
    }

    private static UserScan scanUsers(NBTTagCompound root) {
        Set<UUID> users = new LinkedHashSet<>();
        Set<UUID> completionUsers = new LinkedHashSet<>();
        List<QuestRecordId> questIds = new ArrayList<>();
        List<String> issues = new ArrayList<>();
        List<String> emptyCompletionRecords = new ArrayList<>();
        NBTTagList quests = NbtCompat.getListOrEmpty(root, "questProgress");
        boolean nonEmptyTaskProgress = false;
        for (int i = 0; i < quests.tagCount(); i++) {
            NBTTagCompound quest = NbtCompat.getCompoundAt(quests, i);
            String questLocation = "questProgress[" + i + "]";
            if (quest == null) {
                issues.add(questLocation + " is not a compound");
                continue;
            }
            QuestIdScan questId = scanQuestId(quest, questLocation);
            if (questId.issue() == null) {
                questIds.add(new QuestRecordId(questId.id(), questLocation));
            } else {
                issues.add(questId.issue());
            }
            if (quest.hasKey("completed") && NbtCompat.getTagId(quest, "completed") != 9) {
                issues.add(questLocation + ".completed is not a list");
            }
            NBTTagList completed = NbtCompat.getListOrEmpty(quest, "completed");
            if (completed.tagCount() == 0) emptyCompletionRecords.add(questLocation);
            for (int j = 0; j < completed.tagCount(); j++) {
                NBTTagCompound item = NbtCompat.getCompoundAt(completed, j);
                String location = questLocation + ".completed[" + j + "]";
                if (item == null) {
                    issues.add(location + " is not a compound");
                    continue;
                }
                if (NbtCompat.getTagId(item, "uuid") != 8) {
                    issues.add(location + ".uuid is missing or is not a string");
                    continue;
                }
                addUuid(completionUsers, issues, item.getString("uuid"), location + ".uuid");
            }
            users.addAll(completionUsers);
            if (quest.hasKey("tasks") && NbtCompat.getTagId(quest, "tasks") != 9) {
                issues.add(questLocation + ".tasks is not a list");
            }
            TaskScan taskScan = scanTasks(NbtCompat.getListOrEmpty(quest, "tasks"),
                questLocation + ".tasks");
            users.addAll(taskScan.users());
            issues.addAll(taskScan.issues());
            nonEmptyTaskProgress |= taskScan.nonEmpty();
        }
        return new UserScan(
            users.stream().sorted(Comparator.comparing(UUID::toString)).toList(),
            completionUsers.stream().sorted(Comparator.comparing(UUID::toString)).toList(),
            List.copyOf(questIds), issues, nonEmptyTaskProgress, List.copyOf(emptyCompletionRecords));
    }

    private static QuestIdScan scanQuestId(NBTTagCompound quest, String location) {
        int highType = NbtCompat.getTagId(quest, "questIDHigh");
        int lowType = NbtCompat.getTagId(quest, "questIDLow");
        if (highType != 0 || lowType != 0) {
            if (highType != 4 || lowType != 4) {
                return QuestIdScan.invalid(location
                    + " quest ID must use long questIDHigh and questIDLow fields");
            }
            return QuestIdScan.valid(UuidValueType.QUEST.readId(quest));
        }
        if (NbtCompat.getTagId(quest, "questID") != 3) {
            return QuestIdScan.invalid(location + " legacy quest ID must use an int field");
        }
        try {
            return QuestIdScan.valid(UuidConverter.convertLegacyId(quest.getInteger("questID")));
        } catch (IllegalArgumentException invalid) {
            return QuestIdScan.invalid(location + " has an invalid legacy quest ID");
        }
    }

    private static TaskScan scanTasks(NBTTagList tasks, String location) {
        Set<UUID> users = new LinkedHashSet<>();
        List<String> issues = new ArrayList<>();
        boolean nonEmpty = tasks.tagCount() > 0;
        for (int i = 0; i < tasks.tagCount(); i++) {
            NBTTagCompound task = NbtCompat.getCompoundAt(tasks, i);
            String taskLocation = location + "[" + i + "]";
            if (task == null) {
                issues.add(taskLocation + " is not a compound");
                continue;
            }
            boolean hasCompleteUsers = task.hasKey("completeUsers");
            if (hasCompleteUsers && NbtCompat.getTagId(task, "completeUsers") != 9) {
                issues.add(taskLocation + ".completeUsers is not a list");
                continue;
            }
            if (hasCompleteUsers) {
                NBTTagList completeUsers = task.getTagList("completeUsers");
                for (int j = 0; j < completeUsers.tagCount(); j++) {
                    if (completeUsers.tagAt(j).getId() != 8) {
                        issues.add(taskLocation + ".completeUsers[" + j + "] is not a string");
                    } else {
                        addUuid(users, issues, stringValue(completeUsers.tagAt(j)),
                            taskLocation + ".completeUsers[" + j + "]");
                    }
                }
            }
        }
        return new TaskScan(users, issues, nonEmpty);
    }

    private static String stringValue(net.minecraft.NBTBase tag) {
        String value = tag.toString();
        return value.length() >= 2 && value.charAt(0) == '"' && value.charAt(value.length() - 1) == '"'
            ? value.substring(1, value.length() - 1) : value;
    }

    private static void addUuid(Set<UUID> users, List<String> issues, String value, String location) {
        try {
            UUID uuid = UUID.fromString(value);
            if (!uuid.toString().equals(value)) {
                issues.add(location + " is not a canonical UUID: " + value);
            } else {
                users.add(uuid);
            }
        } catch (IllegalArgumentException failure) {
            issues.add(location + " is not a UUID: " + value);
        }
    }

    private record UserScan(List<UUID> users, List<UUID> completionUsers,
                            List<QuestRecordId> questIds, List<String> issues,
                            boolean nonEmptyTaskProgress, List<String> emptyCompletionRecords) {
    }

    private record TaskScan(Set<UUID> users, List<String> issues, boolean nonEmpty) {
    }

    private record QuestRecordId(UUID id, String location) {
    }

    private record QuestIdScan(UUID id, String issue) {
        static QuestIdScan valid(UUID id) { return new QuestIdScan(id, null); }
        static QuestIdScan invalid(String issue) { return new QuestIdScan(null, issue); }
    }

    private enum ValidationStatus { ACCEPTED, BLOCKED, INVALID }

    private record ValidationResult(ValidationStatus status, String issue) {
        static ValidationResult accepted() { return new ValidationResult(ValidationStatus.ACCEPTED, null); }
        static ValidationResult blocked(String issue) { return new ValidationResult(ValidationStatus.BLOCKED, issue); }
        static ValidationResult invalid(String issue) { return new ValidationResult(ValidationStatus.INVALID, issue); }
    }

    private record StagedPlayer(UUID uuid, NBTTagCompound root) {
    }

    private static final class BlockedProgressException extends IOException {
        BlockedProgressException(String issue) {
            super(issue);
        }
    }

    public enum LoadStatus { ABSENT, LOADED, QUARANTINED, BLOCKED, OVERSIZED }

    public record LoadReport(LoadStatus status, List<UUID> loadedPlayers, List<String> issues,
                             Optional<LegacyMigrationReport> legacyMigration) {
        public LoadReport(LoadStatus status, List<UUID> loadedPlayers, List<String> issues) {
            this(status, loadedPlayers, issues, Optional.empty());
        }

        public LoadReport {
            loadedPlayers = List.copyOf(loadedPlayers);
            issues = List.copyOf(issues);
            legacyMigration = Objects.requireNonNull(legacyMigration, "legacyMigration");
        }
    }

    public enum MigrationStatus { ABSENT, MIGRATED, BLOCKED, QUARANTINED, OVERSIZED }

    public record LegacyMigrationReport(MigrationStatus status, List<UUID> discoveredUuids,
                                        Optional<java.nio.file.Path> backupPath,
                                        boolean sourcePreserved, List<String> issues) {
        public LegacyMigrationReport {
            discoveredUuids = List.copyOf(discoveredUuids);
            backupPath = Objects.requireNonNull(backupPath, "backupPath");
            issues = List.copyOf(issues);
        }
    }
}
