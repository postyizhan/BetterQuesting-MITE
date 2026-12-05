package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.api.storage.INameCache;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongSupplier;
import net.minecraft.NBTTagCompound;

/**
 * 客户端的名称同步会话：重组 S2C 分片，凑齐一条完整回包后应用进名称缓存。
 *
 * <p>本类把三段既有逻辑串起来：{@link BoundedFragmentAssembler}（分片重组）、
 * {@link BoundedNbtWireCodec} + {@link NameSyncPayloadCodec}（NBT 解码）、
 * {@link NameSyncApplier}（应用）。自身不持有任何分片或 NBT 状态。</p>
 *
 * <p><b>本类不碰 NameCache 之外的任何全局状态。</b>没有集成服务器开关、没有观测钩子、
 * 不发事件、不读单例：它只写构造时注入的那个缓存实例，以及自己的 assembler。</p>
 *
 * <p><b>每次 {@link #accept} 只处理一个连接的分片。</b>一个实例对应一条客户端连接；
 * assembler 的并发传输数、预留字节数、跟踪 ID 数都有上限，超限的分片返回
 * {@link Outcome#REJECTED} 而不是被缓存起来等以后处理。</p>
 *
 * <p><b>完成判定只认 assembler。</b>分片是否凑齐由 assembler 的 {@code Result.isCompleted()}
 * 判定——它同时校验字节总和、元数据一致性与重复冲突，比「数到 fragmentCount 片」可靠。</p>
 *
 * <p><b>一次请求只接受一条完整回包。</b>接线层在登录时只发一条全量请求，服务端对一条请求
 * 只回一条完整回包。本类在应用成功后立即置 {@code completed} 并关闭 assembler：之后到达的
 * 任何分片都返回 {@link Outcome#REJECTED}，不会让第二条回包改写缓存。请求带截止时间
 * {@link #REQUEST_TIMEOUT_NANOS}：超过它（例如服务端无响应或根本没发首片）会话即过期，
 * 之后的 {@code accept} 一律拒绝，接线层在 tick 里用 {@link #isExpired()} 释放它——
 * 「没有首片的会话永不过期」不再可能。</p>
 *
 * <p>本类不在主线程与网络线程之间做切换：调用方（接线层）必须保证 {@link #accept} 与
 * 名称缓存的其他访问在同一个线程（MITE 在 tick 里排空读包队列，包处理本来就在主线程）。</p>
 */
public final class NameSyncClientSession {

    /** 一条登录请求等待完整回包的截止时间；与分片空闲超时同量级。 */
    public static final long REQUEST_TIMEOUT_NANOS = 60_000_000_000L;

    private final INameCache cache;
    private final LongSupplier nanoClock;
    private final BoundedFragmentAssembler assembler;
    private final long startedNanos;
    private final long requestTimeoutNanos;
    private final boolean fullReplyOnly;
    private boolean completed;
    private boolean expired;

    /**
     * 创建只接受全量（{@code merge == false}）回包的会话；登录时只发过一条
     * {@code NameSyncRequest.everything()}，增量回包不应被当成这次请求的答案。
     *
     * @param cache     客户端名称缓存，非 null
     * @param nanoClock 单调纳秒时钟，非 null
     * @return 严格会话
     */
    public static NameSyncClientSession forFullReply(INameCache cache, LongSupplier nanoClock) {
        return new NameSyncClientSession(cache, nanoClock, REQUEST_TIMEOUT_NANOS, true);
    }

    /**
     * 便捷构造器：时钟用 {@link System#nanoTime}。
     *
     * @param cache 客户端名称缓存，非 null
     */
    public NameSyncClientSession(INameCache cache) {
        this(cache, System::nanoTime);
    }

    /**
     * @param cache     客户端名称缓存，非 null
     * @param nanoClock 单调纳秒时钟，供 assembler 判空闲超时；非 null
     * @throws NullPointerException 任一参数为 null
     */
    public NameSyncClientSession(INameCache cache, LongSupplier nanoClock) {
        this(cache, nanoClock, REQUEST_TIMEOUT_NANOS, false);
    }

    /**
     * 测试用构造器：显式指定请求截止时间；接受任意 merge 旗标的回包。
     *
     * @param cache               客户端名称缓存，非 null
     * @param nanoClock           单调纳秒时钟，非 null
     * @param requestTimeoutNanos 从创建到请求过期的纳秒数，必须为正
     */
    NameSyncClientSession(INameCache cache, LongSupplier nanoClock, long requestTimeoutNanos) {
        this(cache, nanoClock, requestTimeoutNanos, false);
    }

    private NameSyncClientSession(
        INameCache cache,
        LongSupplier nanoClock,
        long requestTimeoutNanos,
        boolean fullReplyOnly
    ) {
        if (requestTimeoutNanos <= 0L) {
            throw new IllegalArgumentException("requestTimeoutNanos must be positive");
        }
        this.cache = Objects.requireNonNull(cache, "cache");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.assembler = new BoundedFragmentAssembler(NameSyncTransportPackets.FRAGMENT_LIMITS);
        this.startedNanos = nanoClock.getAsLong();
        this.requestTimeoutNanos = requestTimeoutNanos;
        this.fullReplyOnly = fullReplyOnly;
    }

