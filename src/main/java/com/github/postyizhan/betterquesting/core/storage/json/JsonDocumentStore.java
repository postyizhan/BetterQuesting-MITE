package com.github.postyizhan.betterquesting.core.storage.json;

import com.github.postyizhan.betterquesting.core.storage.StorageRecoveryReport;
import com.github.postyizhan.betterquesting.core.storage.StorageRecoveryReport.Recovery;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;
import net.minecraft.NBTTagCompound;

/**
 * Reads and writes BetterQuesting JSON documents over a {@link WorldStorage}.
 *
 * <p>Two upstream behaviours are reproduced here:
 * <ul>
 *   <li>A parse failure quarantines the file as {@code malformed_<name>.json} beside the original
 *       and reports an empty document, mirroring JsonHelper.java:185-195. See
 *       {@link #quarantineNameFor} for the literal naming rule.</li>
 *   <li>A write is validated by re-parsing the finished temporary file before it replaces the
 *       target, mirroring JsonHelper.java:247-255. A document that cannot be read back never
 *       replaces a good one.</li>
 * </ul>
 *
 * <p>Inherits {@link WorldStorage}'s same-path serialization requirement: call from the server main
 * thread or otherwise prevent concurrent access to one relative path.
 */
public final class JsonDocumentStore {
    private static final String QUARANTINE_PREFIX = "malformed_";
    private static final String QUARANTINE_SUFFIX = ".json";

    private final WorldStorage storage;
    private final NbtJsonCodec codec;
    private final NbtJsonDiagnostics diagnostics;
    private final StorageRecoveryReport recovery;

    public JsonDocumentStore(WorldStorage storage) {
        this(storage, new NbtJsonCodec(), NbtJsonDiagnostics.IGNORE);
    }

    public JsonDocumentStore(WorldStorage storage, StorageRecoveryReport recovery) {
        this(storage, new NbtJsonCodec(), NbtJsonDiagnostics.IGNORE, recovery);
    }

    public JsonDocumentStore(WorldStorage storage, NbtJsonCodec codec, NbtJsonDiagnostics diagnostics) {
        this(storage, codec, diagnostics, new StorageRecoveryReport());
    }

