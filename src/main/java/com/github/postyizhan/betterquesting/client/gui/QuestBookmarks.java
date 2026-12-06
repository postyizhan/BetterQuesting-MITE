package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.core.storage.AtomicFileStorage;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Local bookmarks for one client installation. All access is on the client thread. */
public final class QuestBookmarks {
    public static final String FILE_NAME = "betterquesting-bookmarks.json";
    private static final Logger LOGGER = LogManager.getLogger(QuestBookmarks.class);
    private static final Set<String> ENTRY_FIELDS = Set.of("line", "lineName", "title");
    private final Path file;
    private final AtomicFileStorage files = new AtomicFileStorage();
    private Map<String, Map<String, Map<UUID, Entry>>> players;

    public QuestBookmarks(Path file) {
        this.file = file;
        players = load();
    }

    public Profile profile(String player, String location) {
        return new Profile(player.toLowerCase(Locale.ROOT), location);
    }

    /** Last known labels let a deleted quest still have a recognizable entry. */
    public record Entry(UUID questId, UUID lineId, String lineName, String title) {
        public Entry {
            Objects.requireNonNull(questId, "questId");
            Objects.requireNonNull(lineName, "lineName");
            Objects.requireNonNull(title, "title");
        }
    }

    public final class Profile {
        private final String player;
        private final String location;

        private Profile(String player, String location) {
            this.player = player;
            this.location = location;
        }

        public List<Entry> entries() {
            return List.copyOf(current().values());
        }

        public boolean contains(UUID questId) {
            return current().containsKey(questId);
        }

        public boolean toggle(Entry entry) {
            var next = new LinkedHashMap<>(current());
            if (next.remove(entry.questId()) == null) next.put(entry.questId(), entry);
            return save(next);
        }

        public boolean removeAll(Set<UUID> questIds) {
            var next = new LinkedHashMap<>(current());
            return !next.keySet().removeAll(questIds) || save(next);
        }

        private Map<UUID, Entry> current() {
            return players.getOrDefault(player, Map.of()).getOrDefault(location, Map.of());
        }

        private boolean save(Map<UUID, Entry> entries) {
            var locations = new LinkedHashMap<>(players.getOrDefault(player, Map.of()));
            if (entries.isEmpty()) locations.remove(location);
            else locations.put(location, entries);
            var next = new LinkedHashMap<>(players);
            if (locations.isEmpty()) next.remove(player);
            else next.put(player, locations);
            try {
                files.write(file, output -> {
                    var json = new JsonWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
                    json.setIndent("  ");
                    json.setSerializeNulls(true);
                    write(json, next);
                    json.flush();
                });
                players = next;
                return true;
            } catch (IOException | SecurityException failure) {
                LOGGER.warn("Could not save quest bookmarks ({})", failure.getClass().getSimpleName());
                return false;
            }
        }
    }

    private Map<String, Map<String, Map<UUID, Entry>>> load() {
        try (var json = new JsonReader(Files.newBufferedReader(file, StandardCharsets.UTF_8))) {
            Map<String, Map<String, Map<UUID, Entry>>> loaded = new LinkedHashMap<>();
            json.beginObject();
            while (json.hasNext()) {
                String player = json.nextName().toLowerCase(Locale.ROOT);
                Map<String, Map<UUID, Entry>> locations = new LinkedHashMap<>();
                json.beginObject();
                while (json.hasNext()) {
                    String location = json.nextName();
                    if (locations.putIfAbsent(location, readEntries(json)) != null) {
                        throw new IOException("duplicate bookmark location");
                    }
                }
                json.endObject();
                if (loaded.putIfAbsent(player, locations) != null) throw new IOException("duplicate bookmark player");
            }
            json.endObject();
            if (json.peek() != JsonToken.END_DOCUMENT) throw new IOException("trailing bookmark data");
            return loaded;
        } catch (NoSuchFileException missing) {
            return Map.of();
        } catch (IOException | IllegalStateException | IllegalArgumentException | SecurityException invalid) {
            LOGGER.warn("Could not read quest bookmarks ({}), using an empty list", invalid.getClass().getSimpleName());
            return Map.of();
        }
    }

    private static Map<UUID, Entry> readEntries(JsonReader json) throws IOException {
        Map<UUID, Entry> entries = new LinkedHashMap<>();
        json.beginObject();
        while (json.hasNext()) {
            UUID quest = uuid(json.nextName());
            Map<String, String> fields = new HashMap<>();
            json.beginObject();
            while (json.hasNext()) {
                String field = json.nextName();
                if (!ENTRY_FIELDS.contains(field) || fields.containsKey(field)) {
                    throw new IOException("invalid bookmark field");
                }
                if ("line".equals(field) && json.peek() == JsonToken.NULL) {
                    json.nextNull();
                    fields.put(field, null);
                } else {
                    if (json.peek() != JsonToken.STRING) throw new IOException("invalid bookmark field type");
                    fields.put(field, json.nextString());
                }
            }
            json.endObject();
            if (!fields.keySet().equals(ENTRY_FIELDS)) throw new IOException("missing bookmark field");
            String line = fields.get("line");
            var entry = new Entry(quest, line == null ? null : uuid(line), fields.get("lineName"), fields.get("title"));
            if (entries.putIfAbsent(quest, entry) != null) throw new IOException("duplicate bookmark quest");
        }
        json.endObject();
        return entries;
    }

    private static UUID uuid(String value) throws IOException {
        UUID id = UUID.fromString(value);
        if (!id.toString().equalsIgnoreCase(value)) throw new IOException("invalid bookmark UUID");
        return id;
    }

    private static void write(JsonWriter json, Map<String, Map<String, Map<UUID, Entry>>> players) throws IOException {
        json.beginObject();
        for (var player : players.entrySet()) {
            json.name(player.getKey()).beginObject();
            for (var location : player.getValue().entrySet()) {
                json.name(location.getKey()).beginObject();
                for (Entry entry : location.getValue().values()) {
                    json.name(entry.questId().toString()).beginObject();
                    json.name("line").value(entry.lineId() == null ? null : entry.lineId().toString());
                    json.name("lineName").value(entry.lineName());
                    json.name("title").value(entry.title());
                    json.endObject();
                }
                json.endObject();
            }
            json.endObject();
        }
        json.endObject();
    }

    record Chapter(UUID id, String name, Collection<UUID> quests) {}

    static Map<UUID, QuestLineSource.BookmarkTarget> resolve(List<Entry> bookmarks, List<Chapter> chapters,
                                                            Function<UUID, String> title, Predicate<UUID> completed) {
        Map<UUID, Entry> requested = new HashMap<>();
        bookmarks.forEach(entry -> requested.put(entry.questId(), entry));
        Map<UUID, Chapter> locations = new HashMap<>();
        for (Chapter chapter : chapters) {
            for (UUID id : chapter.quests()) {
                Entry entry = requested.get(id);
                if (entry == null) continue;
                if (chapter.id().equals(entry.lineId())) locations.put(id, chapter);
                else locations.putIfAbsent(id, chapter);
            }
        }
        Map<UUID, QuestLineSource.BookmarkTarget> targets = new HashMap<>();
        for (Entry entry : bookmarks) {
            UUID id = entry.questId();
            String name = title.apply(id);
            if (name == null) continue;
            Chapter chapter = locations.get(id);
            targets.put(id, new QuestLineSource.BookmarkTarget(id, chapter == null ? null : chapter.id(),
                chapter == null ? QuestLineSource.ALL_QUESTS_TITLE : chapter.name(), name, completed.test(id)));
        }
        return targets;
    }
}
