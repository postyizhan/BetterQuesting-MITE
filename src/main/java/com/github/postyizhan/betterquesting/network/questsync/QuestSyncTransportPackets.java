package com.github.postyizhan.betterquesting.network.questsync;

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
 * 任务同步（上游 {@code NetQuestSync}）的 RIC transport 层：真实频道注册与收发入口。
 *
 * <p><b>通道名。</b>上游 1.7.10 的 {@code betterquesting:quest_sync} 有 24 个字符，
 * 而 1.6.4 的 {@code Packet250CustomPayload} 接收侧只读 20 个字符的频道名，
 * 原样使用会被对端截断成另一个频道，因此这里改用两个更短的名字：
 * 请求走 {@link #C2S_CHANNEL}（{@code betterquesting:qreq}），回包走
 * {@link #S2C_CHANNEL}（{@code betterquesting:qsync}）。两个 ID 都用三参
 * {@code ResourceLocation} 构造器：它们只是逻辑标识，不是可加载资源，
 * 否则会被登记进资源校验队列并在单人模式 HUD 上持续刷红字。</p>
 *
 * <p><b>方向绑定。</b>请求只会在 C2S 频道到达，分片只会在 S2C 频道到达，
 * 每个频道只按自己方向的格式解码，所以带错方向内容的帧在到达 receiver 之前就被拒绝。</p>
 *
 * <p><b>为什么 C2S 是单包而 S2C 要分片。</b>请求只有两个旗标和一个可选的 ID 列表，
 * 很小，直接放进一个 Packet；回包携带任务配置与进度，NBT 可以远超单包 32766 字节的载荷上限，
 * 所以 {@link #s2c} 先把整条回包编成一段字节，再按 {@link #FRAGMENT_LIMITS} 切成
 * {@link QuestingFragment}，一包一片。</p>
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
public final class QuestSyncTransportPackets {
    /** 客户端发请求的频道，19 个字符。 */
    public static final ResourceLocation C2S_CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "qreq", false);
    /** 服务端回包的频道，20 个字符，正好是接收侧上限。 */
    public static final ResourceLocation S2C_CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "qsync", false);

    /** 单个请求的线上字节上限，即 custom payload 的载荷上限。 */
    public static final int MAX_REQUEST_BYTES = PacketLimits.MAX_ENVELOPE_BYTES;
    /** 一次回包（分片之前的完整 NBT）的字节上限。 */
    public static final int MAX_TRANSFER_BYTES = 8 * 1024 * 1024;
    /** 单个分片的载荷上限：一包只装一片，包体 = 分片头 + 载荷，不能超过载荷上限。 */
    public static final int MAX_FRAGMENT_BYTES =
        PacketLimits.MAX_ENVELOPE_BYTES - QuestingFragmentCodec.HEADER_BYTES;
    public static final int MAX_FRAGMENTS_PER_TRANSFER =
        (MAX_TRANSFER_BYTES + MAX_FRAGMENT_BYTES - 1) / MAX_FRAGMENT_BYTES;
    public static final int MAX_CONCURRENT_TRANSFERS = 2;
    public static final long MAX_RESERVED_BYTES = 40L * 1024L * 1024L;
    public static final int MAX_TRACKED_TRANSFER_IDS = 128;
    public static final long FRAGMENT_IDLE_TIMEOUT_NANOS = 30_000_000_000L;

    public static final FragmentAssemblyLimits FRAGMENT_LIMITS = new FragmentAssemblyLimits(
        MAX_FRAGMENT_BYTES,
        MAX_TRANSFER_BYTES,
        MAX_FRAGMENTS_PER_TRANSFER,
        MAX_CONCURRENT_TRANSFERS,
        MAX_RESERVED_BYTES,
        MAX_TRACKED_TRANSFER_IDS,
        FRAGMENT_IDLE_TIMEOUT_NANOS);
    public static final QuestingFragmentCodec FRAGMENT_CODEC =
        new QuestingFragmentCodec(FRAGMENT_LIMITS);

    /**
     * 请求 NBT 的边界：root → requestIDs 列表 → 元素 compound → 两个 long，深度正好 4。
     *
     * <p>实际起约束作用的是最后一维 {@code maxSerializedBytes}：一个 id 元素线上占 44 字节，
     * 请求基线 32 字节，所以单包最多装 743 个 id；{@code listItems} 的 8192 在这之上，
     * 是防御性上限而不是可达的边界。</p>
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
    /** 回包 NBT 的边界：要装下真实的任务配置与进度。 */
    public static final NbtLimits PAYLOAD_LIMITS = new NbtLimits(
        128,
        1_000_000L,
        16_384,
        1_000_000,
        32_767,
        1_048_576,
        65_536,
        MAX_TRANSFER_BYTES);

    private static final BoundedFragmenter FRAGMENTER = new BoundedFragmenter(FRAGMENT_LIMITS);
    private static final AtomicLong NEXT_TRANSFER_ID = new AtomicLong(1L);

    private QuestSyncTransportPackets() {
    }

    /** 服务端收到的、已通过 codec 的请求。请求内容仍来自客户端，不可信。 */
    @FunctionalInterface
    public interface RequestReceiver {
        void receive(EntityPlayer player, QuestSyncRequest request);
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
    public static Packet c2s(QuestSyncRequest request) {
        if (request == null) {
            return rejected(C2S_CHANNEL);
        }
        try {
            byte[] encoded = BoundedNbtWireCodec.encode(
                QuestSyncRequestCodec.encode(request), REQUEST_LIMITS);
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
    public static List<Packet> s2c(QuestSyncPayload payload) {
        if (payload == null) {
            return List.of();
        }
        try {
            byte[] encoded = BoundedNbtWireCodec.encode(
                QuestSyncPayloadCodec.encode(payload), PAYLOAD_LIMITS);
            if (encoded.length > MAX_TRANSFER_BYTES) {
                return List.of();
            }
            List<QuestingFragment> fragments =
                FRAGMENTER.split(NEXT_TRANSFER_ID.getAndIncrement(), encoded);
            List<Packet> packets = new ArrayList<Packet>(fragments.size());
            for (QuestingFragment fragment : fragments) {
                byte[] frame = FRAGMENT_CODEC.encode(fragment);
                if (frame.length > PacketLimits.MAX_ENVELOPE_BYTES) {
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
    public static Optional<QuestSyncRequest> extractRequest(Packet packet) {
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
        Optional<QuestSyncRequest> decoded = decodeRequest(encoded);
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

    private static Optional<QuestSyncRequest> decodeRequest(byte[] encoded) {
        try {
            Optional<NBTTagCompound> root = BoundedNbtWireCodec.decode(encoded, REQUEST_LIMITS);
            return root.flatMap(QuestSyncRequestCodec::decode);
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
            "BetterQuesting quest sync {} receiver failed; the failure was contained so it could not "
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
