package com.github.postyizhan.betterquesting.questing.edit;

import java.util.HashMap;
import java.util.Map;

/**
 * Optimistic version tracking for edit requests on server side objects.
 * <p>
 * Every object key carries a monotonically increasing version, starting at {@code 0} for a key that
 * has never been committed to. An edit request presents the version it was based on; the commit
 * succeeds only when that is still the current version. A request based on an outdated version is
 * reported as {@link Outcome#STALE} and leaves the version untouched, so a later write can never
 * silently overwrite an earlier one.
 * <p>
 * This class only decides whether an edit may be applied. It stores no object content, performs no
 * permission or field limit checks and does no persistence or network encoding; those belong to
 * other layers. The caller is expected to apply the actual edit only after {@link Outcome#APPLIED}.
 * <p>
 * All methods are {@code synchronized}, so this class is safe to call from outside the server main
 * thread. The order in which edits arrive is still the caller's responsibility.
 * <p>
 * <b>Known limitations.</b>
 * <ul>
 *   <li>After {@link #forget(Object)} the same key starts again from version {@code 0}, so a request
 *   prepared against the old object can be accepted for a recreated one (an ABA problem). Version
 *   numbers are only unique within one lifetime of a key. If object IDs may be reused, callers
 *   should key this guard by a monotonic ID or add a separate generation field.</li>
 *   <li>Once a version saturates at {@link Long#MAX_VALUE}, further commits still report
 *   {@link Outcome#APPLIED} without advancing the version, so stale requests can no longer be
 *   detected for that key. Reaching this point is not realistic in practice.</li>
 * </ul>
 *
 * @param <K> type of the object key
 */
public final class EditVersionGuard<K> {

    /** Result of a commit attempt. */
    public enum Outcome {
        /** The expected version matched and the version was advanced. */
        APPLIED,
        /** The expected version does not match the current version; nothing changed. */
        STALE,
        /** The request was malformed (null key or negative version); nothing changed. */
        REJECTED
    }

    /**
     * The outcome of a commit together with the current version after the attempt.
     * <p>
     * For {@link Outcome#APPLIED} this is the newly assigned version. For {@link Outcome#STALE}
     * and {@link Outcome#REJECTED} this is the unchanged current version, or {@code 0} when the key
     * is unknown (or {@code null}).
     */
    public record Result(Outcome outcome, long version) {
    }

    private final Map<K, Long> versions = new HashMap<>();

    /**
     * Returns the current version of the given key, or {@code 0} when the key has never been
     * committed to or has been forgotten.
     *
     * @param key the object key; {@code null} reports {@code 0}
     * @return the current version, never negative
     */
    public synchronized long versionOf(K key) {
        if (key == null) return 0L;
        Long version = versions.get(key);
        return version == null ? 0L : version;
    }

    /**
     * Whether the given version is the current version of the given key.
     * <p>
     * Aligned with {@link #commit(Object, long)}: a {@code null} key or a negative version can
     * never be current and reports {@code false}, matching {@link Outcome#REJECTED}.
     *
     * @param key the object key; {@code null} reports {@code false}
     * @param version the version to compare against; negative reports {@code false}
     * @return {@code true} when {@code version == versionOf(key)}
     */
    public synchronized boolean isCurrent(K key, long version) {
        if (key == null || version < 0L) return false;
        return versionOf(key) == version;
    }

    /**
     * Attempts to advance the version of the given key.
     * <p>
     * The order of checks is:
     * <ol>
     *   <li>{@code key == null} → {@link Outcome#REJECTED} with version {@code 0}</li>
     *   <li>{@code expectedVersion < 0} → {@link Outcome#REJECTED} with the unchanged current
     *   version</li>
     *   <li>{@code expectedVersion != versionOf(key)} → {@link Outcome#STALE} with the unchanged
     *   current version</li>
     *   <li>otherwise the version is incremented and {@link Outcome#APPLIED} is returned with the
     *   new version; once the version has reached {@link Long#MAX_VALUE} it stays there
     *   (saturated) while {@link Outcome#APPLIED} is still reported</li>
     * </ol>
     * A key that has never been committed to has version {@code 0}, so a creation request can
     * commit with {@code expectedVersion == 0} without having read anything first.
     *
     * @param key the object key; must not be {@code null}
     * @param expectedVersion the version the edit was based on; must not be negative
     * @return the outcome and the current version after the attempt
     */
    public synchronized Result commit(K key, long expectedVersion) {
        if (key == null) return new Result(Outcome.REJECTED, 0L);
        long current = versionOf(key);
        if (expectedVersion < 0) return new Result(Outcome.REJECTED, current);
        if (expectedVersion != current) return new Result(Outcome.STALE, current);
        long next = nextVersion(current);
        versions.put(key, next);
        return new Result(Outcome.APPLIED, next);
    }

    /**
     * Drops the tracked version of the given key, to be called when the object is deleted.
     * A later commit for the same key starts again from version {@code 0}.
     *
     * @param key the object key; {@code null} is a no-op
     */
    public synchronized void forget(K key) {
        if (key == null) return;
        versions.remove(key);
    }

    /**
     * Returns the number of keys currently tracked. This is a read-only observation intended for
     * leak checks and tests.
     *
     * @return the number of tracked keys
     */
    public synchronized int trackedKeyCount() {
        return versions.size();
    }

    /**
     * Returns the version that follows {@code current}.
     * <p>
     * Saturates at {@link Long#MAX_VALUE} instead of wrapping around. Reaching this value is not
     * realistic in practice; this is a defensive trade-off: wrapping to a negative number would
     * make the next commit look like an illegal token or {@link Outcome#STALE}.
     * <p>
     * Package-private so tests in the same package can exercise the saturation branch directly.
     *
     * @param current the current version, {@code >= 0}
     * @return {@code current + 1}, or {@link Long#MAX_VALUE} when already there
     */
    static long nextVersion(long current) {
        // 饱和而非回绕：回绕成负数会让下一次提交被误判为非法令牌或 STALE。
        if (current == Long.MAX_VALUE) return Long.MAX_VALUE;
        return current + 1L;
    }
}
