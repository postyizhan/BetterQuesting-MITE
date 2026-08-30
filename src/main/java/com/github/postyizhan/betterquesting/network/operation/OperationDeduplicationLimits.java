package com.github.postyizhan.betterquesting.network.operation;

public record OperationDeduplicationLimits(int maxEntries, long expiryNanos, long maxResultBytes) {
    /**
     * Keeps the pre-budget constructor source-compatible while retaining the old worst-case bound
     * of one maximum-sized result per cache entry.
     */
    public OperationDeduplicationLimits(int maxEntries, long expiryNanos) {
        this(maxEntries, expiryNanos, defaultMaxResultBytes(maxEntries));
    }

    public OperationDeduplicationLimits {
        if (maxEntries <= 0 || expiryNanos <= 0L || maxResultBytes <= 0L) {
            throw new IllegalArgumentException("operation deduplication limits must be positive");
        }
    }

    private static long defaultMaxResultBytes(int maxEntries) {
        return maxEntries * (long) MutationProtocol.MAX_RESULT_PAYLOAD_BYTES;
    }
}
