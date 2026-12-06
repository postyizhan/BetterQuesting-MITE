package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** A detached, ordered list of chapters and their stored membership at one database revision. */
public record QuestLineCatalog(long revision, List<QuestLineCatalog.Chapter> chapters) {
    private static final int ICON_EXTENSION = 0x49434F4E; // ICON

    public QuestLineCatalog {
        chapters = List.copyOf(chapters);
        if (revision < 0 || chapters.size() > LoginChapterSnapshot.MAX_CHAPTERS) {
            throw new IllegalArgumentException("Invalid quest line catalog bounds");
        }
        Set<UUID> ids = new HashSet<>();
        int members = 0;
        for (Chapter chapter : chapters) {
            members += chapter.members().size();
            if (!ids.add(chapter.id()) || members > LoginChapterSnapshot.MAX_TOTAL_NODES) {
                throw new IllegalArgumentException("Invalid quest line catalog membership");
            }
        }
    }

    public record Chapter(UUID id, String name, List<UUID> members, String iconId) {
        public Chapter(UUID id, String name, List<UUID> members) {
            this(id, name, members, "");
        }

        public Chapter {
            Objects.requireNonNull(id);
            iconId = EditFieldLimits.lineIconOrEmpty(iconId);
            members = List.copyOf(members);
            if (name.length() > LoginChapterSnapshot.MAX_NAME_UTF16
                || members.size() > LoginChapterSnapshot.MAX_NODES_PER_CHAPTER
                || new HashSet<>(members).size() != members.size()) {
                throw new IllegalArgumentException("Invalid quest line entry");
            }
        }
    }

    /** Projects the memberships of the next revision for a single quest move. */
    public QuestLineCatalog afterQuestMove(UUID source, UUID destination, List<UUID> quests) {
        Set<UUID> moving = Set.copyOf(quests);
        return new QuestLineCatalog(revision + 1, chapters.stream().map(chapter -> {
            if (chapter.id().equals(source)) {
                return new Chapter(source, chapter.name(), chapter.members().stream()
                    .filter(id -> !moving.contains(id)).toList(), chapter.iconId());
            }
            if (chapter.id().equals(destination)) {
                var existing = Set.copyOf(chapter.members());
                var members = new ArrayList<>(chapter.members());
                quests.stream().filter(id -> !existing.contains(id)).forEach(members::add);
                return new Chapter(destination, chapter.name(), members, chapter.iconId());
            }
            return chapter;
        }).toList());
    }

    public static QuestLineCatalog capture(long revision, QuestLineDatabase database) {
        synchronized (database) {
            return new QuestLineCatalog(revision, database.copyForDefinitionEdit().getOrderedEntries().stream()
                .map(entry -> new Chapter(entry.getKey(), entry.getValue().getProperty(NativeProps.NAME),
                    entry.getValue().orderedEntries().map(Map.Entry::getKey).toList(),
                    entry.getValue().getProperty(QuestLine.ICON_ID)))
                .toList());
        }
    }

    void write(DataOutputStream out, boolean includeIcons) throws IOException {
        out.writeLong(revision);
        out.writeInt(chapters.size());
        for (Chapter chapter : chapters) {
            writeId(out, chapter.id());
            out.writeUTF(chapter.name());
            out.writeInt(chapter.members().size());
            for (UUID id : chapter.members()) writeId(out, id);
        }
        if (includeIcons && chapters.stream().anyMatch(chapter -> !chapter.iconId().isEmpty())) {
            out.writeInt(ICON_EXTENSION);
            for (Chapter chapter : chapters) out.writeUTF(chapter.iconId());
        }
    }

    static QuestLineCatalog read(DataInputStream in) throws IOException {
        long revision = in.readLong();
        int count = in.readInt();
        if (count < 0 || count > LoginChapterSnapshot.MAX_CHAPTERS) throw new IOException("Invalid quest line count");
        var chapters = new ArrayList<Chapter>(count);
        int remaining = LoginChapterSnapshot.MAX_TOTAL_NODES;
        for (int i = 0; i < count; i++) {
            UUID id = readId(in);
            String name = in.readUTF();
            int size = in.readInt();
            if (size < 0 || size > LoginChapterSnapshot.MAX_NODES_PER_CHAPTER || size > remaining
                || size > in.available() / (2 * Long.BYTES)) {
                throw new IOException("Invalid quest line member count");
            }
            remaining -= size;
            var members = new ArrayList<UUID>(size);
            for (int j = 0; j < size; j++) members.add(readId(in));
            chapters.add(new Chapter(id, name, members));
        }
        if (in.available() > 0) {
            if (in.readInt() != ICON_EXTENSION || chapters.isEmpty()) throw new IOException("Invalid quest line icon extension");
            for (int i = 0; i < chapters.size(); i++) {
                Chapter chapter = chapters.get(i);
                chapters.set(i, new Chapter(chapter.id(), chapter.name(), chapter.members(), in.readUTF()));
            }
        }
        return new QuestLineCatalog(revision, chapters);
    }

    private static void writeId(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readId(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
