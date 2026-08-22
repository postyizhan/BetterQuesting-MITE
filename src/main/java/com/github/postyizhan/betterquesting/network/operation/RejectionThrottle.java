package com.github.postyizhan.betterquesting.network.operation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Fixed-window rate limiter for rejection reporting, with a suppressed-event counter.
 *
 * <p>plan.md stage 4 item 9 asks for rejected requests to be recorded without letting a malicious
 * client flood the log. Reporting every refusal is a flood primitive; reporting nothing — which the
 * mutation dispatcher did before — loses the diagnostics an operator needs. This gives the middle
 * ground: a per-key budget, a global budget behind it, and a count of everything dropped in between
 * that is carried out on the next allowed report.</p>
 *
 * <p><b>Two budgets, checked per-key first.</b> The per-key budget is consulted before the global one
 * so a single noisy player is stopped by their own quota without eating into everyone else's
 * diagnostics. The global budget exists because the per-key table is bounded and LRU-evicted: an
 * attacker who rotates through more identities than {@code maxTrackedKeys} would otherwise get a
 * fresh full quota on every request, since their evicted entry is recreated as a brand-new window.
 * Rotating identities is cheap on an offline-mode server, so the per-key budget alone does not close
 * the flood path — the global budget does.</p>
 *
 * <p><b>Nothing is dropped silently.</b> When a key is evicted, its pending count is folded into the
 * global bucket rather than discarded, so it is still reported later. {@link #restoreSuppressed} lets
 * a caller hand a count back when it consumed the budget but then failed to actually record it.</p>
 *
 * <p>Carrying counts forward instead of emitting a window-closing summary is deliberate: a summary
 * would need a timer, and this layer must not own one. The information arrives slightly late.</p>
 *
 * <p>Not thread-safe on its own; callers run on the server main thread (see
 * {@link ServerMutationHandler}). Unlike {@link OperationDeduplicator} this tolerates a regressed
 * clock — a backwards jump simply starts a new window — because a broken clock must not turn logging
 * into an exception path. The time source is server-side and not client-controlled, so that leniency
 * is not an attack surface here.</p>
 */
public final class RejectionThrottle {
    private final long windowNanos;
    private final int maxPerWindow;
    private final int maxGlobalPerWindow;
    private final int maxTrackedKeys;
    private final Window globalWindow = new Window(0L);
    private final LinkedHashMap<String, Window> windows;

    public RejectionThrottle(
        long windowNanos,
        int maxPerWindow,
        int maxGlobalPerWindow,
        int maxTrackedKeys
    ) {
        if (windowNanos <= 0L || maxPerWindow <= 0 || maxGlobalPerWindow <= 0 || maxTrackedKeys <= 0) {
            throw new IllegalArgumentException("rejection throttle bounds must be positive");
        }
        if (maxGlobalPerWindow < maxPerWindow) {
            throw new IllegalArgumentException(
                "the global budget must not be smaller than the per-key budget");
        }
        this.windowNanos = windowNanos;
        this.maxPerWindow = maxPerWindow;
        this.maxGlobalPerWindow = maxGlobalPerWindow;
        this.maxTrackedKeys = maxTrackedKeys;
        this.windows = new LinkedHashMap<String, Window>(16, 0.75f, true) {
            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Window> eldest) {
                if (size() <= RejectionThrottle.this.maxTrackedKeys) {
                    return false;
                }
                // Fold the evicted key's pending count into the global bucket instead of dropping it,
                // so an eviction cannot make suppressed refusals disappear without trace.
                RejectionThrottle.this.globalWindow.suppressed += eldest.getValue().suppressed;
                return true;
            }
        };
    }

    /**
     * Registers one refusal and decides whether it should be reported.
     *
     * @return {@link Decision#shouldReport()} plus, when reporting, how many refusals were dropped
     *         since the previous report — both this key's own and whatever the global bucket has
     *         accumulated, including counts inherited from evicted keys
     */
    public Decision onRejection(String key, long nowNanos) {
        Objects.requireNonNull(key, "key");
        Window window = windows.get(key);
        if (window == null) {
            window = new Window(nowNanos);
            windows.put(key, window);
        } else {
            rollIfElapsed(window, nowNanos);
        }
        rollIfElapsed(globalWindow, nowNanos);

        if (window.reported >= maxPerWindow) {
            window.suppressed++;
            return new Decision(false, 0L);
        }
        if (globalWindow.reported >= maxGlobalPerWindow) {
            // Global backstop: identity rotation cannot get past this one.
            globalWindow.suppressed++;
            return new Decision(false, 0L);
        }

        window.reported++;
        globalWindow.reported++;
        long carried = window.suppressed + globalWindow.suppressed;
        window.suppressed = 0L;
        globalWindow.suppressed = 0L;
        return new Decision(true, carried);
    }

    /**
     * Hands a carried count back after the caller consumed the budget but failed to record it.
     *
     * <p>Goes into the global bucket, so it needs no key and cannot disturb the per-key LRU order. It
     * will be emitted with the next allowed report.</p>
     */
    public void restoreSuppressed(long count) {
        if (count < 0L) {
            throw new IllegalArgumentException("restored count must not be negative");
        }
        globalWindow.suppressed += count;
    }

    public int trackedKeyCount() {
        return windows.size();
    }

    /**
     * Pending, not-yet-reported refusals for a key; for tests and diagnostics.
     *
     * <p>Iterates rather than calling {@code get}: this map is in access order, so a lookup would
     * make a read-only query reorder the LRU chain and change which key gets evicted next.</p>
     */
    public long pendingSuppressed(String key) {
        Objects.requireNonNull(key, "key");
        for (Map.Entry<String, Window> entry : windows.entrySet()) {
            if (entry.getKey().equals(key)) {
                return entry.getValue().suppressed;
            }
        }
        return 0L;
    }

    /** Pending refusals held globally, including counts inherited from evicted keys. */
    public long pendingGlobalSuppressed() {
        return globalWindow.suppressed;
    }

    private void rollIfElapsed(Window window, long nowNanos) {
        if (nowNanos - window.startedAtNanos >= windowNanos || nowNanos < window.startedAtNanos) {
            // A backwards clock starts a fresh window rather than throwing: logging must not become
            // an exception path just because the time source misbehaved.
            window.startedAtNanos = nowNanos;
            window.reported = 0;
        }
    }

    public record Decision(boolean shouldReport, long suppressedSincePreviousReport) {
        public Decision {
            if (!shouldReport && suppressedSincePreviousReport != 0L) {
                throw new IllegalArgumentException(
                    "a suppressed decision cannot carry a suppressed count");
            }
            if (suppressedSincePreviousReport < 0L) {
                throw new IllegalArgumentException("suppressed count must not be negative");
            }
        }
    }

    private static final class Window {
        private long startedAtNanos;
        private int reported;
        private long suppressed;

        private Window(long startedAtNanos) {
            this.startedAtNanos = startedAtNanos;
        }
    }
}
