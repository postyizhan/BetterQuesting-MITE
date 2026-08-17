package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.client.state.ClientQuestState;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshotCodec;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommonBootstrapLoginQuestSnapshotTest {
    private static final UUID NATURAL_FIRST =
        UUID.fromString("80000000-0000-0000-0000-000000000201");
    private static final UUID NATURAL_SECOND =
        UUID.fromString("7fffffff-ffff-ffff-ffff-ffffffffffff");
    private static final UUID DANGLING_REQUIREMENT =
        UUID.fromString("00000000-0000-0000-0000-000000000203");
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000204");

    @Test
    void captureRequiresTheExactActiveLifecycleServerPlayerAndHandlerBinding() {
        Object owner = new Object();
        Object handler = new Object();
        Object lifecycle = new Object();
        QuestDatabase quests = database();

        Optional<LoginQuestSnapshot> captured = capture(
            owner, handler, owner, handler, owner, lifecycle, quests);

        assertEquals(List.of(NATURAL_FIRST, NATURAL_SECOND), captured.orElseThrow().quests()
            .stream().map(LoginQuestSnapshot.Quest::questId).toList());
        assertTrue(capture(null, handler, owner, handler, owner, lifecycle, quests).isEmpty());
        assertTrue(capture(owner, null, owner, handler, owner, lifecycle, quests).isEmpty());
        assertTrue(capture(owner, handler, new Object(), handler, owner, lifecycle, quests).isEmpty());
        assertTrue(capture(owner, handler, owner, new Object(), owner, lifecycle, quests).isEmpty());
        assertTrue(capture(owner, handler, owner, handler, new Object(), lifecycle, quests).isEmpty());
        assertTrue(capture(owner, handler, owner, handler, owner, null, quests).isEmpty());
        assertTrue(capture(owner, handler, owner, handler, owner, lifecycle, null).isEmpty());
    }

    @Test
    void captureIncludesOnlyDefinitionsRetainsDanglingRequirementsAndNeverMutatesTheDatabase() {
        Object owner = new Object();
        Object handler = new Object();
        QuestDatabase database = database();
        QuestInstance serverQuest = (QuestInstance) database.get(NATURAL_FIRST);
        LoginQuestSnapshot snapshot = capture(
            owner, handler, owner, handler, owner, new Object(), database).orElseThrow();
        LoginQuestSnapshot.Quest captured = snapshot.quests().get(0);

        assertEquals("Server quest", captured.name());
        assertEquals("Server-authored description", captured.description());
        assertEquals(EnumQuestVisibility.SECRET, captured.visibility());
        assertEquals(EnumLogic.NAND, captured.questLogic());
        assertEquals(EnumLogic.XOR, captured.taskLogic());
        assertEquals(37, captured.repeatTime());
        assertTrue(captured.lockedProgress());
        assertTrue(captured.autoClaim());
        assertTrue(captured.silent());
        assertTrue(captured.main());
        assertTrue(captured.global());
        assertTrue(captured.globalShare());
        assertTrue(captured.simultaneous());
        assertTrue(!captured.countAsQuest());
        assertEquals(List.of(new LoginQuestSnapshot.Requirement(
            DANGLING_REQUIREMENT, IQuest.RequirementType.HIDDEN)), captured.requirements());

        LoginQuestSnapshot detached = LoginQuestSnapshotCodec.decode(
            LoginQuestSnapshotCodec.encode(snapshot)).orElseThrow();
        ClientQuestState state = new ClientQuestState();
        ClientQuestState.ConnectionLease lease = state.openConnectionLease();
        lease.publish(detached);
        lease.close();

        assertSame(serverQuest, database.get(NATURAL_FIRST));
        assertTrue(serverQuest.isComplete(PLAYER_ID));
        assertEquals(IQuest.RequirementType.HIDDEN,
            serverQuest.getRequirementType(DANGLING_REQUIREMENT));
    }

    private static QuestDatabase database() {
        QuestInstance first = new QuestInstance();
        first.setProperty(NativeProps.NAME, "Server quest");
        first.setProperty(NativeProps.DESC, "Server-authored description");
        first.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.SECRET);
        first.setProperty(NativeProps.LOGIC_QUEST, EnumLogic.NAND);
        first.setProperty(NativeProps.LOGIC_TASK, EnumLogic.XOR);
        first.setProperty(NativeProps.REPEAT_TIME, 37);
        first.setProperty(NativeProps.REPEAT_REL, false);
        first.setProperty(NativeProps.LOCKED_PROGRESS, true);
        first.setProperty(NativeProps.AUTO_CLAIM, true);
        first.setProperty(NativeProps.SILENT, true);
        first.setProperty(NativeProps.MAIN, true);
        first.setProperty(NativeProps.GLOBAL, true);
        first.setProperty(NativeProps.GLOBAL_SHARE, true);
        first.setProperty(NativeProps.SIMULTANEOUS, true);
        first.setProperty(NativeProps.COUNT_AS_QUEST, false);
        first.setRequirements(List.of(DANGLING_REQUIREMENT));
        first.setRequirementType(DANGLING_REQUIREMENT, IQuest.RequirementType.HIDDEN);
        first.setComplete(PLAYER_ID, 123L);

        QuestDatabase database = new QuestDatabase();
        database.put(NATURAL_SECOND, new QuestInstance());
        database.put(NATURAL_FIRST, first);
        return database;
    }

    private static Optional<LoginQuestSnapshot> capture(
        Object serverOwner,
        Object handler,
        Object playerServer,
        Object playerHandler,
        Object databaseServer,
        Object databaseLifecycle,
        QuestDatabase quests
    ) {
        return CommonBootstrap.captureLoginQuestSnapshot(
            serverOwner,
            handler,
            playerServer,
            playerHandler,
            databaseServer,
            databaseLifecycle,
            quests);
    }
}
