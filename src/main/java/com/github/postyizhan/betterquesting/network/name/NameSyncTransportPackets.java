package com.github.postyizhan.betterquesting.network.name;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmenter;
import com.github.postyizhan.betterquesting.network.fragment.FragmentAssemblyLimits;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ResourceLocation;

/**
 * 名称缓存同步（上游 {@code NetNameSync}）的 RIC transport 层：真实频道注册与收发入口。
 *
 * <p><b>通道名。</b>上游 1.7.10 的 {@code betterquesting:name_sync} 有 22 个字符，
 * 而 1.6.4 的 {@code Packet250CustomPayload} 接收侧只读 20 个字符的频道名，
 * 原样使用会被对端截断成另一个频道，因此这里改用两个更短的名字：
 * 请求走 {@link #C2S_CHANNEL}（{@code betterquesting:nreq}），回包走
 * {@link #S2C_CHANNEL}（{@code betterquesting:nname}）。两个 ID 都用三参
 * {@code ResourceLocation} 构造器：它们只是逻辑标识，不是可加载资源，
 * 否则会被登记进资源校验队列并在单人模式 HUD 上持续刷红字。</p>
 *
 * <p><b>方向绑定。</b>请求只会在 C2S 频道到达，分片只会在 S2C 频道到达，
 * 每个频道只按自己方向的格式解码，所以带错方向内容的帧在到达 receiver 之前就被拒绝。</p>
 *
 * <p><b>为什么 C2S 是单包而 S2C 要分片。</b>请求只有两个可选的字符串列表，很小，
 * 直接放进一个 Packet；回包携带名称缓存条目，人多的服务器上 NBT 可以超过单包 32766
 * 字节的载荷上限，所以 {@link #s2c} 先把整条回包编成一段字节，再按 {@link #FRAGMENT_LIMITS}
 * 切成 {@link QuestingFragment}，一包一片。</p>
 *
 * <p><b>为什么自建一套分片实例而不复用 quest_sync 的。</b>两个功能的 transferId 都由
 * 类内计数器从 1 开始单调分配。若共用计数器或 codec 实例，名称同步与任务同步的回包会
 * 拿到相邻的 transferId；而各自的 assembler 都会把作废的 transferId 记进 retired 名单，
 * 一旦接线层把两种 S2C 分片送进同一个 assembler，一个功能的 ID 就会被另一个功能的
 * 作废记录命中。各一套实例从根上避免这种 transferId 混淆。</p>
 *
 * <p><b>本类不做分片重组。</b>入站回调的签名就是 {@code (EntityPlayer, QuestingFragment)}：
 * 每个到达的分片原样交给 {@link FragmentReceiver}，{@code BoundedFragmentAssembler} 的状态
 * 由上层 wiring 按连接持有，本类不缓存、不拼接、不跨包记忆任何分片。</p>
 *
 * <p><b>apply 吞异常。</b>RIC 直接从 {@code NetServerHandler.handleCustomPayload} 调用
 * {@code Packet.apply} 且不做隔离，receiver 抛出的 {@code RuntimeException} / {@code Error}
 * 若逃出去会 unwound 进 vanilla 的包处理流程，所以这里吞掉并记一条 warn 日志。</p>
 *
 * <p>出站方法<b>从不抛异常</b>：失败一律降级（见各方法 javadoc），调用方不需要 try/catch。</p>
 */
public final class NameSyncTransportPackets {

