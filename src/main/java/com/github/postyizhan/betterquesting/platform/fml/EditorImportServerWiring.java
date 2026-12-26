package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.storage.UuidDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorImportTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorImportTransportPackets.ImportRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncPayloadCodec;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumChatFormatting;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * Server-side handler for {@code betterquesting:imp} (upstream {@code NetImport}).
 *
 * <p>Enforces server-authoritative database availability and editor permissions BEFORE fragment
 * buffering, allocates fresh non-colliding UUIDs for every imported quest and chapter, remaps
 * prerequisites and {@link IQuest.RequirementType}, and validates chapter snapshot bounds and
 * quest-sync wire limits before mutating live databases.
 */
final class EditorImportServerWiring {
    private static final RejectionThrottle REJECTIONS = new RejectionThrottle(1_000_000_000L, 8, 64, 256);
    private static final Map<NetServerHandler, BoundedFragmentAssembler> ASSEMBLERS = new IdentityHashMap<>();

    private EditorImportServerWiring() {
    }

    static void registerReader() {
        EditorImportTransportPackets.registerServer(EditorImportServerWiring::receiveFragment);
    }

    static void onPlayerLoggedOut(ServerPlayer player) {
        if (player == null || player.playerNetServerHandler == null) {
            return;
        }
        BoundedFragmentAssembler removed;
        synchronized (ASSEMBLERS) {
            removed = ASSEMBLERS.remove(player.playerNetServerHandler);
        }
        if (removed != null) {
            removed.close();
        }
    }

    static void resetConnections() {
        List<BoundedFragmentAssembler> toClose;
        synchronized (ASSEMBLERS) {
            toClose = new ArrayList<>(ASSEMBLERS.values());
            ASSEMBLERS.clear();
        }
        for (BoundedFragmentAssembler assembler : toClose) {
            assembler.close();
        }
    }

