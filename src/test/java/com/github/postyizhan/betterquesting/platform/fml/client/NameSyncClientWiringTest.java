package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.storage.INameCache;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.name.NameCacheNameSyncSource;
import com.github.postyizhan.betterquesting.network.name.NameSyncClientSession;
import com.github.postyizhan.betterquesting.network.name.NameSyncRequest;
import com.github.postyizhan.betterquesting.network.name.NameSyncResponder;
import com.github.postyizhan.betterquesting.network.name.NameSyncTransportPackets;
import com.github.postyizhan.betterquesting.storage.NameCache;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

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

    /** 5. sender 抛异常：不逃出 login，也不留下无人请求的会话或缓存。 */
    @Test
    void senderFailureDoesNotEscapeLoginAndLeavesNoSession() {
        NameSyncClientWiring wiring = new NameSyncClientWiring(
            NameCache::new, () -> false, System::nanoTime, packet -> {
                throw new IllegalStateException("send failed");
            });

        assertDoesNotThrow(wiring::login);

        assertNull(wiring.currentCache());
        // 若会话仍存在，这份 merge=false 的回包会先清库
        NameCache serverCache = new NameCache();
        serverCache.updateName(new UUID(12L, 1200L), "ServerOnly", false);
        wiring.receive(null, fragmentsOf(serverCache, NameSyncRequest.everything()).get(0));
        assertNull(wiring.currentCache());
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
