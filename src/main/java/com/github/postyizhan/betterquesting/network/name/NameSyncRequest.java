package com.github.postyizhan.betterquesting.network.name;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 不可变值对象：一条玩家名称缓存同步请求（上游 {@code NetNameSync.sendRequest}，
 * 通道 {@code betterquesting:name_sync}）。
 *
 * <p>请求有两个互相独立的筛选维度：按 UUID（{@code "uuids"}）与按名称
 * （{@code "names"}）。每个维度线上要么<b>没有</b>该键，要么键存在（<b>空列表也写</b>）。
 * 因此每个维度各有一个 {@code *Specified} 旗标，而不能把「空列表」折叠成「没给」。</p>
 *
 * <p><b>缺键 ≠ 空列表</b>（NetNameSync.java:109、120）：</p>
 * <ul>
 *   <li><b>两个键都缺</b> → 服务端 {@code idList == null} → 回包
 *       {@code merge = false} 且携带<b>全部</b>名称缓存，客户端先
 *       {@code cache.clear()} 再重灌（全量替换）；</li>
 *   <li><b>某个键存在但是空列表</b> → 只要任一键存在，服务端 {@code idList}
 *       就是非 null 的空列表 → 回包 {@code merge = true}；而
 *       {@code NameCache.writeToNBT(users = 空列表)} 一个条目都匹配不上，
 *       所以 {@code data} 为空 → 客户端 merge 后<b>无变更</b>。</li>
 * </ul>
 * <p>两者线上行为完全不同：一个是「清库重灌全部」，一个是「什么都不做」。把空列表
 * 当缺键，会让一个无害的空请求变成全量清库。</p>
 *
 * <p>不变量：两个列表永不为 null、不可变、不含 null 元素；构造器做防御拷贝，
 * 调用方改入参 list 不影响内部状态。</p>
 *
 * <p>与 {@code PartySyncRequest} 一致，故意<b>不</b>实现 {@code equals}/{@code hashCode}，
 * 只支持同一性比较。</p>
 */
public final class NameSyncRequest {

    private final List<UUID> uuids;
    private final List<String> names;
    private final boolean uuidsSpecified;
    private final boolean namesSpecified;

    /**
     * 唯一构造器；对两个列表做不可变防御拷贝。
     *
     * @param uuids          按 UUID 筛选的列表；null 按空列表处理
     * @param names          按名称筛选的列表；null 按空列表处理
     * @param uuidsSpecified 线上是否带 {@code "uuids"} 键
     * @param namesSpecified 线上是否带 {@code "names"} 键
     * @throws NullPointerException 任一列表含 null 元素
     */
    public NameSyncRequest(List<UUID> uuids, List<String> names,
                           boolean uuidsSpecified, boolean namesSpecified) {
        this.uuids = copyOf(uuids, "uuids");
        this.names = copyOf(names, "names");
        this.uuidsSpecified = uuidsSpecified;
        this.namesSpecified = namesSpecified;
    }

    private static <T> List<T> copyOf(List<T> source, String name) {
        if (source == null) {
            return List.of();
        }
        List<T> copy = new ArrayList<>(source.size());
        for (T element : source) {
            copy.add(Objects.requireNonNull(element, name));
        }
        return List.copyOf(copy);
    }

    /**
     * 请求全部名称缓存：线上两个键都不写（上游注释：空请求 = 要全部）。
     *
     * @return 请求对象
     */
    public static NameSyncRequest everything() {
        return new NameSyncRequest(List.of(), List.of(), false, false);
    }

    /**
     * 同时按 UUID 与名称筛选：线上两个键都写（空列表也写）。
     *
     * @param uuids 按 UUID 筛选的列表
     * @param names 按名称筛选的列表
     * @return 请求对象
     * @throws NullPointerException 任一列表含 null 元素
     */
    public static NameSyncRequest of(List<UUID> uuids, List<String> names) {
        return new NameSyncRequest(uuids, names, true, true);
    }

    /**
     * 只按名称筛选：线上只写 {@code "names"}。
     *
     * @param names 按名称筛选的列表
     * @return 请求对象
     * @throws NullPointerException 列表含 null 元素
     */
    public static NameSyncRequest byNames(List<String> names) {
        return new NameSyncRequest(List.of(), names, false, true);
    }

    /**
     * 只按 UUID 筛选：线上只写 {@code "uuids"}。
     *
     * @param uuids 按 UUID 筛选的列表
     * @return 请求对象
     * @throws NullPointerException 列表含 null 元素
     */
    public static NameSyncRequest byIds(List<UUID> uuids) {
        return new NameSyncRequest(uuids, List.of(), true, false);
    }

    /**
     * @return UUID 的不可变快照，按请求顺序；永不为 null
     */
    public List<UUID> uuids() {
        return uuids;
    }

    /**
     * @return 名称的不可变快照，按请求顺序；永不为 null
     */
    public List<String> names() {
        return names;
    }

    /**
     * @return 线上是否带显式 UUID 筛选（{@code "uuids"} 存在，可能为空）
     */
    public boolean uuidsSpecified() {
        return uuidsSpecified;
    }

    /**
     * @return 线上是否带显式名称筛选（{@code "names"} 存在，可能为空）
     */
    public boolean namesSpecified() {
        return namesSpecified;
    }

    /**
     * @return 两个键都不存在时为 true；任一键存在（哪怕是空列表）都<b>不算</b>
     *         「请求全部」——此时回包是 {@code merge = true} 的空回包，客户端无变更
     */
    public boolean requestsEverything() {
        return !uuidsSpecified && !namesSpecified;
    }
}
