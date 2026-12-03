package com.github.postyizhan.betterquesting.network.standard;

import java.util.List;
import java.util.Objects;

import net.minecraft.NBTTagCompound;

/**
 * 不可变值对象：一次记分板同步（上游 {@code NetScoreSync.sendScore} 构造的 payload，
 * 通道 {@code bq_standard:score_sync}）。
 *
 * <p>由两部分组成：{@code entries}（每个元素 = 一个记分项的不透明 compound，
 * 上游 {@code ScoreboardBQ.writeToNBT} 产出的 {@code {"name", "scores"}} 形态）与
 * {@code merge} 旗标。</p>
 *
 * <p><b>空 {@code entries} 是合法报文</b>（记分板为空，或指定玩家没有任何分数）。
 * 此时 {@code merge == false} 会让客户端先清空整个记分板再什么都不加
 * （即「现在没有任何分数」）；{@code merge == true} 时客户端不清库、无变更。</p>
 *
 * <p>不变量：{@code entries} 永不为 null、不可变、不含 null 元素。</p>
 */
public final class ScoreSyncPayload {

    private final List<ScoreSyncEntry> entries;
    private final boolean merge;

    /**
     * @param entries 报文元素，非 null、不含 null 元素
     * @param merge   线上 {@code "merge"} 旗标
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    private ScoreSyncPayload(List<ScoreSyncEntry> entries, boolean merge) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        this.merge = merge;
    }

    /**
     * 构造一条同步报文。
     *
     * <p>上游（NetScoreSync.java:36）：{@code payload.setBoolean("merge", player != null)}。
     * 指定了单个玩家 → 增量合并；广播给所有人 → 全量替换。</p>
     *
     * @param entries        报文元素，非 null、不含 null 元素（存不可变副本）
     * @param playerSelected 是否只针对单个玩家（对应上游 {@code player != null}）
     * @return 同步报文对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static ScoreSyncPayload of(List<ScoreSyncEntry> entries, boolean playerSelected) {
        return new ScoreSyncPayload(entries, StandardChannelRules.scoreSyncMerges(playerSelected));
    }

    /**
     * 从线上数据构造同步报文，供解码侧使用。
     *
     * <p>解码侧已经拿到线上 {@code merge} 值，不能再经
     * {@link StandardChannelRules#scoreSyncMerges} 反推；本方法原样保留线上值。
     * 服务端构造报文请用 {@link #of(List, boolean)}。</p>
     *
     * @param entries 报文元素，非 null、不含 null 元素（存不可变副本）
     * @param merge   线上 {@code "merge"} 旗标
     * @return 同步报文对象
     * @throws NullPointerException {@code entries} 或其任一元素为 null
     */
    public static ScoreSyncPayload fromWire(List<ScoreSyncEntry> entries, boolean merge) {
        return new ScoreSyncPayload(entries, merge);
    }

    /**
     * @return 元素的不可变快照，按发送顺序；空列表合法
     */
    public List<ScoreSyncEntry> entries() {
        return List.copyOf(entries);
    }

    /**
     * @return {@code "merge"} 旗标：true 表示增量合并，false 表示全量替换（客户端先清空记分板）
     */
    public boolean merge() {
        return merge;
    }

    /**
     * 同步报文里的一个元素：一个记分项的不透明 compound（上游
     * {@code ScoreboardBQ.writeToNBT} 每个元素带 {@code "name"} 与 {@code "scores"}，
     * ScoreboardBQ.java:45-50）。
     *
     * <p>内部键对本层<b>不透明</b>：codec 不解析、不校验其中任何键，原样搬运，
     * 由客户端的 {@code ScoreboardBQ.readFromNBT} 负责。即使是空 compound 也是合法元素。</p>
     *
     * <p>不变量：{@code data} 永不为 null；构造器做 {@code copy()}，访问器也返回
     * {@code copy()}，调用方拿到的永远是独立副本。</p>
     *
     * <p>{@code NBTTagCompound} 可变，同一对象 {@code equals} 结果会随时间变化，
     * 不应依赖 {@code equals}/{@code hashCode}。</p>
     */
    public static final class ScoreSyncEntry {

        private final NBTTagCompound data;

        /**
         * @param data 记分项 compound，非 null（存深拷贝）
         * @throws NullPointerException {@code data} 为 null
         */
        public ScoreSyncEntry(NBTTagCompound data) {
            this.data = (NBTTagCompound) Objects.requireNonNull(data, "data").copy();
        }

        /**
         * @return 记分项 compound 的深拷贝，永不为 null
         */
        public NBTTagCompound data() {
            return (NBTTagCompound) data.copy();
        }
    }
}
