package com.github.postyizhan.betterquesting.network.operation;

/**
 * Receives refused mutation requests so they can be recorded.
 *
 * <p>Kept as an injected interface so {@link ServerMutationDispatcher} stays a plain JVM unit under
 * test and carries no logger dependency. {@link #DISABLED} is the no-op used by tests that do not
 * assert on reporting, and it is what the dispatcher falls back to when no reporter is supplied.</p>
 *
 * <p>Implementations must rate-limit; see {@link RejectionThrottle}. Reporting every refusal would
 * hand a malicious client a log-flood primitive, which is exactly what plan.md stage 4 item 9 exists
 * to prevent.</p>
 */
@FunctionalInterface
public interface MutationRejectionReporter {
    /** Records nothing. */
    MutationRejectionReporter DISABLED = (throttleKey, reason, nowNanos) -> { };

    /**
     * @param throttleKey a server-derived bucket for rate limiting — the normalized username when the
     *                    identity resolved, otherwise a fixed placeholder. Never client-supplied text.
     * @param reason      why the request was refused
     * @param nowNanos    monotonic time, supplied by the dispatcher's clock
     */
    void report(String throttleKey, MutationRejectionReason reason, long nowNanos);
}
