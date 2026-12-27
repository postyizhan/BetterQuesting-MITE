package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.Objects;

/**
 * 把一条任务同步回包应用进任务库，对齐上游 {@code NetQuestSync.onClient}
 * （NetQuestSync.java:162-198）：
 *
 * <ol>
 *   <li>{@code merge == false} 时先 {@link QuestDatabase#clear()}；</li>
 *   <li>每个元素：带 {@code config} 时任务不存在就 {@code createNew}，然后
 *       {@code readFromNBT(config)}；</li>
 *   <li>带 {@code progress} 且任务已存在时 {@code readProgressFromNBT(progress, mergeProgress)}，
 *       其中 {@code mergeProgress} 由 {@link QuestSyncMerge#mergesProgress} 按
 *       {@code !resetCompletion && (merge || isIntegratedServerRunning())} 推导；</li>
 *   <li>任务不存在而元素只带进度时跳过，不创建「只有进度」的任务。</li>
 * </ol>
 *
 * <p><b>与上游的唯一差异：不 post {@code DatabaseEvent.Update(QUEST)}。</b>上游在循环结束后
 * 向事件总线投递更新事件以刷新 GUI 与缓存；本仓库的阶段 4 还没有这条事件通道，所以由
 * 接线层在调用本方法之后自行负责通知。除这一点外语义与上游逐条一致。</p>
 *
 * <p>本方法不做任何网络校验：{@code payload} 必须已经过 {@link QuestSyncPayloadCodec#decode}。</p>
 */
public final class QuestSyncApplier {

    private QuestSyncApplier() {
    }

    /**
     * 应用一条回包。
     *
     * @param payload          已解码的回包，非 null
     * @param database         客户端任务库，非 null
     * @param integratedServer 对应上游 {@code Minecraft.getMinecraft().isIntegratedServerRunning()}
     * @return 被创建或更新的任务数（即 {@code quest != null} 的元素个数）
     * @throws NullPointerException {@code payload} 或 {@code database} 为 null
     */
    public static int apply(QuestSyncPayload payload, QuestDatabase database, boolean integratedServer) {
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(database, "database");

        boolean mergeProgress = QuestSyncMerge.mergesProgress(
            payload.merge(), payload.resetCompletion(), integratedServer);

        int applied = 0;
        synchronized (database) {
            if (QuestSyncMerge.clearsBeforeApply(payload.merge())) {
                database.clear();
            }
            for (QuestSyncEntry entry : payload.entries()) {
                IQuest quest = database.get(entry.questId());
                if (entry.hasConfig()) {
                    if (quest == null) {
                        quest = database.createNew(entry.questId());
                    }
                    quest.readFromNBT(entry.config());
                }
                if (entry.hasProgress() && quest != null) {
                    quest.readProgressFromNBT(entry.progress(), mergeProgress);
                }
                if (quest != null) {
                    applied++;
                }
            }
        }
        return applied;
    }
}
