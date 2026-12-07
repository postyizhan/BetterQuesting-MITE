package com.github.postyizhan.betterquesting.core.storage;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

public final class StorageRecoveryAssertions {
    private StorageRecoveryAssertions() {}

    public static Path assertIsolated(Path source, byte[] original) throws IOException {
        assertFalse(Files.exists(source), source::toString);
        for (Path isolated : isolatedFiles(source)) {
            if (Arrays.equals(original, Files.readAllBytes(isolated))) return isolated;
        }
        throw new AssertionError("No byte-exact quarantine for " + source);
    }

    public static List<Path> isolatedFiles(Path source) throws IOException {
        try (var siblings = Files.list(source.getParent())) {
            String prefix = source.getFileName() + ".corrupt-";
            return siblings.filter(path -> path.getFileName().toString().startsWith(prefix)).toList();
        }
    }
}
