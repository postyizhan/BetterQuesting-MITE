package com.github.postyizhan.betterquesting.network.station;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import java.util.Optional;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.ResourceLocation;

/** Carries the station NBT payload in a session-bound C2S mutation frame. */
public final class StationEditRequest {
    public static final ResourceLocation CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "station_edit", false);
    public static final String OPERATION_TYPE = "station/edit";
    private static final NbtLimits LIMITS = new NbtLimits(2, 16, 15, 0, 32, 0, 0, 512);

    private StationEditRequest() {}

    public static Packet packet(UUID token, String operationId, StationEditPayload payload) {
        byte[] encoded = BoundedNbtWireCodec.encode(StationEditCodec.encode(payload), LIMITS);
        return MutationTransportPackets.c2s(CHANNEL, new MutationRequest(token, operationId, OPERATION_TYPE, encoded));
    }

    public static Optional<StationEditPayload> decode(MutationRequest request) {
        if (!OPERATION_TYPE.equals(request.operationType())) return Optional.empty();
        return BoundedNbtWireCodec.decode(request.payload(), LIMITS).flatMap(StationEditCodec::decode);
    }
}
