package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.operation.MutationPermissionPolicy;
import com.github.postyizhan.betterquesting.network.operation.MutationRejectionReason;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationResult;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicationLimits;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.ServerMutationDispatcher;
import com.github.postyizhan.betterquesting.network.operation.ServerMutationHandler;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityResolution;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Packet;
import org.junit.jupiter.api.Test;

class MutationServerWiringTest {
    private static final String TYPE = "quest/test";
    private static final UUID TOKEN = new UUID(3L, 4L);
    private static final PlayerIdentity ALICE = new PlayerIdentity(new UUID(0L, 1L), "alice");

    private final AtomicLong clock = new AtomicLong();
    private final AtomicInteger handlerCalls = new AtomicInteger();
    private final OperationDeduplicator deduplicator =
        new OperationDeduplicator(new OperationDeduplicationLimits(16, 1_000_000L));
    private final List<Sent> sent = new ArrayList<>();

    private PlayerIdentityResolution resolution = PlayerIdentityResolution.local(ALICE);
    private UUID loginToken = TOKEN;

    @Test
    void bindOpensASessionAndUnbindClosesIt() {
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();

        wiring.bind(server, handler, new Object());
        OperationDeduplicator.Session session = wiring.currentSession(server, handler).orElseThrow();
        assertFalse(session.isClosed());
        assertEquals(1, wiring.boundConnectionCount());

        wiring.unbind(server, handler);
        assertTrue(session.isClosed());
        assertEquals(0, wiring.boundConnectionCount());
        assertTrue(wiring.currentSession(server, handler).isEmpty());
    }

