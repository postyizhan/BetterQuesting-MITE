package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.placeholders.tasks.FactoryTaskPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.NBTTagCompound;

/**
 * 客户端的任务同步会话：重组 S2C 分片，凑齐一条完整回包后应用进任务库。
 *
 * <p>本类把三段既有逻辑串起来：{@link BoundedFragmentAssembler}（分片重组）、
 * {@link BoundedNbtWireCodec} + {@link QuestSyncPayloadCodec}（NBT 解码）、
 * {@link QuestSyncApplier}（应用）。自身不持有任何分片或 NBT 状态。</p>
 *
 * <p><b>每次 {@link #accept} 只处理一个连接的分片。</b>一个实例对应一条客户端连接；
 * assembler 的并发传输数、预留字节数、跟踪 ID 数都有上限，超限的分片返回
 * {@link Outcome#REJECTED} 而不是被缓存起来等以后处理。</p>
 *
 * <p><b>完成判定只认 assembler。</b>分片是否凑齐由 assembler 的 {@code Result.isCompleted()}
 * 判定——它同时校验字节总和、元数据一致性与重复冲突，比「数到 fragmentCount 片」可靠。</p>
 *
 * <p>本类不在主线程与网络线程之间做切换：调用方（接线层）必须保证 {@link #accept} 与
 * 任务库的其他访问在同一个线程（MITE 在 tick 里排空读包队列，包处理本来就在主线程）。</p>
 */
public final class QuestSyncClientSession {

    private final QuestDatabase database;
    private final BooleanSupplier integratedServer;
    private final LongSupplier nanoClock;
    private final BoundedFragmentAssembler assembler;
    private final Consumer<QuestSyncPayload> onAssembled;
    private final Map<UUID, Boolean> viewerCompletion = new HashMap<>();
    private final Map<UUID, Set<Integer>> syncedTasks = new HashMap<>();
    private boolean hasAppliedProgress;
    private volatile long definitionRevision;

    /**
     * 便捷构造器：时钟用 {@link System#nanoTime}。
     *
     * @param database         客户端任务库，非 null
     * @param integratedServer 是否正在运行内置服务器，非 null
     */
    public QuestSyncClientSession(QuestDatabase database, BooleanSupplier integratedServer) {
        this(database, integratedServer, System::nanoTime);
    }

    /**
     * 便捷构造器：不带观测钩子。
     *
     * @param database         客户端任务库，非 null
     * @param integratedServer 是否正在运行内置服务器（对应上游 {@code isIntegratedServerRunning}），非 null
     * @param nanoClock        单调纳秒时钟，供 assembler 判空闲超时；非 null
     * @throws NullPointerException 任一参数为 null
     */
    public QuestSyncClientSession(
        QuestDatabase database, BooleanSupplier integratedServer, LongSupplier nanoClock) {
        this(database, integratedServer, nanoClock, payload -> { });
    }

    /**
     * @param database         客户端任务库，非 null
     * @param integratedServer 是否正在运行内置服务器（对应上游 {@code isIntegratedServerRunning}），非 null
     * @param nanoClock        单调纳秒时钟，供 assembler 判空闲超时；非 null
     * @param onAssembled      观测钩子：分片重组并解码成功后、应用前调用一次；可为空实现，
     *                         不得依赖其副作用（钩子抛出的 {@link RuntimeException} 会被吞掉，
     *                         不影响应用阶段）
     * @throws NullPointerException 任一参数为 null
     */
    public QuestSyncClientSession(
        QuestDatabase database,
        BooleanSupplier integratedServer,
        LongSupplier nanoClock,
        Consumer<QuestSyncPayload> onAssembled
    ) {
        this.database = Objects.requireNonNull(database, "database");
        this.integratedServer = Objects.requireNonNull(integratedServer, "integratedServer");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.onAssembled = Objects.requireNonNull(onAssembled, "onAssembled");
        this.assembler = new BoundedFragmentAssembler(QuestSyncTransportPackets.FRAGMENT_LIMITS);
    }

