package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link QuestSyncPayload} 的 NBT 编解码，对齐上游 {@code NetQuestSync.sendSync} /
 * {@code onClient} 的线上布局（通道 {@code betterquesting:quest_sync}）。
 *
 * <p><b>相对上游的收紧，解码时整包拒绝（与 {@link #decode} 逐条对应）：</b></p>
 * <ol>
 *   <li>{@code "merge"} 缺键或不是 byte；</li>
 *   <li>{@code "resetCompletion"} 缺键或不是 byte；</li>
 *   <li>{@code "data"} 缺键或不是 list；</li>
 *   <li>元素不是 compound：上游把元素直接当 compound 读，本仓库在读之前先判类型；</li>
 *   <li>元素的 {@code "questIDHigh"} / {@code "questIDLow"} 任一缺键或不是 4 号 long：
 *       上游 {@code continue} 跳过该元素、其余照常应用，等于把畸形包当成<b>部分更新</b>；
 *       这里整包拒绝；</li>
 *   <li>元素的 {@code "config"} 与 {@code "progress"} 都缺：上游对这种元素是 no-op，
 *       说明发送侧本不该这样发；这里不允许。只带其一是合法的；</li>
 *   <li>元素的 {@code "config"} / {@code "progress"} 存在但不是 compound：上游
 *       {@code hasKey(..., TAG_COMPOUND)} 会把它当作「缺省」静默忽略；这里不允许；</li>
 *   <li>{@code payload} 为 null。</li>
 * </ol>
 *
 * <p>合法形态：空 {@code "data"} 列表 + {@code merge == false} 也是合法回包
 * （全量同步时任务库为空），客户端会清库。</p>
 */
public final class QuestSyncPayloadCodec {

    /** 上游 {@code TAG_QUEST_LIST}：回包元素列表。 */
    public static final String TAG_QUEST_LIST = "data";
    /** 上游 {@code TAG_QUEST_CONFIG}：元素内的任务配置 compound。 */
    public static final String TAG_QUEST_CONFIG = "config";
    /** 上游 {@code TAG_QUEST_PROGRESS}：元素内的任务进度 compound。 */
    public static final String TAG_QUEST_PROGRESS = "progress";
    /** 上游 {@code TAG_MERGE}：是否增量合并。 */
    public static final String TAG_MERGE = "merge";
    /** 上游 {@code TAG_RESET_COMPLETION}：是否要求客户端重置完成状态。 */
    public static final String TAG_RESET_COMPLETION = "resetCompletion";

    private static final String TAG_QUEST_ID_HIGH = "questIDHigh";
    private static final String TAG_QUEST_ID_LOW = "questIDLow";

    private static final int TAG_BYTE = 1;
    private static final int TAG_LONG = 4;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    private QuestSyncPayloadCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条回包，与上游 {@code sendSync} 逐键一致。
     *
     * <p>{@code "data"} 写成 NBTTagList，每个元素是新建的 compound，带
     * {@code questIDHigh} / {@code questIDLow}，以及元素自带的 {@code config} /
     * {@code progress}（缺省的不写该键）。{@code "data"}、{@code "merge"} 与
     * {@code "resetCompletion"} <b>总是写</b>，空列表也写。不写其他键。</p>
     *
     * @param payload 待序列化的回包，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code payload} 为 null
     */
    public static NBTTagCompound encode(QuestSyncPayload payload) {
        Objects.requireNonNull(payload, "payload");

        NBTTagList list = new NBTTagList();
        for (QuestSyncEntry entry : payload.entries()) {
            NBTTagCompound element = new NBTTagCompound();
            NbtUuid.UuidValueType.QUEST.writeId(entry.questId(), element);
            // config() / progress() 已返回副本（缺省为 null），直接放入，不做第二次拷贝
            if (entry.hasConfig()) {
                element.setTag(TAG_QUEST_CONFIG, entry.config());
            }
            if (entry.hasProgress()) {
                element.setTag(TAG_QUEST_PROGRESS, entry.progress());
            }
            list.appendTag(element);
        }

        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(TAG_QUEST_LIST, list);
        tag.setBoolean(TAG_MERGE, payload.merge());
        tag.setBoolean(TAG_RESET_COMPLETION, payload.resetCompletion());
        return tag;
    }

    /**
     * 从不可信线上数据反序列化回包，严格 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "merge"} 缺键或不是 1 号 byte；</li>
     *   <li>{@code "resetCompletion"} 缺键或不是 1 号 byte；</li>
     *   <li>{@code "data"} 缺键或不是 9 号 list；</li>
     *   <li>任一元素不是 compound；</li>
     *   <li>任一元素的 {@code "questIDHigh"} / {@code "questIDLow"} 任一缺键或不是 4 号 long；</li>
     *   <li>任一元素的 {@code "config"} 与 {@code "progress"} 都缺；</li>
     *   <li>任一元素的 {@code "config"} / {@code "progress"} 存在但不是 compound。</li>
     * </ul>
     *
     * <p>空 {@code "data"} 列表是合法回包：{@code merge == true} 时客户端不清库、无变更，
     * {@code merge == false} 时先清库再什么都不加。未知多余键（外层与元素内）忽略。
     * 本方法对畸形输入不抛异常；返回的 payload 拥有每个 compound 的深拷贝，且不修改入参。</p>
     *
     * <p>任务 ID 只接受 4 号 long，不像 {@code PartySyncPayloadCodec} 那样对数值标签做窄化：
     * MITE 的 {@code NBTTagCompound.getLong} 内部直接 {@code checkcast NBTTagLong}，对
     * byte/short/int/float/double 一律抛 {@code ReportedException}；{@link NbtUuid.UuidValueType#tryReadId}
     * 内部是 {@code isNumeric}(1..6) + {@code getLong}，在该平台上会抛，因此这里不能用它，
     * 必须先判 {@code getTagId == 4} 再读。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<QuestSyncPayload> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_MERGE) != TAG_BYTE) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_RESET_COMPLETION) != TAG_BYTE) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_QUEST_LIST) != TAG_LIST) {
            return Optional.empty();
        }

        NBTTagList list = payload.getTagList(TAG_QUEST_LIST);
        int count = list.tagCount();
        List<QuestSyncEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            NBTTagCompound element = NbtCompat.getCompoundAt(list, index);
            if (element == null) {
                return Optional.empty();
            }
            // MITE 的 getLong 对非 long 标签抛异常，必须在读之前把类型挡掉（见方法 javadoc）
            if (NbtCompat.getTagId(element, TAG_QUEST_ID_HIGH) != TAG_LONG
                    || NbtCompat.getTagId(element, TAG_QUEST_ID_LOW) != TAG_LONG) {
                return Optional.empty();
            }
            // config / progress 各自可缺省（对应上游 hasKey），但存在时必须是 compound，且不能都缺
            int configId = NbtCompat.getTagId(element, TAG_QUEST_CONFIG);
            int progressId = NbtCompat.getTagId(element, TAG_QUEST_PROGRESS);
            if (configId == 0 && progressId == 0) {
                return Optional.empty();
            }
            if ((configId != 0 && configId != TAG_COMPOUND)
                    || (progressId != 0 && progressId != TAG_COMPOUND)) {
                return Optional.empty();
            }

            // 深拷贝：解码结果不与入参共享 NBT 状态。类型已确认为 long / compound，读取不会抛
            entries.add(new QuestSyncEntry(
                    new UUID(element.getLong(TAG_QUEST_ID_HIGH), element.getLong(TAG_QUEST_ID_LOW)),
                    configId == 0 ? null : element.getCompoundTag(TAG_QUEST_CONFIG),
                    progressId == 0 ? null : element.getCompoundTag(TAG_QUEST_PROGRESS)));
        }

        return Optional.of(QuestSyncPayload.fromWire(
                entries, payload.getBoolean(TAG_MERGE), payload.getBoolean(TAG_RESET_COMPLETION)));
    }
}
