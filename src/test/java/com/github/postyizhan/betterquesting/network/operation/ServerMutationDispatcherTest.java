package com.github.postyizhan.betterquesting.network.operation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityResolution;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ServerMutationDispatcherTest {
    private static final String TYPE = "quest/test";
    private static final String OTHER_TYPE = "quest/other";
    private static final String OPERATION_ID = "operation-1";
    private static final UUID TOKEN = new UUID(7L, 9L);
    private static final PlayerIdentity ALICE =
        new PlayerIdentity(new UUID(0L, 1L), "alice");
    private static final PlayerIdentityResolution RESOLVED_ALICE =
        PlayerIdentityResolution.local(ALICE);
    private static final PlayerIdentityResolution UNRESOLVED =
        PlayerIdentityResolution.isolated(new UUID(0L, 99L));
    private static final byte[] RESPONSE = new byte[] {4, 5, 6};

    private final AtomicLong clock = new AtomicLong();
    private final OperationDeduplicator deduplicator =
        new OperationDeduplicator(new OperationDeduplicationLimits(16, 1_000_000L));
    private final RecordingHandler handler = new RecordingHandler();

    @Test
    void executedRequestRunsTheHandlerAndReturnsItsResponse() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        MutationResult result = dispatcher.dispatch(connection(TOKEN), request(OPERATION_ID));

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
        assertEquals(MutationRejectionReason.NONE, result.rejectionReason());
        assertArrayEquals(RESPONSE, result.payload());
        assertEquals(1, handler.calls.get());
        assertEquals(1, deduplicator.cachedOperationCount());
    }

    @Test
    void duplicateRequestReplaysTheCachedResponseWithoutCallingTheHandlerAgain() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        ServerMutationDispatcher.Connection connection = connection(TOKEN);

        dispatcher.dispatch(connection, request(OPERATION_ID));
        clock.incrementAndGet();
        MutationResult duplicate = dispatcher.dispatch(connection, request(OPERATION_ID));

        assertEquals(OperationDeduplicator.Outcome.DUPLICATE, duplicate.outcome());
        assertArrayEquals(RESPONSE, duplicate.payload());
        assertEquals(1, handler.calls.get());
    }

    /**
     * plan.md stage 4 item 7: business idempotence must rest on persisted state, not on a stale
     * session ID. A reconnect must therefore execute the mutation again rather than replay.
     */
    @Test
    void reconnectOpensANewSessionThatDoesNotReplayTheOldResult() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        OperationDeduplicator.Session first = deduplicator.openSession("connection-1", ALICE);
        dispatcher.dispatch(connection(first, RESOLVED_ALICE, TOKEN), request(OPERATION_ID));
        assertEquals(1, handler.calls.get());

        first.close();
        assertEquals(0, deduplicator.cachedOperationCount());

        OperationDeduplicator.Session second = deduplicator.openSession("connection-2", ALICE);
        clock.incrementAndGet();
        MutationResult afterReconnect =
            dispatcher.dispatch(connection(second, RESOLVED_ALICE, TOKEN), request(OPERATION_ID));

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, afterReconnect.outcome());
        assertEquals(2, handler.calls.get());
    }

    @Test
    void permissionDenialDoesNotReserveTheOperationId() {
        AtomicInteger allowed = new AtomicInteger();
        MutationPermissionPolicy togglePolicy =
            (identity, operationType) -> allowed.get() > 0;
        ServerMutationDispatcher dispatcher = dispatcher(togglePolicy);
        ServerMutationDispatcher.Connection connection = connection(TOKEN);

        MutationResult denied = dispatcher.dispatch(connection, request(OPERATION_ID));
        assertEquals(MutationRejectionReason.PERMISSION_DENIED, denied.rejectionReason());
        assertEquals(0, handler.calls.get());
        assertEquals(0, deduplicator.cachedOperationCount());

        allowed.set(1);
        clock.incrementAndGet();
        MutationResult afterGrant = dispatcher.dispatch(connection, request(OPERATION_ID));

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, afterGrant.outcome());
        assertEquals(1, handler.calls.get());
    }

    @Test
    void handlerFailureIsNotCachedAndTheOperationIdCanBeRetried() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        ServerMutationDispatcher.Connection connection = connection(TOKEN);
        handler.failure = new IllegalStateException("handler blew up");

        MutationResult failed = dispatcher.dispatch(connection, request(OPERATION_ID));
        assertEquals(OperationDeduplicator.Outcome.REJECTED, failed.outcome());
        assertEquals(MutationRejectionReason.HANDLER_FAILED, failed.rejectionReason());
        assertEquals(0, deduplicator.cachedOperationCount());

        handler.failure = null;
        clock.incrementAndGet();
        MutationResult retried = dispatcher.dispatch(connection, request(OPERATION_ID));

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, retried.outcome());
        assertEquals(2, handler.calls.get());
    }

    @Test
    void handlerThrowingIllegalStateIsReportedAsHandlerFailureNotAsClosed() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        handler.failure = new IllegalStateException("looks like a closed session but is not");

        MutationResult result = dispatcher.dispatch(connection(TOKEN), request(OPERATION_ID));

        assertEquals(MutationRejectionReason.HANDLER_FAILED, result.rejectionReason());
    }

    @Test
    void oversizedHandlerResponseIsRejectedAndNotCached() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        handler.response = new byte[MutationProtocol.MAX_RESULT_PAYLOAD_BYTES + 1];

        MutationResult result = dispatcher.dispatch(connection(TOKEN), request(OPERATION_ID));

        assertEquals(MutationRejectionReason.HANDLER_FAILED, result.rejectionReason());
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    @Test
    void maximumSizedHandlerResponseIsAccepted() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        handler.response = new byte[MutationProtocol.MAX_RESULT_PAYLOAD_BYTES];

        MutationResult result = dispatcher.dispatch(connection(TOKEN), request(OPERATION_ID));

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
        assertEquals(MutationProtocol.MAX_RESULT_PAYLOAD_BYTES, result.payload().length);
    }

    @Test
    void totalResultByteBudgetRejectsWithoutCachingAndAllowsRetryAfterExpiry() {
        OperationDeduplicator bounded = new OperationDeduplicator(
            new OperationDeduplicationLimits(4, 10L, 3L));
        ServerMutationDispatcher dispatcher = new ServerMutationDispatcher(
            bounded, Map.of(TYPE, handler), allowAll(), clock::get);
        OperationDeduplicator.Session session = bounded.openSession("bounded-connection", ALICE);
        ServerMutationDispatcher.Connection connection =
            connection(session, RESOLVED_ALICE, TOKEN);

        handler.response = new byte[] {1, 2};
        MutationResult first = dispatcher.dispatch(connection, request("operation-1"));
        handler.response = new byte[] {3, 4};
        clock.incrementAndGet();
        MutationResult overBudget = dispatcher.dispatch(connection, request("operation-2"));

        assertEquals(OperationDeduplicator.Outcome.EXECUTED, first.outcome());
        assertEquals(OperationDeduplicator.Outcome.REJECTED, overBudget.outcome());
        assertEquals(MutationRejectionReason.RESULT_BYTE_BUDGET_EXCEEDED,
            overBudget.rejectionReason());
        assertEquals(1, handler.calls.get(), "budget rejection must not rerun the handler");
        assertEquals(1, bounded.cachedOperationCount());
        assertEquals(2L, bounded.cachedResultBytes());

        bounded.expire(10L);
        clock.set(10L);
        MutationResult retry = dispatcher.dispatch(connection, request("operation-2"));
        assertEquals(OperationDeduplicator.Outcome.EXECUTED, retry.outcome());
        assertEquals(2L, bounded.cachedResultBytes());
        assertEquals(2, handler.calls.get());
    }

    @Test
    void nullHandlerResponseIsRejectedAndNotCached() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        handler.response = null;

        MutationResult result = dispatcher.dispatch(connection(TOKEN), request(OPERATION_ID));

        assertEquals(MutationRejectionReason.HANDLER_FAILED, result.rejectionReason());
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    @Test
    void reusingAnOperationIdForAnotherOperationTypeConflicts() {
        ServerMutationDispatcher dispatcher = new ServerMutationDispatcher(
            deduplicator,
            Map.of(TYPE, handler, OTHER_TYPE, handler),
            allowAll(),
            clock::get);
        ServerMutationDispatcher.Connection connection = connection(TOKEN);

        dispatcher.dispatch(connection, request(OPERATION_ID));
        clock.incrementAndGet();
        MutationResult conflict = dispatcher.dispatch(connection,
            new MutationRequest(TOKEN, OPERATION_ID, OTHER_TYPE, new byte[0]));

        assertEquals(OperationDeduplicator.Outcome.REJECTED, conflict.outcome());
        assertEquals(MutationRejectionReason.OPERATION_ID_CONFLICT, conflict.rejectionReason());
        assertEquals(1, handler.calls.get());
    }

    @Test
    void unboundConnectionIsRejected() {
        MutationResult result = dispatcher(allowAll()).dispatch(null, request(OPERATION_ID));

        assertEquals(MutationRejectionReason.UNKNOWN_CONNECTION, result.rejectionReason());
        assertEquals(0, handler.calls.get());
    }

    @Test
    void unresolvedIdentityIsRejected() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", ALICE);

        MutationResult result = dispatcher.dispatch(
            connection(session, UNRESOLVED, TOKEN), request(OPERATION_ID));

        assertEquals(MutationRejectionReason.UNRESOLVED_IDENTITY, result.rejectionReason());
        assertEquals(0, handler.calls.get());
    }

    @Test
    void missingLoginTokenIsRejectedAsNotLoggedIn() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());

        MutationResult result = dispatcher.dispatch(connection(null), request(OPERATION_ID));

        assertEquals(MutationRejectionReason.NOT_LOGGED_IN, result.rejectionReason());
        assertEquals(0, handler.calls.get());
    }

    @Test
    void tokenFromAnotherConnectionIsRejectedAsWrongToken() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());

        MutationResult result = dispatcher.dispatch(
            connection(new UUID(1L, 1L)), request(OPERATION_ID));

        assertEquals(MutationRejectionReason.WRONG_TOKEN, result.rejectionReason());
        assertEquals(0, handler.calls.get());
    }

    @Test
    void unregisteredOperationTypeIsRejected() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());

        MutationResult result = dispatcher.dispatch(connection(TOKEN),
            new MutationRequest(TOKEN, OPERATION_ID, OTHER_TYPE, new byte[0]));

        assertEquals(MutationRejectionReason.UNKNOWN_OPERATION_TYPE, result.rejectionReason());
        assertEquals(0, handler.calls.get());
    }

    @Test
    void closedSessionAndClosedDeduplicatorAreRejected() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", ALICE);
        session.close();

        assertEquals(MutationRejectionReason.CLOSED, dispatcher.dispatch(
            connection(session, RESOLVED_ALICE, TOKEN), request(OPERATION_ID)).rejectionReason());

        OperationDeduplicator.Session live = deduplicator.openSession("connection-2", ALICE);
        deduplicator.close();
        assertEquals(MutationRejectionReason.CLOSED, dispatcher.dispatch(
            connection(live, RESOLVED_ALICE, TOKEN), request(OPERATION_ID)).rejectionReason());
    }

    /** Every refusal must leave the cache untouched, so refusals cannot consume the cache budget. */
    @Test
    void everyRejectionLeavesTheDeduplicationCacheEmpty() {
        ServerMutationDispatcher denying = dispatcher((identity, operationType) -> false);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", ALICE);

        denying.dispatch(null, request(OPERATION_ID));
        denying.dispatch(connection(session, UNRESOLVED, TOKEN), request(OPERATION_ID));
        denying.dispatch(connection(session, RESOLVED_ALICE, null), request(OPERATION_ID));
        denying.dispatch(connection(session, RESOLVED_ALICE, new UUID(2L, 2L)), request(OPERATION_ID));
        denying.dispatch(connection(session, RESOLVED_ALICE, TOKEN),
            new MutationRequest(TOKEN, OPERATION_ID, OTHER_TYPE, new byte[0]));
        denying.dispatch(connection(session, RESOLVED_ALICE, TOKEN), request(OPERATION_ID));

        assertEquals(0, deduplicator.cachedOperationCount());
        assertEquals(0, handler.calls.get());
    }

    /** The production configuration: no handlers registered and a deny-all policy. */
    @Test
    void productionDefaultsRefuseEveryRequest() {
        ServerMutationDispatcher production = new ServerMutationDispatcher(
            deduplicator,
            Map.<String, ServerMutationHandler>of(),
            MutationPermissionPolicy.DENY_ALL,
            clock::get);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", ALICE);

        MutationResult result = production.dispatch(
            connection(session, RESOLVED_ALICE, TOKEN), request(OPERATION_ID));

        assertTrue(result.isRejected());
        assertEquals(MutationRejectionReason.UNKNOWN_OPERATION_TYPE, result.rejectionReason());
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    /**
     * A regressed monotonic clock is a server fault. Reporting it as a client rejection would hide a
     * server-side bug behind a protocol-looking refusal.
     */
    @Test
    void serverClockRegressionPropagatesInsteadOfBecomingARejection() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll());
        ServerMutationDispatcher.Connection connection = connection(TOKEN);
        clock.set(100L);
        dispatcher.dispatch(connection, request(OPERATION_ID));

        clock.set(50L);
        assertThrows(IllegalArgumentException.class,
            () -> dispatcher.dispatch(connection, request("operation-2")));
    }

    /**
     * A fault in the time source must propagate as a server fault rather than be reported to the
     * client as CLOSED. This is why the clock is read outside the try that maps deduplicator
     * exceptions: reading it inside would let an IllegalStateException from the supplier be caught
     * and disguised as a protocol refusal.
     */
    @Test
    void clockSourceFailurePropagatesInsteadOfBeingReportedAsClosed() {
        ServerMutationDispatcher dispatcher = new ServerMutationDispatcher(
            deduplicator,
            Map.of(TYPE, handler),
            allowAll(),
            () -> {
                throw new IllegalStateException("clock source unavailable");
            });

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> dispatcher.dispatch(connection(TOKEN), request(OPERATION_ID)));

        assertEquals("clock source unavailable", failure.getMessage());
        assertEquals(0, handler.calls.get());
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    /**
     * plan.md stage 4 item 9: refusals must be recordable. Every refusal reaches the reporter exactly
     * once, and the successful paths report nothing.
     */
    @Test
    void everyRefusalIsReportedOnceAndSuccessesAreNotReported() {
        RecordingReporter reports = new RecordingReporter();
        ServerMutationDispatcher dispatcher = dispatcher(allowAll(), reports);
        ServerMutationDispatcher.Connection connection = connection(TOKEN);

        dispatcher.dispatch(connection, request(OPERATION_ID));
        clock.incrementAndGet();
        dispatcher.dispatch(connection, request(OPERATION_ID));

        assertTrue(reports.reasons.isEmpty(), "executed and duplicate must not be reported");

        dispatcher.dispatch(null, request("operation-2"));
        dispatcher.dispatch(connection(new UUID(9L, 9L)), request("operation-3"));
        dispatcher.dispatch(connection(null), request("operation-4"));
        dispatcher.dispatch(connection(TOKEN),
            new MutationRequest(TOKEN, "operation-5", OTHER_TYPE, new byte[0]));

        assertEquals(
            List.of(
                MutationRejectionReason.UNKNOWN_CONNECTION,
                MutationRejectionReason.WRONG_TOKEN,
                MutationRejectionReason.NOT_LOGGED_IN,
                MutationRejectionReason.UNKNOWN_OPERATION_TYPE),
            reports.reasons);
    }

    @Test
    void permissionDenialAndHandlerFailureAreReported() {
        RecordingReporter reports = new RecordingReporter();
        ServerMutationDispatcher denying =
            dispatcher((identity, operationType) -> false, reports);
        denying.dispatch(connection(TOKEN), request(OPERATION_ID));
        assertEquals(List.of(MutationRejectionReason.PERMISSION_DENIED), reports.reasons);

        RecordingReporter failureReports = new RecordingReporter();
        ServerMutationDispatcher allowing = dispatcher(allowAll(), failureReports);
        handler.failure = new IllegalStateException("handler blew up");
        allowing.dispatch(connection(TOKEN), request(OPERATION_ID));
        assertEquals(List.of(MutationRejectionReason.HANDLER_FAILED), failureReports.reasons);
    }

    /**
     * The throttle bucket must come from server-resolved state only, so a client cannot spread its
     * refusals across unlimited buckets to defeat rate limiting.
     */
    @Test
    void throttleKeyComesFromServerResolvedIdentityNotFromTheRequest() {
        RecordingReporter reports = new RecordingReporter();
        ServerMutationDispatcher dispatcher = dispatcher(allowAll(), reports);
        OperationDeduplicator.Session session = deduplicator.openSession("connection-1", ALICE);

        dispatcher.dispatch(null, request(OPERATION_ID));
        dispatcher.dispatch(connection(session, UNRESOLVED, TOKEN), request(OPERATION_ID));
        dispatcher.dispatch(connection(session, RESOLVED_ALICE, null), request(OPERATION_ID));

        assertEquals(
            List.of("<unbound-connection>", "<unresolved-identity>", ALICE.normalizedUsername()),
            reports.keys);
    }

    /** The clock is read once per dispatch, so the reporter and the execute share one timestamp. */
    @Test
    void reporterReceivesTheSameTimestampTheDispatchUsed() {
        RecordingReporter reports = new RecordingReporter();
        AtomicInteger clockReads = new AtomicInteger();
        ServerMutationDispatcher dispatcher = new ServerMutationDispatcher(
            deduplicator,
            Map.of(TYPE, handler),
            allowAll(),
            () -> {
                clockReads.incrementAndGet();
                return 4242L;
            },
            reports);

        dispatcher.dispatch(null, request(OPERATION_ID));

        assertEquals(1, clockReads.get(), "the clock must be read exactly once per dispatch");
        assertEquals(List.of(4242L), reports.timestamps);
    }

    /**
     * The reporter is the logging path itself, so a failure inside it has no second channel to be
     * announced on. It must never change the protocol answer.
     */
    @Test
    void aFailingReporterDoesNotChangeTheRefusalReturnedToTheClient() {
        ServerMutationDispatcher dispatcher = dispatcher(allowAll(),
            (key, reason, nowNanos) -> {
                throw new IllegalStateException("logging subsystem is down");
            });

        MutationResult result = dispatcher.dispatch(null, request(OPERATION_ID));

        assertEquals(MutationRejectionReason.UNKNOWN_CONNECTION, result.rejectionReason());
        assertTrue(result.isRejected());
    }

    @Test
    void reporterIsRequiredWhenSuppliedAndDefaultsToDisabled() {
        assertThrows(NullPointerException.class, () -> new ServerMutationDispatcher(
            deduplicator, Map.of(TYPE, handler), allowAll(), clock::get, null));
        // The four-argument constructor must keep working and report nothing.
        assertEquals(MutationRejectionReason.UNKNOWN_CONNECTION,
            dispatcher(allowAll()).dispatch(null, request(OPERATION_ID)).rejectionReason());
    }

    @Test
    void invalidHandlerRegistrationIsRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new ServerMutationDispatcher(
            deduplicator, Map.of("bad type", handler), allowAll(), clock::get));
        assertThrows(NullPointerException.class, () -> new ServerMutationDispatcher(
            deduplicator, null, allowAll(), clock::get));
    }

    private ServerMutationDispatcher dispatcher(MutationPermissionPolicy permissions) {
        return new ServerMutationDispatcher(
            deduplicator, Map.of(TYPE, handler), permissions, clock::get);
    }

    private ServerMutationDispatcher dispatcher(
        MutationPermissionPolicy permissions,
        MutationRejectionReporter reporter
    ) {
        return new ServerMutationDispatcher(
            deduplicator, Map.of(TYPE, handler), permissions, clock::get, reporter);
    }

    private static MutationPermissionPolicy allowAll() {
        return (identity, operationType) -> true;
    }

    private static MutationRequest request(String operationId) {
        return new MutationRequest(TOKEN, operationId, TYPE, new byte[] {1, 2});
    }

    private ServerMutationDispatcher.Connection connection(UUID loginToken) {
        return connection(
            deduplicator.openSession("connection-" + UUID.randomUUID(), ALICE),
            RESOLVED_ALICE,
            loginToken);
    }

    private static ServerMutationDispatcher.Connection connection(
        OperationDeduplicator.Session session,
        PlayerIdentityResolution identity,
        UUID loginToken
    ) {
        return new ServerMutationDispatcher.Connection(session, identity, loginToken);
    }

    private static final class RecordingHandler implements ServerMutationHandler {
        private final AtomicInteger calls = new AtomicInteger();
        private byte[] response = RESPONSE;
        private Exception failure;

        @Override
        public byte[] apply(PlayerIdentity identity, byte[] payload) throws Exception {
            calls.incrementAndGet();
            if (failure != null) {
                throw failure;
            }
            return response;
        }
    }

    /** Captures what the dispatcher hands to the reporter, in order. */
    private static final class RecordingReporter implements MutationRejectionReporter {
        private final List<String> keys = new ArrayList<>();
        private final List<MutationRejectionReason> reasons = new ArrayList<>();
        private final List<Long> timestamps = new ArrayList<>();

        @Override
        public void report(String throttleKey, MutationRejectionReason reason, long nowNanos) {
            keys.add(throttleKey);
            reasons.add(reason);
            timestamps.add(nowNanos);
        }
    }
}
