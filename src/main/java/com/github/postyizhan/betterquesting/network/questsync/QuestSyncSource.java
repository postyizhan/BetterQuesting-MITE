package com.github.postyizhan.betterquesting.network.questsync;

/**
 * 任务同步回包的数据来源：给定一条（不可信的）{@link QuestSyncRequest} 与一个接收方，
 * 产出要回给该接收方的 {@link QuestSyncPayload}。
 *
 * <p>本接口让 {@link QuestSyncResponder} 不依赖任务库的具体形态，也不依赖任何平台类型：
 * {@code recipient} 是不透明对象，由实现自己解释（例如
 * {@link QuestDatabaseQuestSyncSource.ViewerResolver} 解析出观看者 UUID）。
 * 实现必须自行处理「请求为 null」与「拒绝回包」两种情况。</p>
 */
@FunctionalInterface
public interface QuestSyncSource {

    /**
     * @param request  已通过 codec 的请求；内容仍来自客户端，不可信
     * @param recipient 接收回包的一方，对本接口不透明，可为 null
     * @return 要回给该接收方的回包；{@code null} 表示拒绝回包（responder 什么都不发）
     */
    QuestSyncPayload capture(QuestSyncRequest request, Object recipient);
}
