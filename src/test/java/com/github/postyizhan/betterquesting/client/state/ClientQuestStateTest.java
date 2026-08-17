package com.github.postyizhan.betterquesting.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClientQuestStateTest {
    private static final UUID QUEST_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000101");

    @Test
    void owningLeasePublishesOneImmutableSnapshotIdempotentlyAndClearsIt() {
        ClientQuestState state = new ClientQuestState();
        ClientQuestState.ConnectionLease lease = state.openConnectionLease();
        LoginQuestSnapshot snapshot = snapshot("Quest");

        lease.publish(snapshot);
        lease.publish(snapshot("Quest"));

        assertSame(snapshot, state.current().orElseThrow());
        assertThrows(IllegalStateException.class, () -> lease.publish(snapshot("Conflict")));
        assertSame(snapshot, state.current().orElseThrow());
        lease.close();
        lease.close();
        assertTrue(state.current().isEmpty());
    }

    @Test
    void rebindClearsOldQuestsAndStaleCallbacksCannotTouchTheReplacement() {
        ClientQuestState state = new ClientQuestState();
        ClientQuestState.ConnectionLease oldLease = state.openConnectionLease();
        oldLease.publish(snapshot("Old"));

        ClientQuestState.ConnectionLease replacementLease = state.openConnectionLease();
        assertTrue(state.current().isEmpty());
        LoginQuestSnapshot replacement = snapshot("Replacement");
        replacementLease.publish(replacement);

        assertThrows(IllegalStateException.class, () -> oldLease.publish(snapshot("Delayed")));
        oldLease.close();
        assertSame(replacement, state.current().orElseThrow());
        assertEquals("Replacement", state.current().orElseThrow().quests().get(0).name());
        replacementLease.close();
        assertTrue(state.current().isEmpty());
    }

    private static LoginQuestSnapshot snapshot(String name) {
        return new LoginQuestSnapshot(List.of(new LoginQuestSnapshot.Quest(
            QUEST_ID,
            name,
            "Description",
            EnumQuestVisibility.NORMAL,
            EnumLogic.AND,
            EnumLogic.OR,
            -1,
            true,
            false,
            false,
            false,
            false,
            false,
            false,
            false,
            true,
            List.of())));
    }
}
