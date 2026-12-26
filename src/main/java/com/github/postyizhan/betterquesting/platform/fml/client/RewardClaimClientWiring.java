package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import java.util.Objects;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/** Client-side claim send and result delivery, called on the client thread. */
public final class RewardClaimClientWiring {
    private static NetClientHandler connection;
    private static QuestClaimSession session;

    private RewardClaimClientWiring() {}

    static void registerReader() {
        RewardClaimTransportPackets.registerClient(RewardClaimClientWiring::receiveClaim, RewardClaimClientWiring::receiveCheck);
    }

    public static void registerReader(Consumer<RewardClaimResult> receive) {
        RewardClaimTransportPackets.registerClient(Objects.requireNonNull(receive, "receive"));
    }

    public static void onLogin(NetClientHandler handler) {
        onTerminal(connection);
        if (handler != null) {
            connection = handler;
            session = new QuestClaimSession(System::nanoTime,
                check -> isCurrent(handler) && sendCheck(check),
                request -> isCurrent(handler) && sendRequest(request));
        }
    }

    public static void onTerminal(NetClientHandler handler) {
        if (handler != null && handler == connection) {
            session.close();
            session = null;
            connection = null;
        }
    }

    static QuestClaimSession current(NetClientHandler handler) {
        return handler != null && handler == connection ? session : null;
    }

    private static void receiveClaim(EntityPlayer player, RewardClaimResult result) {
        if (player instanceof EntityClientPlayerMP clientPlayer) {
            QuestClaimSession current = current(clientPlayer.sendQueue);
            if (current != null) {
                current.receiveClaim(result);
                com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh.refreshIfNeeded();
            }
        }
    }

    private static void receiveCheck(EntityPlayer player, RewardClaimCheck.Result result) {
        if (player instanceof EntityClientPlayerMP clientPlayer) {
            QuestClaimSession current = current(clientPlayer.sendQueue);
            if (current != null) {
                current.receiveCheck(result);
                com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh.refreshIfNeeded();
            }
        }
    }

    private static boolean isCurrent(NetClientHandler handler) {
        Minecraft client = Minecraft.getMinecraft();
        return current(handler) != null && client != null && client.getNetHandler() == handler;
    }

    private static boolean sendCheck(RewardClaimCheck check) {
        Network.sendToServer(RewardClaimTransportPackets.check(check));
        return true;
    }

    /** Returns true when the request was queued on the current client connection. */
    public static boolean sendRequest(RewardClaimRequest request) {
        Minecraft client = Minecraft.getMinecraft();
        return client != null && client.getNetHandler() != null && sendRequest(request, Network::sendToServer);
    }

    static boolean sendRequest(RewardClaimRequest request, Consumer<Packet> sender) {
        if (request == null) return false;
        sender.accept(RewardClaimTransportPackets.request(request));
        return true;
    }
}
