package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.operation.MutationPermissionPolicy;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationResult;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.ServerMutationDispatcher;
import com.github.postyizhan.betterquesting.network.operation.ServerMutationHandler;
import com.github.postyizhan.betterquesting.network.operation.ThrottledRejectionReporter;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityResolution;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityService;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * Binds one mutation deduplication session per connection and moves requests into the dispatcher.
 *
 * <p>Sessions are opened on player login rather than on network bind because
 * {@link OperationDeduplicator#openSession} needs a resolved {@link PlayerIdentity}, which is not
 * available until a player exists. If the identity cannot be resolved the connection is
 * <em>not</em> bound at all, so production refusals surface as
 * {@code UNKNOWN_CONNECTION}; the dispatcher's {@code UNRESOLVED_IDENTITY} branch stays as a defence
 * for directly constructed connections.</p>
 *
 * <p>The identity captured at login is the one used for the whole connection. An administrator who
 * changes a legacy mapping mid-session takes effect on the player's next reconnect, which keeps the
 * session's cache key and the request's identity from diverging.</p>
 *
 * <p>Server stop closes every session but deliberately does not close the deduplicator: closing it is
 * irreversible, and an integrated server can start another world in the same JVM.</p>
 *
 * <p>Production ships zero handlers and {@link MutationPermissionPolicy#DENY_ALL}, so every request
 * is refused. Real edit, claim, party and submit mutations belong to stages 7 and 9.</p>
 */
public final class MutationServerWiring {
    @FunctionalInterface
    interface Sender {
        void send(Object recipient, Packet packet);
    }

    @FunctionalInterface
    interface IdentityResolver {
        PlayerIdentityResolution resolve(Object serverOwner, Object recipient);
    }

    /** Returns this connection's login-sync token, or empty when login has not completed. */
    @FunctionalInterface
    interface LoginTokenLookup {
        Optional<UUID> tokenFor(Object serverOwner, Object handler);
    }

    private static final MutationServerWiring PRODUCTION = new MutationServerWiring(
        new ServerMutationDispatcher(
            new OperationDeduplicator(MutationProtocol.DEDUPLICATION_LIMITS),
            Map.<String, ServerMutationHandler>of(),
            MutationPermissionPolicy.DENY_ALL,
            System::nanoTime,
            new ThrottledRejectionReporter()),
        (recipient, packet) -> Network.sendToClient((ServerPlayer) recipient, packet),
        MutationServerWiring::resolveProductionIdentity,
        LoginSyncServerWiring::currentConnectionToken);

    private final Object lifecycleLock = new Object();
    private final ServerMutationDispatcher dispatcher;
    private final Sender sender;
    private final IdentityResolver identities;
    private final LoginTokenLookup loginTokens;
    private final IdentityHashMap<Object, Binding> bindings = new IdentityHashMap<>();

    MutationServerWiring(
        ServerMutationDispatcher dispatcher,
        Sender sender,
        IdentityResolver identities,
        LoginTokenLookup loginTokens
    ) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.identities = Objects.requireNonNull(identities, "identities");
        this.loginTokens = Objects.requireNonNull(loginTokens, "loginTokens");
    }

    public static void registerReader() {
        try {
            MutationTransportPackets.registerServer(MutationServerWiring::receiveFromRic);
            // Register an inert client reader so result frames are decoded and discarded safely
            // until a client-side consumer exists in stage 5.
            MutationTransportPackets.registerClient((player, result) -> { });
        } catch (RuntimeException | Error failure) {
            logFailure("register the mutation readers", failure);
        }
    }

    public static void onPlayerLoggedIn(ServerPlayer player) {
        if (player != null) {
            PRODUCTION.bind(player.mcServer, player.playerNetServerHandler, player);
        }
    }

    public static void onPlayerLoggedOut(ServerPlayer player) {
        if (player != null) {
            PRODUCTION.unbind(player.mcServer, player.playerNetServerHandler);
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        PRODUCTION.closeAll(server);
    }

    private static void receiveFromRic(EntityPlayer player, MutationRequest request) {
        if (player instanceof ServerPlayer serverPlayer) {
            PRODUCTION.receive(
                serverPlayer.mcServer,
                serverPlayer.playerNetServerHandler,
                serverPlayer,
                request);
        }
    }

    private static PlayerIdentityResolution resolveProductionIdentity(
        Object serverOwner,
        Object recipient
    ) {
        if (!(serverOwner instanceof MinecraftServer server)
            || !(recipient instanceof EntityPlayer player)) {
            return null;
        }
        PlayerIdentityService service = ServerIdentityContext.current(server).orElse(null);
        return service == null ? null : new MitePlayerIdentityAdapter(service).resolve(player);
    }

    void bind(Object serverOwner, Object handler, Object recipient) {
        if (serverOwner == null || handler == null || recipient == null) {
            return;
        }
        PlayerIdentityResolution resolution;
        try {
            resolution = identities.resolve(serverOwner, recipient);
        } catch (RuntimeException | Error failure) {
            logFailure("resolve the identity for a mutation session", failure);
            return;
        }
        // Fail closed: without a resolved identity there is no cache key to bind the session to.
        if (resolution == null || !resolution.resolved()) {
            return;
        }
        PlayerIdentity identity = resolution.identity().orElseThrow();

        Binding previous;
        Binding created;
        synchronized (lifecycleLock) {
            try {
                created = new Binding(
                    serverOwner,
                    dispatcher.openSession(UUID.randomUUID().toString(), identity),
                    resolution);
            } catch (RuntimeException | Error failure) {
                logFailure("open a mutation session", failure);
                return;
            }
            previous = bindings.put(handler, created);
        }
        // Closing the displaced binding is correct even when it belonged to a different serverOwner.
        // The map is an IdentityHashMap keyed on the handler *instance*, and one connection object
        // cannot belong to two servers at once, so a cross-owner collision can only mean the handler
        // instance was reused after its previous connection ended — in which case the old session is
        // dead and must be released. Note that unbind() and currentBinding() do compare serverOwner:
        // there a stale owner must not be able to disturb a live binding.
        closeQuietly(previous);
    }

    void unbind(Object serverOwner, Object handler) {
        if (serverOwner == null || handler == null) {
            return;
        }
        Binding removed;
        synchronized (lifecycleLock) {
            Binding current = bindings.get(handler);
            if (current == null || current.serverOwner != serverOwner) {
                return;
            }
            bindings.remove(handler);
            removed = current;
        }
        closeQuietly(removed);
    }

    void closeAll(Object serverOwner) {
        if (serverOwner == null) {
            return;
        }
        List<Binding> closing = new ArrayList<>();
        synchronized (lifecycleLock) {
            bindings.entrySet().removeIf(entry -> {
                if (entry.getValue().serverOwner != serverOwner) {
                    return false;
                }
                closing.add(entry.getValue());
                return true;
            });
        }
        for (Binding binding : closing) {
            closeQuietly(binding);
        }
    }

    MutationResult receive(
        Object serverOwner,
        Object handler,
        Object recipient,
        MutationRequest request
    ) {
        if (request == null) {
            return null;
        }
        try {
            Binding binding = currentBinding(serverOwner, handler);
            ServerMutationDispatcher.Connection connection = binding == null
                ? null
                : new ServerMutationDispatcher.Connection(
                    binding.session,
                    binding.identity,
                    loginTokens.tokenFor(serverOwner, handler).orElse(null));
            MutationResult result = dispatcher.dispatch(connection, request);
            sender.send(recipient, MutationTransportPackets.s2c(result));
            return result;
        } catch (RuntimeException | Error failure) {
            // Only reachable through a server-side fault: every client-controlled path returns a
            // result instead of throwing, so this cannot be driven by a malicious client and is not
            // the rate-limited rejection logging deferred to plan.md stage 4 item 9.
            logFailure("dispatch a mutation request", failure);
            return null;
        }
    }

    int boundConnectionCount() {
        synchronized (lifecycleLock) {
            return bindings.size();
        }
    }

    Optional<OperationDeduplicator.Session> currentSession(Object serverOwner, Object handler) {
        Binding binding = currentBinding(serverOwner, handler);
        return binding == null ? Optional.empty() : Optional.of(binding.session);
    }

    static Optional<OperationDeduplicator.Session> currentProductionSession(Object serverOwner, Object handler) {
        return PRODUCTION.currentSession(serverOwner, handler);
    }

    private Binding currentBinding(Object serverOwner, Object handler) {
        if (serverOwner == null || handler == null) {
            return null;
        }
        synchronized (lifecycleLock) {
            Binding binding = bindings.get(handler);
            return binding != null && binding.serverOwner == serverOwner ? binding : null;
        }
    }

    private static void closeQuietly(Binding binding) {
        if (binding == null) {
            return;
        }
        try {
            binding.session.close();
        } catch (RuntimeException | Error failure) {
            logFailure("close a mutation session", failure);
        }
    }

    private static void logFailure(String operation, Throwable failure) {
        BetterQuestingMod.LOGGER.warn("Failed to {}", operation, failure);
    }

    private static final class Binding {
        private final Object serverOwner;
        private final OperationDeduplicator.Session session;
        private final PlayerIdentityResolution identity;

        private Binding(
            Object serverOwner,
            OperationDeduplicator.Session session,
            PlayerIdentityResolution identity
        ) {
            this.serverOwner = serverOwner;
            this.session = session;
            this.identity = identity;
        }
    }
}
