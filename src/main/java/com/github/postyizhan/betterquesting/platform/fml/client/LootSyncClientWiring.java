package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Action;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Status;
import fi.dy.masa.malilib.event.TickHandler;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.NetClientHandler;

/** Holds the display list for the active client connection. */
public final class LootSyncClientWiring {
    private static final LootSyncClientWiring PRODUCTION = new LootSyncClientWiring(
        LoginSyncClientWiring::currentConnectionToken, Network::sendToServer, System::nanoTime);

    public record View(Status status, List<Group> groups) {
        public View {
            groups = List.copyOf(groups);
        }
    }

    private final Function<Object, UUID> token;
    private final Consumer<Packet> sender;
    private final LongSupplier clock;
    private Object owner;
    private View view;
    private BoundedFragmentAssembler assembly;
    private long transferId;
    private int nextIndex;

    LootSyncClientWiring(Function<Object, UUID> token, Consumer<Packet> sender, LongSupplier clock) {
        this.token = token;
        this.sender = sender;
        this.clock = clock;
    }

    static void registerReader() {
        LootSyncTransportPackets.registerClient((player, reply) -> {
            if (player instanceof EntityClientPlayerMP client) PRODUCTION.receive(client.sendQueue, reply);
        });
        TickHandler.getInstance().registerClientTickHandler(minecraft -> PRODUCTION.expire());
    }

    public static void onLogin(NetClientHandler handler) {
        PRODUCTION.login(handler);
    }

    public static void onTerminal(NetClientHandler handler) {
        PRODUCTION.close(handler);
    }

    public static Optional<View> current() {
        return PRODUCTION.view();
    }

    public static boolean requestRefresh() {
        return PRODUCTION.refresh();
    }

    void login(Object connection) {
        if (owner == connection) return;
        close(owner);
        owner = connection;
    }

    void close(Object connection) {
        if (owner != connection) return;
        owner = null;
        view = null;
        clearAssembly();
    }

    Optional<View> view() {
        return Optional.ofNullable(view);
    }

    boolean refresh() {
        UUID current = owner == null ? null : token.apply(owner);
        return current != null && assembly == null && send(LootSyncTransportPackets.request(current, Action.READ));
    }

    void receive(Object connection, Reply reply) {
        if (owner == null || owner != connection || !reply.token().equals(token.apply(connection))) return;
        switch (reply.status()) {
            case AVAILABLE -> receivePart(reply.token(), reply.fragment());
            case UNAVAILABLE -> {
                clearAssembly();
                view = new View(Status.UNAVAILABLE, List.of());
            }
            case READ_ONLY -> { }
        }
    }

    private void receivePart(UUID token, QuestingFragment fragment) {
        if (assembly == null && fragment.fragmentIndex() == 0) {
            assembly = new BoundedFragmentAssembler(LootSyncTransportPackets.FRAGMENT_LIMITS);
            transferId = fragment.transferId();
            nextIndex = 0;
        }
        if (assembly == null || transferId != fragment.transferId() || nextIndex != fragment.fragmentIndex()) return;

        var result = assembly.accept(fragment, clock.getAsLong());
        switch (result.outcome()) {
            case COMPLETED -> {
                clearAssembly();
                result.payload().flatMap(LootSyncCodec::decode)
                    .ifPresent(groups -> view = new View(Status.AVAILABLE, groups));
            }
            // Pull one part at a time so even a large catalog cannot fill the login send queue.
            case ACCEPTED -> {
                if (!send(LootSyncTransportPackets.next(token, transferId, ++nextIndex))) clearAssembly();
            }
            case REJECTED -> clearAssembly();
            case DUPLICATE -> { }
        }
    }

    void expire() {
        if (assembly != null && assembly.expireIdle(clock.getAsLong()) > 0) clearAssembly();
    }

    private void clearAssembly() {
        if (assembly != null) {
            assembly.close();
            assembly = null;
        }
    }

    private boolean send(Packet packet) {
        try {
            sender.accept(packet);
            return true;
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not send a loot_sync request", failure);
            return false;
        }
    }
}