    /** 客户端发请求的频道，19 个字符。 */
    public static final ResourceLocation C2S_CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "nreq", false);
    /** 服务端回包的频道，20 个字符，正好是接收侧上限。 */
    public static final ResourceLocation S2C_CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "nname", false);

    /** 单个请求的线上字节上限，即 custom payload 的载荷上限。 */
    public static final int MAX_REQUEST_BYTES = PacketLimits.MAX_ENVELOPE_BYTES;
    /** 一次回包（分片之前的完整 NBT）的字节上限。 */
    public static final int MAX_TRANSFER_BYTES = 2 * 1024 * 1024;
    /**
     * MITE {@code TcpConnection} 的发送队列上限：{@code sendQueueByteLength > 2097152} 时
     * 直接以 {@code disconnect.overflow} 断开（写入线程 {@code b()} 的字节码常量）。
     */
    public static final int SEND_QUEUE_LIMIT_BYTES = 2 * 1024 * 1024;
    /**
     * 单条回包允许占用的线上字节预算：队列上限减去 512 KiB 余量，留给登录快照、任务同步等在途数据。
     * 分片头也计入预算。真正的「按连接剩余预算」需要读 {@code TcpConnection} 的私有
     * {@code sendQueueByteLength}，RIC 与 MITE 都没有公开这个值；因此这里只保证一条名称回包
     * 自己不可能把空队列顶到上限，更严格的跨通道预算留待服务端统一发送调度。
     */
    public static final int MAX_REPLY_WIRE_BYTES = SEND_QUEUE_LIMIT_BYTES - 512 * 1024;
    /** 单个分片的载荷上限：一包只装一片，包体 = 分片头 + 载荷，不能超过载荷上限。 */
    public static final int MAX_FRAGMENT_BYTES =
        PacketLimits.MAX_ENVELOPE_BYTES - QuestingFragmentCodec.HEADER_BYTES;
    /** 由 {@link #MAX_TRANSFER_BYTES} 与 {@link #MAX_FRAGMENT_BYTES} 向上取整推出：65 片。 */
    public static final int MAX_FRAGMENTS_PER_TRANSFER =
        (MAX_TRANSFER_BYTES + MAX_FRAGMENT_BYTES - 1) / MAX_FRAGMENT_BYTES;
    /**
     * 客户端同一时刻允许并行重组的传输数：名称同步只占一个会话，
     * 但同一连接上可能同时有一次进行中的回包与一次刚作废的传输。
     */
    public static final int MAX_CONCURRENT_TRANSFERS = 2;
    /** 客户端同时为所有进行中的传输预留的字节上限。 */
    public static final long MAX_RESERVED_BYTES = 16L * 1024L * 1024L;
    /** 作废 / 进行中的 transferId 的跟踪上限，防止旧 ID 被无限记忆。 */
    public static final int MAX_TRACKED_TRANSFER_IDS = 128;
    /** 一个传输多久没有新分片到达就被判空闲超时丢弃。 */
    public static final long FRAGMENT_IDLE_TIMEOUT_NANOS = 30_000_000_000L;

    /** 分片重组与切片共用的边界，由上面的常量组装而成。 */
    public static final FragmentAssemblyLimits FRAGMENT_LIMITS = new FragmentAssemblyLimits(
        MAX_FRAGMENT_BYTES,
        MAX_TRANSFER_BYTES,
        MAX_FRAGMENTS_PER_TRANSFER,
        MAX_CONCURRENT_TRANSFERS,
        MAX_RESERVED_BYTES,
        MAX_TRACKED_TRANSFER_IDS,
        FRAGMENT_IDLE_TIMEOUT_NANOS);
    /** 分片帧的编码器，与 {@link #FRAGMENT_LIMITS} 绑定；入站分片也由它解码。 */
    public static final QuestingFragmentCodec FRAGMENT_CODEC =
        new QuestingFragmentCodec(FRAGMENT_LIMITS);

    /**
     * 请求 NBT 的边界：root → {@code uuids} / {@code names} 两个字符串列表 → 元素 string，
     * 深度正好 3，取 4 留一级余量。
     *
     * <p>实际起约束作用的是最后一维 {@code maxSerializedBytes}：一个 UUID 元素线上占 42 字节，
     * 空请求基线 11 字节，所以单包最多装约 779 个 UUID；{@code listItems} 的 8192 在这之上，
     * 是防御性上限而不是可达的边界。{@code maxString} 的 64 只服务请求侧：它必须装下
     * 36 字符的 UUID 文本，同时把客户端能塞进 {@code names} 的单个字符串限制在 64 字符内。
     * 回包侧的字符串上限另见 {@link #PAYLOAD_LIMITS}，不复用这个值。</p>
     */
    public static final NbtLimits REQUEST_LIMITS = new NbtLimits(
        4,
        65_536L,
        8,
        8192,
        64,
        0,
        0,
        MAX_REQUEST_BYTES);

    /**
     * 回包 NBT 的边界：root → {@code data} 列表 → 元素 compound → 三个键值，深度正好 4，
     * 取 6 留两级余量。
     *
     * <p>{@code maxListItems} 65536 对应最多 65536 个名称条目；每条目线上约 90 字节，
     * 这个数量远超 {@link #MAX_TRANSFER_BYTES} 能装下的条数，真正的边界仍是最后一维。
     * 名称条目只有 string 与 byte 两个键，不携带 byte / int 数组，所以这两维取 0。</p>
     */
    public static final NbtLimits PAYLOAD_LIMITS = new NbtLimits(
        6,
        262_144L,
        8,
        65_536,
        32_767,
        0,
        0,
        MAX_TRANSFER_BYTES);

    private static final BoundedFragmenter FRAGMENTER = new BoundedFragmenter(FRAGMENT_LIMITS);
    private static final AtomicLong NEXT_TRANSFER_ID = new AtomicLong(1L);

    private NameSyncTransportPackets() {
    }

    /** 服务端收到的、已通过 codec 的请求。请求内容仍来自客户端，不可信。 */
    @FunctionalInterface
    public interface RequestReceiver {
        void receive(EntityPlayer player, NameSyncRequest request);
    }

    /**
     * 客户端收到的一个分片。本类不重组，分片是否成序列、是否完整由上层持有的
     * assembler 判断。
     */
    @FunctionalInterface
    public interface FragmentReceiver {
        void receive(EntityPlayer player, QuestingFragment fragment);
    }

    /** 两个方向都注册空实现：合法帧被接受但不触发任何业务，畸形帧被安全拒绝。 */
    public static void register() {
        registerServer((player, request) -> { });
        registerClient((player, fragment) -> { });
    }

    /**
     * 把 C2S 频道的服务端 reader 指向 {@code receiver}。重复调用不抛异常，
     * 后注册者替换先注册者。
     */
    public static void registerServer(RequestReceiver receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerServerPacketReader(C2S_CHANNEL, buffer -> readRequest(buffer, receiver));
    }

    /**
     * 把 S2C 频道的客户端 reader 指向 {@code receiver}。重复调用不抛异常，
     * 后注册者替换先注册者。
     */
    public static void registerClient(FragmentReceiver receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerClientPacketReader(S2C_CHANNEL, buffer -> readFragment(buffer, receiver));
    }

    /**
     * 把一条请求编成单个 C2S Packet。
     *
     * <p>以下情况返回 {@link #isRejected} 的 Packet（不抛异常）：{@code request} 为 null、
     * NBT 编码失败（例如超过 {@link #REQUEST_LIMITS}）、编码结果超过 {@link #MAX_REQUEST_BYTES}。</p>
     */
    public static Packet c2s(NameSyncRequest request) {
        if (request == null) {
            return rejected(C2S_CHANNEL);
        }
        try {
            byte[] encoded = BoundedNbtWireCodec.encode(
                NameSyncRequestCodec.encode(request), REQUEST_LIMITS);
            if (encoded.length > MAX_REQUEST_BYTES) {
                return rejected(C2S_CHANNEL);
            }
            return new SyncPacket(C2S_CHANNEL, encoded, null);
        } catch (RuntimeException invalidRequest) {
            return rejected(C2S_CHANNEL);
        }
    }

    /**
     * 把一条回包编成一段字节并切片，一包一片。
     *
     * <p>transferId 由类内计数器单调递增分配（从 1 开始），同一次回包的所有分片共用。</p>
     *
     * <p>以下情况返回<b>空 List</b>（什么都不发，不抛异常）：{@code payload} 为 null、
     * NBT 编码失败（例如超过 {@link #PAYLOAD_LIMITS} 的任一维度）、编码结果超过
     * {@link #MAX_TRANSFER_BYTES}、切片结果超过 {@link #MAX_FRAGMENTS_PER_TRANSFER}、
     * 任一片编码后超过单包载荷上限。</p>
     */
    public static List<Packet> s2c(NameSyncPayload payload) {
        if (payload == null) {
            return List.of();
        }
        try {
            byte[] encoded = BoundedNbtWireCodec.encode(
                NameSyncPayloadCodec.encode(payload), PAYLOAD_LIMITS);
            if (encoded.length > MAX_TRANSFER_BYTES) {
                return List.of();
            }
            List<QuestingFragment> fragments =
                FRAGMENTER.split(NEXT_TRANSFER_ID.getAndIncrement(), encoded);
            List<Packet> packets = new ArrayList<Packet>(fragments.size());
            int wireBytes = 0;
            for (QuestingFragment fragment : fragments) {
                byte[] frame = FRAGMENT_CODEC.encode(fragment);
                if (frame.length > PacketLimits.MAX_ENVELOPE_BYTES) {
                    return List.of();
                }
                wireBytes += frame.length;
                if (wireBytes > MAX_REPLY_WIRE_BYTES) {
                    // 整条回包按线上字节（含分片头）封顶，避免一次把队列顶到 TcpConnection 上限
                    return List.of();
                }
                packets.add(new SyncPacket(S2C_CHANNEL, frame, null));
            }
            return List.copyOf(packets);
        } catch (RuntimeException invalidPayload) {
            return List.of();
        }
    }

    /** rejected 包不写任何字节、{@code apply} 是空操作。 */
    public static boolean isRejected(Packet packet) {
        return (packet instanceof SyncPacket sync) && sync.encoded.length == 0;
    }

    /**
     * 若 {@code packet} 是本类产生、携带 C2S 请求且能解回请求的 Packet，返回该请求；
     * 否则（rejected、S2C 分片、外来 Packet、null）返回 empty，且不调用外来 Packet 的任何方法。
     */
    public static Optional<NameSyncRequest> extractRequest(Packet packet) {
        if (!(packet instanceof SyncPacket sync) || sync.encoded.length == 0
            || sync.channel != C2S_CHANNEL) {
            return Optional.empty();
        }
        return decodeRequest(sync.encoded);
    }

    /**
     * 若 {@code packet} 是本类产生、携带 S2C 分片的 Packet，返回该分片；
     * 否则（rejected、C2S 请求、外来 Packet、null）返回 empty。
     */
    public static Optional<QuestingFragment> extractFragment(Packet packet) {
        if (!(packet instanceof SyncPacket sync) || sync.encoded.length == 0
            || sync.channel != S2C_CHANNEL) {
            return Optional.empty();
        }
        return FRAGMENT_CODEC.decode(sync.encoded);
    }

    private static Packet rejected(ResourceLocation channel) {
        return new SyncPacket(channel, new byte[0], null);
    }

    private static Packet readRequest(PacketByteBuf buffer, RequestReceiver receiver) {
        byte[] encoded = readBytes(buffer, MAX_REQUEST_BYTES);
        if (encoded == null) {
            return rejected(C2S_CHANNEL);
        }
        Optional<NameSyncRequest> decoded = decodeRequest(encoded);
        return decoded.<Packet>map(request -> new SyncPacket(C2S_CHANNEL, encoded, player -> {
            try {
                receiver.receive(player, request);
            } catch (RuntimeException | Error failure) {
                logReceiverFailure("request", failure);
            }
        })).orElseGet(() -> rejected(C2S_CHANNEL));
    }

    private static Packet readFragment(PacketByteBuf buffer, FragmentReceiver receiver) {
        byte[] encoded = readBytes(buffer, FRAGMENT_CODEC.maxEncodedBytes());
        if (encoded == null) {
            return rejected(S2C_CHANNEL);
        }
        Optional<QuestingFragment> decoded = FRAGMENT_CODEC.decode(encoded);
        return decoded.<Packet>map(fragment -> new SyncPacket(S2C_CHANNEL, encoded, player -> {
            try {
                receiver.receive(player, fragment);
            } catch (RuntimeException | Error failure) {
                logReceiverFailure("fragment", failure);
            }
        })).orElseGet(() -> rejected(S2C_CHANNEL));
    }

    private static Optional<NameSyncRequest> decodeRequest(byte[] encoded) {
        try {
            Optional<NBTTagCompound> root = BoundedNbtWireCodec.decode(encoded, REQUEST_LIMITS);
            return root.flatMap(NameSyncRequestCodec::decode);
        } catch (RuntimeException malformedRequest) {
            return Optional.empty();
        }
    }

    /**
     * 最多读到上限之外的一个字节，这样超长帧会被检出，而不是被截断成
     * 碰巧能解码的东西。
     */
    private static byte[] readBytes(PacketByteBuf buffer, int maxEncodedBytes) {
        try {
            DataInputStream input = buffer == null ? null : buffer.getInputStream();
            if (input == null) {
                return null;
            }
            byte[] encoded = input.readNBytes(maxEncodedBytes + 1);
            return encoded.length > maxEncodedBytes ? null : encoded;
        } catch (IOException | RuntimeException malformedInput) {
            return null;
        }
    }

    private static void logReceiverFailure(String frameKind, Throwable failure) {
        BetterQuestingMod.LOGGER.warn(
            "BetterQuesting name sync {} receiver failed; the failure was contained so it could not "
                + "unwind into vanilla packet handling", frameKind, failure);
    }

    /**
     * 本类产生的唯一 Packet 实现，三种形态：
     * <ul>
     *   <li>出站包：{@code encoded} 非空，{@code dispatch} 为 null，{@code apply} 是空操作；</li>
     *   <li>入站包：{@code encoded} 非空，{@code dispatch} 在 {@code apply} 时调用 receiver；</li>
     *   <li>rejected 包：{@code encoded} 为空且 {@code dispatch} 为 null，不写任何字节。</li>
     * </ul>
     */
    private static final class SyncPacket implements Packet {
        private final ResourceLocation channel;
        private final byte[] encoded;
        private final Consumer<EntityPlayer> dispatch;

        private SyncPacket(
            ResourceLocation channel,
            byte[] encoded,
            Consumer<EntityPlayer> dispatch
        ) {
            this.channel = channel;
            this.encoded = encoded.clone();
            this.dispatch = dispatch;
        }

        @Override
        public void write(PacketByteBuf buffer) {
            if (buffer != null && encoded.length > 0) {
                buffer.write(encoded, 0, encoded.length);
            }
        }

        @Override
        public void apply(EntityPlayer player) {
            if (dispatch != null) {
                dispatch.accept(player);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return channel;
        }
    }
}
