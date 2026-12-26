package com.github.postyizhan.betterquesting.network.questaction;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Strict C2S codec for {@code betterquesting:quest_action}.
 * Enforces MITE's 32766-byte custom payload ceiling and rejects null/malformed/oversized lists.
 */
public final class QuestActionCodec {
    public static final int MAX_PAYLOAD_BYTES = 32766;
    private static final int ACTION_DETECT = 1;
    private static final int ACTION_CLAIM_ALL = 2;

    private QuestActionCodec() {
    }

    public static byte[] encode(QuestActionRequest request) {
        if (request == null || request.questIds().isEmpty()) {
            throw new IllegalArgumentException("QuestActionRequest must have at least one questId");
        }
        int max = request.type() == QuestActionRequest.Type.DETECT
            ? QuestActionRequest.MAX_DETECT_IDS
            : QuestActionRequest.MAX_CLAIM_ALL_IDS;
        if (request.questIds().size() > max) {
            throw new IllegalArgumentException("QuestActionRequest exceeds max quest count: " + max);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(request.type() == QuestActionRequest.Type.DETECT ? ACTION_DETECT : ACTION_CLAIM_ALL);
            out.writeBoolean(request.forceChoice());
            out.writeShort(request.questIds().size());
            for (UUID id : request.questIds()) {
                if (id == null) {
                    throw new IllegalArgumentException("QuestActionRequest contains null questId");
                }
                out.writeLong(id.getMostSignificantBits());
                out.writeLong(id.getLeastSignificantBits());
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode QuestActionRequest", ex);
        }
        byte[] encoded = bytes.toByteArray();
        if (encoded.length > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("QuestActionRequest exceeds " + MAX_PAYLOAD_BYTES + " bytes");
        }
        return encoded;
    }

    public static Optional<QuestActionRequest> decode(byte[] data) {
        if (data == null || data.length < 4 || data.length > MAX_PAYLOAD_BYTES) {
            BetterQuestingMod.LOGGER.warn("Rejected quest_action packet: invalid length {}", data == null ? -1 : data.length);
            return Optional.empty();
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int action = in.readUnsignedByte();
            boolean forceChoice = in.readBoolean();
            int count = in.readUnsignedShort();
            QuestActionRequest.Type type = switch (action) {
                case ACTION_DETECT -> QuestActionRequest.Type.DETECT;
                case ACTION_CLAIM_ALL -> QuestActionRequest.Type.CLAIM_ALL;
                default -> null;
            };
            if (type == null) {
                BetterQuestingMod.LOGGER.warn("Rejected quest_action packet: unknown action {}", action);
                return Optional.empty();
            }
            if (type == QuestActionRequest.Type.DETECT && forceChoice) {
                BetterQuestingMod.LOGGER.warn("Rejected quest_action DETECT packet with forceChoice=true");
                return Optional.empty();
            }
            int max = type == QuestActionRequest.Type.DETECT
                ? QuestActionRequest.MAX_DETECT_IDS
                : QuestActionRequest.MAX_CLAIM_ALL_IDS;
            if (count == 0 || count > max) {
                BetterQuestingMod.LOGGER.warn("Rejected quest_action packet: invalid count {} for {}", count, type);
                return Optional.empty();
            }
            List<UUID> ids = new ArrayList<>(count);
            java.util.Set<UUID> seen = new java.util.HashSet<>(count);
            for (int i = 0; i < count; i++) {
                UUID id = new UUID(in.readLong(), in.readLong());
                if (!seen.add(id)) {
                    BetterQuestingMod.LOGGER.warn("Rejected quest_action packet: duplicate questId {}", id);
                    return Optional.empty();
                }
                ids.add(id);
            }
            if (in.available() != 0) {
                BetterQuestingMod.LOGGER.warn("Rejected quest_action packet: trailing {} bytes", in.available());
                return Optional.empty();
            }
            return Optional.of(new QuestActionRequest(type, ids, forceChoice));
        } catch (IOException | RuntimeException ex) {
            BetterQuestingMod.LOGGER.warn("Rejected malformed quest_action packet", ex);
            return Optional.empty();
        }
    }
}
