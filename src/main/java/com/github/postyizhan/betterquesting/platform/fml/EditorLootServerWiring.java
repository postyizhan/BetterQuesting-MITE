package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.C2SRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.ImportLoot;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.RequestSync;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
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
 * Server-side handler for {@code betterquesting:edl} (loot group editor sync &amp; live import).
 *
 * <p>Strictly authorizes OP or integrated server owner BEFORE fragment buffering. Imports stage
 * into a fresh {@link LootRegistry} and validate S2C wire bounds before replacing the live
 * in-memory registry via {@link CommonBootstrap#replaceQuestLootGroups(MinecraftServer, LootRegistry)}.
 * {@code QuestLoot.json} remains read-only on disk; operators persist edits to
 * {@code DefaultLoot.json} via {@code /bqs_loot default save}.</p>
 */
final class EditorLootServerWiring {
    private static final RejectionThrottle REJECTIONS = new RejectionThrottle(1_000_000_000L, 8, 64, 256);
    private static final Map<NetServerHandler, BoundedFragmentAssembler> ASSEMBLERS = new IdentityHashMap<>();

    private EditorLootServerWiring() {
    }

    static void registerReader() {
        EditorLootTransportPackets.registerServer(EditorLootServerWiring::receiveFragment);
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

    static boolean isAuthorized(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null) {
            return false;
        }
        String username = player.getCommandSenderName();
        var configuration = server.getConfigurationManager();
        boolean operator = configuration != null && configuration.isPlayerOpped(username);
        String owner = server.isDedicatedServer() ? null : server.getServerOwner();
        return isAuthorized(operator, username, owner);
    }

    static boolean isAuthorized(boolean operator, String username, String owner) {
        return operator || (owner != null && username != null && owner.equalsIgnoreCase(username));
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
        if (!isAuthorized(server, player)) {
            if (REJECTIONS.onRejection(player.getEntityName(), now).shouldReport()) {
                player.sendChatToPlayer(ChatMessageComponent.createFromText("You need to be OP to edit loot groups!")
                    .setColor(EnumChatFormatting.RED));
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
        C2SRequest request = EditorLootTransportPackets.decodeC2S(assembled).orElse(null);
        if (request == null) {
            return;
        }
        if (request instanceof RequestSync) {
            if (LoginSyncServerWiring.currentConnectionToken(server, handler).isPresent()) {
                sendSync(player, CommonBootstrap.questLootGroups(server));
            }
        } else if (request instanceof ImportLoot imp) {
            Optional<LootRegistry> staged = stageAndValidateImport(imp.data());
            if (staged.isEmpty()) {
                if (REJECTIONS.onRejection(player.getEntityName(), now).shouldReport()) {
                    player.sendChatToPlayer(ChatMessageComponent.createFromText(
                        "[BetterQuesting] Loot import rejected (invalid data or exceeds sync limits).")
                        .setColor(EnumChatFormatting.RED));
                }
                return;
            }
            CommonBootstrap.replaceQuestLootGroups(server, staged.get());
            broadcastSync(server, staged.get());
        }
    }

    static Optional<LootRegistry> stageAndValidateImport(NBTTagCompound data) {
        if (data == null) {
            return Optional.empty();
        }
        try {
            LootRegistry staged = new LootRegistry();
            staged.readFromNBT(data, false);
            NBTTagCompound serialized = staged.writeToNBT(new NBTTagCompound(), null);
            EditorLootTransportPackets.encodeS2CSync(serialized);
            return Optional.of(staged);
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Rejected edl loot import: {}", failure.getMessage());
            return Optional.empty();
        }
    }

    static List<Packet> buildSyncPackets(LootRegistry current) {
        LootRegistry source = current == null ? new LootRegistry() : current;
        NBTTagCompound serialized = source.writeToNBT(new NBTTagCompound(), null);
        return EditorLootTransportPackets.encodeS2CSync(serialized);
    }

    static boolean handleRequestForTest(
        C2SRequest request,
        LootRegistry current,
        Consumer<LootRegistry> installer,
        Consumer<List<Packet>> syncSender
    ) {
        if (request instanceof RequestSync) {
            if (syncSender != null) {
                syncSender.accept(buildSyncPackets(current));
            }
            return true;
        }
        if (request instanceof ImportLoot imp) {
            Optional<LootRegistry> staged = stageAndValidateImport(imp.data());
            if (staged.isEmpty()) {
                return false;
            }
            if (installer != null) {
                installer.accept(staged.get());
            }
            if (syncSender != null) {
                syncSender.accept(buildSyncPackets(staged.get()));
            }
            return true;
        }
        return false;
    }

    private static void sendSync(ServerPlayer player, LootRegistry current) {
        if (player == null) {
            return;
        }
        List<Packet> packets;
        try {
            packets = buildSyncPackets(current);
        } catch (IllegalArgumentException failure) {
            BetterQuestingMod.LOGGER.warn("Failed encoding edl loot sync for {}", player.getEntityName(), failure);
            return;
        }
        sendPackets(player, packets);
    }

    static void broadcastSync(MinecraftServer server, LootRegistry current) {
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        List<Packet> packets;
        try {
            packets = buildSyncPackets(current);
        } catch (IllegalArgumentException failure) {
            BetterQuestingMod.LOGGER.warn("Failed encoding edl loot sync broadcast", failure);
            return;
        }
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player
                && isAuthorized(server, player)
                && LoginSyncServerWiring.currentConnectionToken(
                    player.mcServer, player.playerNetServerHandler).isPresent()) {
                sendPackets(player, packets);
            }
        }
    }

    private static void sendPackets(ServerPlayer player, List<Packet> packets) {
        try {
            for (Packet packet : packets) {
                Network.sendToClient(player, packet);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending edl sync to {}", player.getEntityName(), failure);
        }
    }
}
