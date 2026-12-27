package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.C2SRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CompleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.DeleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.EditQuests;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncPayloadCodec;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumChatFormatting;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * Server-side handler for {@code betterquesting:edq} (upstream {@code NetQuestEdit}).
 * Enforces server-authoritative editor permission and player UUID resolution.
 */
final class EditorQuestServerWiring {
    private static final RejectionThrottle REJECTIONS = new RejectionThrottle(1_000_000_000L, 8, 64, 256);
    private static final Map<NetServerHandler, BoundedFragmentAssembler> ASSEMBLERS = new IdentityHashMap<>();

    private EditorQuestServerWiring() {
    }

    static void registerReader() {
        EditorQuestTransportPackets.registerServer(EditorQuestServerWiring::receiveFragment);
    }

    static void onPlayerLoggedOut(ServerPlayer player) {
        if (player == null || player.playerNetServerHandler == null) return;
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
        if (!(sender instanceof ServerPlayer player) || fragment == null) return;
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
        C2SRequest request = EditorQuestTransportPackets.decodeC2S(assembled).orElse(null);
        if (request == null) {
            return;
        }
        applyRequest(server, player, playerId, request, QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE,
            System.currentTimeMillis());
    }

    static Outcome applyRequest(
        MinecraftServer server,
        ServerPlayer player,
        UUID senderId,
        C2SRequest request,
        QuestDatabase quests,
        QuestLineDatabase lines,
        long nowMillis
    ) {
        if (request instanceof EditQuests edit) {
            Map<UUID, NBTTagCompound> stagedEdits = new LinkedHashMap<>();
            try {
                for (Map.Entry<UUID, NBTTagCompound> entry : edit.entries().entrySet()) {
                    UUID id = entry.getKey();
                    IQuest quest = quests.get(id);
                    if (quest == null || entry.getValue() == null) continue;
                    QuestInstance staged = new QuestInstance();
                    staged.readFromNBT(entry.getValue());
                    stagedEdits.put(id, staged.writeToNBT(new NBTTagCompound()));
                }
                if (!stagedEdits.isEmpty()) {
                    validateSyncLimits(quests, stagedEdits, List.of());
                }
            } catch (RuntimeException invalid) {
                BetterQuestingMod.LOGGER.warn("Rejected quest edit exceeding sync payload limits or invalid NBT: {}",
                    invalid.getMessage());
                return new Outcome(Set.of(), List.of(), false);
            }
            Set<UUID> touched = new LinkedHashSet<>();
            Set<UUID> affectedPlayers = new LinkedHashSet<>();
            for (Map.Entry<UUID, NBTTagCompound> entry : stagedEdits.entrySet()) {
                UUID id = entry.getKey();
                IQuest quest = quests.get(id);
                if (quest == null) continue;
                NBTTagCompound savedProgress = quest instanceof QuestInstance qi
                    ? qi.writeProgressToNBT(new NBTTagCompound(), null) : null;
                if (quest instanceof QuestInstance qi) {
                    qi.getUsersWithProgressData(affectedPlayers);
                }
                quest.readFromNBT(entry.getValue());
                if (savedProgress != null && quest instanceof QuestInstance qi) {
                    qi.readProgressFromNBT(savedProgress, true);
                    qi.getUsersWithProgressData(affectedPlayers);
                }
                touched.add(id);
            }
            if (!touched.isEmpty()) {
                quests.markDefinitionProgressDirty(affectedPlayers);
                if (server != null) {
                    CommonBootstrap.onQuestWorldSave(server, false);
                    QuestSyncServerWiring.sendDefinitions(server, touched);
                    broadcastRefresh(server);
                }
            }
            return new Outcome(touched, List.of(), false);
        }
        if (request instanceof DeleteQuests del) {
            Set<UUID> deleted = new LinkedHashSet<>();
            boolean chaptersChanged = false;
            for (UUID id : del.questIds()) {
                if (quests.remove(id) != null) {
                    quests.retireQuest(id);
                    deleted.add(id);
                }
                if (lines.removeQuestAndReport(id)) {
                    chaptersChanged = true;
                }
            }
            if ((!deleted.isEmpty() || chaptersChanged) && server != null) {
                CommonBootstrap.onQuestWorldSave(server, false);
                if (!deleted.isEmpty()) {
                    broadcastDelete(server, deleted);
                }
                if (chaptersChanged) {
                    EditorChapterServerWiring.broadcastSync(server);
                }
            }
            return new Outcome(Set.of(), List.copyOf(deleted), chaptersChanged);
        }
        if (request instanceof CompleteQuests comp) {
            if (senderId == null) {
                return new Outcome(Set.of(), List.of(), false);
            }
            Set<UUID> touched = new LinkedHashSet<>();
            for (UUID id : comp.questIds()) {
                IQuest quest = quests.get(id);
                if (!(quest instanceof QuestInstance qi)) continue;
                if (comp.complete()) {
                    qi.setComplete(senderId, nowMillis);
                } else {
                    qi.resetUser(senderId, true);
                }
                touched.add(id);
            }
            if (!touched.isEmpty() && server != null && player != null) {
                CommonBootstrap.onQuestWorldSave(server, false);
                QuestSyncServerWiring.sendProgress(player, touched);
                sendRefresh(player);
            }
            return new Outcome(touched, List.of(), false);
        }
        if (request instanceof CreateQuests create) {
            Set<UUID> reserved = new HashSet<>(quests.keySet());
            List<Map.Entry<UUID, NBTTagCompound>> stagedAdditions = new ArrayList<>();
            try {
                for (CreateEntry entry : create.entries()) {
                    UUID id = entry.requestedId();
                    if (id == null || reserved.contains(id) || quests.containsKey(id)) {
                        id = quests.generateKey();
                        while (id == null || reserved.contains(id) || quests.containsKey(id)) {
                            id = UUID.randomUUID();
                        }
                    }
                    reserved.add(id);
                    QuestInstance staged = new QuestInstance();
                    if (entry.config() != null) {
                        staged.readFromNBT(entry.config());
                    }
                    stagedAdditions.add(Map.entry(id, staged.writeToNBT(new NBTTagCompound())));
                }
                if (!stagedAdditions.isEmpty()) {
                    validateSyncLimits(quests, Map.of(), stagedAdditions);
                }
            } catch (RuntimeException invalid) {
                BetterQuestingMod.LOGGER.warn("Rejected quest creation exceeding sync payload limits or invalid NBT: {}",
                    invalid.getMessage());
                return new Outcome(Set.of(), List.of(), false);
            }
            Set<UUID> created = new LinkedHashSet<>();
            for (Map.Entry<UUID, NBTTagCompound> add : stagedAdditions) {
                IQuest quest = quests.createNew(add.getKey());
                quest.readFromNBT(add.getValue());
                created.add(add.getKey());
            }
            if (!created.isEmpty() && server != null) {
                CommonBootstrap.onQuestWorldSave(server, false);
                QuestSyncServerWiring.sendDefinitions(server, created);
                broadcastRefresh(server);
            }
            return new Outcome(created, List.of(), false);
        }
        return new Outcome(Set.of(), List.of(), false);
    }

