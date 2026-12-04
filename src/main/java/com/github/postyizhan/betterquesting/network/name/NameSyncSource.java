package com.github.postyizhan.betterquesting.network.name;

/**
 * 名称同步回包的数据来源：给定一条（不可信的）{@link NameSyncRequest} 与一个接收方，
 * 产出要回给该接收方的 {@link NameSyncPayload}。
 *
 * <p>本接口让 {@link NameSyncResponder} 不依赖名称缓存的具体形态，也不依赖任何平台类型：
 * {@code recipient} 对本接口<b>不透明</b>，由实现自己解释（例如解析出观看者 UUID 做权限判断）。
 * 名称缓存对所有玩家公开，所以生产实现 {@link NameCacheNameSyncSource} 不读 {@code recipient}；
 * 保留这个参数是为了让接线层日后能按接收方收紧回包范围而不必改接口。</p>
 *
 * <p>实现必须自行处理「请求为 null」的情况：返回 {@code null} 即表示<b>拒绝回包</b>
 * （responder 什么都不发）。只有请求合法时才返回回包，哪怕是空条目的回包——
 * 名称同步没有 quest_sync 那种「早退条件」。</p>
 */
@FunctionalInterface
public interface NameSyncSource {

    /**
     * @param request   已通过 codec 的请求；内容仍来自客户端，不可信
     * @param recipient 接收回包的一方，对本接口不透明，可为 null
     * @return 要回给该接收方的回包；{@code null} 表示拒绝回包（responder 什么都不发）
     */
    NameSyncPayload capture(NameSyncRequest request, Object recipient);
}
