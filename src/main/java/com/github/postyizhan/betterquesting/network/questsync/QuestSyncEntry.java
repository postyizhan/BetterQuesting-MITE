package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;

import java.util.Objects;
import java.util.UUID;

/**
 * 不可变值对象：任务同步回包里的一个元素（上游 {@code NetQuestSync.sendSync} 构造的
 * 每个 compound，NetQuestSync.java:103-120）：任务 ID + 两个<b>可缺省</b>的不透明
 * compound。
 *
 * <p>{@code config} 与 {@code progress} 对本层不透明：codec 不解析、不校验其中任何键，
 * 原样搬运，内容由客户端的 {@code IQuest.readFromNBT} / {@code IQuest.readProgressFromNBT}
 * 负责。两者都允许为 null，对应上游按 {@code config} / {@code progress} 请求旗标决定
 * 是否写这两个键，以及 {@code onClient} 的 {@code hasKey} 判断：缺哪个键就不动哪部分。</p>
 *
 * <p>本类<b>不</b>强制「至少带 config 或 progress 之一」：codec 的解码会拒绝两者皆缺的
 * 元素（上游对这种元素是 no-op，发送侧本不该发出），但服务端构造回包的中间过程
 * 可以持有这样的对象。</p>
 *
 * <p>不变量：{@code questId} 永不为 null；{@code config} / {@code progress} 非 null 时，
 * 紧凑构造器做 {@code copy()}，访问器也返回 {@code copy()}，调用方拿到的永远是独立副本。</p>
 *
 * <p>record 自带按 {@code config} / {@code progress} 内容比较的 {@code equals}，但
 * {@code NBTTagCompound} 可变，同一对象比较结果会随时间变化；与
 * {@code PartySyncEntry} 一致，不应依赖 {@code equals}/{@code hashCode}。</p>
 */
public record QuestSyncEntry(UUID questId, NBTTagCompound config, NBTTagCompound progress) {
    static final String VIEWER_COMPLETED = "miteViewerCompleted";

    /**
     * 紧凑构造器：拒绝 null 的 {@code questId}，并对非 null 的 compound 做深拷贝。
     *
     * @param questId  任务 ID，非 null
     * @param config   任务配置 compound，可为 null（非 null 时存副本）
     * @param progress 任务进度 compound，可为 null（非 null 时存副本）
     * @throws NullPointerException {@code questId} 为 null
     */
    public QuestSyncEntry {
        Objects.requireNonNull(questId, "questId");
        config = config == null ? null : (NBTTagCompound) config.copy();
        progress = progress == null ? null : (NBTTagCompound) progress.copy();
    }

    /**
     * @return 任务配置的深拷贝；缺省时为 null
     */
    @Override
    public NBTTagCompound config() {
        return config == null ? null : (NBTTagCompound) config.copy();
    }

    /**
     * @return 任务进度的深拷贝；缺省时为 null
     */
    @Override
    public NBTTagCompound progress() {
        return progress == null ? null : (NBTTagCompound) progress.copy();
    }

    /**
     * @return 该元素是否带任务配置
     */
    public boolean hasConfig() {
        return config != null;
    }

    /**
     * @return 该元素是否带任务进度
     */
    public boolean hasProgress() {
        return progress != null;
    }

    /** Older servers only send the viewer's individual progress records. */
    Boolean viewerCompleted() {
        return hasProgress() && NbtCompat.getTagId(progress, VIEWER_COMPLETED) == 1
            ? progress.getBoolean(VIEWER_COMPLETED) : null;
    }
}
