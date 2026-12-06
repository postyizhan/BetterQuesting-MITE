package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.client.gui.QuestEditAccess;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginSyncProtocol;
import fi.dy.masa.malilib.event.TickHandler;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/** Uses the current login-sync token to correlate GUI requests on the client thread. */
public final class QuestEditClientWiring implements QuestEditAccess {
    private static final long TIMEOUT = Duration.ofSeconds(10).toNanos();
    private static NetClientHandler connection;
    private static QuestEditClientWiring current;

    private final Supplier<UUID> loginToken;
    private final LongSupplier clock;
    private final Consumer<Packet> sender;
    private final Consumer<UUID> refresh;
    private final BooleanSupplier treeSupported;
    private boolean accessRequested;
    private UUID allowedToken;
    private Pending pending;
    private QuestTreeSnapshot lastTree;
    private UUID lastTreeToken;
    private boolean closed;

    QuestEditClientWiring(Supplier<UUID> loginToken, LongSupplier clock, Consumer<Packet> sender, Consumer<UUID> refresh) {
        this(loginToken, clock, sender, refresh, () -> false);
    }

    QuestEditClientWiring(Supplier<UUID> loginToken, LongSupplier clock, Consumer<Packet> sender, Consumer<UUID> refresh,
                          BooleanSupplier treeSupported) {
        this.loginToken = loginToken;
        this.clock = clock;
        this.sender = sender;
        this.refresh = refresh;
        this.treeSupported = treeSupported;
    }

    static void registerReader() {
        QuestEditReply.registerClient((player, fragment) -> {
            if (player instanceof EntityClientPlayerMP client) {
                QuestEditClientWiring edits = current(client.sendQueue);
                if (edits != null) edits.receive(fragment);
            }
        });
        TickHandler.getInstance().registerClientTickHandler(minecraft -> {
            if (current != null) current.tick();
        });
    }

    public static void onLogin(NetClientHandler handler) {
        onTerminal(connection);
        if (handler != null) {
            connection = handler;
            current = new QuestEditClientWiring(() -> {
                Minecraft client = Minecraft.getMinecraft();
                return client != null && client.getNetHandler() == handler
                    ? LoginSyncClientWiring.currentConnectionToken(handler, LoginSyncProtocol.QUEST_EDIT_GUI) : null;
            }, System::nanoTime, Network::sendToServer, id -> QuestSyncClientWiring.refreshDefinition(handler, id),
                () -> LoginSyncClientWiring.currentConnectionToken(handler, LoginSyncProtocol.QUEST_TREE_EDIT) != null);
        }
    }

    public static void onTerminal(NetClientHandler handler) {
        QuestEditClientWiring old = current(handler);
        if (old != null) {
            current = null;
            connection = null;
            old.close();
        }
    }

    static QuestEditClientWiring current(NetClientHandler handler) {
        return handler != null && handler == connection ? current : null;
    }

    void requestAccess() {
        allowedToken = null;
        accessRequested = true;
        tick();
    }

    @Override
    public boolean allowed() {
        return !closed && allowedToken != null && allowedToken.equals(loginToken.get());
    }

    @Override
    public void inspect(UUID questId, Consumer<Result> reply) {
        if (!allowed()) {
            reply.accept(new Result(Status.DENIED));
            return;
        }
        send((token, id) -> QuestEditRequest.inspectPacket(token, id, questId), reply);
    }

    @Override
    public void save(long revision, QuestEditPayload payload, Consumer<Result> reply) {
        if (!allowed()) {
            reply.accept(new Result(Status.DENIED));
            return;
        }
        send((token, id) -> new QuestEditRequest(revision, payload).guiPacket(token, id).orElse(null), result -> {
            try {
                if (result.status() == Status.SAVED || result.status() == Status.REFRESH_FAILED) {
                    refresh.accept(payload.entries().get(0).questId());
                }
            } finally {
                reply.accept(result);
            }
        });
    }

