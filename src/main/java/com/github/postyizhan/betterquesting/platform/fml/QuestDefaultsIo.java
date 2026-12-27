package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.AtomicFileStorage;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Pure file I/O helper for {@code /bq_admin default <save|load|set|exportlang> [name]}.
 * Uses Gson 2.2.2 APIs only and rejects any path traversal characters strictly.
 */
final class QuestDefaultsIo {
    static final String DEFAULT_FILE = "DefaultQuests.json";
    static final long MAX_FILE_BYTES = 16L * 1024L * 1024L;
    static final String SAVED_DIR = "saved_quests";
    static final String TEMPLATE_LANG = "template.lang";
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_\\- ]{1,64}");
    private static final JsonParser JSON_PARSER = new JsonParser();
    private static final AtomicFileStorage STORAGE = new AtomicFileStorage();
    private static final NbtJsonCodec NBT_CODEC = new NbtJsonCodec();

    enum NameError { NONE, INVALID, ARCHIVE, RESERVED }

    private QuestDefaultsIo() {
    }

    static NameError validateBackupName(String name, boolean forSave) {
        if (name == null || name.isBlank()) return NameError.INVALID;
        if (name.endsWith(".gz")) return NameError.ARCHIVE;
        if (forSave && "json".equalsIgnoreCase(name)) return NameError.RESERVED;
        if (name.startsWith(".") || name.contains("..") || name.contains("/") || name.contains("\\")
            || !SAFE_NAME.matcher(name).matches()) {
            return NameError.INVALID;
        }
        return NameError.NONE;
    }

    static Path resolveTarget(Path defaultDir, String name, boolean forSave) throws IOException {
        if (name == null || name.isBlank() || "DefaultQuests".equalsIgnoreCase(name)
            || (!forSave && "json".equalsIgnoreCase(name))) {
            return defaultDir.resolve(DEFAULT_FILE);
        }
        NameError err = validateBackupName(name, forSave);
        if (err != NameError.NONE) {
            throw new IOException("Invalid backup name (" + err + "): " + name);
        }
        Path savedDir = defaultDir.resolve(SAVED_DIR).toAbsolutePath().normalize();
        Path target = savedDir.resolve(name.trim() + ".json").toAbsolutePath().normalize();
        if (!target.startsWith(savedDir)) {
            throw new IOException("Backup path escaped saved_quests directory: " + name);
        }
        return target;
    }

    static Path save(Path defaultDir, String name, QuestDatabase quests, QuestLineDatabase lines,
                     QuestSettings settings) throws IOException {
        Path target = resolveTarget(defaultDir, name, true);
        NBTTagCompound root = new NBTTagCompound();
        root.setString("format", "3.1.0");
        NBTTagCompound settingsTag = settings.writeToNBT(new NBTTagCompound());
        // Strip EDIT_MODE from exported defaults (matches upstream QuestCommandDefaults).
        QuestSettings copySettings = new QuestSettings();
        copySettings.readFromNBT(settingsTag);
        copySettings.setProperty(NativeProps.EDIT_MODE, false);
        root.setTag("questSettings", copySettings.writeToNBT(new NBTTagCompound()));
        root.setTag("questDatabase", quests.writeToNBT(new NBTTagList(), null));
        root.setTag("questLines", lines.writeToNBT(new NBTTagList(), null));
        writeJson(target, NBT_CODEC.toJson(root, new JsonObject(), true));
        return target;
    }

    static Path load(Path defaultDir, String name, QuestDatabase quests, QuestLineDatabase lines,
                     QuestSettings settings) throws IOException {
        Path target = resolveTarget(defaultDir, name, false);
        if (Files.isSymbolicLink(target)) {
            throw new IOException("Defaults file must not be a symbolic link: " + target);
        }
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        long size = Files.size(target);
        if (size > MAX_FILE_BYTES) {
            throw new IOException("Defaults file exceeds 16 MiB limit (" + size + " bytes): " + target);
        }
        String raw = Files.readString(target, StandardCharsets.UTF_8);
        JsonElement parsed = JSON_PARSER.parse(raw);
        if (parsed == null || !parsed.isJsonObject()) {
            throw new IOException("Defaults root is not a JSON object: " + target);
        }
        NBTTagCompound root = NBT_CODEC.toNbt(parsed.getAsJsonObject(), true);
        if (root == null) {
            throw new IOException("Defaults NBT decoding failed: " + target);
        }

        // Validate NBT types and stage decoding into fresh instances before mutating live state.
        if (root.hasKey("questSettings") && NbtCompat.getTagId(root, "questSettings") != 10) {
            throw new IOException("Defaults questSettings tag is not a compound: " + target);
        }
        if (root.hasKey("questDatabase") && NbtCompat.getTagId(root, "questDatabase") != 9) {
            throw new IOException("Defaults questDatabase tag is not a list: " + target);
        }
        if (root.hasKey("questLines") && NbtCompat.getTagId(root, "questLines") != 9) {
            throw new IOException("Defaults questLines tag is not a list: " + target);
        }

        boolean keepEdit = Boolean.TRUE.equals(settings.getProperty(NativeProps.EDIT_MODE));
        boolean keepHardcore = Boolean.TRUE.equals(settings.getProperty(NativeProps.HARDCORE));

        QuestSettings stagedSettings = new QuestSettings();
        stagedSettings.readFromNBT(settings.writeToNBT(new NBTTagCompound()));
        if (root.hasKey("questSettings")) {
            stagedSettings.readFromNBT(root.getCompoundTag("questSettings"));
        }
        stagedSettings.setProperty(NativeProps.EDIT_MODE, keepEdit);
        stagedSettings.setProperty(NativeProps.HARDCORE, keepHardcore);

        QuestDatabase stagedQuests = quests.copyForDefinitionEdit();
        if (root.hasKey("questDatabase")) {
            stagedQuests.readFromNBT(root.getTagList("questDatabase"), false);
        }

        QuestLineDatabase stagedLines = lines.copyForDefinitionEdit();
        if (root.hasKey("questLines")) {
            stagedLines.readFromNBT(root.getTagList("questLines"), false);
        }

        // Preserve current player progress across definition reloads.
        Map<UUID, NBTTagCompound> savedProgress = new LinkedHashMap<>();
        for (Map.Entry<UUID, IQuest> entry : quests.entrySet()) {
            if (entry.getValue() instanceof QuestInstance qi) {
                savedProgress.put(entry.getKey(), qi.writeProgressToNBT(new NBTTagCompound(), null));
            }
        }

        settings.readFromNBT(stagedSettings.writeToNBT(new NBTTagCompound()));
        quests.replaceDefinitionsAndMarkDirty(stagedQuests);
        lines.replaceDefinitions(stagedLines);

        for (Map.Entry<UUID, NBTTagCompound> entry : savedProgress.entrySet()) {
            IQuest quest = quests.get(entry.getKey());
            if (quest instanceof QuestInstance qi) {
                qi.readProgressFromNBT(entry.getValue(), true);
            }
        }
        return target;
    }

    static Path setDefault(Path defaultDir, String name) throws IOException {
        if ("DefaultQuests".equalsIgnoreCase(name == null ? "" : name.trim())) {
            throw new IOException("Cannot copy DefaultQuests.json onto itself");
        }
        NameError err = validateBackupName(name, true);
        if (err != NameError.NONE) {
            throw new IOException("Invalid backup name (" + err + "): " + name);
        }
        Path source = resolveTarget(defaultDir, name, true);
        if (!Files.isRegularFile(source)) {
            throw new IOException("Saved backup not found: " + name);
        }
        Path target = defaultDir.resolve(DEFAULT_FILE);
        byte[] content = Files.readAllBytes(source);
        STORAGE.write(target, out -> {
            out.write(content);
            out.flush();
        });
        return target;
    }

    static Path exportLang(Path defaultDir, String name, QuestDatabase quests, QuestLineDatabase lines)
        throws IOException {
        Path baseDir;
        if (name == null || name.isBlank() || "DefaultQuests".equalsIgnoreCase(name)) {
            baseDir = defaultDir;
        } else {
            NameError err = validateBackupName(name, true);
            if (err != NameError.NONE) {
                throw new IOException("Invalid backup name (" + err + "): " + name);
            }
            Path savedDir = defaultDir.resolve(SAVED_DIR).toAbsolutePath().normalize();
            baseDir = savedDir.resolve(name.trim()).toAbsolutePath().normalize();
            if (!baseDir.startsWith(savedDir)) {
                throw new IOException("Export path escaped saved_quests directory: " + name);
            }
        }
        Path target = baseDir.resolve(TEMPLATE_LANG);
        Map<String, String> entries = new TreeMap<>();
        for (Map.Entry<UUID, IQuestLine> entry : lines.entrySet()) {
            IQuestLine line = entry.getValue();
            if (line == null) continue;
            entries.put("questline." + entry.getKey() + ".name", escape(line.getProperty(NativeProps.NAME)));
            entries.put("questline." + entry.getKey() + ".desc", escape(line.getProperty(NativeProps.DESC)));
        }
        for (Map.Entry<UUID, IQuest> entry : quests.entrySet()) {
            IQuest quest = entry.getValue();
            if (quest == null) continue;
            entries.put("quest." + entry.getKey() + ".name", escape(quest.getProperty(NativeProps.NAME)));
            entries.put("quest." + entry.getKey() + ".desc", escape(quest.getProperty(NativeProps.DESC)));
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : entries.entrySet()) {
            sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        STORAGE.write(target, out -> {
            out.write(bytes);
            out.flush();
        });
        return target;
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("%", "%%").replace("\r", "").replace("\n", "%n");
    }

    private static void writeJson(Path target, JsonObject obj) throws IOException {
        STORAGE.write(target, out -> {
            JsonWriter writer = new JsonWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
            writer.setIndent("  ");
            com.google.gson.internal.Streams.write(obj, writer);
            writer.flush();
        });
    }
}
