package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineDatabase;
import com.github.postyizhan.betterquesting.network.editor.EditorImportTransportPackets;
import java.util.List;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagList;

/**
 * Client-side sender for {@code betterquesting:imp} (upstream {@code NetImport}).
 */
public final class EditorImportClientWiring {
    private EditorImportClientWiring() {
    }

    public static void requestImport(IQuestDatabase quests, IQuestLineDatabase lines) {
        if (quests == null || lines == null) {
            return;
        }
        try {
            NBTTagList questsTag = quests.writeToNBT(new NBTTagList(), null);
            NBTTagList chaptersTag = lines.writeToNBT(new NBTTagList(), null);
            List<Packet> packets = EditorImportTransportPackets.encodeC2S(questsTag, chaptersTag);
            for (Packet packet : packets) {
                Network.sendToServer(packet);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending imp import request", failure);
        }
    }
}
