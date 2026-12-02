package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.function.LongSupplier;

/**
 * Keeps successful mutation results for in-process connection sessions.
 *
 * <p>Admission is reserved under the state lock, while the mutation and result sizing callbacks
 * run outside it. A callback can therefore reenter this instance safely; the final commit
 * recalculates eviction against the state that actually exists at commit time. Byte-array results
 * use their array length by default; callers with another result type can provide a
 * {@link ResultSizer}. This is an in-memory, single-process guard; it is not persisted or shared
 * across processes.</p>
 */
public final class OperationDeduplicator implements AutoCloseable {
    private final Object lock = new Object();
    private final OperationDeduplicationLimits limits;
    private final Map<String, SessionState> sessions = new HashMap<String, SessionState>();
    private final LinkedHashMap<CacheKey, CompletedOperation> completed =
        new LinkedHashMap<CacheKey, CompletedOperation>();
    private final Map<CacheKey, PendingOperation> pending =
        new HashMap<CacheKey, PendingOperation>();

    private long cachedResultBytes;
    private long reservedResultBytes;
    private long lastObservedNanos;
    private boolean hasObservedTime;
    private boolean closed;

    public OperationDeduplicator(OperationDeduplicationLimits limits) {
        this.limits = Objects.requireNonNull(limits, "limits");
    }

    public OperationDeduplicationLimits limits() {
        return limits;
    }

    public Session openSession(String connectionSessionId, PlayerIdentity playerIdentity) {
        validateIdentifier(connectionSessionId, "connection session ID");
        Objects.requireNonNull(playerIdentity, "playerIdentity");
        synchronized (lock) {
            ensureOpen();
            if (sessions.containsKey(connectionSessionId)) {
                throw new IllegalStateException("operation session is already open: " + connectionSessionId);
            }
            SessionState state = new SessionState(connectionSessionId, playerIdentity);
            sessions.put(connectionSessionId, state);
            return new Session(state);
        }
    }

    public int expire(long nowNanos) {
        synchronized (lock) {
            ensureOpen();
            return maintainAt(nowNanos);
        }
    }

    public int cachedOperationCount() {
        synchronized (lock) {
            return completed.size();
        }
    }

    /** Returns the total result bytes currently retained by the cache. */
    public long cachedResultBytes() {
        synchronized (lock) {
            return cachedResultBytes;
        }
    }

    public boolean isClosed() {
        synchronized (lock) {
            return closed;
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            for (SessionState state : sessions.values()) {
                state.closed = true;
            }
            sessions.clear();
            completed.clear();
            cachedResultBytes = 0L;
            for (PendingOperation operation : pending.values()) {
                operation.complete();
            }
            pending.clear();
            reservedResultBytes = 0L;
            closed = true;
        }
    }

    private <T> Result<T> execute(
        SessionState state,
        String operationId,
        String operationType,
        long nowNanos,
        OperationMutation<T> mutation
    ) throws Exception {
        validateIdentifier(operationId, "operation ID");
        validateIdentifier(operationType, "operation type");
        Objects.requireNonNull(mutation, "mutation");
        return executeReserved(state, operationId, operationType, nowNanos,
            () -> limits.maxResultBytes(), mutation, OperationDeduplicator::defaultResultBytes);
    }

    private <T> Result<T> execute(
        SessionState state,
        String operationId,
        String operationType,
        long nowNanos,
        long resultBytesUpperBound,
        OperationMutation<T> mutation
    ) throws Exception {
        validateIdentifier(operationId, "operation ID");
        validateIdentifier(operationType, "operation type");
        Objects.requireNonNull(mutation, "mutation");
        return executeReserved(state, operationId, operationType, nowNanos,
            () -> resultBytesUpperBound, mutation, OperationDeduplicator::defaultResultBytes);
    }

