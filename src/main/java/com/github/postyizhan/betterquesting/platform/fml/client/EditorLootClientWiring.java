package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.SyncUpdate;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.util.List;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;

/**
 * Client-side transport and synced registry snapshot for {@code betterquesting:edl}.
 */
public final class EditorLootClientWiring {
    private static volatile BoundedFragmentAssembler assembler = EditorPayloadTransport.newAssembler();
    private static volatile LootRegistry currentRegistry = new LootRegistry();

    private EditorLootClientWiring() {
    }

    public static void registerReader() {
        EditorLootTransportPackets.registerClient(EditorLootClientWiring::receiveFragment);
    }

    public static void resetConnection() {
        BoundedFragmentAssembler previous = assembler;
        assembler = EditorPayloadTransport.newAssembler();
        currentRegistry = new LootRegistry();
        if (previous != null) {
            previous.close();
        }
    }

    public static LootRegistry currentRegistry() {
        return currentRegistry;
    }

    public static void requestSync() {
        send(EditorLootTransportPackets.encodeC2SRequestSync());
    }

    public static void sendImport(LootRegistry registry) {
        if (registry == null) {
            return;
        }
        try {
            NBTTagCompound data = registry.writeToNBT(new NBTTagCompound(), null);
            send(EditorLootTransportPackets.encodeC2SImport(data));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed encoding edl loot import request", failure);
        }
    }

    private static void send(List<Packet> packets) {
        try {
            for (Packet packet : packets) {
                Network.sendToServer(packet);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending edl request", failure);
        }
    }

    private static void receiveFragment(EntityPlayer player, QuestingFragment fragment) {
        NBTTagCompound assembled = EditorPayloadTransport.acceptAndDecode(assembler, fragment, System.nanoTime())
            .orElse(null);
        if (assembled == null) {
            return;
        }
        SyncUpdate sync = EditorLootTransportPackets.decodeS2CSync(assembled).orElse(null);
        if (sync == null) {
            return;
        }
        applySync(sync);
        ClientGuiRefresh.refreshIfNeeded();
    }

    static boolean applySync(SyncUpdate sync) {
        if (sync == null) {
            return false;
        }
        try {
            LootRegistry decoded = new LootRegistry();
            decoded.readFromNBT(sync.data(), false);
            currentRegistry = decoded;
            return true;
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed applying edl loot sync snapshot", failure);
            return false;
        }
    }
}
