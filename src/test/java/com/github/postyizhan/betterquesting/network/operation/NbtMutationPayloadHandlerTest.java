package com.github.postyizhan.betterquesting.network.operation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtFieldAllowlist;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityResolution;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class NbtMutationPayloadHandlerTest {
    private static final NbtLimits LIMITS = new NbtLimits(
        16, 128, 16, 16, 64, 64, 64, 4_096L);
    private static final NbtFieldAllowlist SCHEMA = NbtFieldAllowlist.builder()
        .required("amount", NbtFieldAllowlist.TagType.INT)
        .build();
    private static final PlayerIdentity ALICE =
        new PlayerIdentity(new UUID(0L, 1L), "alice");

    @Test
    void adapterInvokesBusinessCodeOnlyAfterAdmissionAndPassesDetachedTree() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        NbtMutationPayloadHandler handler = new NbtMutationPayloadHandler(
            LIMITS,
            SCHEMA,
            (identity, payload) -> {
                calls.incrementAndGet();
                assertEquals(ALICE, identity);
                assertEquals(4, payload.getInteger("amount"));
                payload.setInteger("amount", 99);
                return new byte[]{8};
            });
        NBTTagCompound input = new NBTTagCompound();
        input.setInteger("amount", 4);

        byte[] response = handler.apply(ALICE, BoundedNbtWireCodec.encode(input, LIMITS));

        assertArrayEquals(new byte[]{8}, response);
        assertEquals(1, calls.get());
    }

    @Test
    void rejectedPayloadNeverReachesBusinessCode() {
        AtomicInteger calls = new AtomicInteger();
        NbtMutationPayloadHandler handler = new NbtMutationPayloadHandler(
            LIMITS,
            SCHEMA,
            (identity, payload) -> {
                calls.incrementAndGet();
                return new byte[0];
            });
        NBTTagCompound invalid = new NBTTagCompound();
        invalid.setString("amount", "not-an-int");

        NbtMutationPayloadHandler.RejectedPayloadException failure = assertThrows(
            NbtMutationPayloadHandler.RejectedPayloadException.class,
            () -> handler.apply(ALICE, BoundedNbtWireCodec.encode(invalid, LIMITS)));

        assertEquals(NbtFieldAllowlist.RejectionReason.WRONG_TAG_TYPE, failure.reason());
        assertEquals("amount", failure.fieldPath());
        assertEquals(0, calls.get());
    }

    @Test
    void dispatcherDoesNotCacheRejectedNbtAndCanRetryTheSameOperationId() {
        AtomicInteger calls = new AtomicInteger();
        NbtMutationPayloadHandler handler = new NbtMutationPayloadHandler(
            LIMITS,
            SCHEMA,
            (identity, payload) -> {
                calls.incrementAndGet();
                return new byte[]{(byte) payload.getInteger("amount")};
            });
        OperationDeduplicator deduplicator = new OperationDeduplicator(
            new OperationDeduplicationLimits(8, 1_000_000L));
        PlayerIdentityResolution resolved = PlayerIdentityResolution.local(ALICE);
        OperationDeduplicator.Session session = deduplicator.openSession("test", ALICE);
        ServerMutationDispatcher dispatcher = new ServerMutationDispatcher(
            deduplicator,
            java.util.Map.of("quest/test", handler),
            (identity, operationType) -> true,
            () -> 1L);
        ServerMutationDispatcher.Connection connection =
            new ServerMutationDispatcher.Connection(session, resolved, UUID.randomUUID());
        UUID token = connection.loginToken();
        NBTTagCompound invalid = new NBTTagCompound();
        invalid.setString("amount", "wrong");
        MutationRequest rejectedRequest = new MutationRequest(
            token, "retry", "quest/test", BoundedNbtWireCodec.encode(invalid, LIMITS));

        MutationResult rejected = dispatcher.dispatch(connection, rejectedRequest);

        assertEquals(MutationRejectionReason.HANDLER_FAILED, rejected.rejectionReason());
        assertEquals(0, deduplicator.cachedOperationCount());
        assertEquals(0, calls.get());

        NBTTagCompound valid = new NBTTagCompound();
        valid.setInteger("amount", 4);
        MutationResult executed = dispatcher.dispatch(connection, new MutationRequest(
            token, "retry", "quest/test", BoundedNbtWireCodec.encode(valid, LIMITS)));

        assertTrue(executed.outcome() == OperationDeduplicator.Outcome.EXECUTED);
        assertEquals(1, calls.get());
    }
}
