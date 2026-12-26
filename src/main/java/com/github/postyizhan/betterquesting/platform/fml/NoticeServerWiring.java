package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.network.notices.NoticeMessage;
import com.github.postyizhan.betterquesting.network.notices.NoticeTransportPackets;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;

/**
 * Server-side sender for S2C quest completion notifications ({@code betterquesting:notification}).
 */
final class NoticeServerWiring {
    private NoticeServerWiring() {
    }

    static void sendCompletionNotice(ServerPlayer player, java.util.UUID questId, IQuest quest) {
        if (player == null || questId == null || quest == null) {
            return;
        }
        if (Boolean.TRUE.equals(quest.getProperty(NativeProps.SILENT))) {
            return;
        }
        if (LoginSyncServerWiring.currentConnectionToken(player.mcServer, player.playerNetServerHandler).isEmpty()) {
            return;
        }
        try {
            String mainText = quest.getProperty(NativeProps.NOTIFICATION_TITLE);
            if (mainText == null || mainText.isEmpty()) {
                mainText = "betterquesting.notice.complete";
            }
            String subText = quest.getProperty(NativeProps.NAME);
            if (subText == null) {
                subText = "";
            }
            String sound = quest.getProperty(NativeProps.SOUND_COMPLETE);
            if (sound == null || sound.isEmpty()) {
                sound = NativeProps.SOUND_COMPLETE.getDefault();
            }
            NBTTagCompound iconNbt = null;
            BigItemStack icon = quest.getProperty(NativeProps.ICON);
            if (icon != null) {
                ItemStack base = icon.getBaseStack();
                if (base != null) {
                    iconNbt = base.writeToNBT(new NBTTagCompound(""));
                }
            }
            NoticeConfig cfg = NoticeConfig.fromQuest(quest);
            NoticeMessage msg = new NoticeMessage(mainText, subText, questId, iconNbt, sound, cfg);
            Network.sendToClient(player, NoticeTransportPackets.notice(msg));
        } catch (RuntimeException ex) {
            BetterQuestingMod.LOGGER.warn("Failed to send completion notice for quest {}", questId, ex);
        }
    }
}