    /**
     * 处理一个到达的 S2C 分片。
     *
     * <p>{@code fragment} 为 null、assembler 判定拒绝、或重组后的字节解不出合法回包时，
     * 返回 {@link Outcome#REJECTED}，此时尚未触碰任务库。只有 assembler 判定完成、且整条回包
     * 成功应用后才返回 {@link Outcome#APPLIED}。</p>
     *
     * <p><b>应用阶段的异常不在这里吞掉。</b>{@link QuestSyncApplier#apply} 抛出的
     * {@link RuntimeException} 会向上传播，因为 apply 可能已经清库或写入了部分元素，
     * 返回 {@code REJECTED} 会谎称任务库未变；由 transport 层记录并隔离（见
     * {@code QuestSyncTransportPackets} 的 receiver 包裹）。</p>
     *
     * @param fragment 到达的分片，可为 null
     * @return 本次处理结果
     */
    public Outcome accept(QuestingFragment fragment) {
        if (fragment == null) {
            return Outcome.REJECTED;
        }
        QuestSyncPayload payload;
        try {
            // assembler 理论上不抛，但时间倒退会抛 IllegalArgumentException、关闭后会抛 IllegalStateException；
            // 这里守住，保证一个坏分片不会把异常带进 vanilla 的包处理流程
            BoundedFragmentAssembler.Result result = assembler.accept(fragment, nanoClock.getAsLong());
            if (result.isRejected()) {
                return Outcome.REJECTED;
            }
            if (!result.isCompleted()) {
                return Outcome.PENDING;
            }
            Optional<byte[]> assembled = result.payload();
            if (assembled.isEmpty()) {
                return Outcome.REJECTED;
            }
            Optional<NBTTagCompound> root = BoundedNbtWireCodec.decode(
                assembled.get(), QuestSyncTransportPackets.PAYLOAD_LIMITS);
            if (root.isEmpty()) {
                return Outcome.REJECTED;
            }
            Optional<QuestSyncPayload> decoded = QuestSyncPayloadCodec.decode(root.get());
            if (decoded.isEmpty()) {
                return Outcome.REJECTED;
            }
            payload = decoded.get();
        } catch (RuntimeException failure) {
            return Outcome.REJECTED;
        }
        try {
            // 调试钩子只做观测：不得影响应用阶段，也不得把异常带进 vanilla 的包处理
            onAssembled.accept(payload);
        } catch (RuntimeException ignored) {
        }
        // 应用阶段不在这里吞异常：QuestSyncApplier.apply 可能已经 clear() 或写入了部分元素，
        // 此时返回 REJECTED 会谎称「任务库不变」。让异常向上传播，由 transport 层记录并隔离。
        boolean hadProgress;
        boolean definitionsChanged;
        synchronized (database) {
            synchronized (viewerCompletion) {
                hadProgress = hasAppliedProgress;
                hasAppliedProgress = false;
            }
            QuestSyncApplier.apply(payload, database, integratedServer.getAsBoolean());
            synchronized (viewerCompletion) {
                if (!payload.merge()) {
                    viewerCompletion.clear();
                    syncedTasks.clear();
                }
                boolean containsProgress = false;
                definitionsChanged = !payload.merge();
                for (QuestSyncEntry entry : payload.entries()) {
                    definitionsChanged |= entry.hasConfig();
                    // Applying a definition replaces its task instances and their progress.
                    if (entry.hasConfig()) syncedTasks.remove(entry.questId());
                    IQuest quest = database.get(entry.questId());
                    if (entry.hasProgress() && quest != null) {
                        containsProgress = true;
                        // A present key with no explicit marker means an older server sent progress.
                        viewerCompletion.put(entry.questId(), entry.viewerCompleted());
                        recordTaskProgress(entry, quest);
                    }
                }
                hasAppliedProgress = containsProgress || (payload.merge() && hadProgress);
            }
        }
        if (definitionsChanged) definitionRevision++;
        return Outcome.APPLIED;
    }

