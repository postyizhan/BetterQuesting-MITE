package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.core.storage.AtomicFileStorage;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The confirmed quest-book appearance for this client installation. Used on the client thread. */
final class QuestThemePreferences {
    static final String FILE_NAME = "betterquesting-appearance.json";
    private static final Logger LOGGER = LogManager.getLogger(QuestThemePreferences.class);

    private final Path file;
    private final AtomicFileStorage files = new AtomicFileStorage();
    private String selected;
    private String warnedUnavailable;

    QuestThemePreferences(Path file) {
        this.file = file;
        selected = load();
    }

    String selectedTheme(Set<String> available) {
        if (available.contains(selected)) {
            warnedUnavailable = null;
            return selected;
        }
        if (!selected.equals(warnedUnavailable)) {
            LOGGER.warn("Saved quest book theme '{}' is unavailable, using default", selected);
            warnedUnavailable = selected;
        }
        return ThemeRegistry.DEFAULT_ID;
    }

    boolean save(String id) {
        if (!ThemeRegistry.isThemeId(id)) throw new IllegalArgumentException("invalid theme ID");
        try {
            byte[] contents = ("{\"theme\":\"" + id + "\"}\n").getBytes(StandardCharsets.UTF_8);
            files.write(file, output -> output.write(contents));
            selected = id;
            warnedUnavailable = null;
            return true;
        } catch (IOException | SecurityException failure) {
            LOGGER.warn("Could not save quest book appearance ({}), keeping the previous theme",
                failure.getClass().getSimpleName());
            return false;
        }
    }

    private String load() {
        try (var json = new JsonReader(Files.newBufferedReader(file, StandardCharsets.UTF_8))) {
            json.beginObject();
            if (!json.hasNext() || !"theme".equals(json.nextName()) || json.peek() != JsonToken.STRING) {
                throw new IOException("expected a theme ID");
            }
            String id = json.nextString();
            json.endObject();
            if (!ThemeRegistry.isThemeId(id) || json.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("invalid theme ID or trailing data");
            }
            return id;
        } catch (NoSuchFileException missing) {
            return ThemeRegistry.DEFAULT_ID;
        } catch (IOException | IllegalStateException | SecurityException invalid) {
            LOGGER.warn("Could not read quest book appearance ({}), using default",
                invalid.getClass().getSimpleName());
            return ThemeRegistry.DEFAULT_ID;
        }
    }
}
