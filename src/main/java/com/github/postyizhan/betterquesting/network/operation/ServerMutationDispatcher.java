package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityResolution;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Validates and dispatches client-to-server mutation requests, then deduplicates them per session.
 *
 * <p>All validation lives here rather than in the platform wiring so it can be exercised as a plain
 * JVM unit under test. The wiring's only job is to translate Minecraft types into a
 * {@link Connection} and to move bytes.</p>
 *
 * <p>Validation order matters: the deduplication cache is not touched until every check has passed.
 * A refused request therefore consumes no cache budget and can leave no cached side effect. Moving
 * the permission check after the cache lookup would let a denied operation ID reserve an entry.</p>
 *
 * <p>Runs on the server main thread; see {@link ServerMutationHandler}. Every refusal is handed to the
 * injected {@link MutationRejectionReporter}, which owns rate limiting — reporting refusals without
 * rate limiting would hand a malicious client a log-flood primitive (plan.md stage 4 item 9).</p>
 */
public final class ServerMutationDispatcher {
    private final OperationDeduplicator deduplicator;
    private final Map<String, ServerMutationHandler> handlers;
    private final MutationPermissionPolicy permissions;
    private final LongSupplier clock;
    private final MutationRejectionReporter reporter;

    /** Refusals are not reported. Equivalent to passing {@link MutationRejectionReporter#DISABLED}. */
    public ServerMutationDispatcher(
        OperationDeduplicator deduplicator,
        Map<String, ServerMutationHandler> handlers,
        MutationPermissionPolicy permissions,
        LongSupplier clock
    ) {
        this(deduplicator, handlers, permissions, clock, MutationRejectionReporter.DISABLED);
    }

    public ServerMutationDispatcher(
        OperationDeduplicator deduplicator,
        Map<String, ServerMutationHandler> handlers,
        MutationPermissionPolicy permissions,
        LongSupplier clock,
        MutationRejectionReporter reporter
    ) {
        this.deduplicator = Objects.requireNonNull(deduplicator, "deduplicator");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.reporter = Objects.requireNonNull(reporter, "reporter");
        Objects.requireNonNull(handlers, "handlers");
        Map<String, ServerMutationHandler> copy = new HashMap<String, ServerMutationHandler>();
        for (Map.Entry<String, ServerMutationHandler> entry : handlers.entrySet()) {
            String operationType = Objects.requireNonNull(entry.getKey(), "operation type");
            if (!MutationProtocol.isValidOperationType(operationType)) {
                throw new IllegalArgumentException("invalid mutation operation type: " + operationType);
            }
            copy.put(operationType, Objects.requireNonNull(entry.getValue(), "handler"));
        }
        this.handlers = Map.copyOf(copy);
    }

    /**
     * Opens a per-connection deduplication session. The caller owns closing it on disconnect.
     */
    public OperationDeduplicator.Session openSession(String connectionSessionId, PlayerIdentity identity) {
        return deduplicator.openSession(connectionSessionId, identity);
    }

    /**
     * Applies every check and, if all pass, executes the mutation exactly once per operation ID.
     *
     * <p>Every refusal is handed to the {@link MutationRejectionReporter}, which owns rate limiting
     * (plan.md stage 4 item 9). The successful paths report nothing.</p>
     *
     * @param connection the bound connection, or {@code null} when no mutation session is bound to
     *                   the sending connection (reported as
     *                   {@link MutationRejectionReason#UNKNOWN_CONNECTION})
     * @throws RuntimeException if the clock or the deduplicator reports a server-side fault such as a
     *                          regressed monotonic clock. Such faults are not disguised as client
     *                          rejections.
     */
    public MutationResult dispatch(Connection connection, MutationRequest request) {
        Objects.requireNonNull(request, "request");
        // Read the clock exactly once, before any refusal can be produced, and reuse it for both
        // reporting and the deduplicated execute. A fault in the time source is a server fault and
        // propagates from here; reading it later (inside the try below) would let the failure be
        // caught and reported to the client as CLOSED, disguising a server bug as a protocol refusal.
        long nowNanos = clock.getAsLong();
        UUID token = request.connectionToken();

        if (connection == null) {
            return refuse(connection, request, nowNanos,
                MutationRejectionReason.UNKNOWN_CONNECTION);
        }
        if (deduplicator.isClosed() || connection.session().isClosed()) {
            return refuse(connection, request, nowNanos, MutationRejectionReason.CLOSED);
        }
        if (!connection.identity().resolved()) {
            return refuse(connection, request, nowNanos,
                MutationRejectionReason.UNRESOLVED_IDENTITY);
        }
        if (connection.loginToken() == null) {
            return refuse(connection, request, nowNanos, MutationRejectionReason.NOT_LOGGED_IN);
        }
        if (!connection.loginToken().equals(token)) {
            return refuse(connection, request, nowNanos, MutationRejectionReason.WRONG_TOKEN);
        }

        ServerMutationHandler handler = handlers.get(request.operationType());
        if (handler == null) {
            return refuse(connection, request, nowNanos,
                MutationRejectionReason.UNKNOWN_OPERATION_TYPE);
        }

        PlayerIdentity identity = connection.identity().identity().orElseThrow();
        if (!permissions.isAllowed(identity, request.operationType())) {
            return refuse(connection, request, nowNanos, MutationRejectionReason.PERMISSION_DENIED);
        }

        // Nothing above this line touches the deduplication cache.
        return execute(connection, request, handler, identity, nowNanos);
    }

