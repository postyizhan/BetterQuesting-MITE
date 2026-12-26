package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.standard.CheckboxClick;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ClickReply;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ScoreSnapshot;
import com.github.postyizhan.betterquesting.standard.ScoreboardBQ;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.NetClientHandler;

/** Owns the display cache and sends user actions for the current client connection. */
public final class StandardChannelClientWiring {
    private static final StandardChannelClientWiring PRODUCTION = new StandardChannelClientWiring(
        LoginSyncClientWiring::currentConnectionToken, Network::sendToServer);

    private final Function<Object, UUID> token;
    private final Consumer<Packet> sender;
    private Object owner;
    private ScoreboardBQ scoreboard = new ScoreboardBQ();
    private long clickId;
    private ClickReply lastReply;

    StandardChannelClientWiring(Function<Object, UUID> token, Consumer<Packet> sender) {
        this.token = token;
        this.sender = sender;
    }

    static void registerReaders() {
        StandardChannelTransportPackets.registerClient((player, snapshot) -> {
            if (player instanceof EntityClientPlayerMP client) PRODUCTION.acceptScores(client.sendQueue, snapshot);
        }, (player, reply) -> {
            if (player instanceof EntityClientPlayerMP client) PRODUCTION.acceptClick(client.sendQueue, reply);
        });
    }

    public static void onLogin(NetClientHandler handler) {
        PRODUCTION.login(handler);
    }

    public static void onTerminal(NetClientHandler handler) {
        PRODUCTION.close(handler);
    }

    public static boolean requestScores() {
        return PRODUCTION.sendScoreRequest();
    }

    public static Map<String, Integer> scores() {
        return PRODUCTION.view();
    }

    /** Returns the request ID when the click was sent to the server. */
    public static OptionalLong clickCheckbox(UUID questId, int taskId) {
        return PRODUCTION.sendClick(new CheckboxClick(questId, taskId));
    }

    public static Optional<ClickReply> lastCheckboxReply() {
        return PRODUCTION.reply();
    }

    void login(Object connection) {
        if (owner == connection) return;
        close(owner);
        owner = connection;
    }

    void close(Object connection) {
        if (owner != connection) return;
        owner = null;
        scoreboard = new ScoreboardBQ();
        clickId = 0;
        lastReply = null;
    }

    boolean sendScoreRequest() {
        UUID current = owner == null ? null : token.apply(owner);
        return current != null && send(StandardChannelTransportPackets.scoreRequest(current));
    }

    OptionalLong sendClick(CheckboxClick click) {
        UUID current = owner == null ? null : token.apply(owner);
        if (current == null) return OptionalLong.empty();
        long id = ++clickId;
        return send(StandardChannelTransportPackets.click(current, id, click))
            ? OptionalLong.of(id) : OptionalLong.empty();
    }

    void acceptScores(Object connection, ScoreSnapshot snapshot) {
        if (matches(connection, snapshot.token())) {
            scoreboard.apply(snapshot.payload());
            com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh.refreshIfNeeded();
        }
    }

    void acceptClick(Object connection, ClickReply reply) {
        if (matches(connection, reply.token()) && reply.id() <= clickId
            && (lastReply == null || reply.id() >= lastReply.id())) {
            lastReply = reply;
            com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh.refreshIfNeeded();
        }
    }

    Map<String, Integer> view() {
        return scoreboard.view();
    }

    Optional<ClickReply> reply() {
        return Optional.ofNullable(lastReply);
    }

    private boolean matches(Object connection, UUID incomingToken) {
        return owner != null && owner == connection && incomingToken.equals(token.apply(connection));
    }

    private boolean send(Packet packet) {
        try {
            sender.accept(packet);
            return true;
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not send a standard channel request", failure);
            return false;
        }
    }
}