    private <T> Result<T> execute(
        SessionState state,
        String operationId,
        String operationType,
        long nowNanos,
        OperationMutation<T> mutation,
        ResultSizer<? super T> resultSizer
    ) throws Exception {
        validateIdentifier(operationId, "operation ID");
        validateIdentifier(operationType, "operation type");
        Objects.requireNonNull(mutation, "mutation");
        Objects.requireNonNull(resultSizer, "resultSizer");
        return executeReserved(state, operationId, operationType, nowNanos,
            resultSizer::upperBound, mutation, resultSizer);
    }

    private <T> Result<T> execute(
        SessionState state,
        String operationId,
        String operationType,
        long nowNanos,
        long resultBytesUpperBound,
        OperationMutation<T> mutation,
        ResultSizer<? super T> resultSizer
    ) throws Exception {
        validateIdentifier(operationId, "operation ID");
        validateIdentifier(operationType, "operation type");
        Objects.requireNonNull(mutation, "mutation");
        Objects.requireNonNull(resultSizer, "resultSizer");
        return executeReserved(state, operationId, operationType, nowNanos,
            () -> resultBytesUpperBound, mutation, resultSizer);
    }

    private <T> Result<T> executeReserved(
        SessionState state,
        String operationId,
        String operationType,
        long nowNanos,
        LongSupplier resultBytesUpperBoundSupplier,
        OperationMutation<T> mutation,
        ResultSizer<? super T> resultSizer
    ) throws Exception {
        CacheKey key = new CacheKey(state, operationId);
        PendingOperation operation;
        while (true) {
            boolean owner = false;
            synchronized (lock) {
                ensureOpen();
                ensureSessionOpen(state);
                maintainAt(nowNanos);

                CompletedOperation existing = completed.get(key);
                if (existing != null) {
                    if (!existing.operationType.equals(operationType)
                        || !existing.playerIdentity.equals(state.playerIdentity)) {
                        return Result.rejected(RejectionReason.OPERATION_ID_OWNERSHIP_CONFLICT);
                    }
                    @SuppressWarnings("unchecked")
                    T value = (T) existing.value;
                    return Result.duplicate(value);
                }

                operation = pending.get(key);
                if (operation == null) {
                    operation = new PendingOperation(Thread.currentThread());
                    pending.put(key, operation);
                    owner = true;
                } else if (operation.owner == Thread.currentThread()) {
                    // A callback cannot wait for its own result; reject only this recursive
                    // duplicate so the owning business callback still runs exactly once.
                    return Result.rejected(RejectionReason.OPERATION_IN_PROGRESS);
                }
            }

            if (owner) {
                break;
            }
            operation.await();
        }

        long resultBytesUpperBound;
        try {
            resultBytesUpperBound = resultBytesUpperBoundSupplier.getAsLong();
            if (resultBytesUpperBound == Long.MAX_VALUE) {
                resultBytesUpperBound = limits.maxResultBytes();
            }
            if (resultBytesUpperBound < 0L) {
                throw new IllegalArgumentException("result byte upper bound must not be negative");
            }

            synchronized (lock) {
                ensureOpen();
                ensureSessionOpen(state);
                Reservation reservation = reserve(resultBytesUpperBound);
                if (!reservation.available) {
                    finishPending(key, operation);
                    return Result.rejected(RejectionReason.RESULT_BYTE_BUDGET_EXCEEDED);
                }
                operation.reservedBytes = resultBytesUpperBound;
                operation.reserved = true;
                reservedResultBytes += resultBytesUpperBound;
            }

            T value = mutation.commit();
            long resultBytes = resultSizer.bytes(value);
            if (resultBytes < 0L) {
                throw new IllegalArgumentException("result byte count must not be negative");
            }
            if (resultBytes > resultBytesUpperBound) {
                throw new IllegalArgumentException(
                    "result byte count exceeded its preflight upper bound");
            }

            synchronized (lock) {
                ensureOpen();
                ensureSessionOpen(state);
                long commitTime = hasObservedTime ? Math.max(nowNanos, lastObservedNanos) : nowNanos;
                maintainAt(commitTime);
                commitCompleted(key, state.playerIdentity, operationType, value,
                    commitTime, resultBytes);
                finishPending(key, operation);
                return Result.executed(value);
            }
        } catch (Exception failure) {
            abortPending(key, operation);
            throw failure;
        } catch (Error failure) {
            abortPending(key, operation);
            throw failure;
        }
    }