    private JsonDocumentStore(WorldStorage storage, NbtJsonCodec codec, NbtJsonDiagnostics diagnostics,
        StorageRecoveryReport recovery) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.codec = Objects.requireNonNull(codec, "codec");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
        this.recovery = Objects.requireNonNull(recovery, "recovery");
    }

    /**
     * Loads one document as NBT.
     *
     * <p>A missing file yields {@link Outcome#ABSENT}. Unreadable content yields
     * {@link Outcome#QUARANTINED} with an empty root, after copying the original aside; the original
     * is deliberately left in place so an administrator can inspect it, which means a repeated load
     * re-copies it. Genuine IO faults propagate rather than being reported as malformed, so a
     * transient disk error cannot be mistaken for data loss.
     */
    public LoadResult load(String relativePath, boolean format) throws IOException {
        Optional<NBTTagCompound> loaded;
        try {
            loaded = storage.read(relativePath,
                input -> codec.toNbt(JsonDocuments.parseObject(input), new NBTTagCompound(), format));
        } catch (MalformedJsonDocumentException malformed) {
            diagnostics.warn("An error occurred while loading JSON from file " + relativePath
                + ": " + malformed);
            String quarantinePath = quarantineCopy(relativePath);
            return new LoadResult(Outcome.QUARANTINED, new NBTTagCompound(), quarantinePath);
        }

        return loaded
            .map(root -> new LoadResult(Outcome.LOADED, root, null))
            .orElseGet(() -> new LoadResult(Outcome.ABSENT, new NBTTagCompound(), null));
    }

    /** Copies a document aside using the same recovery naming rule as a parse failure. */
    public String quarantine(String relativePath) throws IOException {
        return quarantineCopy(relativePath);
    }

    public <T> RecoveredDocument<T> loadRecovering(String path, ToIntFunction<NBTTagCompound> count,
        DocumentReader<T> reader) throws IOException {
        return loadRecovering(path, 0, count, reader);
    }

    /** Returns -1 when the expected list is missing or unreadable. */
    public static int countRecords(NBTTagCompound root, String key) {
        return NbtCompat.getTagId(root, key) == 9 ? root.getTagList(key).tagCount() : -1;
    }

    /**
     * Loads a world snapshot. The reader validates and decodes into detached state. Malformed
     * content permits a fallback, while read failures and unsupported data propagate unchanged.
     */
    public <T> RecoveredDocument<T> loadRecovering(String path, int maxBytes,
        ToIntFunction<NBTTagCompound> count, DocumentReader<T> reader) throws IOException {
        return applyRecovery(prepareRecovery(path, maxBytes, count, reader));
    }

    /** Recovers a JSON document with a format-specific reader that validates and counts its entries. */
    public RecoveredDocument<Integer> recoverWithReader(String path, WorldStorage.InputReader<Integer> reader)
        throws IOException {
        return applyRecovery(prepareRecovery(path, input -> {
            try {
                int count = reader.read(input);
                return new Candidate<>(count, OptionalInt.of(count), null);
            } catch (MalformedJsonDocumentException malformed) {
                return new Candidate<Integer>(null, malformed.entryCount(), malformed.getMessage());
            }
        }));
    }

    /** Validates both generations before applying any recovery changes on disk. */
    public <T> RecoveryPlan<T> prepareRecovery(String path, int maxBytes,
        ToIntFunction<NBTTagCompound> count, DocumentReader<T> reader) throws IOException {
        return prepareRecovery(path, input -> readCandidate(input, maxBytes, count, reader));
    }

    private <T> RecoveryPlan<T> prepareRecovery(String path, WorldStorage.InputReader<Candidate<T>> reader)
        throws IOException {
        Candidate<T> primary = storage.read(path, reader).orElseGet(Candidate::absent);
        Candidate<T> backup = primary.value() == null ? storage.read(path + ".bak", reader).orElseGet(Candidate::absent)
            : Candidate.absent();
        return new RecoveryPlan<>(path, primary, backup);
    }

    public <T> RecoveredDocument<T> applyRecovery(RecoveryPlan<T> plan) throws IOException {
        Candidate<T> primary = plan.primary;
        Candidate<T> backup = plan.backup;
        if (primary.value() != null) return new RecoveredDocument<>(Outcome.LOADED, primary.value(), null);
        if (!plan.requiresRecovery()) {
            return new RecoveredDocument<>(Outcome.ABSENT, null, null);
        }

        String path = plan.path;
        String backupPath = path + ".bak";
        List<String> isolated = new ArrayList<>(2);
        if (backup.problem() != null) isolated.add(storage.isolate(backupPath));
        if (primary.problem() != null) isolated.add(storage.isolate(path));
        String detail = path + ": " + primary.description() + "; " + backupPath + ": " + backup.description();
        OptionalInt discarded = primary.problem() != null ? primary.entryCount()
            : backup.problem() != null ? backup.entryCount() : OptionalInt.of(0);
        if (backup.value() != null) {
            storage.restoreBackup(path);
            recovery.record(new Recovery(path, Optional.of(backupPath), backup.entryCount().orElse(0),
                discarded, isolated, detail));
            return new RecoveredDocument<>(Outcome.LOADED, backup.value(), null);
        }
        recovery.record(new Recovery(path, Optional.empty(), 0, discarded, isolated, detail));
        return new RecoveredDocument<>(Outcome.QUARANTINED, null, detail);
    }

    private <T> Candidate<T> readCandidate(InputStream input, int maxBytes,
        ToIntFunction<NBTTagCompound> count, DocumentReader<T> reader) throws IOException {
        NBTTagCompound root;
        try {
            var document = JsonDocuments.parseObject(bounded(input, maxBytes));
            for (var entry : document.entrySet()) {
                if (entry.getKey().endsWith(":9") && !entry.getValue().isJsonObject()
                    && !entry.getValue().isJsonArray()) {
                    throw new MalformedJsonDocumentException("Expected a list at " + entry.getKey());
                }
            }
            root = codec.toNbt(document, new NBTTagCompound(), true);
        } catch (MalformedJsonDocumentException malformed) {
            return new Candidate<>(null, malformed.entryCount(), malformed.getMessage());
        }
        int entries = count.applyAsInt(root);
        OptionalInt entryCount = entries < 0 ? OptionalInt.empty() : OptionalInt.of(entries);
        try {
            return new Candidate<>(Objects.requireNonNull(reader.read(root)), entryCount, null);
        } catch (MalformedJsonDocumentException malformed) {
            return new Candidate<>(null, entryCount, malformed.getMessage());
        }
    }

    private static InputStream bounded(InputStream input, int maxBytes) throws IOException {
        if (maxBytes == 0) return input;
        byte[] bytes = input.readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            throw new OversizedJsonDocumentException("document exceeds " + maxBytes + " bytes");
        }
        return new ByteArrayInputStream(bytes);
    }

    /**
     * Writes one document, validating that it parses back before the replacement is committed.
     *
     * <p>The payload is streamed straight from NBT, so a large database is never materialized as a
     * {@code JsonObject} tree first.
     */
    public void save(String relativePath, NBTTagCompound root, boolean format) throws IOException {
        Objects.requireNonNull(root, "root");
        storage.writeAtomically(relativePath,
            output -> writeDocument(output, root, format),
            JsonDocuments::parseObject);
    }

    private void writeDocument(OutputStream output, NBTTagCompound root, boolean format) throws IOException {
        // JsonWriter is not closed here: closing it would close the caller's stream, which
        // AtomicFileStorage owns and still needs to sync. Flushing pushes the buffered characters
        // through, which is the contract OutputWriter states.
        com.google.gson.stream.JsonWriter json = JsonDocuments.writer(output);
        codec.write(root, json, format);
        json.flush();
    }

    private String quarantineCopy(String relativePath) throws IOException {
        String quarantinePath = quarantineNameFor(relativePath);
        byte[] original = storage.read(relativePath, JsonDocumentStore::readAllBytes)
            .orElse(null);
        if (original == null) {
            // The file vanished between the failed parse and the copy; nothing to preserve.
            return null;
        }
        storage.writeAtomically(quarantinePath, output -> output.write(original));
        diagnostics.warn("Created backup at: " + quarantinePath);
        return quarantinePath;
    }

    /**
     * Builds the quarantine path for a document.
     *
     * <p>Reproduces upstream JsonHelper.java:189 literally: the prefix and the {@code .json} suffix
     * are both applied to the <em>whole</em> original file name, so {@code QuestDatabase.json}
     * becomes {@code malformed_QuestDatabase.json.json}. The doubled extension is upstream's, kept
     * so a world migrated from 1.7.10 has one naming rule rather than two.
     *
     * <p>The result always contains {@code malformed_}, which
     * {@code WorldDataStorage.list} excludes, so a quarantined file is never re-enumerated as
     * player progress. That exclusion lives solely in {@code list}; nothing here filters again.
     */
    public static String quarantineNameFor(String relativePath) {
        int lastSeparator = Math.max(relativePath.lastIndexOf('/'), relativePath.lastIndexOf('\\'));
        String directory = lastSeparator < 0 ? "" : relativePath.substring(0, lastSeparator + 1);
        String name = relativePath.substring(lastSeparator + 1);
        return directory + QUARANTINE_PREFIX + name + QUARANTINE_SUFFIX;
    }

    private static byte[] readAllBytes(java.io.InputStream input) throws IOException {
        return input.readAllBytes();
    }

    /** What {@link #load} found on disk. */
    public enum Outcome {
        ABSENT,
        LOADED,
        QUARANTINED
    }

    @FunctionalInterface
    public interface DocumentReader<T> {
        T read(NBTTagCompound root) throws IOException;
    }

    public record RecoveredDocument<T>(Outcome outcome, T value, String issue) {}

    public static final class RecoveryPlan<T> {
        private final String path;
        private final Candidate<T> primary;
        private final Candidate<T> backup;

        private RecoveryPlan(String path, Candidate<T> primary, Candidate<T> backup) {
            this.path = path;
            this.primary = primary;
            this.backup = backup;
        }

        public boolean requiresRecovery() {
            return primary.problem() != null || backup.problem() != null || restoresBackup();
        }

        public boolean restoresBackup() {
            return backup.value() != null;
        }
    }

    private record Candidate<T>(T value, OptionalInt entryCount, String problem) {
        static <T> Candidate<T> absent() {
            return new Candidate<>(null, OptionalInt.empty(), null);
        }

        String description() {
            if (value != null) return "valid";
            return problem == null ? "missing" : problem;
        }
    }

    /** Load outcome plus the resulting root; the root is empty unless {@link Outcome#LOADED}. */
    public static final class LoadResult {
        private final Outcome outcome;
        private final NBTTagCompound root;
        private final String quarantinePath;

        LoadResult(Outcome outcome, NBTTagCompound root, String quarantinePath) {
            this.outcome = outcome;
            this.root = root;
            this.quarantinePath = quarantinePath;
        }

        public Outcome outcome() {
            return outcome;
        }

        public NBTTagCompound root() {
            return root;
        }

        /** Present only when the original was successfully copied aside. */
        public Optional<String> quarantinePath() {
            return Optional.ofNullable(quarantinePath);
        }
    }
}