    /** Logout must clear the cached operations belonging to that connection. */
    @Test
    void logoutClearsCachedOperationsForThatConnection() {
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();
        wiring.bind(server, handler, new Object());

        MutationResult executed = wiring.receive(server, handler, new Object(), request("op-1"));
        assertEquals(OperationDeduplicator.Outcome.EXECUTED, executed.outcome());
        assertEquals(1, deduplicator.cachedOperationCount());

        wiring.unbind(server, handler);
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    @Test
    void unresolvedIdentityIsNotBoundSoRequestsAreRefused() {
        resolution = PlayerIdentityResolution.isolated(new UUID(0L, 9L));
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();

        wiring.bind(server, handler, new Object());

        assertEquals(0, wiring.boundConnectionCount());
        MutationResult result = wiring.receive(server, handler, new Object(), request("op-1"));
        assertEquals(MutationRejectionReason.UNKNOWN_CONNECTION, result.rejectionReason());
        assertEquals(0, handlerCalls.get());
    }

    @Test
    void nullIdentityResolutionIsNotBound() {
        resolution = null;
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();

        wiring.bind(server, handler, new Object());

        assertEquals(0, wiring.boundConnectionCount());
    }

    @Test
    void anotherServerOwnerIsNotTreatedAsBound() {
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();
        wiring.bind(server, handler, new Object());

        assertTrue(wiring.currentSession(new Object(), handler).isEmpty());
        MutationResult result = wiring.receive(new Object(), handler, new Object(), request("op-1"));
        assertEquals(MutationRejectionReason.UNKNOWN_CONNECTION, result.rejectionReason());

        // The stale owner must not be able to unbind the live binding either.
        wiring.unbind(new Object(), handler);
        assertEquals(1, wiring.boundConnectionCount());
    }

    @Test
    void rebindingTheSameHandlerClosesThePreviousSession() {
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();

        wiring.bind(server, handler, new Object());
        OperationDeduplicator.Session first = wiring.currentSession(server, handler).orElseThrow();
        wiring.bind(server, handler, new Object());
        OperationDeduplicator.Session second = wiring.currentSession(server, handler).orElseThrow();

        assertTrue(first.isClosed());
        assertFalse(second.isClosed());
        assertEquals(1, wiring.boundConnectionCount());
    }

    /**
     * A cross-owner collision on the same handler instance can only mean the handler was reused
     * after its previous connection ended, so displacing and closing the old session is the correct
     * cleanup rather than a leak of someone else's session.
     */
    @Test
    void rebindingTheSameHandlerUnderAnotherOwnerDisplacesAndClosesTheOldSession() {
        MutationServerWiring wiring = wiring();
        Object firstServer = new Object();
        Object secondServer = new Object();
        Object handler = new Object();

        wiring.bind(firstServer, handler, new Object());
        OperationDeduplicator.Session first =
            wiring.currentSession(firstServer, handler).orElseThrow();
        wiring.bind(secondServer, handler, new Object());

        assertTrue(first.isClosed());
        assertTrue(wiring.currentSession(firstServer, handler).isEmpty());
        assertFalse(wiring.currentSession(secondServer, handler).orElseThrow().isClosed());
        assertEquals(1, wiring.boundConnectionCount());
    }

    @Test
    void serverStopClosesOnlyThatOwnersSessions() {
        MutationServerWiring wiring = wiring();
        Object stoppingServer = new Object();
        Object otherServer = new Object();
        Object stoppingHandler = new Object();
        Object otherHandler = new Object();
        wiring.bind(stoppingServer, stoppingHandler, new Object());
        wiring.bind(otherServer, otherHandler, new Object());

        OperationDeduplicator.Session stopping =
            wiring.currentSession(stoppingServer, stoppingHandler).orElseThrow();
        OperationDeduplicator.Session surviving =
            wiring.currentSession(otherServer, otherHandler).orElseThrow();

        wiring.closeAll(stoppingServer);

        assertTrue(stopping.isClosed());
        assertFalse(surviving.isClosed());
        assertEquals(1, wiring.boundConnectionCount());
    }

    /**
     * Closing the deduplicator is irreversible, so server stop must not close it: an integrated
     * server can start another world in the same JVM and must still be able to bind.
     */
    @Test
    void serverStopLeavesTheDeduplicatorUsableForAnotherWorld() {
        MutationServerWiring wiring = wiring();
        Object firstWorld = new Object();
        Object firstHandler = new Object();
        wiring.bind(firstWorld, firstHandler, new Object());
        wiring.closeAll(firstWorld);

        assertFalse(deduplicator.isClosed());

        Object secondWorld = new Object();
        Object secondHandler = new Object();
        wiring.bind(secondWorld, secondHandler, new Object());

        assertEquals(1, wiring.boundConnectionCount());
        MutationResult result =
            wiring.receive(secondWorld, secondHandler, new Object(), request("op-1"));
        assertEquals(OperationDeduplicator.Outcome.EXECUTED, result.outcome());
    }

    @Test
    void resultIsEncodedAndSentBackToTheRequestingRecipient() {
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();
        Object recipient = new Object();
        wiring.bind(server, handler, recipient);

        MutationResult result = wiring.receive(server, handler, recipient, request("op-1"));

        assertEquals(1, sent.size());
        assertSame(recipient, sent.get(0).recipient);
        assertFalse(MutationTransportPackets.isRejected(sent.get(0).packet));
        assertEquals(result, MutationTransportPackets.extractResult(sent.get(0).packet).orElseThrow());
    }

    @Test
    void missingLoginTokenIsRefusedEvenWhenBound() {
        loginToken = null;
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();
        wiring.bind(server, handler, new Object());

        MutationResult result = wiring.receive(server, handler, new Object(), request("op-1"));

        assertEquals(MutationRejectionReason.NOT_LOGGED_IN, result.rejectionReason());
        assertEquals(0, handlerCalls.get());
        assertEquals(0, deduplicator.cachedOperationCount());
    }

    @Test
    void nullRequestAndNullLifecycleArgumentsAreIgnored() {
        MutationServerWiring wiring = wiring();
        Object server = new Object();
        Object handler = new Object();

        wiring.bind(null, handler, new Object());
        wiring.bind(server, null, new Object());
        wiring.bind(server, handler, null);
        assertEquals(0, wiring.boundConnectionCount());

        wiring.unbind(null, handler);
        wiring.unbind(server, null);
        wiring.closeAll(null);

        wiring.bind(server, handler, new Object());
        assertNull(wiring.receive(server, handler, new Object(), null));
        assertEquals(0, sent.size());
    }

    /** Kept to document that the production policy refuses everything. */
    @Test
    void productionPermissionPolicyDeniesEveryOperation() {
        assertFalse(MutationPermissionPolicy.DENY_ALL.isAllowed(ALICE, TYPE));
        assertFalse(MutationPermissionPolicy.DENY_ALL.isAllowed(ALICE, "anything/else"));
    }

    private MutationServerWiring wiring() {
        ServerMutationDispatcher dispatcher = new ServerMutationDispatcher(
            deduplicator,
            Map.<String, ServerMutationHandler>of(TYPE, (identity, payload) -> {
                handlerCalls.incrementAndGet();
                return new byte[] {1};
            }),
            (identity, operationType) -> true,
            clock::incrementAndGet);
        return new MutationServerWiring(
            dispatcher,
            (recipient, packet) -> sent.add(new Sent(recipient, packet)),
            (serverOwner, recipient) -> resolution,
            (serverOwner, handler) -> Optional.ofNullable(loginToken));
    }

    private static MutationRequest request(String operationId) {
        return new MutationRequest(TOKEN, operationId, TYPE, new byte[] {1, 2});
    }

    private static final class Sent {
        private final Object recipient;
        private final Packet packet;

        private Sent(Object recipient, Packet packet) {
            this.recipient = recipient;
            this.packet = packet;
        }
    }
}
