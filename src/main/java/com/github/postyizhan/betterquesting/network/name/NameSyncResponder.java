package com.github.postyizhan.betterquesting.network.name;

import java.util.List;
import java.util.Objects;
import moddedmite.rustedironcore.network.Packet;

/**
 * 服务端的名称同步应答器：收一条 {@link NameSyncRequest}，经 {@link NameSyncSource} 取回包，
 * 再编成分片 Packet 交给 {@link Sender} 发出。
 *
 * <p>本类对齐上游 {@code NetNameSync.onServer} → {@code sendNames}
 * （NetNameSync.java:129-151、108-127）。与上游的差异：</p>
 * <ul>
 *   <li>上游在 FML 网络线程里构造 NBT；本类在调用线程里同步完成。调用方（接线层）必须保证
 *       在服务端主线程调用，因为 {@link NameSyncSource} 会读名称缓存；</li>
 *   <li>上游把失败留给网络线程静默死掉；本类的发送前失败都归结为「返回 0、什么都不发」，
 *       发送中途失败则停下来并返回已发出的包数。</li>
 * </ul>
 *
 * <p><b>没有早退条件。</b>与 quest_sync 不同，名称同步只要请求合法就<b>一定有回包</b>：
 * 全量请求得到全量回包，带筛选的请求得到增量回包（哪怕一条都查不到，也是
 * {@code merge = true} 的空回包）。所以本类不做任何业务判断，唯一的拒绝来源是
 * {@link NameSyncSource#capture} 返回 null 或抛异常。</p>
 *
 * <p><b>不解析身份、不校验权限。</b>{@code recipient} 原样交给 {@link NameSyncSource}；
 * 请求内容仍来自客户端，本类只做传输层的「取回包 → 切片 → 发出」，不做业务授权。</p>
 */
public final class NameSyncResponder {

    /** 把一个 Packet 发给某个接收方的手段，由接线层提供（本类不依赖 RIC Network）。 */
    @FunctionalInterface
    public interface Sender {
        /**
         * @param recipient 接收方
         * @param packet    要发的包
         */
        void send(Object recipient, Packet packet);
    }

    private final NameSyncSource source;
    private final Sender sender;

    /**
     * @param source 回包来源，非 null
     * @param sender 发送手段，非 null
     * @throws NullPointerException 任一参数为 null
     */
    public NameSyncResponder(NameSyncSource source, Sender sender) {
        this.source = Objects.requireNonNull(source, "source");
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    /**
     * 处理一条请求并发出回包。
     *
     * <p>以下情况返回 0 且什么都不发：{@code request} 为 null；{@link NameSyncSource#capture}
     * 抛出 {@link RuntimeException}；capture 返回 null；{@link NameSyncTransportPackets#s2c}
     * 返回空列表（编码失败或超限）。</p>
     *
     * <p><b>发送中途失败不回滚。</b>{@link Sender} 抛出 {@link RuntimeException} 时，
     * 已发出去的分片收不回来，本方法停在那里并返回已发送的包数。客户端那侧的
     * assembler 会因为永远凑不齐而超时丢弃，不会把半截回包应用进名称缓存。</p>
     *
     * @param recipient 接收方，原样交给 source
     * @param request   已通过 codec 的请求；内容仍来自客户端，不可信
     * @return 实际发出的包数（0 表示什么都没发）
     */
    public int receive(Object recipient, NameSyncRequest request) {
        if (request == null) {
            return 0;
        }
        NameSyncPayload payload;
        try {
            payload = source.capture(request, recipient);
        } catch (RuntimeException captureFailure) {
            // source 属于接线层，异常不穿透传输层：本条回包不发
            return 0;
        }
        if (payload == null) {
            return 0;
        }
        List<Packet> packets = NameSyncTransportPackets.s2c(payload);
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