    private void recordTaskProgress(QuestSyncEntry entry, IQuest quest) {
        var tasks = NbtCompat.getListOrEmpty(entry.progress(), "tasks");
        for (int i = 0; i < tasks.tagCount(); i++) {
            var tag = NbtCompat.getCompoundAt(tasks, i);
            if (tag == null || !NbtCompat.isNumeric(tag, "index")) continue;
            int index = tag.getInteger("index");
            var task = quest.getTasks().getValue(index);
            if (task == null) continue;
            ResourceKey type = ResourceKey.parse(tag.getString("taskID"));
            if (task.getFactoryID().equals(type) || (FactoryTaskPlaceholder.INSTANCE.getRegistryName().equals(type)
                && NbtCompat.getTagId(tag, "orig_prog") == 10)) {
                syncedTasks.computeIfAbsent(entry.questId(), id -> new HashSet<>()).add(index);
            }
        }
    }

    /** Even an empty viewer record establishes progress for a received task slot. */
    public boolean hasTaskProgress(UUID questId, int index) {
        synchronized (viewerCompletion) {
            Set<Integer> indices = syncedTasks.get(questId);
            return hasAppliedProgress && indices != null && indices.contains(index);
        }
    }

    public long definitionRevision() {
        return definitionRevision;
    }

    /** Returns null until this connection has received progress for this quest. */
    public Boolean questCompletion(UUID questId, UUID viewer) {
        if (viewer == null || questId == null) return null;
        boolean present;
        Boolean synced;
        synchronized (viewerCompletion) {
            present = viewerCompletion.containsKey(questId);
            synced = present ? viewerCompletion.get(questId) : null;
        }
        if (!present) return null;
        if (synced != null) return synced;
        IQuest quest;
        synchronized (database) {
            quest = database.get(questId);
        }
        return quest == null ? null : quest.isComplete(viewer);
    }

    /** Returns a detached completion set for the viewer of this connection's applied progress. */
    public Set<UUID> completedQuestIds(UUID viewer) {
        if (viewer == null) {
            return Set.of();
        }
        Map<UUID, Boolean> completionSnapshot;
        QuestDatabase dbSnapshot;
        synchronized (database) {
            synchronized (viewerCompletion) {
                if (!hasAppliedProgress) {
                    return Set.of();
                }
                completionSnapshot = new HashMap<>(viewerCompletion);
            }
            dbSnapshot = database.copyForDefinitionEdit();
        }
        Set<UUID> completed = new HashSet<>();
        for (Map.Entry<UUID, IQuest> entry : dbSnapshot.entrySet()) {
            UUID id = entry.getKey();
            IQuest quest = entry.getValue();
            if (id == null || quest == null) continue;
            Boolean synced = completionSnapshot.get(id);
            if (synced != null ? synced : quest.isComplete(viewer)) {
                completed.add(id);
            }
        }
        return Set.copyOf(completed);
    }

    /**
     * 清理空闲超时的传输，直接转发给 assembler。
     *
     * @return 被清掉的传输数
     */
    public int expireIdle() {
        return assembler.expireIdle(nanoClock.getAsLong());
    }

    /**
     * 关闭会话：丢弃所有未完成的传输，之后不能再复用。
     */
    public void close() {
        assembler.close();
        synchronized (viewerCompletion) {
            viewerCompletion.clear();
            syncedTasks.clear();
            hasAppliedProgress = false;
        }
    }

    /** {@link #accept} 的处理结果。 */
    public enum Outcome {
        /** 分片已接受，但还没凑齐一条完整回包。 */
        PENDING,
        /** 一条完整回包已成功应用进任务库。 */
        APPLIED,
        /** 分片被拒绝（null、元数据非法、超限、解码失败等）；此时任务库尚未被触碰。 */
        REJECTED
    }
}
