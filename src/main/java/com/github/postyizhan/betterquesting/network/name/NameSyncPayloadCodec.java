package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@link NameSyncPayload} 的 NBT 编解码，对齐上游 {@code NetNameSync.sendNames} /
 * {@code onClient} 的线上布局（通道 {@code betterquesting:name_sync}）。
 *
 * <p><b>相对上游的收紧，解码时整包拒绝（与 {@link #decode} 逐条对应）：</b></p>
 * <ol>
 *   <li>{@code "merge"} 缺键或不是 byte：上游 {@code getBoolean} 对缺键或非数值
 *       一律返回 false，会把畸形包当成「全量替换」；这里拒绝；</li>
 *   <li>{@code "data"} 缺键或不是 list：上游 {@code getTagList} 返回空列表，
 *       配合 {@code merge = false} 同样会清库；这里拒绝；</li>
 *   <li>任一元素不是 compound：上游 {@code NameCache.readFromNBT} 自己用
 *       {@code NbtCompat.getCompoundAt} 跳过非 compound 元素、其余照常应用，等于把
 *       畸形包当成<b>部分更新</b>；本层决定不让畸形包进入缓存，整包拒绝；</li>
 *   <li>{@code payload} 为 null。</li>
 * </ol>
 *
 * <p><b>元素内部键名不检查。</b>条目对本层不透明：{@code uuid} / {@code name} /
 * {@code isOP} 三个键是否存在、类型是否正确，都由客户端 {@code NameCache.readFromNBT}
 * 负责（它会跳过坏 uuid、对缺键取默认值）。本层只保证每个元素是 compound。</p>
 *
 * <p>合法形态：空 {@code "data"} 列表是合法回包，{@code merge} 取决于请求是否带筛选。</p>
 */
public final class NameSyncPayloadCodec {

    /** 上游 {@code TAG_NAME_CACHE}：回包元素列表。 */
    public static final String TAG_DATA = "data";
    /** 上游 {@code TAG_MERGE}：是否增量合并。 */
    public static final String TAG_MERGE = "merge";

    private static final int TAG_BYTE = 1;
    private static final int TAG_LIST = 9;

    private NameSyncPayloadCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条回包，与上游 {@code sendNames} 逐键一致。
     *
     * <p>{@code "data"} 写成 NBTTagList，每个元素是 {@code entry.copy()} 得到的
     * 新 compound。{@code "data"} 与 {@code "merge"} <b>总是写</b>，空列表也写。
     * 不写其他键。</p>
     *
     * @param payload 待序列化的回包，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code payload} 为 null
     */
    public static NBTTagCompound encode(NameSyncPayload payload) {
        Objects.requireNonNull(payload, "payload");

        NBTTagList list = new NBTTagList();
        for (NameSyncEntry entry : payload.entries()) {
            // entry() 已返回副本，直接放入，不做第二次拷贝
            list.appendTag(entry.entry());
        }

        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(TAG_DATA, list);
        tag.setBoolean(TAG_MERGE, payload.merge());
        return tag;
    }

    /**
     * 从不可信线上数据反序列化回包，严格 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "merge"} 缺键或不是 1 号 byte；</li>
     *   <li>{@code "data"} 缺键或不是 9 号 list；</li>
     *   <li>任一元素不是 10 号 compound（整包拒绝，哪怕坏元素在好元素之后）。</li>
     * </ul>
     *
     * <p>空 {@code "data"} 列表是合法回包：{@code merge == true} 时客户端不清库、无变更，
     * {@code merge == false} 时先清库再什么都不加。元素内部的键不检查（见类 javadoc）：
     * 空 compound、内层类型不对（如 {@code "uuid"} 是 int）的元素都照常接受，由
     * {@code NameCache.readFromNBT} 处理。未知多余键忽略。本方法对畸形输入不抛异常；
     * 返回的 payload 拥有每个条目的
     * 深拷贝，且不修改入参。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<NameSyncPayload> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_MERGE) != TAG_BYTE) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_DATA) != TAG_LIST) {
            return Optional.empty();
        }

        NBTTagList list = payload.getTagList(TAG_DATA);
        int count = list.tagCount();
        List<NameSyncEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            NBTTagCompound element = NbtCompat.getCompoundAt(list, index);
            if (element == null) {
                return Optional.empty();
            }
            // NameSyncEntry 构造器做深拷贝，解码结果不与入参共享 NBT 状态
            entries.add(new NameSyncEntry(element));
        }

        return Optional.of(NameSyncPayload.fromWire(entries, payload.getBoolean(TAG_MERGE)));
    }
}
