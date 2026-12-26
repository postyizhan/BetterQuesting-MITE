package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload.Action;
import com.github.postyizhan.betterquesting.network.station.StationEditRequest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/**
 * Client-side sender for C2S {@code betterquesting:station_edit} requests.
 */
public final class StationEditClientWiring {
    private static final AtomicLong OPERATION_SEQ = new AtomicLong();

    private StationEditClientWiring() {
    }

    public static boolean sendSetup(int x, int y, int z, UUID questId, int taskId) {
        if (questId == null || taskId < 0) return false;
        return send(new StationEditPayload(Action.SETUP, questId, taskId, x, y, z));
    }

    public static boolean sendReset(int x, int y, int z) {
        return send(new StationEditPayload(Action.RESET, null, -1, x, y, z));
    }

    private static boolean send(StationEditPayload payload) {
        Minecraft mc = Minecraft.getMinecraft();
        NetClientHandler handler = mc == null ? null : mc.getNetHandler();
        if (mc == null || mc.theWorld == null || handler == null) return false;
        UUID token = LoginSyncClientWiring.currentConnectionToken(handler);
        if (token == null) return false;
        String opId = "station-" + OPERATION_SEQ.incrementAndGet();
        try {
            Network.sendToServer(StationEditRequest.packet(token, opId, payload));
            return true;
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not send station_edit request {}",
                payload.action(), failure);
            return false;
        }
    }
}
