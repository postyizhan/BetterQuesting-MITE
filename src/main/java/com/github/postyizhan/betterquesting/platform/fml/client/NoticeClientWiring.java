package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.network.notices.NoticeMessage;
import com.github.postyizhan.betterquesting.network.notices.NoticeTransportPackets;
import net.minecraft.ItemStack;

/**
 * Client-side listener for S2C {@code betterquesting:notification}.
 */
public final class NoticeClientWiring {
    private NoticeClientWiring() {
    }

    static void registerReader() {
        NoticeTransportPackets.registerClient((player, msg) -> accept(msg));
    }

    private static void accept(NoticeMessage message) {
        if (message == null) return;
        String subTxt = message.subText();
        if (message.questId() != null) {
            IQuest quest = QuestSyncClientWiring.activeDatabase().get(message.questId());
            if (quest != null) {
                String translated = QuestTranslation.translateQuestName(message.questId(), quest);
                subTxt = (translated != null && !translated.isEmpty()) ? translated : quest.getProperty(NativeProps.NAME);
            } else if (subTxt == null || subTxt.isEmpty()) {
                subTxt = message.questId().toString();
            }
        }
        ItemStack icon = null;
        if (message.iconNbt() != null) {
            icon = ItemStack.loadItemStackFromNBT(message.iconNbt());
        }
        QuestNotification.scheduleNotice(message.mainText(), subTxt, icon, message.sound(), message.config());
    }
}
