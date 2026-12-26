package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh;
import com.github.postyizhan.betterquesting.client.state.ClientChapterState;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.C2SRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.DeleteChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.EditChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.ReorderChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.SyncUpdate;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;

/**
 * Client-side sender and S2C chapter-sync receiver for {@code betterquesting:edc}
 * (upstream {@code NetChapterEdit} + {@code NetChapterSync}).
 */
public final class EditorChapterClientWiring {
    private static volatile BoundedFragmentAssembler assembler = EditorPayloadTransport.newAssembler();

    private EditorChapterClientWiring() {
    }

    public static void registerReader() {
        EditorChapterTransportPackets.registerClient(EditorChapterClientWiring::receiveFragment);
    }

    public static void resetConnection() {
        BoundedFragmentAssembler previous = assembler;
        assembler = EditorPayloadTransport.newAssembler();
        if (previous != null) {
            previous.close();
        }
    }

    public static void requestEdit(UUID lineId, IQuestLine line) {
        if (lineId == null || line == null) return;
        requestEditNbt(lineId, line.writeToNBT(new NBTTagCompound(), null));
    }

    public static void requestEditNbt(UUID lineId, NBTTagCompound config) {
        if (lineId == null || config == null) return;
        send(new EditChapters(Map.of(lineId, config)));
    }

    public static void requestDelete(Collection<UUID> lineIds) {
        if (lineIds == null || lineIds.isEmpty()) return;
        send(new DeleteChapters(new ArrayList<>(lineIds)));
    }

    public static void requestReorder(List<UUID> orderedLineIds) {
        if (orderedLineIds == null) return;
        send(new ReorderChapters(orderedLineIds));
    }

    public static void requestCreate(UUID requestedId, NBTTagCompound config) {
        send(new CreateChapters(List.of(new CreateEntry(requestedId, config))));
    }

    private static void send(C2SRequest request) {
        try {
            List<Packet> packets = EditorChapterTransportPackets.encodeC2S(request);
            for (Packet packet : packets) {
                Network.sendToServer(packet);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending edc edit request", failure);
        }
    }

    private static void receiveFragment(EntityPlayer player, QuestingFragment fragment) {
        NBTTagCompound assembled = EditorPayloadTransport.acceptAndDecode(assembler, fragment, System.nanoTime())
            .orElse(null);
        if (assembled == null) {
            return;
        }
        SyncUpdate sync = EditorChapterTransportPackets.decodeS2CSync(assembled).orElse(null);
        if (sync == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || !mc.isIntegratedServerRunning()) {
            try {
                QuestLineDatabase decoded = new QuestLineDatabase();
                decoded.readFromNBT(sync.questLines(), false);
                ClientChapterState.INSTANCE.replaceFromSync(LoginChapterSnapshot.capture(decoded));
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn("Failed applying edc chapter sync snapshot", failure);
                return;
            }
        }
        ClientGuiRefresh.refreshIfNeeded();
    }
}
