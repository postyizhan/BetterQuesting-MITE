package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.C2SRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CompleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.DeleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.DeletedQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.EditQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.RefreshSignal;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.S2CUpdate;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;

/**
 * Client-side sender and S2C receiver for {@code betterquesting:edq} (upstream {@code NetQuestEdit}).
 */
public final class EditorQuestClientWiring {
    private static volatile BoundedFragmentAssembler assembler = EditorPayloadTransport.newAssembler();

    private EditorQuestClientWiring() {
    }

    public static void registerReader() {
        EditorQuestTransportPackets.registerClient(EditorQuestClientWiring::receiveFragment);
    }

    public static void resetConnection() {
        BoundedFragmentAssembler previous = assembler;
        assembler = EditorPayloadTransport.newAssembler();
        if (previous != null) {
            previous.close();
        }
    }

    public static void requestEdit(Map<UUID, IQuest> quests) {
        if (quests == null || quests.isEmpty()) return;
        Map<UUID, NBTTagCompound> encoded = new LinkedHashMap<>();
        for (Map.Entry<UUID, IQuest> entry : quests.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            encoded.put(entry.getKey(), entry.getValue().writeToNBT(new NBTTagCompound()));
        }
        if (!encoded.isEmpty()) {
            send(new EditQuests(encoded));
        }
    }

    public static void requestEditNbt(Map<UUID, NBTTagCompound> entries) {
        if (entries == null || entries.isEmpty()) return;
        send(new EditQuests(entries));
    }

    public static void requestDelete(Collection<UUID> questIds) {
        if (questIds == null || questIds.isEmpty()) return;
        send(new DeleteQuests(new ArrayList<>(questIds)));
    }

    public static void requestComplete(Collection<UUID> questIds, boolean complete) {
        if (questIds == null || questIds.isEmpty()) return;
        send(new CompleteQuests(new ArrayList<>(questIds), complete));
    }

    public static void requestCreate(Map<UUID, IQuest> templates) {
        List<CreateEntry> entries = new ArrayList<>();
        if (templates == null || templates.isEmpty()) {
            entries.add(new CreateEntry(null, null));
        } else {
            for (Map.Entry<UUID, IQuest> e : templates.entrySet()) {
                NBTTagCompound cfg = e.getValue() == null ? null : e.getValue().writeToNBT(new NBTTagCompound());
                entries.add(new CreateEntry(e.getKey(), cfg));
            }
        }
        send(new CreateQuests(entries));
    }

    private static void send(C2SRequest request) {
        try {
            List<Packet> packets = EditorQuestTransportPackets.encodeC2S(request);
            for (Packet packet : packets) {
                Network.sendToServer(packet);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending edq edit request", failure);
        }
    }

    private static void receiveFragment(EntityPlayer player, QuestingFragment fragment) {
        NBTTagCompound assembled = EditorPayloadTransport.acceptAndDecode(assembler, fragment, System.nanoTime())
            .orElse(null);
        if (assembled == null) {
            return;
        }
        S2CUpdate update = EditorQuestTransportPackets.decodeS2C(assembled).orElse(null);
        if (update instanceof DeletedQuests deleted) {
            QuestSyncClientWiring.applyDeletedQuests(deleted.questIds());
        } else if (update instanceof RefreshSignal) {
            ClientGuiRefresh.refreshIfNeeded();
        }
    }
}