    private static void validateSyncLimits(
        QuestDatabase quests,
        Map<UUID, NBTTagCompound> stagedEdits,
        List<Map.Entry<UUID, NBTTagCompound>> stagedAdditions
    ) {
        NBTTagList syncData = new NBTTagList();
        for (Map.Entry<UUID, IQuest> existing : quests.orderedEntries().toList()) {
            if (existing.getKey() == null || existing.getValue() == null) {
                continue;
            }
            NBTTagCompound elem = new NBTTagCompound();
            UuidValueType.QUEST.writeId(existing.getKey(), elem);
            elem.setTag(QuestSyncPayloadCodec.TAG_QUEST_CONFIG,
                stagedEdits.containsKey(existing.getKey())
                    ? stagedEdits.get(existing.getKey()).copy()
                    : existing.getValue().writeToNBT(new NBTTagCompound()));
            syncData.appendTag(elem);
        }
        for (Map.Entry<UUID, NBTTagCompound> add : stagedAdditions) {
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
    }

    private static void broadcastDelete(MinecraftServer server, Set<UUID> deleted) {
        if (server == null || server.getConfigurationManager() == null || deleted.isEmpty()) return;
        List<Packet> packets = EditorQuestTransportPackets.encodeS2CDelete(deleted);
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer p
                && LoginSyncServerWiring.currentConnectionToken(p.mcServer, p.playerNetServerHandler).isPresent()) {
                sendAll(p, packets);
            }
        }
    }

    static void broadcastRefresh(MinecraftServer server) {
        if (server == null || server.getConfigurationManager() == null) return;
        List<Packet> packets = EditorQuestTransportPackets.encodeS2CRefresh();
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer p
                && LoginSyncServerWiring.currentConnectionToken(p.mcServer, p.playerNetServerHandler).isPresent()) {
                sendAll(p, packets);
            }
        }
    }

    private static void sendRefresh(ServerPlayer player) {
        if (player == null
            || LoginSyncServerWiring.currentConnectionToken(player.mcServer, player.playerNetServerHandler).isEmpty()) {
            return;
        }
        sendAll(player, EditorQuestTransportPackets.encodeS2CRefresh());
    }

    private static void sendAll(ServerPlayer player, List<Packet> packets) {
        try {
            for (Packet packet : packets) {
                Network.sendToClient(player, packet);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending edq update to {}", player.getEntityName(), failure);
        }
    }

    record Outcome(Set<UUID> touchedIds, List<UUID> deletedIds, boolean chaptersChanged) {}
}
