package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.storage.INameCache;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.name.NameCacheNameSyncSource;
import com.github.postyizhan.betterquesting.network.name.NameSyncClientSession;
import com.github.postyizhan.betterquesting.network.name.NameSyncEntry;
import com.github.postyizhan.betterquesting.network.name.NameSyncPayload;
import com.github.postyizhan.betterquesting.network.name.NameSyncPayloadCodec;
import com.github.postyizhan.betterquesting.network.name.NameSyncRequest;
import com.github.postyizhan.betterquesting.network.name.NameSyncResponder;
import com.github.postyizhan.betterquesting.network.name.NameSyncTransportPackets;
import com.github.postyizhan.betterquesting.platform.fml.mixin.client.NetClientHandlerLoginSyncMixin;
import com.github.postyizhan.betterquesting.storage.NameCache;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 客户端名称同步接线的单元测试：全部走包级构造器注入，不加载 Minecraft。
 *
 * <p>分片一律由服务端 {@link NameSyncResponder} + {@link NameCacheNameSyncSource} 对一条独立的
 * {@link NameCache} 真实生成，再经 {@code NameSyncTransportPackets.extractFragment} 取出，
 * 而不是手工拼 NBT。</p>
 *
 * <p>会话缓存由 {@link NameSyncClientWiring.SessionCacheFactory} 创建，测试通过
 * {@code wiring.currentCache()} 拿到被应用的实例；生产实例永远不碰
 * {@link NameCache#INSTANCE}（单机存档的服务端缓存）。</p>
 */
class NameSyncClientWiringTest {
    private static final Object RECIPIENT = new Object();
    /** 生产 S2C 频道 key（与 {@code NameSyncTransportPackets.S2C_CHANNEL} 一致）。 */
    private static final String S2C_KEY = "betterquesting:nname";
    private static final String WIRING_OWNER =
        "com/github/postyizhan/betterquesting/platform/fml/client/NameSyncClientWiring";
    private static final String MIXIN_OWNER =
        "com/github/postyizhan/betterquesting/platform/fml/mixin/client/"
            + "NetClientHandlerLoginSyncMixin";
    private static final String INJECT_DESCRIPTOR =
        "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String AT_DESCRIPTOR = "Lorg/spongepowered/asm/mixin/injection/At;";

    /** 1. 专服登录：恰好发 1 个 C2S 包，解回后是一条不带筛选的全量请求。 */
    @Test
    void dedicatedLoginSendsExactlyOneFullRequest() {
        List<Packet> sent = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, sent::add);

        wiring.login();

        assertEquals(1, sent.size());
        NameSyncRequest request = NameSyncTransportPackets.extractRequest(sent.get(0)).orElse(null);
        assertNotNull(request, "发出的包应当能解回一条 C2S 请求");
        assertTrue(request.requestsEverything());
        assertFalse(request.uuidsSpecified());
        assertFalse(request.namesSpecified());
        assertTrue(request.uuids().isEmpty());
        assertTrue(request.names().isEmpty());
    }

    /** 2. 单人登录：不建缓存、不发包、不建会话，随后送来的合法分片也不改变任何缓存。 */
    @Test
    void integratedServerLoginSendsNothingAndBuildsNoSession() {
        AtomicInteger caches = new AtomicInteger();
        List<Packet> sent = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            () -> {
                caches.incrementAndGet();
                return new NameCache();
            },
            () -> true, System::nanoTime, sent::add);
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(12L, 1200L), "ServerOnly", false);

        wiring.login();
        wiring.receive(null, fragmentsOf(serverCache, NameSyncRequest.everything()).get(0));

        assertTrue(sent.isEmpty());
        assertEquals(0, caches.get(), "单人下不应创建会话缓存");
        assertNull(wiring.currentCache());
    }

    /** 3. 服务端回包写进会话缓存，不是 NameCache.INSTANCE；合并旗标与 OP 字段都保留。 */
    @Test
    void receiveAppliesResponderFragmentIntoSessionCache() {
        UUID idA = new UUID(11L, 1100L);
        UUID idB = new UUID(12L, 1200L);
        NameCache serverCache = new NameCache();
        serverCache.updateName(idA, "Alpha", false);
        serverCache.updateName(idB, "Bravo", true);
        int integratedBefore = NameCache.INSTANCE.size();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { });

        wiring.login();
        INameCache sessionCache = wiring.currentCache();
        assertNotNull(sessionCache, "专服登录必须为这条连接建一份会话缓存");
        assertNotSame(NameCache.INSTANCE, sessionCache, "会话缓存不能是单机存档用的单例");
        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
            wiring.receive(null, fragment);
        }

        assertEquals(2, sessionCache.size());
        assertEquals("Alpha", sessionCache.getName(idA));
        assertEquals("Bravo", sessionCache.getName(idB));
        assertTrue(sessionCache.isOP(idB));
        assertFalse(sessionCache.isOP(idA));
        assertEquals(integratedBefore, NameCache.INSTANCE.size(),
            "远程回包不得写进 NameCache.INSTANCE");
    }

    /** 4. 关闭会话：会话缓存引用被释放；之后再送分片不抛异常、缓存不变；重复关闭无害。 */
    @Test
    void receiveAfterTerminalIsIgnored() {
        List<NameSyncClientSession> created = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { },
            (cache, clock) -> {
                NameSyncClientSession session = new NameSyncClientSession(cache, clock);
                created.add(session);
                return session;
            });
        wiring.login();
        NameSyncClientSession live = created.get(0);
        INameCache sessionCache = wiring.currentCache();
        assertNotNull(sessionCache);
        // 对照：关闭前多片回包的第一片是合法的，只 PENDING、不动缓存
        QuestingFragment first = largeTransfer().get(0);
        assertEquals(NameSyncClientSession.Outcome.PENDING, live.accept(first),
            "关闭前该分片应当被接受，否则后面的 REJECTED 不能归因于关闭");
        wiring.closeSession();
        wiring.closeSession();

        assertNull(wiring.currentSession(), "关闭会话必须释放接收会话");
        assertNull(wiring.currentCache(), "断开后必须释放会话缓存引用");
        // 已关闭的会话把一切分片收敛成 REJECTED（NameSyncClientSession.accept 的既有语义）
        assertEquals(NameSyncClientSession.Outcome.REJECTED, live.accept(first),
            "关闭会话必须关闭当前会话");
        // 经接线送进来的是一份 merge=false 的全量回包：若会话没关，它会先清库
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(12L, 1200L), "ServerOnly", false);
        assertDoesNotThrow(() -> wiring.receive(
            null, fragmentsOf(serverCache, NameSyncRequest.everything()).get(0)));
        assertEquals(0, sessionCache.size(), "被释放的会话缓存不得再被写入");
    }

    /** 5. sender 抛异常：不逃出 login，也不留下无人请求的会话或缓存；迟到回包不写任何缓存。 */
    @Test
    void senderFailureDoesNotEscapeLoginAndLeavesNoSession() {
        List<NameCache> created = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            () -> {
                NameCache cache = new NameCache();
                created.add(cache);
                return cache;
            },
            () -> false, System::nanoTime, packet -> {
                throw new IllegalStateException("send failed");
            });

        assertDoesNotThrow(wiring::login);

        assertNull(wiring.currentSession());
        assertNull(wiring.currentCache());
        // 若会话仍存在，这份 merge=false 的回包会先清库
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(12L, 1200L), "ServerOnly", false);
        wiring.receive(null, fragmentsOf(serverCache, NameSyncRequest.everything()).get(0));
        assertNull(wiring.currentSession());
        assertNull(wiring.currentCache());
        for (NameCache cache : created) {
            assertEquals(0, cache.size(), "发送失败后迟到回包不得写入任何会话缓存");
        }
    }

    /** 6. receive 在应用阶段抛异常：被吞掉并关会话，不逃进包处理；后续分片不得再写缓存。 */
    @Test
    void applyFailureIsContained() {
        NameCache delegate = new NameCache();
        AtomicInteger reads = new AtomicInteger();
        INameCache hostile = new INameCache() {
            @Override
            public NBTTagList writeToNBT(NBTTagList nbt, List<UUID> users) {
                return delegate.writeToNBT(nbt, users);
            }

            @Override
            public void readFromNBT(NBTTagList nbt, boolean merge) {
                if (reads.getAndIncrement() == 0) {
                    throw new IllegalStateException("cache refused to replace");
                }
                delegate.readFromNBT(nbt, merge);
            }

            @Override
            public boolean updateName(UUID uuid, String name, boolean operator) {
                return delegate.updateName(uuid, name, operator);
            }

            @Override
            public String getName(UUID uuid) {
                return delegate.getName(uuid);
            }

            @Override
            public UUID getUUID(String name) {
                return delegate.getUUID(name);
            }

            @Override
            public List<String> getAllNames() {
                return delegate.getAllNames();
            }

            @Override
            public boolean isOP(UUID uuid) {
                return delegate.isOP(uuid);
            }

            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public void reset() {
                delegate.reset();
            }
        };
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(12L, 1200L), "ServerOnly", false);
        QuestingFragment fragment = fragmentsOf(serverCache, NameSyncRequest.everything()).get(0);
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            () -> hostile, () -> false, System::nanoTime, packet -> { });
        wiring.login();

        assertDoesNotThrow(() -> wiring.receive(null, fragment));
        // 换一条全新的回包（新的 transferId）：若会话没关，它会被应用，readFromNBT 第二次就会写入 delegate
        NameCache serverCache2 = new NameCache();
        serverCache2.updateName(new UUID(13L, 1300L), "Second", false);
        QuestingFragment second = fragmentsOf(serverCache2, NameSyncRequest.everything()).get(0);
        assertDoesNotThrow(() -> wiring.receive(null, second));
        assertEquals(1, reads.get(), "apply 失败后只应尝试应用一次");
        assertEquals(0, delegate.size(), "apply 失败后会话必须关闭，后续分片不得再写缓存");
        assertNull(wiring.currentSession());
        assertNull(wiring.currentCache());
    }

    /** 调试日志的三个观测点按顺序各记一行。fixture 是两条名称的回包，只有一片。 */
    @Test
    void debugLogRecordsTheObservationPoints() {
        List<Packet> sent = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, sent::add,
            NameSyncClientSession::new, logs::add);
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
        serverCache.updateName(new UUID(12L, 1200L), "Bravo", false);

        wiring.login();
        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
            wiring.receive(null, fragment);
        }

        assertEquals(3, logs.size(), logs.toString());
        assertTrue(logs.get(0).contains("sent login request"), logs.get(0));
        assertTrue(logs.get(1).contains("received fragment"), logs.get(1));
        assertTrue(logs.get(2).contains("applied"), logs.get(2));
        assertTrue(logs.get(2).contains("holds 2"), logs.get(2));
    }

    /** 7. 应用完整回包后释放会话与缓存引用，缓存先交给交付出口；迟到回包不得改写它。 */
    @Test
    void appliedReplyReleasesSessionAndCacheAfterDelivery() {
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
        List<INameCache> delivered = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY, NameSyncDebug::info, suppressed -> { },
            delivered::add);

        wiring.login();
        INameCache sessionCache = wiring.currentCache();
        assertNotNull(sessionCache);
        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
            wiring.receive(null, fragment);
        }

        assertNull(wiring.currentSession(), "应用成功后必须释放接收会话");
        assertNull(wiring.currentCache(), "应用成功后必须释放本次请求持有的缓存引用");
        assertEquals(1, delivered.size(), "应用成功必须把缓存交付给消费方");
        assertSame(sessionCache, delivered.get(0));
        assertEquals(1, sessionCache.size());

        NameCache second = new NameCache();
        second.updateName(new UUID(12L, 1200L), "Bravo", false);
        assertDoesNotThrow(() -> wiring.receive(
            null, fragmentsOf(second, NameSyncRequest.everything()).get(0)));
        assertEquals(1, sessionCache.size(), "迟到回包不得改写已交付的缓存");
        assertEquals("Alpha", sessionCache.getName(new UUID(11L, 1100L)));
        assertNull(sessionCache.getUUID("Bravo"));
        assertEquals(1, delivered.size(), "迟到回包不得再次交付");
    }

    /** 8. 请求在截止时间内没收到任何分片：tick 释放会话与缓存引用。 */
    @Test
    void tickReleasesSessionAfterRequestDeadline() {
        long[] clock = {1_000L};
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, () -> clock[0], packet -> { });

        wiring.login();
        assertNotNull(wiring.currentSession());
        assertNotNull(wiring.currentCache());
        clock[0] += NameSyncClientSession.REQUEST_TIMEOUT_NANOS;
        for (int tick = 0; tick < 20; tick++) {
            wiring.tick(clock[0]);
        }

        assertNull(wiring.currentSession(), "超过请求截止时间必须释放会话");
        assertNull(wiring.currentCache(), "超时未同步的缓存一并丢弃");
        // 迟到的分片落在空会话上：不抛、不建缓存
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(12L, 1200L), "Late", false);
        assertDoesNotThrow(() -> wiring.receive(
            null, fragmentsOf(serverCache, NameSyncRequest.everything()).get(0)));
        assertNull(wiring.currentCache());
    }

    /**
     * 9. 登录只发过全量请求：merge=true 的增量回包即使合法也不能结束接收，
     *    缓存保持为空；随后到达的全量回包才被应用。
     */
    @Test
    void incrementalReplyIsRejectedWhileWaitingForTheFullReply() {
        NameCache serverCache = new NameCache();
        UUID idA = new UUID(11L, 1100L);
        serverCache.updateName(idA, "Alpha", false);
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { });

        wiring.login();
        INameCache sessionCache = wiring.currentCache();
        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.byIds(List.of(idA)))) {
            wiring.receive(null, fragment);
        }

        assertEquals(0, sessionCache.size(), "增量回包不是这次请求的答案");
        assertNotNull(wiring.currentSession(), "拒绝增量回包后仍应等待全量回包");

        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
            wiring.receive(null, fragment);
        }
        assertEquals(1, sessionCache.size());
        assertEquals("Alpha", sessionCache.getName(idA));
        assertNull(wiring.currentSession());
    }

    /**
     * 10. 成功日志抛异常：缓存必须已经交付给消费方、内容完整，不得落入应用失败分支。
     */
    @Test
    void successLogFailureDoesNotDiscardTheAppliedCache() {
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
        List<INameCache> delivered = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY,
            message -> {
                if (message.contains("applied")) {
                    throw new IllegalStateException("logger failed");
                }
            },
            suppressed -> { },
            delivered::add);

        wiring.login();
        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
            assertDoesNotThrow(() -> wiring.receive(null, fragment));
        }

        assertEquals(1, delivered.size(), "成功日志失败不得丢弃已同步的缓存");
        INameCache cache = delivered.get(0);
        assertEquals(1, cache.size());
        assertEquals("Alpha", cache.getName(new UUID(11L, 1100L)));
        assertNull(wiring.currentSession());
        assertNull(wiring.currentCache(), "成功日志失败也不得留下缓存引用");
    }

    /**
     * 10b. 交付出口抛异常：不逃出 receive，会话与缓存引用仍然释放，应用结果照常记录。
     */
    @Test
    void deliveryFailureIsContainedAndReferencesAreStillReleased() {
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
        List<String> logs = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY, logs::add, suppressed -> { },
            applied -> {
                throw new IllegalStateException("sink failed");
            });

        wiring.login();
        for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
            assertDoesNotThrow(() -> wiring.receive(null, fragment));
        }

        assertNull(wiring.currentSession(), "交付失败不得留下接收会话");
        assertNull(wiring.currentCache(), "交付失败不得留下缓存引用");
        assertTrue(logs.get(logs.size() - 1).contains("holds 1"), logs.toString());
    }

    /**
     * 8b. 同一轮维护内跨过截止时间：isExpired 在截止前取样、expireIdle 在截止时取样，
     *     本轮就必须释放会话，不等下一轮 20 tick 检查。
     */
    @Test
    void tickReleasesSessionWhenTheDeadlineIsCrossedDuringMaintenance() {
        long start = 1_000L;
        long deadline = start + NameSyncClientSession.REQUEST_TIMEOUT_NANOS;
        int[] calls = {0};
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false,
            () -> {
                calls[0]++;
                // 第 1 次是构造会话；第 2/3 次（isExpired / expireIdle）在截止前；之后在截止时
                return calls[0] <= 3 ? start : deadline;
            },
            packet -> { });

        wiring.login();
        for (int tick = 0; tick < 20; tick++) {
            wiring.tick(0L);
        }

        assertNull(wiring.currentSession(), "同一轮维护内跨过截止时间必须立即释放会话");
        assertNull(wiring.currentCache());
    }

    /** 11. 截止时到达首片：accept 拒绝后接线立即释放会话，不等 tick。 */
    @Test
    void rejectedFragmentAtTheDeadlineReleasesTheSessionImmediately() {
        long[] clock = {1_000L};
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, () -> clock[0], packet -> { });
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);

        wiring.login();
        clock[0] += NameSyncClientSession.REQUEST_TIMEOUT_NANOS;
        wiring.receive(null, fragmentsOf(serverCache, NameSyncRequest.everything()).get(0));

        assertNull(wiring.currentSession(), "截止时的分片被拒后必须立即释放会话");
        assertNull(wiring.currentCache());
    }

    /** 12. 拒绝日志限频：一窗口只报 4 条，其余汇总到下一次报告。 */
    @Test
    void rejectionLogsAreRateLimitedAndCarrySuppressedCount() {
        long[] clock = {1_000L};
        List<Long> reports = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, () -> clock[0], packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY, message -> { }, reports::add);
        wiring.login();

        for (int index = 0; index < 10; index++) {
            wiring.receive(null, null);
        }
        assertEquals(4, reports.size(), "一窗口最多报告 4 条拒绝日志");

        clock[0] += 61_000_000_000L;
        wiring.receive(null, null);
        assertEquals(5, reports.size());
        assertEquals(6L, reports.get(4), "下一次报告必须携带被抑制的 6 条");
    }

    /** 13. 调试日志限频：逐片刷分片时只放行配额内的行，并汇总被抑制的条数。 */
    @Test
    void debugLinesAreRateLimitedAndSummarised() {
        long[] clock = {1_000L};
        List<String> logs = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, () -> clock[0], packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY, logs::add, suppressed -> { });
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
        QuestingFragment fragment =
            fragmentsOf(serverCache, NameSyncRequest.everything()).get(0);

        wiring.login();
        for (int index = 0; index < 25; index++) {
            wiring.receive(null, fragment);
        }
        long fragmentLines = logs.stream().filter(line -> line.contains("received fragment")).count();
        assertEquals(20L, fragmentLines, "一窗口最多 20 条分片调试日志");

        clock[0] += 61_000_000_000L;
        wiring.receive(null, fragment);
        assertTrue(logs.get(logs.size() - 1).contains("5 similar lines suppressed"),
            logs.get(logs.size() - 1));
    }

    /** 14. 日志出口写失败：已消费的配额与被抑制条数必须归还，下一次报告不能丢数。 */
    @Test
    void failedLogWritesGiveTheSuppressedCountBack() {
        long[] clock = {1_000L};
        List<String> logs = new ArrayList<>();
        boolean[] failNextSummary = {true};
        NameSyncClientWiring debugWiring = new NameSyncClientWiring(
            NameCache::new, () -> false, () -> clock[0], packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY,
            message -> {
                if (failNextSummary[0] && message.contains("similar lines suppressed")) {
                    failNextSummary[0] = false;
                    throw new IllegalStateException("debug log failed");
                }
                logs.add(message);
            }, suppressed -> { });
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
        QuestingFragment fragment =
            fragmentsOf(serverCache, NameSyncRequest.everything()).get(0);
        debugWiring.login();
        for (int index = 0; index < 25; index++) {
            debugWiring.receive(null, fragment);
        }
        clock[0] += 61_000_000_000L;
        debugWiring.receive(null, fragment);
        debugWiring.receive(null, fragment);
        assertTrue(logs.get(logs.size() - 1).contains("6 similar lines suppressed"),
            logs.get(logs.size() - 1));

        long[] rejectionClock = {1_000L};
        List<Long> reports = new ArrayList<>();
        boolean[] failNextReport = {true};
        NameSyncClientWiring rejectionWiring = new NameSyncClientWiring(
            NameCache::new, () -> false, () -> rejectionClock[0], packet -> { },
            NameSyncClientWiring.DEFAULT_SESSION_FACTORY, message -> { }, suppressed -> {
                if (failNextReport[0] && suppressed > 0L) {
                    failNextReport[0] = false;
                    throw new IllegalStateException("warn failed");
                }
                reports.add(suppressed);
            });
        rejectionWiring.login();
        for (int index = 0; index < 10; index++) {
            rejectionWiring.receive(null, null);
        }
        assertEquals(4, reports.size());
        rejectionClock[0] += 61_000_000_000L;
        rejectionWiring.receive(null, null);
        assertEquals(4, reports.size(), "写失败的汇总不能算作已报告");
        // 第 11 条到期分片已在 REJECTED 分支释放了会话；重新登录拿一条新会话再触发报告
        rejectionWiring.login();
        rejectionWiring.receive(null, null);
        assertEquals(5, reports.size());
        assertEquals(7L, reports.get(4), "写失败的那条汇总必须带回下一次报告");
    }

    /**
     * 15. 断线走 mixin 终止钩子调用的静态入口：释放会话与缓存；重连新建会话与缓存并应用新回包。
     *
     * <p>{@code NetClientHandlerLoginSyncMixin} 需要真实 {@code NetClientHandler} 才能应用，
     * 单测加载不到；这里调用的是它注入点真正调用的
     * {@code NameSyncClientWiring.onLogin/onTerminal}，只把这两个入口指向注入实例。</p>
     */
    @Test
    void terminalHookReleasesReferencesAndReconnectReplacesTheSession() {
        List<Packet> sent = new ArrayList<>();
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, sent::add);
        NameSyncClientWiring previous = NameSyncClientWiring.swapEntryPointForTest(wiring);
        try {
            // mixin 在 handleLogin 之后调用的登录入口
            NameSyncClientWiring.onLogin();
            NameSyncClientSession first = wiring.currentSession();
            INameCache firstCache = wiring.currentCache();
            assertNotNull(first, "登录入口必须建会话");
            assertNotNull(firstCache, "登录入口必须建会话缓存");
            assertEquals(1, sent.size());

            // mixin 在各断线注入点调用的终止入口
            NameSyncClientWiring.onTerminal();
            assertNull(wiring.currentSession(), "终止钩子必须释放会话引用");
            assertNull(wiring.currentCache(), "终止钩子必须丢弃会话缓存");
            assertTrue(first.isExpired(), "旧会话必须被关闭");
            // 一次断线可能命中多个注入点：重复触发必须无害
            NameSyncClientWiring.onTerminal();

            NameSyncClientWiring.onLogin();
            NameSyncClientSession second = wiring.currentSession();
            INameCache secondCache = wiring.currentCache();
            assertNotNull(second, "重连必须新建会话");
            assertNotSame(first, second, "重连必须新建会话");
            assertNotSame(firstCache, secondCache, "重连必须新建缓存");
            assertEquals(2, sent.size(), "重连必须重新发全量请求");

            NameCache serverCache = new NameCache();
            serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
            for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
                wiring.receive(null, fragment);
            }
            assertEquals(1, secondCache.size(), "重连后的新回包仍应正常应用");
            assertEquals("Alpha", secondCache.getName(new UUID(11L, 1100L)));
            assertNull(wiring.currentSession());
            assertNull(wiring.currentCache(), "重连后的成功交付同样释放缓存引用");
        } finally {
            NameSyncClientWiring.swapEntryPointForTest(previous);
        }
    }

    /**
     * 16. 检查 mixin 登录与终止注入点的编译产物。FishModLoader 3.4.2 的
     * {@code @Inject} 与 {@code @At} 都采用 RUNTIME retention。ASM 同时读取注解及方法调用。
     */
    @Test
    void theMixinInjectsTheLifecycleHooksIntoTheExpectedVanillaMethods() throws IOException {
        MixinBytecode bytecode = readMixinBytecode();

        Map<String, String[]> expected = new LinkedHashMap<>();
        expected.put("betterquesting$onLogin",
            new String[] {"handleLogin(Lnet/minecraft/Packet1Login;)V", "RETURN"});
        expected.put("betterquesting$onQuit",
            new String[] {"quitWithPacket(Lnet/minecraft/Packet;)V", "HEAD"});
        expected.put("betterquesting$onKick",
            new String[] {"handleKickDisconnect(Lnet/minecraft/Packet255KickDisconnect;)V", "HEAD"});
        expected.put("betterquesting$onNetworkError",
            new String[] {"handleErrorMessage(Ljava/lang/String;[Ljava/lang/Object;)V", "HEAD"});
        expected.put("betterquesting$onDisconnect", new String[] {"disconnect()V", "HEAD"});
        expected.put("betterquesting$onCleanup", new String[] {"cleanup()V", "HEAD"});

        assertEquals(expected.keySet(), bytecode.injections().keySet(),
            "编译产物里的 @Inject 注入方法集合必须恰好是这六个");
        for (Map.Entry<String, String[]> entry : expected.entrySet()) {
            String hook = entry.getKey();
            Injection annotation = bytecode.injections().get(hook);
            assertEquals(List.of(entry.getValue()[0]), annotation.methods(), hook + " 的注入目标");
            assertEquals(-1, annotation.require(), hook + " 的 @Inject.require 必须沿用 Mixin 配置");
            assertEquals(1, annotation.points().size(), hook + " 必须有一个 @At");
            InjectionPoint point = annotation.points().get(0);
            assertEquals(entry.getValue()[1], point.value(), hook + " 的 @At.value");
            assertEquals(-1, point.ordinal(), hook + " 的 @At.ordinal 必须匹配所有位置");
        }

        // 注入点调了谁：登录入口直连 onLogin()，五个断线注入点都必须自己调 terminate()，
        // terminate() 再调 onTerminal()。调用关系也取自字节码，不看源码文本。
        assertTrue(bytecode.calls("betterquesting$onLogin").contains(WIRING_OWNER + ".onLogin()V"),
            "handleLogin 注入点必须调用 onLogin()");
        assertTrue(bytecode.calls("terminate").contains(WIRING_OWNER + ".onTerminal()V"),
            "terminate() 必须调用 onTerminal()");
        for (String injection : List.of(
            "betterquesting$onQuit",
            "betterquesting$onKick",
            "betterquesting$onNetworkError",
            "betterquesting$onDisconnect",
            "betterquesting$onCleanup")) {
            assertTrue(bytecode.calls(injection).contains(MIXIN_OWNER + ".terminate()V"),
                injection + " 必须调用 terminate()");
        }
    }

    /**
     * 18. 生产注册路径把 S2C reader 挂到 {@code betterquesting:nname}，分片经 RIC 注册表
     * → reader → 入口 → 会话应用。删掉注册、或让回调绕过入口，本用例失败。
     */
    @Test
    void theRegisteredReaderDeliversFragmentsToTheEntryPoint() throws ReflectiveOperationException {
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { });
        NameSyncClientWiring previous = NameSyncClientWiring.swapEntryPointForTest(wiring);
        PacketSupplier previousReader = PacketReader.clientReaders.remove(S2C_KEY);
        try {
            registerReaderWithoutChangingTickHandlers();
            NameSyncClientWiring.onLogin();
            INameCache cache = wiring.currentCache();
            assertNotNull(cache, "专服登录必须建会话缓存");
            NameCache serverCache = new NameCache();
            serverCache.updateName(new UUID(11L, 1100L), "Alpha", false);
            for (Packet packet : packetsOf(serverCache, NameSyncRequest.everything())) {
                deliverThroughRegisteredReader(packet);
            }

            assertEquals(1, cache.size(), "注册到 betterquesting:nname 的 reader 必须送到入口");
            assertEquals("Alpha", cache.getName(new UUID(11L, 1100L)));
        } finally {
            NameSyncClientWiring.swapEntryPointForTest(previous);
            PacketReader.clientReaders.remove(S2C_KEY);
            if (previousReader != null) {
                PacketReader.clientReaders.put(S2C_KEY, previousReader);
            }
        }
    }

    /**
     * 19. 生产配置本身：会话缓存工厂 + 会话工厂都不碰 {@code NameCache.INSTANCE}
     * （单人存档的服务端缓存）。用例用生产工厂组合，只替换发送/单机开关/时钟。
     */
    @Test
    void theProductionConfigurationNeverWritesTheSharedCache() {
        NameCache shared = NameCache.INSTANCE;
        NBTTagList previous = shared.writeToNBT(new NBTTagList(), null);
        UUID localId = new UUID(10L, 1000L);
        UUID remoteId = new UUID(11L, 1100L);
        try {
            shared.reset();
            shared.updateName(localId, "LocalOwner", true);
            NameSyncClientWiring wiring = NameSyncClientWiring.withProductionConfig(
                () -> false, System::nanoTime, packet -> { });
            wiring.login();
            INameCache cache = wiring.currentCache();
            assertNotNull(cache, "专服登录必须建会话缓存");
            assertNotSame(shared, cache, "会话缓存不能是单机存档用的单例");

            NameCache serverCache = new NameCache();
            serverCache.updateName(remoteId, "Bravo", false);
            for (QuestingFragment fragment : fragmentsOf(serverCache, NameSyncRequest.everything())) {
                wiring.receive(null, fragment);
            }

            assertEquals(1, cache.size(), "生产配置必须能应用回包");
            assertEquals("Bravo", cache.getName(remoteId), "回包名称必须进入会话缓存");
            assertEquals("Bravo", NameSyncClientWiring.cachedName(remoteId));
            assertEquals("LocalOwner", shared.getName(localId), "远程同步必须保留单机缓存的原有名称");
            assertEquals(localId, shared.getUUID("LocalOwner"), "单机名称仍须指向原有 UUID");
            assertTrue(shared.isOP(localId), "远程同步必须保留单机缓存的原有 OP 标记");
            assertEquals(1, shared.size(), "远程同步必须保留单机缓存的条目数");
            assertNull(shared.getUUID("Bravo"), "远程名称不得进入单机存档缓存");
        } finally {
            NameSyncClientWiring.onTerminal();
            shared.readFromNBT(previous, false);
        }
        assertNull(NameSyncClientWiring.cachedName(remoteId));
    }

    /**
     * 17. 一好一坏混合条目：真实链路（{@code s2c} 编码 → 分片 → 接线 {@code receive}）
     * 必须整包拒绝，原缓存不变；好条目在前与在后两种顺序都覆盖。
     *
     * <p>混合包是 {@code merge=false}：一旦某层先应用好条目，缓存会先被清库、再写入
     * Bravo，Alpha 因此丢失。断言两者都没发生，等价于断言拒绝发生在 apply 之前。</p>
     */
    @Test
    void mixedGoodAndBadEntriesAreRejectedAsAWholeOnTheRealLink() {
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> { });
        wiring.login();
        INameCache cache = wiring.currentCache();
        assertNotNull(cache, "专服登录必须建会话缓存");
        UUID existing = new UUID(11L, 1100L);
        cache.updateName(existing, "Alpha", false);

        UUID goodId = new UUID(12L, 1200L);
        NameSyncEntry good = new NameSyncEntry(entryTag(goodId.toString(), "Bravo"));
        NameSyncEntry bad = new NameSyncEntry(entryTag("not-a-uuid", "Corrupt"));

        for (List<NameSyncEntry> entries : List.of(List.of(good, bad), List.of(bad, good))) {
            NameSyncPayload mixed = NameSyncPayload.fromWire(entries, false);
            List<Packet> packets = NameSyncTransportPackets.s2c(mixed);
            assertFalse(packets.isEmpty(), "混合回包应当能编成线上分片");
            for (Packet packet : packets) {
                QuestingFragment fragment =
                    NameSyncTransportPackets.extractFragment(packet).orElseThrow();
                assertDoesNotThrow(() -> wiring.receive(null, fragment));
            }

            assertEquals(1, cache.size(), "混合包必须整包拒绝：缓存既不清空也不部分写入");
            assertEquals("Alpha", cache.getName(existing));
            assertNull(cache.getUUID("Bravo"), "好条目不得单独应用");
            assertNotNull(wiring.currentSession(), "整包被拒不等于会话失效，仍应等待合法回包");
            assertEquals(cache, wiring.currentCache());
        }

        // 被拒之后会话仍可用：一条合法全量回包必须照常应用。
        // 若解码失败分支错误地把会话置为已完成（却仍返回 REJECTED），这里会失败。
        NameCache validSource = new NameCache();
        UUID laterId = new UUID(13L, 1300L);
        validSource.updateName(laterId, "Charlie", false);
        for (QuestingFragment fragment : fragmentsOf(validSource, NameSyncRequest.everything())) {
            wiring.receive(null, fragment);
        }
        assertEquals(1, cache.size(), "被拒后合法回包必须能应用");
        assertEquals("Charlie", cache.getName(laterId));
        assertNull(cache.getUUID("Alpha"), "merge=false 的合法回包替换缓存");
        assertNull(wiring.currentSession());
    }

    private static NBTTagCompound entryTag(String uuid, String name) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(NameSyncPayloadCodec.TAG_UUID, uuid);
        tag.setString(NameSyncPayloadCodec.TAG_NAME, name);
        tag.setBoolean(NameSyncPayloadCodec.TAG_IS_OP, false);
        return tag;
    }

    /**
     * 读编译产物里的 mixin 契约：每个方法的 {@code @Inject(method=…, at=@At(…))} 目标，
     * 以及它调用了哪些方法（owner + name + descriptor）。
     */
    private static MixinBytecode readMixinBytecode() throws IOException {
        String resource = NetClientHandlerLoginSyncMixin.class.getSimpleName() + ".class";
        byte[] bytes;
        try (InputStream input =
                 NetClientHandlerLoginSyncMixin.class.getResourceAsStream(resource)) {
            assertNotNull(input, "编译产物不在测试类路径上: " + resource);
            bytes = input.readAllBytes();
        }
        Map<String, Injection> injections = new LinkedHashMap<>();
        Map<String, List<String>> calls = new LinkedHashMap<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
                calls.put(name, new ArrayList<>());
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(
                        int opcode, String owner, String methodName, String methodDescriptor,
                        boolean isInterface) {
                        calls.get(name).add(owner + "." + methodName + methodDescriptor);
                    }

                    @Override
                    public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                        if (!INJECT_DESCRIPTOR.equals(annotation)) {
                            return null;
                        }
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            private final List<String> methods = new ArrayList<>();
                            private final List<InjectionPoint> points = new ArrayList<>();
                            // ASM 只返回显式值，省略时沿用注解的默认值。
                            private int require = -1;

                            @Override
                            public void visit(String key, Object value) {
                                if ("require".equals(key)) {
                                    require = (Integer) value;
                                }
                            }

                            @Override
                            public AnnotationVisitor visitArray(String key) {
                                if ("method".equals(key)) {
                                    return new AnnotationVisitor(Opcodes.ASM9) {
                                        @Override
                                        public void visit(String ignored, Object value) {
                                            methods.add((String) value);
                                        }
                                    };
                                }
                                if (!"at".equals(key)) {
                                    return null;
                                }
                                return new AnnotationVisitor(Opcodes.ASM9) {
                                    @Override
                                    public AnnotationVisitor visitAnnotation(
                                        String ignored, String atDescriptor) {
                                        if (!AT_DESCRIPTOR.equals(atDescriptor)) {
                                            return null;
                                        }
                                        return new AnnotationVisitor(Opcodes.ASM9) {
                                            private String value;
                                            private int ordinal = -1;

                                            @Override
                                            public void visit(String atKey, Object atValue) {
                                                if ("value".equals(atKey)) {
                                                    value = (String) atValue;
                                                } else if ("ordinal".equals(atKey)) {
                                                    ordinal = (Integer) atValue;
                                                }
                                            }

                                            @Override
                                            public void visitEnd() {
                                                points.add(new InjectionPoint(value, ordinal));
                                            }
                                        };
                                    }
                                };
                            }

                            @Override
                            public void visitEnd() {
                                injections.put(name, new Injection(methods, points, require));
                            }
                        };
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return new MixinBytecode(injections, calls);
    }

    private record Injection(List<String> methods, List<InjectionPoint> points, int require) { }

    private record InjectionPoint(String value, int ordinal) { }

    /** {@code readMixinBytecode} 的结果：注入目标与每个方法的调用表。 */
    private record MixinBytecode(
        Map<String, Injection> injections,
        Map<String, List<String>> calls
    ) {
        List<String> calls(String method) {
            return calls.getOrDefault(method, List.of());
        }
    }

    private static void registerReaderWithoutChangingTickHandlers() throws ReflectiveOperationException {
        // ManyLib 没有取消注册的接口。临时标记 tick 已注册，单独验证生产入口的 reader 分支。
        Field tickRegistered = NameSyncClientWiring.class.getDeclaredField("tickHandlerRegistered");
        tickRegistered.setAccessible(true);
        synchronized (NameSyncClientWiring.class) {
            boolean previous = tickRegistered.getBoolean(null);
            tickRegistered.setBoolean(null, true);
            try {
                NameSyncClientWiring.registerReader();
            } finally {
                tickRegistered.setBoolean(null, previous);
            }
        }
    }

    /** 经生产注册表投递一帧：与线上一样取 {@code toVanilla().data} 字节再 readPacket/apply。 */
    private static void deliverThroughRegisteredReader(Packet packet) {
        PacketSupplier supplier = PacketReader.clientReaders.get(S2C_KEY);
        assertNotNull(supplier, "生产的 S2C reader 没有注册到 " + S2C_KEY);
        Packet inbound = supplier.readPacket(
            PacketByteBuf.in(new DataInputStream(
                new ByteArrayInputStream(Arrays.copyOf(packet.toVanilla().data,
                    packet.toVanilla().data.length)))));
        assertNotNull(inbound, "帧被生产 reader 拒绝");
        inbound.apply(null);
    }

    private static List<Packet> packetsOf(NameCache serverCache, NameSyncRequest request) {
        List<Packet> packets = new ArrayList<>();
        NameSyncResponder responder = new NameSyncResponder(
            new NameCacheNameSyncSource(serverCache), (recipient, packet) -> packets.add(packet));
        assertTrue(responder.receive(RECIPIENT, request) > 0);
        return packets;
    }

    /** 600 条 60 字符名称的条目：回包被切成多片。 */
    private static List<QuestingFragment> largeTransfer() {
        NameCache serverCache = new NameCache();
        for (int index = 0; index < 600; index++) {
            serverCache.updateName(new UUID(0, index), "n".repeat(60), false);
        }
        List<QuestingFragment> fragments = fragmentsOf(serverCache, NameSyncRequest.everything());
        assertTrue(fragments.size() > 1);
        return fragments;
    }

    private static List<QuestingFragment> fragmentsOf(NameCache serverCache, NameSyncRequest request) {
        List<Packet> packets = new ArrayList<>();
        NameSyncResponder responder = new NameSyncResponder(
            new NameCacheNameSyncSource(serverCache), (recipient, packet) -> packets.add(packet));
        assertTrue(responder.receive(RECIPIENT, request) > 0);
        List<QuestingFragment> fragments = new ArrayList<>();
        for (Packet packet : packets) {
            fragments.add(NameSyncTransportPackets.extractFragment(packet).orElseThrow());
        }
        return fragments;
    }
}
