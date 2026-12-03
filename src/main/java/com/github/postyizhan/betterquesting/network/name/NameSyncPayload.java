package com.github.postyizhan.betterquesting.network.name;

import java.util.List;
import java.util.Objects;

/**
 * 不可变值对象：一条名称缓存同步回包（上游 {@code NetNameSync.sendNames} 构造的
 * payload，通道 {@code betterquesting:name_sync}）。
 *
 * <p>由两部分组成：{@code entries}（每个元素 = 不透明的名称缓存条目 compound）与
 * {@code merge} 旗标。</p>
 *
 * <p><b>空 {@code entries} 是合法回包</b>（请求的 ID 一个都查不到，或请求给的是空列表）。
 * 此时 {@code merge == true} 的回包客户端不清库、无变更；{@code merge == false} 的
 * 回包会让客户端先清库、然后什么都不加（即「现在没有任何名称」），这正是请求全部
 * 而服务端缓存为空时的正确语义。</p>
 *
 * <p>不变量：{@code entries} 永不为 null、不可变、不含 null 元素。</p>
 */
public final class NameSyncPayload {

    private final List<NameSyncEntry> entries;
    private final boolean merge;

    /**
     * @param entries 回包元素，非 null、不含 null 元素
     * @param merge   线上 {@code "merge"} 旗标
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    private NameSyncPayload(List<NameSyncEntry> entries, boolean merge) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        this.merge = merge;
    }

    /**
     * 构造一条回包。
     *
     * <p>{@code merge} 由 {@link NameSyncRules#mergeFlag} 从请求是否带显式筛选推出，
     * 对应上游 {@code payload.setBoolean(TAG_MERGE, idList != null)}
     * （NetNameSync.java:120）。</p>
     *
     * @param entries      回包元素，非 null、不含 null 元素（存不可变副本）
     * @param hasSelection 对应请求是否带了 {@code "uuids"} 或 {@code "names"} 键
     * @return 回包对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static NameSyncPayload of(List<NameSyncEntry> entries, boolean hasSelection) {
        return new NameSyncPayload(entries, NameSyncRules.mergeFlag(hasSelection));
    }

    /**
     * 从线上数据构造回包，供解码侧使用。
     *
     * <p>解码侧已经拿到线上 {@code merge} 值，不能再经 {@link NameSyncRules#mergeFlag}
     * 反推；本方法原样保留线上值。服务端构造回包请用 {@link #of(List, boolean)}。</p>
     *
     * @param entries 回包元素，非 null、不含 null 元素（存不可变副本）
     * @param merge   线上 {@code "merge"} 旗标
     * @return 回包对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static NameSyncPayload fromWire(List<NameSyncEntry> entries, boolean merge) {
        return new NameSyncPayload(entries, merge);
    }

    /**
     * @return 元素的不可变快照，按发送顺序；空列表合法
     */
    public List<NameSyncEntry> entries() {
        return List.copyOf(entries);
    }

    /**
     * @return {@code "merge"} 旗标：true 表示增量合并，false 表示全量替换（客户端先清库）
     */
    public boolean merge() {
        return merge;
    }
}