    /**
     * Computes whether this upper bound can be admitted without mutating committed cache state.
     *
     * <p>This is a deliberately <em>conservative preflight</em>, and it is intentionally a
     * different tier of responsibility from {@link #commitCompleted}. It is not a bug to be
     * "aligned" with the commit path:</p>
     *
     * <ul>
     *   <li>It only projects the <em>minimum</em> eviction needed to reach {@code maxEntries}
     *       (counted against completed entries plus in-flight pending reservations), and then
     *       requires that the new result together with every other in-flight reservation still
     *       fits inside the byte budget after that projection. It never evicts anything here.</li>
     *   <li>Consequently it returns {@code unavailable} for some requests that
     *       {@link #commitCompleted} could have admitted by continuing to evict old entries by
     *       bytes. That asymmetry is an intentional design trade-off, not an inconsistency:
     *       the alternative would be admitting a request by promising to drop already-completed
     *       deduplication entries, which would open a window where the same operationId could be
     *       executed twice. We prefer to fail closed -- reject one request (the handler is not
     *       run, nothing is cached, and the client may retry after expiry) over weakening
     *       duplicate protection.</li>
     * </ul>
     */
    private Reservation reserve(long resultBytesUpperBound) {
        if (resultBytesUpperBound > limits.maxResultBytes()) {
            return Reservation.unavailable();
        }

        long requiredEvictions = Math.max(0L,
            (long) completed.size() + pending.size() - limits.maxEntries());
        int evictionCount = (int) Math.min((long) completed.size(), requiredEvictions);
        long bytesAfterEviction = cachedResultBytes;
        Iterator<CacheKey> entries = completed.keySet().iterator();
        for (int index = 0; index < evictionCount; index++) {
            CacheKey oldest = entries.next();
            bytesAfterEviction -= completed.get(oldest).resultBytes;
        }
        if (reservedResultBytes > limits.maxResultBytes() - resultBytesUpperBound
            || bytesAfterEviction > limits.maxResultBytes()
                - reservedResultBytes - resultBytesUpperBound) {
            return Reservation.unavailable();
        }
        return Reservation.available();
    }

    private void commitCompleted(
        CacheKey key,
        PlayerIdentity playerIdentity,
        String operationType,
        Object value,
        long completedAtNanos,
        long resultBytes
    ) {
        CompletedOperation replaced = completed.remove(key);
        if (replaced != null) {
            releaseResultBytes(replaced);
        }

        // Backstop tier: after a successful reserve() the byte condition below normally does not
        // fire. It only triggers when the reserve projection turned out to be inaccurate (for
        // example a nested mutation whose inner operation committed first and now occupies
        // budget the outer reserve assumed was free), in which case we keep evicting old entries
        // by bytes until the cache is pulled back under its limit.
        //
        // The two tiers having different responsibilities is intentional: reserve() decides
        // "whether to start doing the work" (conservative, never evicts, may fail closed);
        // commitCompleted() guarantees "the cache never exceeds its limits" once the work is
        // done. Do not make reserve() as permissive as this loop, and do not make this loop as
        // strict as reserve().

        // Evict before adding so cachedResultBytes never overflows while making room for a result.
        while (completed.size() >= limits.maxEntries()
            || cachedResultBytes > limits.maxResultBytes() - resultBytes) {
            CacheKey oldest = completed.keySet().iterator().next();
            CompletedOperation evicted = completed.remove(oldest);
            if (evicted != null) {
                releaseResultBytes(evicted);
            }
        }
        completed.put(key, new CompletedOperation(
            playerIdentity, operationType, value, completedAtNanos, resultBytes));
        cachedResultBytes += resultBytes;
    }

