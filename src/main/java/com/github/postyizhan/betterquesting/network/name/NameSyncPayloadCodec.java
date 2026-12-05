package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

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
 *   <li>任一元素的 {@code uuid} / {@code name} / {@code isOP} 缺键或类型不对，或
 *       {@code uuid} 不是规范 UUID 文本：上游 {@code readFromNBT}
 *       会跳过坏 uuid、对缺键取默认值，全量应用时先 {@code clear()} 再跳过，最后仍然
 *       算成功——缓存被清空成半份。这里在应用前整包校验，任一非法整包拒绝
 *       （与 {@code QuestSyncPayloadCodec} 的「先判类型再读」对齐）。{@code name}
 *       只要求是字符串、不要求非空：旧存档的 {@code NameCache} 可能存有空名，
 *       上游会原样写出，拒收会让一份正常回包整包失败；</li>
 *   <li>{@code payload} 为 null。</li>
 * </ol>
 *
 * <p><b>元素字段在解码时校验，但条目本身仍以 compound 形式搬运。</b>三键的类型与
 * UUID 合法性已由本层钉死；其余未知键忽略，条目内容由 {@code NameCache} 解释。
 * 应用侧因此不会再遇到「先 clear 再跳过坏条目」的路径。</p>
 *
 * <p>合法形态：空 {@code "data"} 列表是合法回包，{@code merge} 取决于请求是否带筛选。</p>
 */
public final class NameSyncPayloadCodec {

    /** 上游 {@code TAG_NAME_CACHE}：回包元素列表。 */
    public static final String TAG_DATA = "data";
    /** 上游 {@code TAG_MERGE}：是否增量合并。 */
    public static final String TAG_MERGE = "merge";
    /** 上游 {@code NameCache.writeToNBT} 写出的条目 UUID 文本。 */
    public static final String TAG_UUID = "uuid";
    /** 上游 {@code NameCache.writeToNBT} 写出的玩家名。 */
    public static final String TAG_NAME = "name";
    /** 上游 {@code NameCache.writeToNBT} 写出的 OP 旗标。 */
    public static final String TAG_IS_OP = "isOP";

    private static final int TAG_BYTE = 1;
    private static final int TAG_STRING = 8;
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
     *   <li>任一元素不是 10 号 compound（整包拒绝，哪怕坏元素在好元素之后）；</li>
     *   <li>任一元素的 {@code "uuid"} / {@code "name"} 缺键或不是 8 号 string，
     *       {@code "isOP"} 缺键或不是 1 号 byte；</li>
     *   <li>任一元素的 {@code "uuid"} 不是规范 UUID 文本（36 字符带连字符；
     *       Java 17 的 {@code UUID.fromString} 也接受 {@code 1-1-1-1-1} 这类缩写，这里不接受）。</li>
     * </ul>
     *
     * <p>空 {@code "data"} 列表是合法回包：{@code merge == true} 时客户端不清库、无变更，
     * {@code merge == false} 时先清库再什么都不加。未知多余键（外层与元素内）忽略。
     * 本方法对畸形输入不抛异常；返回的 payload 拥有每个条目的
     * 深拷贝，且不修改入参。</p>
     *
     * <p>字段类型必须在读取前判断：MITE 的 {@code getString} / {@code getBoolean} 对
     * 错误类型直接 checkcast 抛 {@code ReportedException}，畸形包不能靠 try/catch 兜底。</p>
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
            if (element == null || !validEntry(element)) {
                return Optional.empty();
            }
            // NameSyncEntry 构造器做深拷贝，解码结果不与入参共享 NBT 状态
            entries.add(new NameSyncEntry(element));
        }

        return Optional.of(NameSyncPayload.fromWire(entries, payload.getBoolean(TAG_MERGE)));
    }

    /**
     * 条目三键的类型与 UUID 文本规范性检查。调用前必须已确认 {@code element} 非 null。
     *
     * <p>类型先判后读，避免 MITE 的 checkcast 异常。{@code name} 允许空串（见类 javadoc）。
     * UUID 必须是规范 36 字符文本：{@link UUID#fromString} 在 Java 17 上也接受
     * {@code 1-1-1-1-1} 这类缩写，回写时 {@code toString()} 会变成另一种文本，缓存键
     * 因此与发送侧不一致；解析后再比对规范化文本即可挡住。</p>
     */
    private static boolean validEntry(NBTTagCompound element) {
        if (NbtCompat.getTagId(element, TAG_UUID) != TAG_STRING
                || NbtCompat.getTagId(element, TAG_NAME) != TAG_STRING
                || NbtCompat.getTagId(element, TAG_IS_OP) != TAG_BYTE) {
            return false;
        }
        String text = element.getString(TAG_UUID);
        UUID uuid;
        try {
            uuid = UUID.fromString(text);
        } catch (RuntimeException invalidUuid) {
            return false;
        }
        return uuid.toString().equalsIgnoreCase(text);
    }
}
