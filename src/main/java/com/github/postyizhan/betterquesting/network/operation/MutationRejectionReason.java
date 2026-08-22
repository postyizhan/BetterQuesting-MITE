package com.github.postyizhan.betterquesting.network.operation;

/**
 * Why a client-to-server mutation request was refused.
 *
 * <p>Every value except {@link #NONE} means no handler side effect was committed and nothing was
 * written to the deduplication cache. {@link #HANDLER_FAILED} differs only in how far execution
 * got: the handler was entered but threw, so {@link OperationDeduplicator} left the cache untouched
 * and the same operation ID may be retried.</p>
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
    CLOSED
}
