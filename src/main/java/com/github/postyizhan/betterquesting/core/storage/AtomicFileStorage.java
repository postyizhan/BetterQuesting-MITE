package com.github.postyizhan.betterquesting.core.storage;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;

public final class AtomicFileStorage {
    private static final int MAX_BACKUP_COLLISIONS = 100;
    private static final DateTimeFormatter BACKUP_TIMESTAMP =
        DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    private final Clock clock;
    private final MoveStrategy moveStrategy;

    public AtomicFileStorage() {
        this(Clock.systemUTC(), new NioMoveStrategy());
    }

    AtomicFileStorage(Clock clock, MoveStrategy moveStrategy) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.moveStrategy = Objects.requireNonNull(moveStrategy, "moveStrategy");
    }

    /** Writes without readback validation; see {@link #write(Path, OutputWriter, ReadbackValidator)}. */
    public void write(Path target, OutputWriter writer) throws IOException {
        write(target, writer, ReadbackValidator.NONE);
    }

    /**
     * Stages and validates the new contents, replaces the single {@code .bak} with a synchronized
     * copy of the current target, then atomically replaces the target. A filesystem without
     * atomic rename support fails the save. Callers serialize writes to the same target.
     *
     * <p>{@code validator} reads the finished temporary file before the replacement, reproducing the
     * check upstream {@code JsonHelper.WriteToFile2} performs at JsonHelper.java:247-255. A
     * validator failure aborts the replacement and deletes the temporary file, so the previous
     * target survives intact. The validator is a parameter rather than a field so this class keeps
     * no format dependency: plain-text callers such as the identity mapping store pass
     * {@link ReadbackValidator#NONE}.
     */
    public void write(Path target, OutputWriter writer, ReadbackValidator validator) throws IOException {
        write(target, writer, validator, true);
    }

    void restoreBackup(Path target) throws IOException {
        Path backup = target.resolveSibling(target.getFileName() + ".bak");
        if (!regularFileExists(backup)) throw new NoSuchFileException(backup.toString());
        write(target, output -> Files.copy(backup, output), ReadbackValidator.NONE, false);
    }

    Path isolate(Path source) throws IOException {
        if (!regularFileExists(source)) throw new NoSuchFileException(source.toString());
        String base = source.getFileName() + ".corrupt-" + BACKUP_TIMESTAMP.format(clock.instant());
        for (int suffix = 0; suffix < MAX_BACKUP_COLLISIONS; suffix++) {
            Path candidate = source.resolveSibling(suffix == 0 ? base : base + "-" + suffix);
            if (Files.notExists(candidate, LinkOption.NOFOLLOW_LINKS)) {
                moveStrategy.moveAtomically(source, candidate);
                return candidate;
            }
        }
        throw new IOException("Unable to allocate quarantine path for " + source);
    }

    private void write(Path target, OutputWriter writer, ReadbackValidator validator, boolean rotateBackup)
        throws IOException {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(writer, "writer");
        Objects.requireNonNull(validator, "validator");

        Path absoluteTarget = target.toAbsolutePath().normalize();
        Path directory = absoluteTarget.getParent();
        if (directory == null) {
            throw new IOException("Target has no parent directory: " + target);
        }
        Files.createDirectories(directory);

        Path temporary = directory.resolve(absoluteTarget.getFileName().toString() + ".tmp");
        Files.deleteIfExists(temporary);
        Throwable failure = null;
        boolean replaced = false;
        try {
            writeAndSync(temporary, writer);
            validateReadback(temporary, validator);
            if (rotateBackup && regularFileExists(absoluteTarget)) {
                Path backup = absoluteTarget.resolveSibling(absoluteTarget.getFileName() + ".bak");
                write(backup, output -> Files.copy(absoluteTarget, output), ReadbackValidator.NONE, false);
            }
            moveStrategy.moveAtomically(temporary, absoluteTarget);
            replaced = true;
        } catch (IOException | RuntimeException | Error exception) {
            failure = exception;
            throw exception;
        } finally {
            if (!replaced) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanupFailure) {
                    if (failure != null) {
                        failure.addSuppressed(cleanupFailure);
                    } else {
                        throw cleanupFailure;
                    }
                }
            }
        }
    }

    public Optional<Path> backup(Path target) throws IOException {
        Objects.requireNonNull(target, "target");
        Path absoluteTarget = target.toAbsolutePath();
        if (!Files.exists(absoluteTarget)) {
            return Optional.empty();
        }
        if (!Files.isRegularFile(absoluteTarget)) {
            throw new IOException("Backup source is not a regular file: " + target);
        }

        return Optional.of(copyToNextBackupPath(absoluteTarget));
    }

    private void writeAndSync(Path temporary, OutputWriter writer) throws IOException {
        try (FileOutputStream output = new FileOutputStream(temporary.toFile())) {
            writer.write(output);
            output.flush();
            output.getFD().sync();
        }
    }

    private void validateReadback(Path temporary, ReadbackValidator validator) throws IOException {
        if (validator == ReadbackValidator.NONE) {
            return;
        }
        try (InputStream input = Files.newInputStream(temporary)) {
            validator.validate(input);
        }
    }

    private static boolean regularFileExists(Path path) throws IOException {
        try {
            if (!Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)
                .isRegularFile()) {
                throw new IOException("Storage path is not a regular file: " + path);
            }
            return true;
        } catch (NoSuchFileException missing) {
            return false;
        }
    }

    private Path copyToNextBackupPath(Path target) throws IOException {
        String timestamp = BACKUP_TIMESTAMP.format(clock.instant());
        String fileName = target.getFileName().toString();
        Path directory = target.getParent();
        for (int suffix = 0; suffix < MAX_BACKUP_COLLISIONS; suffix++) {
            String collisionSuffix = suffix == 0 ? "" : "-" + suffix;
            Path candidate = directory.resolve(fileName + "." + timestamp + collisionSuffix + ".bak");
            try {
                return Files.copy(target, candidate, StandardCopyOption.COPY_ATTRIBUTES);
            } catch (FileAlreadyExistsException ignored) {
                // Multiple writes in the same millisecond receive a deterministic numeric suffix.
            }
        }
        throw new IOException("Unable to allocate backup path for " + target
            + " after " + MAX_BACKUP_COLLISIONS + " timestamp collisions");
    }

    @FunctionalInterface
    public interface OutputWriter {
        /**
         * Writes the complete payload. Implementations that wrap {@code output} in a buffered
         * writer must flush that wrapper before returning.
         */
        void write(OutputStream output) throws IOException;
    }

    /**
     * Re-reads a finished temporary file and rejects it before it can replace the target.
     *
     * <p>Implementations must throw to reject; returning normally authorizes the replacement. The
     * stream is closed by the caller.
     */
    @FunctionalInterface
    public interface ReadbackValidator {
        /** Accepts anything, skipping the readback entirely. */
        ReadbackValidator NONE = input -> {
        };

        void validate(InputStream input) throws IOException;
    }

    interface MoveStrategy {
        void moveAtomically(Path source, Path target) throws IOException;
    }

    static final class NioMoveStrategy implements MoveStrategy {
        @Override
        public void moveAtomically(Path source, Path target) throws IOException {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }

    }
}
