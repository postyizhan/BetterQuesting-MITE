package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;

/**
 * A server-side handler for one mutation operation type.
 *
 * <p>Called on the server main thread. RustedIronCore invokes {@code Packet.apply} synchronously
 * from {@code NetServerHandler.handleCustomPayload} with no thread hand-off, so implementations may
 * touch the world, inventories, players and databases directly and must not schedule work onto
 * another thread.</p>
 *
 * <p>By the time this runs, the dispatcher has already verified direction, connection ownership,
 * resolved identity, login state, operation type registration, permission and payload size.
 * It has <em>not</em> interpreted the payload: parsing and semantic validation are this handler's
 * responsibility.</p>
 *
 * <p>Contract:</p>
 * <ul>
 *   <li>The return value is cached and replayed verbatim for duplicate requests carrying the same
 *       operation ID, so it must not exceed
 *       {@link MutationProtocol#MAX_RESULT_PAYLOAD_BYTES} and should not embed volatile state.</li>
 *   <li>Throwing means the mutation did not commit. Nothing is cached and the same operation ID may
 *       be retried, so implementations must not leave partial side effects behind before throwing.</li>
 *   <li>Business idempotence must not rely on the operation ID cache. A reconnect opens a new
 *       session, so a repeated request executes again; correctness must come from persisted claim or
 *       submission state (plan.md stage 4 item 7).</li>
 * </ul>
 */
@FunctionalInterface
public interface ServerMutationHandler {
    /**
     * Applies the mutation and returns the response bytes to cache and send back.
     *
     * @param identity the server-resolved identity; never client-supplied
     * @param payload  an opaque, size-bounded copy of the client payload
     */
    byte[] apply(PlayerIdentity identity, byte[] payload) throws Exception;
}
