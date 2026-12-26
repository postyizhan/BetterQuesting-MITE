package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.C2SRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.DeleteChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.EditChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.ReorderChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
 * Server-side handler for {@code betterquesting:edc} (upstream {@code NetChapterEdit} +
 * full chapter sync broadcast).
 */
final class EditorChapterServerWiring {
    private static final RejectionThrottle REJECTIONS = new RejectionThrottle(1_000_000_000L, 8, 64, 256);
    private static final Map<NetServerHandler, BoundedFragmentAssembler> ASSEMBLERS = new IdentityHashMap<>();

    private EditorChapterServerWiring() {
    }

    static void registerReader() {
        EditorChapterTransportPackets.registerServer(EditorChapterServerWiring::receiveFragment);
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
        C2SRequest request = EditorChapterTransportPackets.decodeC2S(assembled).orElse(null);
        if (request == null) {
            return;
        }
        boolean changed = applyRequest(request, QuestLineDatabase.INSTANCE);
        if (changed) {
            CommonBootstrap.onQuestWorldSave(server, false);
            broadcastSync(server);
        }
    }

    static boolean applyRequest(C2SRequest request, QuestLineDatabase lines) {
        if (request instanceof EditChapters edit) {
            QuestLineDatabase staged = lines.copyForDefinitionEdit();
            List<Map.Entry<UUID, IQuestLine>> replacements = new ArrayList<>();
            for (Map.Entry<UUID, NBTTagCompound> entry : edit.entries().entrySet()) {
                if (!staged.containsKey(entry.getKey())) continue;
                IQuestLine copy = new QuestLine();
                copy.readFromNBT(entry.getValue(), false);
                staged.put(entry.getKey(), copy);
                replacements.add(Map.entry(entry.getKey(), copy));
            }
            if (replacements.isEmpty()) {
                return false;
            }
            try {
                LoginChapterSnapshot.capture(staged);
            } catch (IllegalArgumentException invalid) {
                BetterQuestingMod.LOGGER.warn("Rejected out-of-bounds chapter edit: {}", invalid.getMessage());
                return false;
            }
            for (Map.Entry<UUID, IQuestLine> entry : replacements) {
                lines.put(entry.getKey(), entry.getValue());
            }
            return true;
        }
        if (request instanceof DeleteChapters del) {
            boolean changed = false;
            for (UUID id : del.lineIds()) {
                if (lines.remove(id) != null) {
                    changed = true;
                }
            }
            return changed;
        }
        if (request instanceof ReorderChapters reorder) {
            List<UUID> ordered = reorder.orderedLineIds();
            boolean changed = false;
            for (int i = 0; i < ordered.size(); i++) {
                UUID id = ordered.get(i);
                if (lines.containsKey(id)) {
                    lines.setOrderIndex(id, i);
                    changed = true;
                }
            }
            return changed;
        }
        if (request instanceof CreateChapters create) {
            QuestLineDatabase staged = lines.copyForDefinitionEdit();
            List<Map.Entry<UUID, IQuestLine>> additions = new ArrayList<>();
            for (CreateEntry entry : create.entries()) {
                UUID id = entry.requestedId();
                if (id == null || staged.containsKey(id)) {
                    id = staged.generateKey();
                }
                IQuestLine created = staged.createNew(id);
                if (entry.config() != null) {
                    created.readFromNBT(entry.config(), false);
                }
                additions.add(Map.entry(id, created));
            }
            if (additions.isEmpty()) {
                return false;
            }
            try {
                LoginChapterSnapshot.capture(staged);
            } catch (IllegalArgumentException invalid) {
                BetterQuestingMod.LOGGER.warn("Rejected out-of-bounds chapter creation: {}", invalid.getMessage());
                return false;
            }
            for (Map.Entry<UUID, IQuestLine> entry : additions) {
                lines.put(entry.getKey(), entry.getValue());
            }
            return true;
        }
        return false;
    }

    static void broadcastSync(MinecraftServer server) {
        if (server == null || server.getConfigurationManager() == null) return;
        NBTTagList serialized = QuestLineDatabase.INSTANCE.writeToNBT(new NBTTagList(), null);
        List<Packet> packets;
        try {
            packets = EditorChapterTransportPackets.encodeS2CSync(serialized);
        } catch (IllegalArgumentException failure) {
            BetterQuestingMod.LOGGER.warn("Failed encoding edc chapter sync broadcast", failure);
            return;
        }
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player
                && LoginSyncServerWiring.currentConnectionToken(
                    player.mcServer, player.playerNetServerHandler).isPresent()) {
                try {
                    for (Packet packet : packets) {
                        Network.sendToClient(player, packet);
                    }
                } catch (RuntimeException failure) {
                    BetterQuestingMod.LOGGER.warn("Failed sending edc sync to {}", player.getEntityName(), failure);
                }
            }
        }
    }
}
