package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.editor.EditorSettingTransportPackets;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.NBTTagCompound;

/**
 * Client-side sender for {@code betterquesting:eds} (global {@code QuestSettings} edit).
 */
public final class EditorSettingClientWiring {
    private EditorSettingClientWiring() {
    }

    public static void requestEdit(NBTTagCompound settingsTag) {
        if (settingsTag == null) return;
        try {
            Network.sendToServer(EditorSettingTransportPackets.encodeC2S(settingsTag));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed sending eds settings edit request", failure);
        }
    }
}
