package com.github.postyizhan.betterquesting.network.questsync;

import java.util.List;
import java.util.Objects;
import moddedmite.rustedironcore.network.Packet;

/**
 * 服务端的同步应答器：收一条 {@link QuestSyncRequest}，经 {@link QuestSyncSource} 取回包，
 * 再编成分片 Packet 交给 {@link Sender} 发出。
 *
 * <p>本类对齐上游 {@code NetQuestSync.onServer} → {@code sendSync}（NetQuestSync.java:150-159、
 * 86-134）。与上游的差异：</p>
 * <ul>
 *   <li>上游在后台线程里构造 NBT；本类在调用线程里同步完成。调用方（接线层）必须保证
 *       在服务端主线程调用，因为 {@link QuestSyncSource} 会读任务库；</li>
 *   <li>上游把失败留给后台任务静默死掉；本类的发送前失败都归结为「返回 0、什么都不发」，
 *       发送中途失败则停下来并返回已发出的包数。</li>
 * </ul>
 *
 * <p><b>不解析身份、不校验权限。</b>{@code recipient} 原样交给 {@link QuestSyncSource}；
 * 请求内容仍来自客户端，本类只做「要不要发」的传输层早退判断，不做业务授权。</p>
 */
public final class QuestSyncResponder {

    /** 把一个 Packet 发给某个接收方的手段，由接线层提供（本类不依赖 RIC Network）。 */
    @FunctionalInterface
    public interface Sender {
        /**
         * @param recipient 接收方
         * @param packet    要发的包
         */
        void send(Object recipient, Packet packet);
    }

    private final QuestSyncSource source;
    private final Sender sender;

    /**
     * @param source 回包来源，非 null
     * @param sender 发送手段，非 null
     * @throws NullPointerException 任一参数为 null
     */
    public QuestSyncResponder(QuestSyncSource source, Sender sender) {
        this.source = Objects.requireNonNull(source, "source");
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    /**
     * 处理一条请求并发出回包。
     *
     * <p>以下情况返回 0 且什么都不发：{@code request} 为 null；命中上游的早退条件
     * （两项都不请求，或限定了一个空 ID 集）；{@link QuestSyncSource#capture} 返回 null；
     * {@link QuestSyncTransportPackets#s2c} 返回空列表（编码失败或超限）。</p>
     *
     * <p><b>发送中途失败不回滚。</b>{@link Sender} 抛出 {@link RuntimeException} 时，
     * 已发出去的分片收不回来，本方法停在那里并返回已发送的包数。客户端那侧的
     * assembler 会因为永远凑不齐而超时丢弃，不会把半截回包应用进任务库。</p>
     *
     * @param recipient 接收方，原样交给 source
     * @param request   已通过 codec 的请求；内容仍来自客户端，不可信
     * @return 实际发出的包数（0 表示什么都没发）
     */
    public int receive(Object recipient, QuestSyncRequest request) {
        if (request == null) {
            return 0;
        }
        if (QuestSyncMerge.sendsNothing(
                request.getConfig(), request.getProgress(), !request.requestsEverything(),
                request.requestIds().isEmpty())) {
            return 0;
        }
        QuestSyncPayload payload;
        try {
            payload = source.capture(request, recipient);
        } catch (RuntimeException captureFailure) {
            // source 属于接线层，异常不穿透传输层：本条回包不发
            return 0;
        }
        if (payload == null) {
            return 0;
        }
        List<Packet> packets = QuestSyncTransportPackets.s2c(payload);
        int sent = 0;
        for (Packet packet : packets) {
            try {
                sender.send(recipient, packet);
            } catch (RuntimeException sendFailure) {
                break;
            }
            sent++;
        }
        return sent;
    }
}