    /**
     * 处理一个到达的 S2C 分片。
     *
     * <p>{@code fragment} 为 null、assembler 判定拒绝、或重组后的字节解不出合法回包时，
     * 返回 {@link Outcome#REJECTED}，此时尚未触碰名称缓存。只有 assembler 判定完成、且整条回包
     * 成功应用后才返回 {@link Outcome#APPLIED}。</p>
 *
     * <p><b>应用阶段的异常不在这里吞掉。</b>{@link NameSyncApplier#apply} 抛出的
     * {@link RuntimeException} 会向上传播，因为 apply 可能已经清库或写入了部分元素，
     * 返回 {@code REJECTED} 会谎称名称缓存未变；由 transport 层记录并隔离（见
     * {@code NameSyncTransportPackets} 的 receiver 包裹）。</p>
     *
     * @param fragment 到达的分片，可为 null
     * @return 本次处理结果
     */
    public Outcome accept(QuestingFragment fragment) {
        if (fragment == null) {
            return Outcome.REJECTED;
        }
        long now = nanoClock.getAsLong();
        if (completed || expired) {
            // 已完成/已关闭：直接拒绝，不读时钟、不把 completed 会话标成过期
            return Outcome.REJECTED;
        }
        if (elapsedAtLeast(now)) {
            expire();
            return Outcome.REJECTED;
        }
        long relativeNow = now - startedNanos;
        NameSyncPayload payload;
        try {
            // assembler 理论上不抛，但时间倒退会抛 IllegalArgumentException、关闭后会抛 IllegalStateException；
            // 这里守住，保证一个坏分片不会把异常带进 vanilla 的包处理流程。
            // 传相对会话起点的纳秒数：assembler 的单调检查只关心差值，回绕过的绝对时钟也不会误判倒退。
            BoundedFragmentAssembler.Result result = assembler.accept(fragment, relativeNow);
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
                assembled.get(), NameSyncTransportPackets.PAYLOAD_LIMITS);
            if (root.isEmpty()) {
                return Outcome.REJECTED;
            }
            Optional<NameSyncPayload> decoded = NameSyncPayloadCodec.decode(root.get());
            if (decoded.isEmpty()) {
                return Outcome.REJECTED;
            }
            payload = decoded.get();
            if (fullReplyOnly && payload.merge()) {
                // 登录只发过 everything()；合法的增量回包不是这次请求的答案，不能让它结束会话
                return Outcome.REJECTED;
            }
        } catch (RuntimeException failure) {
            return Outcome.REJECTED;
        }
        // 应用阶段不在这里吞异常：NameSyncApplier.apply 可能已经 clear() 或写入了部分元素，
        // 此时返回 REJECTED 会谎称「名称缓存不变」。让异常向上传播，由 transport 层记录并隔离。
        NameSyncApplier.apply(payload, cache);
        completed = true;
        // 本次请求只认这一条回包：关闭 assembler，后续分片连重组机会都没有
        closeAssembler();
        return Outcome.APPLIED;
    }

    /**
     * 请求是否已过期：超过截止时间且尚未应用成功，或已经 {@link #close()}。
     * 接线层据此在 tick 里释放会话（「没有首片的会话永不过期」的修复点）。
     */
    public boolean isExpired() {
        if (expired) {
            return true;
        }
        return !completed && elapsedAtLeast(nanoClock.getAsLong());
    }

    /**
     * 已经过的时间是否达到请求超时。用「当前 - 开始」而不是「当前 >= 开始 + 超时」，
     * 避免纳秒时钟接近 {@link Long#MAX_VALUE} 时加法溢出、把新会话立即判为过期；
     * 时钟倒退（差值为负）时按未过期处理，交给 assembler 的单调时钟检查。
     */
    private boolean elapsedAtLeast(long now) {
        long elapsed = now - startedNanos;
        return elapsed >= requestTimeoutNanos;
    }

    /** 是否已经应用过一条完整回包；之后不再接受任何分片。 */
    public boolean isCompleted() {
        return completed;
    }

    /**
     * 清理空闲超时的传输，直接转发给 assembler；已完成或已过期的会话没有可清理的状态。
     *
     * @return 被清掉的传输数
     */
    public int expireIdle() {
        if (completed || expired) {
            return 0;
        }
        long now = nanoClock.getAsLong();
        if (elapsedAtLeast(now)) {
            // 请求已截止：连 assembler 一起关掉，不再把这次传输当作可清理的空闲状态
            expire();
            return 0;
        }
        return assembler.expireIdle(now - startedNanos);
    }

    /**
     * 关闭会话：丢弃所有未完成的传输，之后不能再复用。
     */
    public void close() {
        expired = true;
        closeAssembler();
    }

    private void expire() {
        expired = true;
        closeAssembler();
    }

    private void closeAssembler() {
        // 不吞异常：调用方（接线层 closeSession / receive 的外层 try）负责隔离并记录。
        // 这里静默吞掉会让关闭失败永远不可见。
        assembler.close();
    }

    /** {@link #accept} 的处理结果。 */
    public enum Outcome {
        /** 分片已接受，但还没凑齐一条完整回包。 */
        PENDING,
        /** 一条完整回包已成功应用进名称缓存。 */
        APPLIED,
        /** 分片被拒绝（null、元数据非法、超限、解码失败等）；此时名称缓存尚未被触碰。 */
        REJECTED
    }
}