    private void finishPending(CacheKey key, PendingOperation operation) {
        if (pending.remove(key, operation)) {
            if (operation.reserved) {
                reservedResultBytes -= operation.reservedBytes;
                operation.reserved = false;
            }
            operation.complete();
        }
    }

    private void abortPending(CacheKey key, PendingOperation operation) {
        synchronized (lock) {
            finishPending(key, operation);
        }
    }

    private void closeSession(SessionState state) {
        synchronized (lock) {
            if (state.closed) {
                return;
            }
            state.closed = true;
            sessions.remove(state.connectionSessionId, state);
            Iterator<Map.Entry<CacheKey, CompletedOperation>> entries = completed.entrySet().iterator();
            while (entries.hasNext()) {
                Map.Entry<CacheKey, CompletedOperation> entry = entries.next();
                if (entry.getKey().session == state) {
                    CompletedOperation operation = entry.getValue();
                    releaseResultBytes(operation);
                    entries.remove();
                }
            }
            Iterator<Map.Entry<CacheKey, PendingOperation>> pendingEntries = pending.entrySet().iterator();
            while (pendingEntries.hasNext()) {
                Map.Entry<CacheKey, PendingOperation> entry = pendingEntries.next();
                if (entry.getKey().session == state) {
                    PendingOperation operation = entry.getValue();
                    if (operation.reserved) {
                        reservedResultBytes -= operation.reservedBytes;
                        operation.reserved = false;
                    }
                    operation.complete();
                    pendingEntries.remove();
                }
            }
        }
    }

    private int maintainAt(long nowNanos) {
        if (hasObservedTime && nowNanos < lastObservedNanos) {
            throw new IllegalArgumentException("monotonic time regressed");
        }
        lastObservedNanos = nowNanos;
        hasObservedTime = true;

        int expired = 0;
        Iterator<Map.Entry<CacheKey, CompletedOperation>> entries = completed.entrySet().iterator();
        while (entries.hasNext()) {
            CompletedOperation operation = entries.next().getValue();
            if (hasElapsed(nowNanos, operation.completedAtNanos)) {
                releaseResultBytes(operation);
                entries.remove();
                expired++;
            }
        }
        return expired;
    }

    private boolean hasElapsed(long nowNanos, long completedAtNanos) {
        long elapsed = nowNanos - completedAtNanos;
        return elapsed < 0L || elapsed >= limits.expiryNanos();
    }

    private void releaseResultBytes(CompletedOperation operation) {
        cachedResultBytes -= operation.resultBytes;
    }

    private static long defaultResultBytes(Object value) {
        return value instanceof byte[] ? ((byte[]) value).length : 0L;
    }

    private void ensureOpen() {
        if (closed) {
            throw new ClosedException("operation deduplicator is closed");
        }
    }

    private static void ensureSessionOpen(SessionState state) {
        if (state.closed) {
            throw new ClosedException("operation session is closed");
        }
    }

