package com.github.postyizhan.betterquesting.network.party;

import java.util.List;
import java.util.Objects;

/**
 * 不可变值对象：一条队伍同步回包（上游 {@code NetPartySync.sendSync} 构造的 payload，
 * 通道 {@code betterquesting:party_sync}）。
 *
 * <p>由两部分组成：{@code entries}（每个元素 = {@code partyID} + 不透明的
 * {@code config} compound）与 {@code merge} 旗标。</p>
 *
 * <p><b>空 {@code entries} 是合法回包</b>（例如所有队伍都被删了，或请求的 ID 一个都
 * 查不到）。此时 {@code merge == false} 的回包会让客户端先清库、然后什么都不加
 * （即「现在没有任何队伍」）；{@code merge == true} 时客户端不清库、无变更。</p>
 *
 * <p>不变量：{@code entries} 永不为 null、不可变、不含 null 元素。</p>
 */
public final class PartySyncPayload {

    private final List<PartySyncEntry> entries;
    private final boolean merge;

    /**
     * @param entries 回包元素，非 null、不含 null 元素
     * @param merge   线上 {@code "merge"} 旗标
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    private PartySyncPayload(List<PartySyncEntry> entries, boolean merge) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        this.merge = merge;
    }

    /**
     * 构造一条回包。
     *
     * @param entries     回包元素，非 null、不含 null 元素（存不可变副本）
     * @param idsProvided 对应请求是否带了 {@code partyIDs} 键
     * @return 回包对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static PartySyncPayload of(List<PartySyncEntry> entries, boolean idsProvided) {
        return new PartySyncPayload(entries, PartySyncRules.mergeFlag(idsProvided));
    }

    /**
     * 从线上数据构造回包，供解码侧使用。
     *
     * <p>解码侧已经拿到线上 {@code merge} 值，不能再经 {@link PartySyncRules#mergeFlag}
     * 反推；本方法原样保留线上值。服务端构造回包请用 {@link #of(List, boolean)}。</p>
     *
     * @param entries 回包元素，非 null、不含 null 元素（存不可变副本）
     * @param merge   线上 {@code "merge"} 旗标
     * @return 回包对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static PartySyncPayload fromWire(List<PartySyncEntry> entries, boolean merge) {
        return new PartySyncPayload(entries, merge);
    }

    /**
     * @return 元素的不可变快照，按发送顺序；空列表合法
     */
    public List<PartySyncEntry> entries() {
        return List.copyOf(entries);
    }

    /**
     * @return {@code "merge"} 旗标：true 表示增量合并，false 表示全量替换（客户端先清库）
     */
    public boolean merge() {
        return merge;
    }
}
