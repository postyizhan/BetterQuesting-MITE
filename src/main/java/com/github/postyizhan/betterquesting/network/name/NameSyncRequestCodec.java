package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link NameSyncRequest} 的 NBT 编解码，逐键对齐上游
 * {@code NetNameSync.sendRequest} / {@code onServer} 的线上布局
 * （NetNameSync.java:53-72、129-142）。
 *
 * <p><b>为什么「缺键」与「空列表」必须区分。</b>上游服务端用
 * {@code payload.hasKey(TAG_UUIDS, TAG_LIST)} 判断「给了没」（NetNameSync.java:134），
 * 数组本身是否为空不影响它；真正决定回包形态的是
 * {@code (uuids == null && names == null) ? null : new ArrayList<>()}
 * （NetNameSync.java:109）。所以缺键 = 该维度不筛选，空列表 = 显式筛选但筛不出东西，
 * 两者不能折叠。</p>
 *
 * <p><b>解码是入站闸门，严格 fail-closed。</b>本层相对上游的收紧在
 * {@link #decode} 的 javadoc 里逐条说明。</p>
 */
public final class NameSyncRequestCodec {

    /** 上游 {@code TAG_UUIDS}：可选的 UUID 筛选列表。 */
    public static final String TAG_UUIDS = "uuids";
    /** 上游 {@code TAG_NAMES}：可选的名称筛选列表。 */
    public static final String TAG_NAMES = "names";

    /** NBT 8 号：字符串。 */
    public static final int TAG_STRING = 8;
    /** NBT 9 号：列表。 */
    public static final int TAG_LIST = 9;

    private NameSyncRequestCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条客户端请求，与上游 {@code sendRequest} 逐键一致。
     *
     * <p>只有 {@link NameSyncRequest#uuidsSpecified()} 为真时才写 {@code "uuids"}
     * （每个 UUID 的 {@code toString()}），只有 {@link NameSyncRequest#namesSpecified()}
     * 为真时才写 {@code "names"}；<b>空列表也写</b>；请求全部时两个键都不写。
     * 写 {@code "names"} 时<b>与上游一样过滤空字符串</b>（NetNameSync.java:66 的
     * {@code StringUtils.isNullOrEmpty(name)}），空名称不占线上位置。
     * 不写其他键。</p>
     *
     * @param request 待序列化的请求，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code request} 为 null
     */
    public static NBTTagCompound encode(NameSyncRequest request) {
        Objects.requireNonNull(request, "request");

        NBTTagCompound payload = new NBTTagCompound();
        if (request.uuidsSpecified()) {
            NBTTagList uuidList = new NBTTagList();
            for (UUID uuid : request.uuids()) {
                uuidList.appendTag(new NBTTagString("", uuid.toString()));
            }
            payload.setTag(TAG_UUIDS, uuidList);
        }
        if (request.namesSpecified()) {
            NBTTagList nameList = new NBTTagList();
            for (String name : request.names()) {
                if (name.isEmpty()) {
                    continue;
                }
                nameList.appendTag(new NBTTagString("", name));
            }
            payload.setTag(TAG_NAMES, nameList);
        }
        return payload;
    }

    /**
     * 从不可信线上数据反序列化名称同步请求，畸形输入 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "uuids"} 存在但不是 9 号 list；</li>
     *   <li>{@code "uuids"} 任一元素不是 8 号 string，或其 {@code data} 为 null；</li>
     *   <li>{@code "uuids"} 任一元素不是合法 UUID 字符串；</li>
     *   <li>{@code "names"} 存在但不是 9 号 list；</li>
     *   <li>{@code "names"} 任一元素不是 8 号 string，或其 {@code data} 为 null。</li>
     * </ul>
     *
     * <p><b>相对上游共三处收紧，均为整包拒绝。</b></p>
     * <ol>
     *   <li><b>键存在但不是 list。</b>上游 {@code payload.hasKey(k, TAG_LIST)}
     *       （NetNameSync.java:134、143）对类型不符的键返回 false，等于当成<b>缺键</b>：
     *       该维度不筛选。这会把一个畸形的显式请求放大成更大范围的回包，所以这里拒绝。</li>
     *   <li><b>列表元素不是 string。</b>上游 {@code getTagList(k, TAG_STRING)} /
     *       {@code getStringTagAt(i)} 在元素类型不符时给出空结果，等于<b>静默丢弃</b>该值，
     *       其余照常处理；有损容忍，这里拒绝。元素值读 {@link NBTTagString#data}
     *       （MITE 单参构造器会留下 null），null 视为畸形；{@code toString()} 对 null
     *       数据会给出字面量 {@code "null"}，不能用来取值。</li>
     *   <li><b>非法 UUID 字符串。</b>上游（NetNameSync.java:137-141）：</li>
     * </ol>
     * <pre>
     * try { uuids[i] = UUID.fromString(uuidTagList.getStringTagAt(i)); }
     * catch (Exception ignored) {}
     * </pre>
     * <p>解析失败时把 {@code null} 留在数组里，随后
     * {@code NameCache.writeToNBT(users = 含 null 的列表)} 里
     * {@code !users.contains(entry.getKey())} 对 {@code null} 元素永远不匹配，等于
     * <b>静默丢弃</b>这个坏值、其余照常处理。这不是等价行为而是有损容忍：客户端
     * 拿到的回包看不出有值被丢了。本仓库选择整包拒绝，让畸形请求显式失败而不是
     * 悄悄降级成部分结果。</p>
     *
     * <p><b>不收紧的地方：解码侧的空字符串名称。</b>上游客户端请求侧会过滤
     * {@code StringUtils.isNullOrEmpty(name)}（NetNameSync.java:66，本层 {@link #encode}
     * 同样过滤），但服务端 {@code onServer} 不过滤，{@code NameCache.getUUID("")} 只是对空串做
     * {@code equalsIgnoreCase} 比较、匹配不到就返回 null。所以服务端对空名称是
     * 天然无害的，本层照上游服务端行为放行。</p>
     *
     * <p>缺键的维度 {@code *Specified == false}；键存在且为空列表的维度
     * {@code *Specified == true}、数量 0。未知多余键忽略。本方法对畸形输入不抛异常，
     * 也不修改 {@code payload}。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<NameSyncRequest> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }

        List<UUID> uuids = null;
        int uuidTagId = NbtCompat.getTagId(payload, TAG_UUIDS);
        if (uuidTagId != 0) {
            if (uuidTagId != TAG_LIST) {
                return Optional.empty();
            }
            uuids = new ArrayList<>();
            NBTTagList uuidList = payload.getTagList(TAG_UUIDS);
            int count = uuidList.tagCount();
            for (int index = 0; index < count; index++) {
                NBTBase element = uuidList.tagAt(index);
                if (element.getId() != TAG_STRING) {
                    return Optional.empty();
                }
                String value = ((NBTTagString) element).data;
                if (value == null) {
                    return Optional.empty();
                }
                try {
                    uuids.add(UUID.fromString(value));
                } catch (IllegalArgumentException invalidUuid) {
                    return Optional.empty();
                }
            }
        }

        List<String> names = null;
        int nameTagId = NbtCompat.getTagId(payload, TAG_NAMES);
        if (nameTagId != 0) {
            if (nameTagId != TAG_LIST) {
                return Optional.empty();
            }
            names = new ArrayList<>();
            NBTTagList nameList = payload.getTagList(TAG_NAMES);
            int count = nameList.tagCount();
            for (int index = 0; index < count; index++) {
                NBTBase element = nameList.tagAt(index);
                if (element.getId() != TAG_STRING) {
                    return Optional.empty();
                }
                String value = ((NBTTagString) element).data;
                if (value == null) {
                    return Optional.empty();
                }
                names.add(value);
            }
        }

        return Optional.of(new NameSyncRequest(uuids, names, uuids != null, names != null));
    }
}
