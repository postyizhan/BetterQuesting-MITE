package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import java.util.Objects;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.Minecraft;

/** Client-side claim send and result delivery, called on the client thread. */
public final class RewardClaimClientWiring {
    private RewardClaimClientWiring() {}

    static void registerReader() {
        registerReader(result -> BetterQuestingMod.LOGGER.debug("BetterQuesting claim result quest={} status={}",
            result.questId(), result.status()));
    }

    public static void registerReader(Consumer<RewardClaimResult> receive) {
        RewardClaimTransportPackets.registerClient(Objects.requireNonNull(receive, "receive"));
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
