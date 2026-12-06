package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.ResourceLocation;

/** Carries a quest edit and its expected database revision in a session-bound C2S request. */
public record QuestEditRequest(long revision, QuestEditPayload edit) {
    public static final ResourceLocation CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "quest_edit", false);
    public static final String OPERATION_TYPE = "quest/edit";
    public static final String GUI_OPERATION_TYPE = "quest/edit_with_reply";
    public static final String INSPECT_OPERATION_TYPE = "quest/edit_inspect";
    private static final String REVISION = "revision";
    private static final NbtLimits LIMITS = new NbtLimits(
        32, 8192, 128, 1024, 4096, 8192, 2048, MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES);

    public Optional<Packet> packet(UUID connectionToken, String operationId) {
        return packet(connectionToken, operationId, OPERATION_TYPE);
    }

    public Optional<Packet> guiPacket(UUID connectionToken, String operationId) {
        return packet(connectionToken, operationId, GUI_OPERATION_TYPE);
    }

    private Optional<Packet> packet(UUID connectionToken, String operationId, String type) {
        if (revision < 0) throw new IllegalArgumentException("Negative quest edit revision");
        return QuestEditCodec.encode(edit).map(root -> {
            root.setLong(REVISION, revision);
            return MutationTransportPackets.c2s(CHANNEL, new MutationRequest(connectionToken, operationId,
                type, BoundedNbtWireCodec.encode(root, LIMITS)));
        });
    }

    public static Optional<QuestEditRequest> decode(MutationRequest request) {
        if (!OPERATION_TYPE.equals(request.operationType()) && !GUI_OPERATION_TYPE.equals(request.operationType())) {
            return Optional.empty();
        }
        return BoundedNbtWireCodec.decode(request.payload(), LIMITS).flatMap(root -> {
            if (NbtCompat.getTagId(root, REVISION) != 4 || root.getLong(REVISION) < 0) return Optional.empty();
            return QuestEditCodec.decode(root).map(edit -> new QuestEditRequest(root.getLong(REVISION), edit));
        });
    }

    /** A missing quest ID queries the current connection's edit permission. */
    public static Packet inspectPacket(UUID token, String operationId, UUID questId) {
        byte[] target = questId == null ? new byte[0] : ByteBuffer.allocate(2 * Long.BYTES)
            .putLong(questId.getMostSignificantBits()).putLong(questId.getLeastSignificantBits()).array();
        return MutationTransportPackets.c2s(CHANNEL, new MutationRequest(token, operationId, INSPECT_OPERATION_TYPE, target));
    }
}
