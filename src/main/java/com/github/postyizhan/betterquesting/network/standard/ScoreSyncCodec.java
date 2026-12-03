package com.github.postyizhan.betterquesting.network.standard;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;

/**
 * {@link ScoreSyncPayload} 的 NBT 编解码，对齐上游 {@code NetScoreSync.sendScore} /
 * {@code onClient} 的线上布局（通道 {@code bq_standard:score_sync}）。
 *
 * <p><b>相对上游的四处收紧，解码时整包拒绝（与 {@link #decode} 逐条对应）：</b></p>
 * <ol>
 *   <li>{@code "merge"} 缺键：上游 {@code message.getBoolean("merge")}（NetScoreSync.java:48）
 *       对缺键返回 false，客户端会把一次<b>增量</b>同步误当<b>全量替换</b>、先清空整个
 *       记分板再只加回报文里那几个分数——其他玩家的分数全部丢失；这里整包拒绝；</li>
 *   <li>{@code "merge"} 不是 1 号 byte：MITE 的 {@code getBoolean} 对错类型标签抛
 *       {@code ReportedException}，而不是上游 1.7.10 的静默取默认值；这里在读之前先判类型，
 *       保证对畸形输入不抛异常；</li>
 *   <li>{@code "data"} 缺键或不是 9 号 list：上游 {@code getTagList("data", 10)} 缺键返回
 *       空列表，配合 {@code merge == false} 同样会清空记分板而不加任何东西；这里不允许；</li>
 *   <li>任一元素不是 10 号 compound：上游 {@code getCompoundTagAt(i)} 把非 compound 元素
 *       强转时抛 {@code ClassCastException}，客户端 handler 直接崩；这里整包拒绝。</li>
 * </ol>
 *
 * <p>元素<b>内部</b>的键（{@code "name"} / {@code "scores"}）<b>不检查</b>：上游
 * {@code ScoreboardBQ.readFromNBT}（ScoreboardBQ.java:33-40）自己处理缺键与坏数据
 * （缺 {@code "name"} 得空串目标、{@code "scores"} 里坏条目被 catch 跳过），本层保持不透明。</p>
 *
 * <p>合法形态：空 {@code "data"} 列表也是合法报文（记分板为空，或指定玩家没有分数），
 * 客户端是否清库由 {@code merge} 决定。</p>
 */
public final class ScoreSyncCodec {

    /** 上游 {@code "data"}：记分项列表。 */
    public static final String TAG_DATA = "data";
    /** 上游 {@code "merge"}：是否增量合并。 */
    public static final String TAG_MERGE = "merge";

    /** NBT 标签 id：byte（boolean 的线上形态）。 */
    public static final int TAG_BYTE = 1;
    /** NBT 标签 id：list。 */
    public static final int TAG_LIST = 9;

    private static final int TAG_COMPOUND = 10;

    private ScoreSyncCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条同步报文，与上游 {@code sendScore}（NetScoreSync.java:30-36）逐键一致。
     *
     * <p>{@code "data"} 写成 NBTTagList，每个元素是 {@link ScoreSyncPayload.ScoreSyncEntry#data()}
     * 返回的深拷贝。{@code "data"} 与 {@code "merge"} <b>总是写</b>，空列表也写。不写其他键。</p>
     *
     * @param payload 待序列化的同步报文，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code payload} 为 null
     */
    public static NBTTagCompound encode(ScoreSyncPayload payload) {
        Objects.requireNonNull(payload, "payload");

        NBTTagList list = new NBTTagList();
        for (ScoreSyncPayload.ScoreSyncEntry entry : payload.entries()) {
            // data() 已返回深拷贝，直接放入，不做第二次拷贝
            list.appendTag(entry.data());
        }

        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(TAG_DATA, list);
        tag.setBoolean(TAG_MERGE, payload.merge());
        return tag;
    }

    /**
     * 从不可信线上数据反序列化同步报文，严格 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "merge"} 缺键或不是 1 号 byte（上游缺键读成 false 会误清库，见类注释第 1、2 条）；</li>
     *   <li>{@code "data"} 缺键或不是 9 号 list（上游缺键读成空列表会误清库，见类注释第 3 条）；</li>
     *   <li>任一元素不是 10 号 compound（上游会 ClassCastException，见类注释第 4 条）。</li>
     * </ul>
     *
     * <p>元素内部的键<b>不检查</b>，空 compound 也是合法元素。未知多余键忽略。
     * 本方法对畸形输入不抛异常；返回的 payload 拥有每个元素的深拷贝，且不修改入参。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<ScoreSyncPayload> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }
        // 上游 getBoolean 缺键给 false → 被当成「全量替换」而清空记分板；这里缺键或非 byte 直接拒绝
        if (NbtCompat.getTagId(payload, TAG_MERGE) != TAG_BYTE) {
            return Optional.empty();
        }
        // 上游 getTagList 缺键给空列表 + merge=false → 清空记分板后什么都不加；这里直接拒绝
        if (NbtCompat.getTagId(payload, TAG_DATA) != TAG_LIST) {
            return Optional.empty();
        }

        NBTTagList list = payload.getTagList(TAG_DATA);
        int count = list.tagCount();
        List<ScoreSyncPayload.ScoreSyncEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            // 上游 getCompoundTagAt 对非 compound 元素抛 ClassCastException；这里整包拒绝
            NBTTagCompound element = NbtCompat.getCompoundAt(list, index);
            if (element == null) {
                return Optional.empty();
            }
            // 构造器深拷贝：解码结果不与入参共享 NBT 状态
            entries.add(new ScoreSyncPayload.ScoreSyncEntry(element));
        }

        return Optional.of(ScoreSyncPayload.fromWire(entries, payload.getBoolean(TAG_MERGE)));
    }
}
