package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.api.storage.INameCache;
import java.util.Objects;
import net.minecraft.NBTTagList;

/**
 * 把一条名称同步回包应用进名称缓存，对齐上游 {@code NetNameSync.onClient}
 * （NetNameSync.java:154-158）：
 *
 * <pre>
 * NameCache.INSTANCE.readFromNBT(payload.getTagList(TAG_NAME_CACHE, TAG_COMPOUND), payload.getBoolean(TAG_MERGE));
 * </pre>
 *
 * <p>即：把回包的条目列表与 {@code merge} 旗标原样交给 {@link INameCache#readFromNBT(NBTTagList, boolean)}。
 * {@code merge == false} 时的清库由 {@code readFromNBT} <b>内部</b>完成（NameCache.java:104
 * 的 {@code if (!merge) cache.clear()}），本方法<b>不再 clear</b>，否则等于清两遍。</p>
 *
 * <p><b>与上游的唯一差异：不 post {@code DatabaseEvent.Update(NAMES)}。</b>上游在应用后
 * 向事件总线投递更新事件以刷新 GUI 与缓存；本仓库的阶段 4 还没有这条事件通道，所以由
 * 接线层在调用本方法之后自行负责通知。这与 {@code QuestSyncApplier} 不投
 * {@code DatabaseEvent.Update(QUEST)} 是同源的差异。除这一点外语义与上游逐条一致。</p>
 *
 * <p>本方法不做任何网络校验：{@code payload} 必须已经过 {@link NameSyncPayloadCodec#decode}。</p>
 */
public final class NameSyncApplier {

    private NameSyncApplier() {
    }

    /**
     * 应用一条回包。
     *
     * @param payload 已解码的回包，非 null
     * @param cache   客户端名称缓存，非 null
     * @return 交给 {@code readFromNBT} 的条目数（即回包携带的元素个数；
     *         {@code NameCache} 对坏 uuid 的条目是跳过而不是报错，所以它不保证等于应用后的缓存大小）
     * @throws NullPointerException {@code payload} 或 {@code cache} 为 null
     */
    public static int apply(NameSyncPayload payload, INameCache cache) {
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(cache, "cache");

        NBTTagList list = new NBTTagList();
        for (NameSyncEntry entry : payload.entries()) {
            // entry() 返回深拷贝，list 与 payload 不共享 NBT 状态
            list.appendTag(entry.entry());
        }
        cache.readFromNBT(list, payload.merge());
        return list.tagCount();
    }
}
