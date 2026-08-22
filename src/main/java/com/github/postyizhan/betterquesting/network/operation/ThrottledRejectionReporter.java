package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import java.util.Objects;

/**
 * Production {@link MutationRejectionReporter}: rate-limits through a {@link RejectionThrottle} and
 * writes surviving refusals to the mod log.
 *
 * <p>The log line carries only the throttle key (a server-derived normalized username or a fixed
 * placeholder), the {@link MutationRejectionReason} enum, and the suppressed count. It deliberately
 * omits the operation ID and operation type: both are client-chosen. They cannot inject log content —
 * the codec restricts them to {@code [a-zA-Z0-9_.:/-]}, so they carry no newlines or control
 * characters — but they add no aggregate diagnostic value beyond the reason, and leaving them out
 * keeps every log line short and free of client-controlled text.</p>
 */
public final class ThrottledRejectionReporter implements MutationRejectionReporter {
    /** Ten seconds. Long enough to collapse a burst, short enough to stay useful while debugging. */
    public static final long DEFAULT_WINDOW_NANOS = 10_000_000_000L;
    public static final int DEFAULT_MAX_PER_WINDOW = 3;
    /** Backstop across all keys, so rotating identities cannot buy an unbounded number of lines. */
    public static final int DEFAULT_MAX_GLOBAL_PER_WINDOW = 30;
    public static final int DEFAULT_MAX_TRACKED_KEYS = 256;

    private final RejectionThrottle throttle;

    public ThrottledRejectionReporter() {
        this(new RejectionThrottle(
            DEFAULT_WINDOW_NANOS,
            DEFAULT_MAX_PER_WINDOW,
            DEFAULT_MAX_GLOBAL_PER_WINDOW,
            DEFAULT_MAX_TRACKED_KEYS));
    }

    public ThrottledRejectionReporter(RejectionThrottle throttle) {
        this.throttle = Objects.requireNonNull(throttle, "throttle");
    }

    @Override
    public void report(String throttleKey, MutationRejectionReason reason, long nowNanos) {
        Objects.requireNonNull(throttleKey, "throttleKey");
        Objects.requireNonNull(reason, "reason");
        RejectionThrottle.Decision decision = throttle.onRejection(throttleKey, nowNanos);
        if (!decision.shouldReport()) {
            return;
        }
        long carried = decision.suppressedSincePreviousReport();
        try {
            if (carried == 0L) {
                BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting refused a mutation request from {}: {}", throttleKey, reason);
            } else {
                BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting refused a mutation request from {}: {} ({} further refusals were "
                        + "rate-limited away since the previous report)",
                    throttleKey, reason, carried);
            }
        } catch (RuntimeException | Error loggingFailure) {
            // The budget was consumed and the carried count already cleared, so hand the count back —
            // plus this refusal, which also went unrecorded — instead of losing it permanently. The
            // throwable itself is rethrown; deciding whether a logging fault may affect the protocol
            // answer belongs to the caller, not here.
            throttle.restoreSuppressed(carried + 1L);
            throw loggingFailure;
        }
    }
}
