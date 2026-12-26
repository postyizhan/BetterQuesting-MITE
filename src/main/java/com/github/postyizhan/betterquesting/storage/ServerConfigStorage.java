package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.core.storage.AtomicFileStorage;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Server/common configuration persisted at {@code config/betterquesting-server.json}
 * using {@link AtomicFileStorage} and Gson 2.2.2-compatible APIs only.
 *
 * <p>Currently enforced at runtime: {@code unrestrictAdminCommands} and {@code defaultDir}.
 * The remaining fields ({@code loadDefaultsOnStartup}, {@code logNullQuests}, {@code noRewards},
 * {@code spawnWithBook}, {@code syncQuestRewards}, {@code hideUpdates}) are persisted for
 * parity and upcoming milestone wiring.</p>
 */
public final class ServerConfigStorage {
    public static final String FILE_NAME = "betterquesting-server.json";
    private static final JsonParser JSON_PARSER = new JsonParser();
    private static final AtomicFileStorage STORAGE = new AtomicFileStorage();

    public static boolean spawnWithBook = false;
    public static boolean syncQuestRewards = false;
    public static boolean hideUpdates = false;

    private static Path configuredPath;

    private ServerConfigStorage() {
    }

    public static Path getPath() {
        return configuredPath;
    }

    public static void load(Path path) {
        configuredPath = path;
        if (path == null) return;
        String raw;
        try {
            raw = Files.readString(path, StandardCharsets.UTF_8);
        } catch (NoSuchFileException ignored) {
            saveTo(path);
            return;
        } catch (IOException ex) {
            BetterQuestingMod.LOGGER.warn("Failed to read server config from {}; using defaults", path, ex);
            return;
        }
        JsonElement parsed;
        try {
            parsed = JSON_PARSER.parse(raw);
        } catch (RuntimeException ex) {
            BetterQuestingMod.LOGGER.warn("Corrupt server config JSON in {}; using defaults", path, ex);
            return;
        }
        if (parsed == null || !parsed.isJsonObject()) {
            BetterQuestingMod.LOGGER.warn("Server config root is not a JSON object in {}; using defaults", path);
            return;
        }
        JsonObject obj = parsed.getAsJsonObject();
        BQ_Settings.loadDefaultsOnStartup = readBool(obj, "loadDefaultsOnStartup", BQ_Settings.loadDefaultsOnStartup);
        BQ_Settings.unrestrictAdminCommands = readBool(obj, "unrestrictAdminCommands", BQ_Settings.unrestrictAdminCommands);
        BQ_Settings.logNullQuests = readBool(obj, "logNullQuests", BQ_Settings.logNullQuests);
        BQ_Settings.noRewards = readBool(obj, "noRewards", BQ_Settings.noRewards);
        String dir = readString(obj, "defaultDir", BQ_Settings.defaultDir);
        BQ_Settings.defaultDir = (dir == null || dir.isBlank()) ? "config/betterquesting/" : dir;
        spawnWithBook = readBool(obj, "spawnWithBook", spawnWithBook);
        syncQuestRewards = readBool(obj, "syncQuestRewards", syncQuestRewards);
        hideUpdates = readBool(obj, "hideUpdates", hideUpdates);
    }

    public static void save() {
        if (configuredPath != null) {
            saveTo(configuredPath);
        }
    }

    public static void saveTo(Path path) {
        if (path == null) return;
        try {
            STORAGE.write(path, out -> {
                JsonWriter w = new JsonWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
                w.setIndent("  ");
                w.beginObject();
                w.name("loadDefaultsOnStartup").value(BQ_Settings.loadDefaultsOnStartup);
                w.name("unrestrictAdminCommands").value(BQ_Settings.unrestrictAdminCommands);
                w.name("logNullQuests").value(BQ_Settings.logNullQuests);
                w.name("noRewards").value(BQ_Settings.noRewards);
                w.name("defaultDir").value(
                    BQ_Settings.defaultDir == null || BQ_Settings.defaultDir.isBlank()
                        ? "config/betterquesting/" : BQ_Settings.defaultDir);
                w.name("spawnWithBook").value(spawnWithBook);
                w.name("syncQuestRewards").value(syncQuestRewards);
                w.name("hideUpdates").value(hideUpdates);
                w.endObject();
                w.flush();
            });
        } catch (IOException ex) {
            BetterQuestingMod.LOGGER.warn("Failed to save server config to {}", path, ex);
        }
    }

    public static void resetDefaults() {
        BQ_Settings.loadDefaultsOnStartup = true;
        BQ_Settings.unrestrictAdminCommands = false;
        BQ_Settings.logNullQuests = true;
        BQ_Settings.noRewards = false;
        BQ_Settings.defaultDir = "config/betterquesting/";
        spawnWithBook = false;
        syncQuestRewards = false;
        hideUpdates = false;
    }

    private static boolean readBool(JsonObject obj, String key, boolean fallback) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        JsonPrimitive prim = el.getAsJsonPrimitive();
        return prim.isBoolean() ? prim.getAsBoolean() : fallback;
    }

    private static String readString(JsonObject obj, String key, String fallback) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        JsonPrimitive prim = el.getAsJsonPrimitive();
        return prim.isString() ? prim.getAsString() : fallback;
    }
}