    private static void receiveFragment(EntityPlayer sender, QuestingFragment fragment) {
        if (!(sender instanceof ServerPlayer player) || fragment == null) {
            return;
        }
        MinecraftServer server = player.mcServer;
        NetServerHandler handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player || handler.isConnectionClosed()) {
            return;
        }
        long now = System.nanoTime();
        QuestDatabaseLifecycle database = CommonBootstrap.writableQuestDatabase(server);
        UUID playerId = MiteHardcoreLives.playerId(server, player.getEntityName());
        boolean permitted = QuestEditServerWiring.isEditor(player, database, playerId);
        if (!permitted) {
            if (REJECTIONS.onRejection(player.getEntityName(), now).shouldReport()) {
                player.sendChatToPlayer(ChatMessageComponent.createFromText("You need to be OP to edit quests!")
                    .setColor(EnumChatFormatting.RED));
            }
            return;
        }
        if (database == null) {
            if (REJECTIONS.onRejection(player.getEntityName(), now).shouldReport()) {
                player.sendChatToPlayer(ChatMessageComponent.createFromText(
                    "[BetterQuesting] Quest database is unavailable for editing."));
            }
            return;
        }
        List<BoundedFragmentAssembler> closedAssemblers = new ArrayList<>();
        NBTTagCompound assembled;
        synchronized (ASSEMBLERS) {
            Iterator<Map.Entry<NetServerHandler, BoundedFragmentAssembler>> it = ASSEMBLERS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<NetServerHandler, BoundedFragmentAssembler> entry = it.next();
                if (entry.getKey().isConnectionClosed()) {
                    closedAssemblers.add(entry.getValue());
                    it.remove();
                }
            }
            BoundedFragmentAssembler assembler = ASSEMBLERS.computeIfAbsent(
                handler, k -> EditorPayloadTransport.newAssembler());
            assembled = EditorPayloadTransport.acceptAndDecode(assembler, fragment, now).orElse(null);
        }
        for (BoundedFragmentAssembler closed : closedAssemblers) {
            closed.close();
        }
        if (assembled == null) {
            return;
        }
        ImportRequest request = EditorImportTransportPackets.decodeC2S(assembled).orElse(null);
        if (request == null) {
            return;
        }
        BetterQuestingMod.LOGGER.info(
            "Processing quest import from {} ({} quest tag(s), {} chapter tag(s))",
            player.getEntityName(),
            request.quests().tagCount(),
            request.chapters().tagCount());
        applyImport(server, request.quests(), request.chapters(), QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE);
    }

    static Outcome applyImport(
        MinecraftServer server,
        NBTTagList questsTag,
        NBTTagList chaptersTag,
        QuestDatabase liveQuests,
        QuestLineDatabase liveLines
    ) {
        if (questsTag == null || chaptersTag == null || liveQuests == null || liveLines == null) {
            return Outcome.EMPTY;
        }
        QuestDatabase importedQuests = new QuestDatabase();
        QuestLineDatabase importedLines = new QuestLineDatabase();
        try {
            importedQuests.readFromNBT(questsTag, false);
            importedLines.readFromNBT(chaptersTag, false);
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Rejected malformed quest import payload: {}", failure.getMessage());
            return Outcome.EMPTY;
        }

        if (importedQuests.isEmpty() && importedLines.isEmpty()) {
            return Outcome.EMPTY;
        }

        // Allocate fresh non-colliding UUIDs for every imported quest.
        Set<UUID> reservedQuestIds = new HashSet<>(liveQuests.keySet());
        Map<UUID, UUID> questIdMap = new LinkedHashMap<>();
        List<Map.Entry<UUID, IQuest>> importedQuestEntries = importedQuests.orderedEntries().toList();
        List<Map.Entry<UUID, NBTTagCompound>> stagedQuestAdditions = new ArrayList<>(importedQuestEntries.size());
        Set<UUID> newQuestIds = new LinkedHashSet<>();

        for (Map.Entry<UUID, IQuest> entry : importedQuestEntries) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            UUID newId = allocateFreshKey(liveQuests, reservedQuestIds);
            reservedQuestIds.add(newId);
            questIdMap.put(entry.getKey(), newId);
        }

        for (Map.Entry<UUID, IQuest> entry : importedQuestEntries) {
            UUID oldId = entry.getKey();
            IQuest quest = entry.getValue();
            UUID newId = questIdMap.get(oldId);
            if (newId == null || quest == null) {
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
                } else if (liveQuests.containsKey(req)) {
                    newReqs.add(req);
                    newTypes.put(req, type);
                }
            }
            quest.setRequirements(newReqs);
            for (Map.Entry<UUID, IQuest.RequirementType> typeEntry : newTypes.entrySet()) {
                quest.setRequirementType(typeEntry.getKey(), typeEntry.getValue());
            }
            stagedQuestAdditions.add(Map.entry(newId, quest.writeToNBT(new NBTTagCompound())));
            newQuestIds.add(newId);
        }

        // Validate exact QuestSyncPayloadCodec envelope wire limits before mutating live quests.
        try {
            NBTTagList syncData = new NBTTagList();
            for (Map.Entry<UUID, IQuest> existing : liveQuests.orderedEntries().toList()) {
                if (existing.getKey() == null || existing.getValue() == null) {
                    continue;
                }
                NBTTagCompound elem = new NBTTagCompound();
                UuidValueType.QUEST.writeId(existing.getKey(), elem);
                elem.setTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG, existing.getValue().writeToNBT(new NBTTagCompound()));
                syncData.appendTag(elem);
            }
            for (Map.Entry<UUID, NBTTagCompound> add : stagedQuestAdditions) {
                NBTTagCompound elem = new NBTTagCompound();
                UuidValueType.QUEST.writeId(add.getKey(), elem);
                elem.setTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG, add.getValue().copy());
                syncData.appendTag(elem);
            }
            NBTTagCompound syncRoot = new NBTTagCompound();
            syncRoot.setTag(QuestSyncPayloadCodec.TAG_QUEST_LIST, syncData);
            syncRoot.setBoolean(QuestSyncPayloadCodec.TAG_MERGE, false);
            syncRoot.setBoolean(QuestSyncPayloadCodec.TAG_RESET_COMPLETION, false);
            BoundedNbtWireCodec.encode(syncRoot, QuestSyncTransportPackets.PAYLOAD_LIMITS);
        } catch (RuntimeException invalid) {
            BetterQuestingMod.LOGGER.warn("Rejected quest import exceeding sync payload limits: {}",
                invalid.getMessage());
            return Outcome.EMPTY;
        }

        // Stage chapters with fresh non-colliding UUIDs and remapped quest entries.
        QuestLineDatabase stagedLines = liveLines.copyForDefinitionEdit();
        Set<UUID> reservedLineIds = new HashSet<>(stagedLines.keySet());
        List<Map.Entry<UUID, IQuestLine>> stagedLineAdditions = new ArrayList<>();
        Set<UUID> newLineIds = new LinkedHashSet<>();

        for (Map.Entry<UUID, IQuestLine> lineEntry : importedLines.getOrderedEntries()) {
            IQuestLine srcLine = lineEntry.getValue();
            if (srcLine == null) {
                continue;
            }
            QuestLine copy = new QuestLine();
            copy.readFromNBT(srcLine.writeToNBT(new NBTTagCompound(), true), false);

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
                        "Skipped unmapped quest entry {} while importing chapter", oldQId);
                    continue;
                }
                copy.put(mappedQId, new QuestLineEntry(
                    qle.getPosX(), qle.getPosY(), qle.getSizeX(), qle.getSizeY()));
                newOrder.add(mappedQId);
                if (srcLine instanceof QuestLine ql && ql.hasExplicitOrder(oldQId)) {
                    hasExplicitOrder = true;
                }
            }
            if (hasExplicitOrder && !newOrder.isEmpty()) {
                copy.setQuestOrder(newOrder);
            }

            UUID newLineId = allocateFreshKey(stagedLines, reservedLineIds);
            reservedLineIds.add(newLineId);
            stagedLines.put(newLineId, copy);
            stagedLines.setOrderIndex(newLineId, stagedLines.size() - 1);
            stagedLineAdditions.add(Map.entry(newLineId, copy));
            newLineIds.add(newLineId);
        }

        // Validate chapter snapshot and S2C sync wire bounds BEFORE mutating live databases.
        try {
            LoginChapterSnapshot.capture(stagedLines);
            EditorChapterTransportPackets.encodeS2CSync(stagedLines.writeToNBT(new NBTTagList(), null));
        } catch (RuntimeException invalid) {
            BetterQuestingMod.LOGGER.warn("Rejected out-of-bounds imported chapter layout: {}",
                invalid.getMessage());
            return Outcome.EMPTY;
        }

        if (stagedQuestAdditions.isEmpty() && stagedLineAdditions.isEmpty()) {
            return Outcome.EMPTY;
        }

        // Commit via liveQuests.createNew so imported QuestInstances inherit liveQuests' DirtyPlayerSink.
        for (Map.Entry<UUID, NBTTagCompound> add : stagedQuestAdditions) {
            IQuest live = liveQuests.createNew(add.getKey());
            live.readFromNBT(add.getValue());
        }
        for (Map.Entry<UUID, IQuestLine> add : stagedLineAdditions) {
            liveLines.put(add.getKey(), add.getValue());
            liveLines.setOrderIndex(add.getKey(), liveLines.size() - 1);
        }

        if (server != null) {
            CommonBootstrap.onQuestWorldSave(server, false);
            if (!newQuestIds.isEmpty()) {
                QuestSyncServerWiring.sendDefinitions(server, newQuestIds);
                EditorQuestServerWiring.broadcastRefresh(server);
            }
            if (!newLineIds.isEmpty()) {
                EditorChapterServerWiring.broadcastSync(server);
            }
        }
        return new Outcome(Set.copyOf(newQuestIds), Set.copyOf(newLineIds), true);
    }

    private static UUID allocateFreshKey(UuidDatabase<?> db, Set<UUID> reserved) {
        UUID candidate = db.generateKey();
        while (candidate == null || reserved.contains(candidate) || db.containsKey(candidate)) {
            candidate = UUID.randomUUID();
        }
        return candidate;
    }

    record Outcome(Set<UUID> addedQuestIds, Set<UUID> addedChapterIds, boolean committed) {
        static final Outcome EMPTY = new Outcome(Set.of(), Set.of(), false);
    }
}
