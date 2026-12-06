package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** A revision, one line's order, and the dependency graph used to check edits across lines. */
public record QuestTreeSnapshot(long revision, UUID lineId, List<UUID> order, int rankedCount, Map<UUID, Node> quests) {
    public QuestTreeSnapshot {
        if (revision < 0 || order.size() > quests.size()
            || rankedCount < 0 || rankedCount > order.size() || (lineId == null && rankedCount != 0)) {
            throw new IllegalArgumentException("Invalid quest tree revision or size");
        }
        order = List.copyOf(order);
        quests = Map.copyOf(quests);
        if (new HashSet<>(order).size() != order.size() || !quests.keySet().containsAll(order)) {
            throw new IllegalArgumentException("Invalid quest line order");
        }
    }

    public record Node(String title, Map<UUID, RequirementType> parents) {
        public Node {
            Objects.requireNonNull(title, "title");
            parents = Map.copyOf(parents);
        }
    }

    void write(DataOutputStream out, int byteLimit) throws IOException {
        if (quests.size() > LoginQuestSnapshot.MAX_QUESTS) throw new IOException("Quest tree exceeds quest limit");
        out.writeLong(revision);
        out.writeBoolean(lineId != null);
        if (lineId != null) writeId(out, lineId);
        out.writeInt(order.size());
        for (UUID id : order) writeId(out, id);
        out.writeInt(rankedCount);
        out.writeInt(quests.size());
        int remaining = LoginQuestSnapshot.MAX_TOTAL_REQUIREMENTS;
        for (var quest : quests.entrySet()) {
            if (out.size() > byteLimit) throw new IOException("Quest tree exceeds reply limit");
            var parents = quest.getValue().parents();
            if (parents.size() > Math.min(remaining, LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST)) {
                throw new IOException("Quest tree exceeds prerequisite limit");
            }
            remaining -= parents.size();
            writeId(out, quest.getKey());
            out.writeUTF(quest.getValue().title());
            out.writeInt(parents.size());
            for (var parent : parents.entrySet()) {
                writeId(out, parent.getKey());
                out.writeByte(parent.getValue().id());
            }
        }
    }

    static QuestTreeSnapshot read(DataInputStream in) throws IOException {
        long revision = in.readLong();
        int lineFlag = in.readUnsignedByte();
        if (lineFlag > 1) throw new IOException("Invalid quest line flag");
        UUID lineId = lineFlag == 1 ? readId(in) : null;
        int orderSize = readCount(in, LoginQuestSnapshot.MAX_QUESTS, 16);
        List<UUID> order = new ArrayList<>(orderSize);
        for (int i = 0; i < orderSize; i++) order.add(readId(in));
        int rankedCount = in.readInt();
        int size = readCount(in, LoginQuestSnapshot.MAX_QUESTS, 22);
        int remaining = LoginQuestSnapshot.MAX_TOTAL_REQUIREMENTS;
        Map<UUID, Node> quests = new HashMap<>();
        for (int i = 0; i < size; i++) {
            UUID id = readId(in);
            String title = in.readUTF();
            int count = readCount(in, Math.min(remaining, LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST), 17);
            remaining -= count;
            Map<UUID, RequirementType> parents = new HashMap<>();
            for (int j = 0; j < count; j++) {
                UUID parent = readId(in);
                byte code = in.readByte();
                RequirementType type = RequirementType.from(code);
                if (code != type.id() || parents.putIfAbsent(parent, type) != null) {
                    throw new IOException("Invalid or duplicate prerequisite");
                }
            }
            if (quests.putIfAbsent(id, new Node(title, parents)) != null) {
                throw new IOException("Duplicate quest in tree");
            }
        }
        return new QuestTreeSnapshot(revision, lineId, order, rankedCount, quests);
    }

    private static int readCount(DataInputStream in, int limit, int minimumBytes) throws IOException {
        int size = in.readInt();
        if (size < 0 || size > limit || size > in.available() / minimumBytes) {
            throw new IOException("Invalid quest tree count");
        }
        return size;
    }

    private static UUID readId(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }

    private static void writeId(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }
}
