package com.github.postyizhan.betterquesting.platform.api;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * World-scoped storage boundary. Relative paths are validated by the platform implementation
 * before any filesystem operation.
 */
public interface WorldStorage {
    boolean isAvailable();

    /**
     * Returns the BetterQuesting data directory when available. The directory may not exist until
     * the first successful {@link #writeAtomically(String, OutputWriter)} or
     * {@link #appendLine(String, String)} call.
     */
    Optional<Path> getDataDirectory();

    Optional<String> getDisabledReason();

    boolean exists(String relativePath) throws IOException;

    /**
     * Returns empty only when the file does not exist. An existing empty file is passed to the
     * reader, while IO and decoding failures propagate to the caller.
     */
    <T> Optional<T> read(String relativePath, InputReader<T> reader) throws IOException;

    /**
     * Returns every UTF-8 line ending in LF, without the LF. A final fragment without LF is
     * silently discarded; callers remain responsible for validating each returned record's format.
     */
    List<String> readLines(String relativePath) throws IOException;

    /**
     * Lists matching regular files. The implementation deliberately merges upstream's enumeration
     * suffix filter with its read-time contains checks for {@code .DS_Store} and
     * {@code malformed_}, because this boundary has no corresponding read-side skip. A failed
     * regular-file stat is omitted silently, unlike upstream's later logged read failure.
     */
    List<String> list(String relativeDirectory, String suffix) throws IOException;

    boolean delete(String relativePath) throws IOException;

    /**
     * Appends one UTF-8 line followed by LF and synchronizes file content and metadata before
     * returning. For a newly created file, its directory entry is not fsynced because Java has no
     * cross-platform parent-directory fsync; following power loss the file may be absent even
     * though this method returned successfully.
     *
     * <p>When a non-empty target lacks a final LF, the implementation first appends LF. This only
     * isolates framing so a crash fragment cannot fuse with the next record; it cannot recognize
     * that the isolated fragment is invalid. {@link #readLines(String)} returns raw framed lines,
     * and the audit record format/parser must be self-validating. Calls must obey the platform
     * implementation's same-path serialization constraint so the last-byte guard and rollback do
     * not race with another append.
     */
    void appendLine(String relativePath, String line) throws IOException;

    /**
     * Atomically replaces a file after rotating its current contents into a single sibling
     * {@code .bak}. Explicit migration evidence is available through {@link #backup(String)}.
     */
    void writeAtomically(String relativePath, OutputWriter writer) throws IOException;

    /** Synchronizes the file and requires an atomic replacement. A failed replacement preserves the prior file. */
    default void writeRequiringAtomicMove(String relativePath, OutputWriter writer) throws IOException {
        throw new IOException("World storage does not support a required atomic replacement");
    }

    /**
     * Replaces a file only if {@code validator} accepts the finished temporary file, reproducing the
     * parse-before-move check in upstream {@code JsonHelper.WriteToFile2}. When the validator
     * throws, the existing target is left untouched and the temporary file is removed.
     *
     * <p>The validator is a parameter, not storage configuration, because this boundary carries both
     * JSON documents and the plain-text identity records, which have no JSON structure to check.
     */
    void writeAtomically(String relativePath, OutputWriter writer, ReadbackValidator validator)
        throws IOException;

    Optional<Path> backup(String relativePath) throws IOException;

    /** Moves a rejected file to a unique sibling named {@code <name>.corrupt-<timestamp>}. */
    default String isolate(String relativePath) throws IOException {
        throw new IOException("World storage does not support isolation");
    }

    /** Copies the validated rolling backup to the primary path without rotating either version. */
    default void restoreBackup(String relativePath) throws IOException {
        throw new IOException("World storage does not support backup restoration");
    }

    void flush() throws IOException;

    @FunctionalInterface
    interface InputReader<T> {
        T read(InputStream input) throws IOException;
    }

    @FunctionalInterface
    interface OutputWriter {
        /**
         * Writes the complete payload. Implementations that wrap {@code output} in a buffered
         * writer must flush that wrapper before returning.
         */
        void write(OutputStream output) throws IOException;
    }

    /**
     * Re-reads a finished temporary file and rejects it before it replaces the target. Throwing
     * rejects; returning normally authorizes the replacement.
     */
    @FunctionalInterface
    interface ReadbackValidator {
        /** Accepts anything, skipping the readback entirely. */
        ReadbackValidator NONE = input -> {
        };

        void validate(InputStream input) throws IOException;
    }
}