    private static void validateIdentifier(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private final class SessionState {
        private final String connectionSessionId;
        private final PlayerIdentity playerIdentity;
        private boolean closed;

        private SessionState(String connectionSessionId, PlayerIdentity playerIdentity) {
            this.connectionSessionId = connectionSessionId;
            this.playerIdentity = playerIdentity;
        }
    }

    private record CacheKey(SessionState session, String operationId) {
    }

    private static final class CompletedOperation {
        private final PlayerIdentity playerIdentity;
        private final String operationType;
        private final Object value;
        private final long completedAtNanos;
        private final long resultBytes;

        private CompletedOperation(
            PlayerIdentity playerIdentity,
            String operationType,
            Object value,
            long completedAtNanos,
            long resultBytes
        ) {
            this.playerIdentity = playerIdentity;
            this.operationType = operationType;
            this.value = value;
            this.completedAtNanos = completedAtNanos;
            this.resultBytes = resultBytes;
        }
    }

    private static final class Reservation {
        private final boolean available;

        private Reservation(boolean available) {
            this.available = available;
        }

        private static Reservation unavailable() {
            return new Reservation(false);
        }

        private static Reservation available() {
            return new Reservation(true);
        }
    }

    private static final class PendingOperation {
        private final Thread owner;
        private final CountDownLatch completed = new CountDownLatch(1);
        private long reservedBytes;
        private boolean reserved;

        private PendingOperation(Thread owner) {
            this.owner = owner;
        }

        private void await() throws InterruptedException {
            completed.await();
        }

        private void complete() {
            completed.countDown();
        }
    }

    static final class ClosedException extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        private ClosedException(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    public interface OperationMutation<T> {
        T commit() throws Exception;
    }

    @FunctionalInterface
    public interface ResultSizer<T> {
        long bytes(T value);

        /**
         * Returns the maximum result size guaranteed before business code is entered. A plain
         * lambda uses the configured per-cache maximum as a conservative bound; callers can use
         * the overload that accepts an explicit upper bound for tighter admission.
         */
        default long upperBound() {
            return Long.MAX_VALUE;
        }
    }

    public final class Session implements AutoCloseable {
        private final SessionState state;

        private Session(SessionState state) {
            this.state = state;
        }

        public String connectionSessionId() {
            return state.connectionSessionId;
        }

        public PlayerIdentity playerIdentity() {
            return state.playerIdentity;
        }

        public boolean isClosed() {
            synchronized (lock) {
                return state.closed;
            }
        }

        public <T> Result<T> execute(
            String operationId,
            String operationType,
            long nowNanos,
            OperationMutation<T> mutation
        ) throws Exception {
            return OperationDeduplicator.this.execute(
                state, operationId, operationType, nowNanos, mutation);
        }

        public <T> Result<T> execute(
            String operationId,
            String operationType,
            long nowNanos,
            long resultBytesUpperBound,
            OperationMutation<T> mutation
        ) throws Exception {
            return OperationDeduplicator.this.execute(
                state, operationId, operationType, nowNanos, resultBytesUpperBound, mutation);
        }

        public <T> Result<T> execute(
            String operationId,
            String operationType,
            long nowNanos,
            OperationMutation<T> mutation,
            ResultSizer<? super T> resultSizer
        ) throws Exception {
            return OperationDeduplicator.this.execute(
                state, operationId, operationType, nowNanos, mutation, resultSizer);
        }

        public <T> Result<T> execute(
            String operationId,
            String operationType,
            long nowNanos,
            long resultBytesUpperBound,
            OperationMutation<T> mutation,
            ResultSizer<? super T> resultSizer
        ) throws Exception {
            return OperationDeduplicator.this.execute(
                state, operationId, operationType, nowNanos, resultBytesUpperBound,
                mutation, resultSizer);
        }

        public void disconnect() {
            close();
        }

        @Override
        public void close() {
            OperationDeduplicator.this.closeSession(state);
        }
    }

    public enum Outcome {
        EXECUTED,
        DUPLICATE,
        REJECTED
    }

    public enum RejectionReason {
        NONE,
        OPERATION_ID_OWNERSHIP_CONFLICT,
        RESULT_BYTE_BUDGET_EXCEEDED,
        OPERATION_IN_PROGRESS
    }

    public record Result<T>(Outcome outcome, RejectionReason rejectionReason, Optional<T> value) {
        public Result {
            Objects.requireNonNull(outcome, "outcome");
            Objects.requireNonNull(rejectionReason, "rejectionReason");
            Objects.requireNonNull(value, "value");
        }

        private static <T> Result<T> executed(T value) {
            return new Result<T>(Outcome.EXECUTED, RejectionReason.NONE, Optional.ofNullable(value));
        }

        private static <T> Result<T> duplicate(T value) {
            return new Result<T>(Outcome.DUPLICATE, RejectionReason.NONE, Optional.ofNullable(value));
        }

        private static <T> Result<T> rejected(RejectionReason reason) {
            return new Result<T>(Outcome.REJECTED, reason, Optional.empty());
        }
    }
}
