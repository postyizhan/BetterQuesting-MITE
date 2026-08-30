package com.github.postyizhan.betterquesting.network.operation;

/**
 * Why a client-to-server mutation request was refused.
 *
 * <p>Every refusal leaves the deduplication cache untouched. Validation refusals happen before the
 * handler is entered. {@link #HANDLER_FAILED} means the handler was entered but threw or returned an
 * invalid response; {@link #RESULT_BYTE_BUDGET_EXCEEDED} means the preflight result-size bound could
 * not fit in the aggregate cache budget, so the handler was not entered. Both leave the operation ID
 * unreserved so a retry remains possible.</p>
 *
 * <p>This is a top-level enum rather than a nested one because it is shared by the wire value type
 * ({@link MutationResult}), the codec, and the dispatcher. Nesting it in the dispatcher would make
 * the value type depend on a server-side component.</p>
 *
 * <p>Ordinals are part of the wire format. Append new values at the end only.</p>
 */
public enum MutationRejectionReason {
    /** The request was accepted; carried by executed and duplicate results. */
    NONE,
    /** The frame could not be decoded, or a decoded field violated its canonical form. */
    MALFORMED,
    /** A length prefix exceeded its bound. */
    OVERSIZED,
    /** The frame's direction did not match the channel it arrived on. */
    WRONG_DIRECTION,
    /** No mutation session is bound to this connection, or the server owner did not match. */
    UNKNOWN_CONNECTION,
    /** The connection has no login-sync token yet, so login synchronization has not completed. */
    NOT_LOGGED_IN,
    /** The request carried a connection token that is not this connection's token. */
    WRONG_TOKEN,
    /** The player's identity could not be resolved, so the request cannot be attributed. */
    UNRESOLVED_IDENTITY,
    /** No handler is registered for the requested operation type. */
    UNKNOWN_OPERATION_TYPE,
    /** The permission policy refused this identity for this operation type. */
    PERMISSION_DENIED,
    /** The operation ID was already used by a different operation type or identity. */
    OPERATION_ID_CONFLICT,
    /** The handler threw. Nothing was cached; the operation ID may be retried. */
    HANDLER_FAILED,
    /** The session or the deduplicator was closed. */
    CLOSED,
    /** The preflight result-size bound could not fit in the deduplicator's total byte budget. */
    RESULT_BYTE_BUDGET_EXCEEDED
}
