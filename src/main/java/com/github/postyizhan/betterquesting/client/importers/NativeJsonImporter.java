package com.github.postyizhan.betterquesting.client.importers;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.client.importers.IImporter;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocuments;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Native BetterQuesting JSON importer ({@code DefaultQuests.json} and exported quest JSON files).
 *
 * <p>Reads each file with Gson 2.2.2 {@code JsonParser} + {@link NbtJsonCodec#toNbt(JsonObject, boolean)}
 * ({@code format=true}), validates {@code questDatabase} and {@code questLines} tag types strictly
 * through {@link NbtCompat}, decodes into isolated databases per file, and remaps UUIDs across
 * multiple imported files without losing internal prerequisites, {@link IQuest.RequirementType}, or
 * chapter membership.
 */
public final class NativeJsonImporter implements IImporter {
    public static final NativeJsonImporter INSTANCE = new NativeJsonImporter();
    public static final int MAX_FILE_BYTES = 16 * 1024 * 1024;
    private static final String KEY_QUEST_DATABASE = "questDatabase";
    private static final String KEY_QUEST_LINES = "questLines";

    private static final FileFilter JSON_FILTER = file ->
        file != null && (file.isDirectory() || file.getName().toLowerCase(Locale.ROOT).endsWith(".json"));

    private NativeJsonImporter() {
    }

    @Override
    public String getUnlocalisedName() {
        return "betterquesting.importer.native.name";
    }

    @Override
    public String getUnlocalisedDescription() {
        return "betterquesting.importer.native.desc";
    }

    @Override
    public FileFilter getFileFilter() {
        return JSON_FILTER;
    }

    @Override
    public void loadFiles(IQuestDatabase questDB, IQuestLineDatabase lineDB, File[] files) {
        if (questDB == null || lineDB == null || files == null || files.length == 0) {
            return;
        }
        Set<UUID> preExistingQuestIds = new HashSet<>(questDB.keySet());
        Set<UUID> usedQuestIds = new HashSet<>(preExistingQuestIds);
        Set<UUID> usedLineIds = new HashSet<>(lineDB.keySet());
        NbtJsonCodec codec = new NbtJsonCodec(msg -> BetterQuestingMod.LOGGER.warn("NativeJsonImporter: {}", msg));

        for (File file : files) {
            if (file == null) {
                continue;
            }
            Path path = file.toPath();
            BasicFileAttributes attrs;
            try {
                attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            } catch (IOException failure) {
                BetterQuestingMod.LOGGER.warn(
                    "Skipped unreadable BetterQuesting JSON import file '{}': {}",
                    file.getName(), failure.getMessage());
                continue;
            }
            if (!attrs.isRegularFile() || attrs.isSymbolicLink()) {
                BetterQuestingMod.LOGGER.warn(
                    "Skipped non-regular or symlink BetterQuesting JSON import file '{}'",
                    file.getName());
                continue;
            }
            if (attrs.size() > MAX_FILE_BYTES) {
                BetterQuestingMod.LOGGER.warn(
                    "Skipped oversized BetterQuesting JSON import file '{}' ({} bytes > {})",
                    file.getName(), attrs.size(), MAX_FILE_BYTES);
                continue;
            }

            NBTTagCompound root = readValidatedRoot(path, file.getName(), codec);
            if (root == null) {
                continue;
            }

            QuestDatabase fileQuests = new QuestDatabase();
            QuestLineDatabase fileLines = new QuestLineDatabase();
            try {
                fileQuests.readFromNBT(root.getTagList(KEY_QUEST_DATABASE), false);
                fileLines.readFromNBT(root.getTagList(KEY_QUEST_LINES), false);
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn(
                    "Skipped malformed BetterQuesting JSON import file '{}': {}",
                    file.getName(), failure.getMessage());
                continue;
            }

            if (fileQuests.isEmpty() && fileLines.isEmpty()) {
                continue;
            }

            Map<UUID, UUID> questIdMap = new LinkedHashMap<>();
            List<Map.Entry<UUID, IQuest>> questEntries = fileQuests.orderedEntries().toList();
            for (Map.Entry<UUID, IQuest> entry : questEntries) {
                UUID oldId = entry.getKey();
                if (oldId == null || entry.getValue() == null) {
                    continue;
                }
                UUID newId = allocateId(oldId, usedQuestIds);
                usedQuestIds.add(newId);
                questIdMap.put(oldId, newId);
            }

            for (Map.Entry<UUID, IQuest> entry : questEntries) {
                IQuest quest = entry.getValue();
                UUID newId = questIdMap.get(entry.getKey());
                if (quest == null || newId == null) {
                    continue;
                }
                Set<UUID> newReqs = new LinkedHashSet<>();
                Map<UUID, IQuest.RequirementType> newTypes = new HashMap<>();
                for (UUID req : quest.getRequirements()) {
                    if (req == null) {
                        continue;
                    }
                    IQuest.RequirementType type = quest.getRequirementType(req);
                    if (questIdMap.containsKey(req)) {
                        UUID mapped = questIdMap.get(req);
                        newReqs.add(mapped);
                        newTypes.put(mapped, type);
                    } else if (preExistingQuestIds.contains(req)) {
                        newReqs.add(req);
                        newTypes.put(req, type);
                    }
                }
                quest.setRequirements(newReqs);
                for (Map.Entry<UUID, IQuest.RequirementType> typeEntry : newTypes.entrySet()) {
                    quest.setRequirementType(typeEntry.getKey(), typeEntry.getValue());
                }
                questDB.put(newId, quest);
            }

            for (Map.Entry<UUID, IQuestLine> lineEntry : fileLines.getOrderedEntries()) {
                UUID oldLineId = lineEntry.getKey();
                IQuestLine srcLine = lineEntry.getValue();
                if (oldLineId == null || srcLine == null) {
                    continue;
                }
                QuestLine remappedLine = new QuestLine();
                NBTTagCompound props = srcLine.writeToNBT(new NBTTagCompound(), true);
                remappedLine.readFromNBT(props, false);

                List<UUID> newOrder = new ArrayList<>();
                boolean hasExplicitOrder = false;
                for (Map.Entry<UUID, IQuestLineEntry> qleEntry : srcLine.orderedEntries().toList()) {
                    UUID oldQId = qleEntry.getKey();
                    IQuestLineEntry qle = qleEntry.getValue();
                    if (oldQId == null || qle == null) {
                        continue;
                    }
                    UUID mappedQId = questIdMap.get(oldQId);
                    if (mappedQId == null) {
                        BetterQuestingMod.LOGGER.warn(
                            "Skipped unmapped quest entry {} in imported chapter from '{}'",
                            oldQId, file.getName());
                        continue;
                    }
                    remappedLine.put(mappedQId, new QuestLineEntry(
                        qle.getPosX(), qle.getPosY(), qle.getSizeX(), qle.getSizeY()));
                    newOrder.add(mappedQId);
                    if (srcLine instanceof QuestLine ql && ql.hasExplicitOrder(oldQId)) {
                        hasExplicitOrder = true;
                    }
                }
                if (hasExplicitOrder && !newOrder.isEmpty()) {
                    remappedLine.setQuestOrder(newOrder);
                }

                UUID newLineId = allocateId(oldLineId, usedLineIds);
                usedLineIds.add(newLineId);
                lineDB.put(newLineId, remappedLine);
                lineDB.setOrderIndex(newLineId, lineDB.size() - 1);
            }
        }
    }

    private static NBTTagCompound readValidatedRoot(Path path, String fileName, NbtJsonCodec codec) {
        byte[] bytes;
        try (InputStream in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            bytes = in.readNBytes(MAX_FILE_BYTES + 1);
        } catch (IOException failure) {
            BetterQuestingMod.LOGGER.warn(
                "Skipped unreadable BetterQuesting JSON import file '{}': {}",
                fileName, failure.getMessage());
            return null;
        }
        if (bytes.length > MAX_FILE_BYTES) {
            BetterQuestingMod.LOGGER.warn(
                "Skipped oversized BetterQuesting JSON import file '{}' (exceeds {} bytes)",
                fileName, MAX_FILE_BYTES);
            return null;
        }
        JsonObject obj;
        try {
            obj = JsonDocuments.parseObject(new ByteArrayInputStream(bytes));
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn(
                "Skipped malformed BetterQuesting JSON import file '{}': {}",
                fileName, failure.getMessage());
            return null;
        }

        NBTTagCompound root;
        try {
            root = codec.toNbt(obj, true);
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn(
                "Failed converting BetterQuesting JSON import file '{}' to NBT: {}",
                fileName, failure.getMessage());
            return null;
        }

        if (NbtCompat.getTagId(root, KEY_QUEST_DATABASE) != 9
            || NbtCompat.getTagId(root, KEY_QUEST_LINES) != 9) {
            BetterQuestingMod.LOGGER.warn(
                "Skipped invalid BetterQuesting JSON import file '{}': expected list tags '{}' and '{}'",
                fileName, KEY_QUEST_DATABASE, KEY_QUEST_LINES);
            return null;
        }
        return root;
    }

    private static UUID allocateId(UUID preferred, Set<UUID> used) {
        if (preferred != null && !used.contains(preferred)) {
            return preferred;
        }
        UUID candidate = UUID.randomUUID();
        while (used.contains(candidate)) {
            candidate = UUID.randomUUID();
        }
        return candidate;
    }
}
