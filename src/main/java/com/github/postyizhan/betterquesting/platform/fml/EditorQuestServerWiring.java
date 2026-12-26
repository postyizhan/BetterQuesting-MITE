package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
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
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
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
            Set<UUID> touched = new LinkedHashSet<>();
            Set<UUID> affectedPlayers = new LinkedHashSet<>();
            for (Map.Entry<UUID, NBTTagCompound> entry : edit.entries().entrySet()) {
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
            Set<UUID> created = new LinkedHashSet<>();
            for (CreateEntry entry : create.entries()) {
                UUID id = entry.requestedId();
                if (id == null || quests.containsKey(id)) {
                    id = quests.generateKey();
                }
                IQuest quest = quests.createNew(id);
                if (entry.config() != null) {
                    quest.readFromNBT(entry.config());
                }
                created.add(id);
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

    private static void broadcastRefresh(MinecraftServer server) {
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