    private MutationResult execute(
        Connection connection,
        MutationRequest request,
        ServerMutationHandler handler,
        PlayerIdentity identity,
        long nowNanos
    ) {
        UUID token = request.connectionToken();
        String operationId = request.operationId();
        try {
            OperationDeduplicator.Result<byte[]> result = connection.session().execute(
                operationId,
                request.operationType(),
                nowNanos,
                Math.min(MutationProtocol.MAX_RESULT_PAYLOAD_BYTES,
                    deduplicator.limits().maxResultBytes()),
                () -> invokeHandler(handler, identity, request));
            byte[] payload = result.value().orElse(new byte[0]);
            return switch (result.outcome()) {
                case EXECUTED -> MutationResult.executed(token, operationId, payload);
                case DUPLICATE -> MutationResult.duplicate(token, operationId, payload);
                case REJECTED -> refuse(connection, request, nowNanos,
                    result.rejectionReason() == OperationDeduplicator.RejectionReason.RESULT_BYTE_BUDGET_EXCEEDED
                        ? MutationRejectionReason.RESULT_BYTE_BUDGET_EXCEEDED
                        : MutationRejectionReason.OPERATION_ID_CONFLICT);
            };
        } catch (HandlerFailure failure) {
            return refuse(connection, request, nowNanos, MutationRejectionReason.HANDLER_FAILED);
        } catch (OperationDeduplicator.ClosedException closed) {
            // Reachable only from the deduplicator's own closed-session and closed-instance guards:
            // handler exceptions are wrapped in HandlerFailure, sizing faults are not lifecycle
            // failures, and the clock is read before the try.
            return refuse(connection, request, nowNanos, MutationRejectionReason.CLOSED);
        } catch (RuntimeException serverFault) {
            throw serverFault;
        } catch (Exception impossible) {
            // invokeHandler wraps everything the handler throws, so no checked exception can escape.
            throw new IllegalStateException("unexpected checked exception from mutation dispatch",
                impossible);
        }
    }

    /** Builds the refusal and hands it to the reporter, which owns rate limiting. */
    private MutationResult refuse(
        Connection connection,
        MutationRequest request,
        long nowNanos,
        MutationRejectionReason reason
    ) {
        try {
            reporter.report(throttleKey(connection), reason, nowNanos);
        } catch (RuntimeException reportingFailure) {
            // Deliberately swallowed, and this is not the same case as a swallowed business callback:
            // the reporter *is* the logging path, so there is no second channel available to announce
            // that logging failed. Letting it escape would turn a well-formed refusal into a dropped
            // response — a logging fault would become a protocol fault.
            //
            // Error is NOT caught here. OutOfMemoryError, LinkageError and friends are not recoverable
            // logging failures, and silently converting them into an ordinary refusal would hide a
            // JVM-level fault. Those propagate to the wiring, which logs and abandons the request.
        }
        return MutationResult.rejected(request.connectionToken(), request.operationId(), reason);
    }

    /**
     * The rate-limiting bucket for a refusal: the server-resolved normalized username when available.
     *
     * <p>Never derived from client-supplied text, so a client cannot spread its refusals across
     * unlimited buckets to defeat the throttle, nor put arbitrary text into a log line.
     * Un-attributable refusals share one bucket, which is the honest grouping — the server genuinely
     * cannot tell those requests apart by player.</p>
     */
    private static String throttleKey(Connection connection) {
        if (connection == null) {
            return "<unbound-connection>";
        }
        return connection.identity().identity()
            .map(PlayerIdentity::normalizedUsername)
            .orElse("<unresolved-identity>");
    }

    /**
     * Runs the handler inside the deduplicator's commit callback and validates its response
     * <em>before</em> returning, so an over-sized or null response is never cached.
     */
    private byte[] invokeHandler(
        ServerMutationHandler handler,
        PlayerIdentity identity,
        MutationRequest request
    ) {
        byte[] response;
        try {
            response = handler.apply(identity, request.payload());
        } catch (Exception failure) {
            throw new HandlerFailure(failure);
        }
        if (response == null) {
            throw new HandlerFailure(new NullPointerException("mutation handler returned null"));
        }
        if (response.length > MutationProtocol.MAX_RESULT_PAYLOAD_BYTES) {
            throw new HandlerFailure(new IllegalArgumentException(
                "mutation handler response exceeds " + MutationProtocol.MAX_RESULT_PAYLOAD_BYTES
                    + " bytes"));
        }
        return response;
    }

    /**
     * One connection's mutation state.
     *
     * @param session    the per-connection deduplication session
     * @param identity   the server-resolved identity; may be unresolved, which the dispatcher refuses
     * @param loginToken this connection's login-sync token, or {@code null} when login
     *                   synchronization has not completed. A matching token proves the handshake
     *                   finished for <em>this</em> connection, because the server only holds a token
     *                   once the handshake established one. The token is <em>not</em> a secret and
     *                   <em>not</em> a credential — the client picks it in its own hello — so it must
     *                   never be treated as authentication. Who the player is comes from the
     *                   server-resolved identity instead.
     */
    public record Connection(
        OperationDeduplicator.Session session,
        PlayerIdentityResolution identity,
        UUID loginToken
    ) {
        public Connection {
            Objects.requireNonNull(session, "session");
            Objects.requireNonNull(identity, "identity");
        }
    }

    /** Marks an exception as originating in handler code rather than in the deduplicator. */
    private static final class HandlerFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private HandlerFailure(Throwable cause) {
            super(cause);
        }
    }
}
