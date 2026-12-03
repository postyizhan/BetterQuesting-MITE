package com.github.postyizhan.betterquesting.network.standard;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.NBTTagCompound;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;

/**
 * {@link CheckboxClick} 的 NBT 编解码，对齐上游 {@code NetTaskCheckbox.requestClick} /
 * {@code onServer} 的线上布局（通道 {@code bq_standard:task_checkbox}）。
 *
 * <p>线上形态：{@code questIDHigh} / {@code questIDLow}（两个 4 号 long，由
 * {@link NbtUuid.UuidValueType#QUEST} 写入）加 {@code "taskID"}（3 号 int）。</p>
 *
 * <p><b>相对上游的收紧，解码时整包拒绝（与 {@link #decode} 逐条对应）：</b></p>
 * <ol>
 *   <li>{@code payload} 为 null；</li>
 *   <li>{@code questIDHigh} / {@code questIDLow} 任一缺键或不是数值：上游
 *       {@code tryReadId} 同样返回 empty 并早退（NetTaskCheckbox.java:48-53），行为一致；</li>
 *   <li>两个 id 字段不是 4 号 long：上游 1.7.10 的 {@code getLong} 对任意数值标签静默
 *       窄化；MITE 的 {@code getLong} 对非 long 标签抛 {@code ReportedException}，
 *       {@code tryReadId} 内部正是 {@code isNumeric} + {@code getLong}，直接调用会把
 *       一个 int 型 id 字段变成服务端异常。这里在读之前先要求两者都是 4 号 long；</li>
 *   <li>{@code "taskID"} 缺键：上游 {@code hasKey(..., TAG_ANY_NUMERIC) ? ... : -1}
 *       把缺键当成 {@code -1} 再早退；这里直接 empty，语义相同但不用构造假值；</li>
 *   <li>{@code "taskID"} 不是 3 号 int：上游对 byte/short/long/float/double 静默窄化；
 *       MITE 的 {@code getInteger} 对这些标签抛 {@code ReportedException}，所以这里先判
 *       {@code getTagId == 3} 再读，并且<b>不放宽</b>——真实客户端永远写 int；</li>
 *   <li>{@code "taskID"} 为负：上游 {@code taskId < 0} 早退（NetTaskCheckbox.java:51），
 *       这里返回 empty，由 {@link CheckboxClick} 构造器把「运行期早退」提前到构造期。</li>
 * </ol>
 *
 * <p>未知多余键<b>忽略</b>，由调用方校验自己用到的字段。</p>
 */
public final class CheckboxClickCodec {

    /** 上游 {@code TAG_TASK_ID}：任务下标。 */
    public static final String TAG_TASK_ID = "taskID";

    /** NBT 标签 id：int。 */
    public static final int TAG_INT = 3;

    private static final int TAG_LONG = 4;

    private CheckboxClickCodec() {
        // 静态工具类
    }

    /**
     * 序列化一次点击请求，与上游 {@code requestClick}（NetTaskCheckbox.java:38-42）逐键一致：
     * 先由 {@code UuidValueType.QUEST.writeId} 写 {@code questIDHigh} / {@code questIDLow}，
     * 再写 {@code "taskID"}。不写其他键。
     *
     * @param click 待序列化的点击请求，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code click} 为 null
     */
    public static NBTTagCompound encode(CheckboxClick click) {
        Objects.requireNonNull(click, "click");

        NBTTagCompound payload = new NBTTagCompound();
        NbtUuid.UuidValueType.QUEST.writeId(click.questId(), payload);
        payload.setInteger(TAG_TASK_ID, click.taskId());
        return payload;
    }

    /**
     * 从不可信线上数据反序列化点击请求，严格 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}（原因见类注释）：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code questIDHigh} / {@code questIDLow} 任一缺键或不是数值；</li>
     *   <li>{@code questIDHigh} / {@code questIDLow} 任一存在但不是 4 号 long
     *       （避免 MITE {@code getLong} 抛 {@code ReportedException}）；</li>
     *   <li>{@code "taskID"} 缺键、不是 3 号 int、或数值为负。</li>
     * </ul>
     *
     * <p>本方法对畸形输入不抛异常，且不修改入参。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<CheckboxClick> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }

        // MITE 的 getLong 只接受 4 号 long，其余数值标签抛 ReportedException；
        // tryReadId 内部是 isNumeric(1..6) + getLong，所以要先于它把非 long 的数值标签挡掉
        if (NbtCompat.getTagId(payload, "questIDHigh") != TAG_LONG
                || NbtCompat.getTagId(payload, "questIDLow") != TAG_LONG) {
            return Optional.empty();
        }
        Optional<UUID> questId = NbtUuid.UuidValueType.QUEST.tryReadId(payload);
        if (questId.isEmpty()) {
            return Optional.empty();
        }

        // 上游 hasKey(..., TAG_ANY_NUMERIC) ? getInteger : -1；MITE 的 getInteger 对非 int 标签抛异常，
        // 所以先判 3 号 int 再读。缺键、非 int 在这里都挡下
        if (NbtCompat.getTagId(payload, TAG_TASK_ID) != TAG_INT) {
            return Optional.empty();
        }
        int taskId = payload.getInteger(TAG_TASK_ID);
        // 上游 taskId < 0 直接 return；这里返回 empty，不构造 CheckboxClick
        if (taskId < 0) {
            return Optional.empty();
        }

        return Optional.of(new CheckboxClick(questId.get(), taskId));
    }
}
