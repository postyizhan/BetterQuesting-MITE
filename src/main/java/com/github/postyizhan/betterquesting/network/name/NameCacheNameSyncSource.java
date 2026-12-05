package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.storage.NameCache;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * 基于名称缓存的 {@link NameSyncSource}，对齐上游 {@code NetNameSync.sendNames}
 * （NetNameSync.java:108-127）的服务端语义：
 *
 * <ol>
 *   <li>请求未带任何筛选（两个键都缺）时 {@code idList == null}，
 *       {@code NameCache.writeToNBT} 返回<b>全部</b>条目，回包 {@code merge = false}；</li>
 *   <li>请求带筛选时 {@code idList} 是非 null 列表：UUID 维度的值原样加入，
 *       名称维度逐个经 {@code NameCache.getUUID} 解析，<b>解析得到 null 的名称直接跳过</b>
 *       （上游 NetNameSync.java:112-116），回包 {@code merge = true}；</li>
 *   <li>回包条目顺序 = {@code NameCache.writeToNBT} 的输出顺序（按 UUID 文本排序）。</li>
 * </ol>
 *
 * <p><b>接线约束（来自 {@link NameSyncRules}）：</b>{@code idList} 只在
 * {@link NameSyncRules#hasSelection} 为假时才是 {@code null}。请求带了筛选但<b>一个都查不到</b>时，
 * {@code idList} 必须是「非 null 的空列表」，<b>绝不能退化成 {@code null}</b>：
 * {@code null} 表示不过滤，会把「一个人都没查到」变成全量回包，而客户端此时按
 * {@code merge = true} 增量合并，结果是把服务端整个名称缓存灌给一个只要了一条记录的客户端。</p>
 *
 * <p>构造参数用具体的 {@link NameCache} 而不是 {@code INameCache}：{@code INameCache} 继承
 * {@code INBTPartial<NBTTagList, UUID>}，其上的 {@code writeToNBT} 在别的实现里可能带
 * 不同语义；本类需要的就是 {@code NameCache} 自己那套「{@code users == null} 不过滤、
 * 非 null 则只写列表内 UUID」的行为，直接依赖具体类把这份契约钉死。</p>
 */
public final class NameCacheNameSyncSource implements NameSyncSource {

    private final NameCache cache;

    /**
     * @param cache 服务端名称缓存，非 null
     * @throws NullPointerException {@code cache} 为 null
     */
    public NameCacheNameSyncSource(NameCache cache) {
        this.cache = Objects.requireNonNull(cache, "cache");
    }

    /**
     * {@code request} 为 null 时返回 null（拒绝回包）。
     *
     * <p>{@code recipient} 不参与计算：名称缓存对所有玩家公开，本实现不看接收方是谁。</p>
     *
     * @param request   已通过 codec 的请求；内容仍来自客户端，不可信。null 表示拒绝回包
     * @param recipient 接收回包的一方，对本实现不透明，忽略
     * @return 回包；仅当 {@code request} 为 null 时为 null
     */
    @Override
    public NameSyncPayload capture(NameSyncRequest request, Object recipient) {
        if (request == null) {
            return null;
        }

        boolean hasSelection = NameSyncRules.hasSelection(
            request.uuidsSpecified(), request.namesSpecified());
        // 只有「没有筛选」才是 null（= 不过滤）；有筛选但查无结果时保持非 null 空列表
        List<UUID> idList = hasSelection ? new ArrayList<>() : null;
        if (hasSelection) {
            // 去重：客户端可以把同一 UUID / 同一名称重复塞进请求，重复项不应重复查索引或重复回包
            Set<UUID> ids = new HashSet<>();
            if (request.uuidsSpecified()) {
                for (UUID id : request.uuids()) {
                    if (ids.add(id)) idList.add(id);
                }
            }
            if (request.namesSpecified()) {
                Set<String> seenNames = new HashSet<>();
                for (String name : request.names()) {
                    if (!seenNames.add(name.toLowerCase(Locale.ROOT))) continue;
                    UUID id = cache.getUUID(name);
                    if (id != null && ids.add(id)) idList.add(id);
                }
            }
        }

        NBTTagList list = cache.writeToNBT(new NBTTagList(), idList);
        List<NameSyncEntry> entries = new ArrayList<>(list.tagCount());
        for (int index = 0; index < list.tagCount(); index++) {
            entries.add(new NameSyncEntry((NBTTagCompound) list.tagAt(index)));
        }
        return NameSyncPayload.of(entries, hasSelection);
    }
}
