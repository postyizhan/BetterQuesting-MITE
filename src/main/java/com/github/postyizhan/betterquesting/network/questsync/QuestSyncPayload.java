package com.github.postyizhan.betterquesting.network.questsync;

import java.util.List;
import java.util.Objects;

/**
 * 不可变值对象：一条任务同步回包（上游 {@code NetQuestSync.sendSync} 构造的 payload，
 * 通道 {@code betterquesting:quest_sync}）。
 *
 * <p>由三部分组成：{@code entries}（每个元素 = 任务 ID + 可缺省的不透明
 * {@code config} / {@code progress} compound）、{@code merge} 旗标与
 * {@code resetCompletion} 旗标。</p>
 *
 * <p><b>空 {@code entries} 是合法回包</b>（例如全量同步时任务库为空）。此时
 * {@code merge == false} 的回包会让客户端先清库、然后什么都不加（即「现在没有任何
 * 任务」）；{@code merge == true} 时客户端不清库、无变更。</p>
 *
 * <p>{@code resetCompletion} 对应上游 {@code onClient} 调用
 * {@code readProgressFromNBT} 时的第二个参数
 * {@code !resetCompletion && (merge || isIntegratedServerRunning())}。本类只搬运旗标，
 * 具体的合并判断由客户端接线用 {@link QuestSyncMerge#mergesProgress} 完成。</p>
 *
 * <p>不变量：{@code entries} 永不为 null、不可变、不含 null 元素。</p>
 */
public final class QuestSyncPayload {

    private final List<QuestSyncEntry> entries;
    private final boolean merge;
    private final boolean resetCompletion;

    /**
     * @param entries         回包元素，非 null、不含 null 元素
     * @param merge           线上 {@code "merge"} 旗标
     * @param resetCompletion 线上 {@code "resetCompletion"} 旗标
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    private QuestSyncPayload(List<QuestSyncEntry> entries, boolean merge, boolean resetCompletion) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        this.merge = merge;
        this.resetCompletion = resetCompletion;
    }

    /**
     * 构造一条回包，供服务端使用。
     *
     * <p>{@code merge} 不由调用方直接给出，而是按上游
     * {@code payload.setBoolean(TAG_MERGE, !config || questIDs != null)} 由
     * {@link QuestSyncMerge#mergeFlag} 推导：只有「全库范围、仅配置」的同步才是全量替换。</p>
     *
     * @param entries         回包元素，非 null、不含 null 元素（存不可变副本）
     * @param config          本次同步是否携带任务配置
     * @param idsProvided     本次同步是否限定到指定任务 ID（对应上游 {@code questIDs != null}）
     * @param resetCompletion 是否要求客户端重置完成状态
     * @return 回包对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static QuestSyncPayload of(List<QuestSyncEntry> entries, boolean config, boolean idsProvided,
                                      boolean resetCompletion) {
        return new QuestSyncPayload(entries, QuestSyncMerge.mergeFlag(config, idsProvided), resetCompletion);
    }

    /**
     * 从线上数据构造回包，供解码侧使用。
     *
     * <p>解码侧已经拿到线上 {@code merge} 值，不能再经 {@link QuestSyncMerge#mergeFlag}
     * 反推；本方法原样保留线上值。服务端构造回包请用
     * {@link #of(List, boolean, boolean, boolean)}。</p>
     *
     * @param entries         回包元素，非 null、不含 null 元素（存不可变副本）
     * @param merge           线上 {@code "merge"} 旗标
     * @param resetCompletion 线上 {@code "resetCompletion"} 旗标
     * @return 回包对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static QuestSyncPayload fromWire(List<QuestSyncEntry> entries, boolean merge, boolean resetCompletion) {
        return new QuestSyncPayload(entries, merge, resetCompletion);
    }

    /**
     * @return 元素的不可变快照，按发送顺序；空列表合法
     */
    public List<QuestSyncEntry> entries() {
        return List.copyOf(entries);
    }

    /**
     * @return {@code "merge"} 旗标：true 表示增量合并，false 表示全量替换（客户端先清库）
     */
    public boolean merge() {
        return merge;
    }

    /**
     * @return {@code "resetCompletion"} 旗标：true 表示进度覆盖而非合并，见
     *         {@link QuestSyncMerge#mergesProgress}
     */
    public boolean resetCompletion() {
        return resetCompletion;
    }
}