    @Override
    public boolean treeAllowed() {
        return allowed() && treeSupported.getAsBoolean();
    }

    @Override
    public void inspectTree(UUID lineId, Consumer<Result> reply) {
        if (!treeAllowed()) {
            reply.accept(new Result(Status.DENIED));
            return;
        }
        send((token, id) -> QuestEditRequest.inspectTreePacket(token, id, lineId), reply);
    }

    @Override
    public void saveTree(long revision, QuestEditPayload payload, Consumer<Result> reply) {
        if (!treeAllowed()) {
            reply.accept(new Result(Status.DENIED));
            return;
        }
        send((token, id) -> new QuestEditRequest(revision, payload).treePacket(token, id).orElse(null), result -> {
            try {
                if (result.status() == Status.TREE_SAVED && result.revision() == revision + 1) {
                    payload.entries().forEach(entry -> refresh.accept(entry.questId()));
                }
            } finally {
                reply.accept(result);
            }
        });
    }

    @Override
    public Optional<QuestTreeSnapshot> lastTree(UUID lineId) {
        return !closed && lastTree != null && lastTreeToken.equals(loginToken.get()) && Objects.equals(lineId, lastTree.lineId())
            ? Optional.of(lastTree) : Optional.empty();
    }

    @Override
    public void rememberTree(QuestTreeSnapshot tree) {
        UUID token = loginToken.get();
        if (closed || token == null || (!token.equals(lastTreeToken) && !treeAllowed())) return;
        if (lastTree == null || !token.equals(lastTreeToken) || tree.revision() >= lastTree.revision()) {
            lastTree = tree;
            lastTreeToken = token;
        }
    }

    void tick() {
        if (closed) return;
        long now = clock.getAsLong();
        if (pending != null && (now - pending.sentAt() >= TIMEOUT || !pending.token().equals(loginToken.get()))) {
            finish(new Result(Status.FAILED));
        }
        if (accessRequested && pending == null && loginToken.get() != null) {
            accessRequested = false;
            send((token, id) -> QuestEditRequest.inspectPacket(token, id, null), result -> {
                if (result.status() == Status.ALLOWED) allowedToken = loginToken.get();
            });
        }
    }

    void receive(QuestingFragment fragment) {
        if (pending != null) {
            pending.assembler().accept(fragment, clock.getAsLong()).payload().flatMap(QuestEditReply::decode)
                .ifPresent(this::receive);
        }
    }

    void receive(QuestEditReply reply) {
        if (pending == null || !pending.id().equals(reply.operationId()) || !pending.token().equals(reply.connectionToken())
            || !pending.token().equals(loginToken.get())) return;
        if (reply.result().status() == Status.DENIED) allowedToken = null;
        finish(reply.result());
    }

    void close() {
        closed = true;
        lastTree = null;
        lastTreeToken = null;
        if (pending != null) finish(new Result(Status.FAILED));
    }

    private void send(BiFunction<UUID, String, Packet> packet, Consumer<Result> reply) {
        UUID token = loginToken.get();
        if (closed || pending != null || token == null) {
            reply.accept(new Result(Status.FAILED));
            return;
        }
        Pending sending = new Pending(token, UUID.randomUUID().toString(), clock.getAsLong(), reply,
            QuestEditReply.newAssembler());
        pending = sending;
        try {
            Packet frame = packet.apply(token, sending.id());
            if (frame != null && !MutationTransportPackets.isRejected(frame)) {
                sender.accept(frame);
                return;
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Could not send a quest edit GUI request", failure);
        }
        if (pending == sending) finish(new Result(Status.FAILED));
    }

    private void finish(Result result) {
        Pending finished = pending;
        pending = null;
        finished.assembler().close();
        finished.reply().accept(result);
    }

    private record Pending(UUID token, String id, long sentAt, Consumer<Result> reply, BoundedFragmentAssembler assembler) {}
}
