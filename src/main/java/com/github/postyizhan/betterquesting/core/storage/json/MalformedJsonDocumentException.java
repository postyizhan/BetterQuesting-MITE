package com.github.postyizhan.betterquesting.core.storage.json;

import java.io.IOException;
import java.util.OptionalInt;

/**
 * Signals that a file's bytes or document structure are invalid.
 *
 * <p>An {@link IOException} subtype so it flows through the storage boundary unchanged, while
 * remaining distinguishable from a genuine IO fault, which must leave the original in place.
 */
public class MalformedJsonDocumentException extends IOException {
    private static final long serialVersionUID = 1L;
    private final int entryCount;

    public MalformedJsonDocumentException(String message) {
        this(message, null);
    }

    public MalformedJsonDocumentException(String message, Throwable cause) {
        super(message, cause);
        entryCount = -1;
    }

    public MalformedJsonDocumentException(String message, int entryCount) {
        super(message);
        this.entryCount = entryCount;
    }

    public OptionalInt entryCount() {
        return entryCount < 0 ? OptionalInt.empty() : OptionalInt.of(entryCount);
    }
}
