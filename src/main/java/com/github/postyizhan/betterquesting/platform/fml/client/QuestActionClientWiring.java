package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.network.questaction.QuestActionRequest;
import com.github.postyizhan.betterquesting.network.questaction.QuestActionTransportPackets;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;

/**
 * Client sender for C2S manual quest actions ({@code betterquesting:quest_action}).
 */
public final class QuestActionClientWiring {
    private QuestActionClientWiring() {
    }

    public static void requestDetect(List<UUID> questIds) {
        if (questIds == null || questIds.isEmpty()) return;
        List<UUID> batch = questIds.size() <= QuestActionRequest.MAX_DETECT_IDS
            ? questIds
            : questIds.subList(0, QuestActionRequest.MAX_DETECT_IDS);
        Network.sendToServer(QuestActionTransportPackets.request(QuestActionRequest.detect(batch)));
    }

    public static void requestClaimAll(List<UUID> questIds, boolean forceChoice) {
        if (questIds == null || questIds.isEmpty()) return;
        List<UUID> batch = questIds.size() <= QuestActionRequest.MAX_CLAIM_ALL_IDS
            ? questIds
            : questIds.subList(0, QuestActionRequest.MAX_CLAIM_ALL_IDS);
        Network.sendToServer(QuestActionTransportPackets.request(QuestActionRequest.claimAll(batch, forceChoice)));
    }
}
