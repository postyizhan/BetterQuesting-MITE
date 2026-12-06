package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;

/** Line-level commands on quest_edit, sharing the mutation envelope and quest database revision. */
public record QuestLineEditRequest(long revision, Action action, UUID lineId, String name, String iconId, int index,
                                   String description) {
    public static final String EDIT_OPERATION_TYPE = "quest/line_edit";
    public static final String INSPECT_OPERATION_TYPE = "quest/line_inspect";
    private static final int MAX_BYTES = 4096;
    private static final int DETAILS_EXTENSION = 0x4C494E45; // LINE
    private static final int MAX_DETAILS_BYTES =
        MAX_BYTES + Integer.BYTES + Short.BYTES + 3 * EditFieldLimits.QUEST_DESCRIPTION.maxChars();

    /** Ordinals are part of the request format. */
    public enum Action { CREATE, RENAME, DELETE, MOVE }

    public QuestLineEditRequest(long revision, Action action, UUID lineId, String name, String iconId, int index) {
        this(revision, action, lineId, name, iconId, index, null);
    }

    public QuestLineEditRequest {
        if (revision < 0) throw new IllegalArgumentException("Negative quest line edit revision");
        Objects.requireNonNull(action);
        if (action != Action.CREATE) Objects.requireNonNull(lineId);
        if (action == Action.CREATE || action == Action.RENAME) Objects.requireNonNull(name);
        if (action == Action.CREATE) Objects.requireNonNull(iconId);
        if (action != Action.CREATE && description != null) throw new IllegalArgumentException("Unexpected description");
    }

    public static QuestLineEditRequest create(long revision, String name, String iconId, int index) {
        return new QuestLineEditRequest(revision, Action.CREATE, null, name, iconId, index);
    }

    /** A wizard creation supplies the description and can leave the icon empty. */
    public static QuestLineEditRequest create(long revision, String name, String iconId, int index, String description) {
        return new QuestLineEditRequest(revision, Action.CREATE, null, name, iconId, index,
            Objects.requireNonNull(description));
    }

    public static QuestLineEditRequest rename(long revision, UUID lineId, String name) {
        return new QuestLineEditRequest(revision, Action.RENAME, lineId, name, null, -1);
    }

    /** An empty icon clears the saved icon. A legacy rename leaves it untouched. */
    public static QuestLineEditRequest rename(long revision, UUID lineId, String name, String iconId) {
        return new QuestLineEditRequest(revision, Action.RENAME, lineId, name, Objects.requireNonNull(iconId), -1);
    }

    public static QuestLineEditRequest delete(long revision, UUID lineId) {
        return new QuestLineEditRequest(revision, Action.DELETE, lineId, null, null, -1);
    }

    public static QuestLineEditRequest move(long revision, UUID lineId, int index) {
        return new QuestLineEditRequest(revision, Action.MOVE, lineId, null, null, index);
    }

    public static Packet inspectPacket(UUID token, String operationId) {
        return MutationTransportPackets.c2s(QuestEditRequest.CHANNEL,
            new MutationRequest(token, operationId, INSPECT_OPERATION_TYPE, new byte[0]));
    }

    public boolean hasDetails() {
        return description != null || (action == Action.RENAME && iconId != null);
    }

    public Optional<Packet> packet(UUID token, String operationId) {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeLong(revision);
            out.writeByte(action.ordinal());
            if (action != Action.CREATE) {
                out.writeLong(lineId.getMostSignificantBits());
                out.writeLong(lineId.getLeastSignificantBits());
            }
            if (action == Action.CREATE || action == Action.RENAME) out.writeUTF(name);
            if (action == Action.CREATE) out.writeUTF(iconId);
            if (action == Action.CREATE || action == Action.MOVE) out.writeInt(index);
            if (hasDetails()) {
                out.writeInt(DETAILS_EXTENSION);
                out.writeUTF(action == Action.CREATE ? description : iconId);
            }
        } catch (IOException invalid) {
            return Optional.empty();
        }
        if (bytes.size() > maxBytes()) return Optional.empty();
        return Optional.of(MutationTransportPackets.c2s(QuestEditRequest.CHANNEL,
            new MutationRequest(token, operationId, EDIT_OPERATION_TYPE, bytes.toByteArray())));
    }

    public static Optional<QuestLineEditRequest> decode(MutationRequest request) {
        if (!EDIT_OPERATION_TYPE.equals(request.operationType())) return Optional.empty();
        byte[] bytes = request.payload();
        if (bytes.length > MAX_DETAILS_BYTES) return Optional.empty();
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            long revision = in.readLong();
            int code = in.readUnsignedByte();
            Action[] actions = Action.values();
            if (code >= actions.length) return Optional.empty();
            Action action = actions[code];
            UUID id = action == Action.CREATE ? null : new UUID(in.readLong(), in.readLong());
            QuestLineEditRequest edit = switch (action) {
                case CREATE -> create(revision, in.readUTF(), in.readUTF(), in.readInt());
                case RENAME -> rename(revision, id, in.readUTF());
                case DELETE -> delete(revision, id);
                case MOVE -> move(revision, id, in.readInt());
            };
            if (in.available() > 0) {
                if ((action != Action.CREATE && action != Action.RENAME) || in.readInt() != DETAILS_EXTENSION) {
                    return Optional.empty();
                }
                edit = action == Action.CREATE ? create(revision, edit.name(), edit.iconId(), edit.index(), in.readUTF())
                    : rename(revision, id, edit.name(), in.readUTF());
            }
            return bytes.length <= edit.maxBytes() && in.read() == -1 ? Optional.of(edit) : Optional.empty();
        } catch (IOException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private int maxBytes() {
        return description != null ? MAX_DETAILS_BYTES : MAX_BYTES;
    }
}
