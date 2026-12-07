package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestObjective.Progress;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockBreak;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockPosition;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockSample;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Changes;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Interact;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Kill;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestEventBridgeTest {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final UUID TEAMMATE = new UUID(0, 2);
    private static final UUID OUTSIDER = new UUID(0, 3);
    private static final UUID QUEST = new UUID(0, 10);
    private static final UUID NEXT = new UUID(0, 11);
    private static final Actor SURVIVOR = new Actor(PLAYER, true, false, false);
    private static final BlockPosition POSITION = new BlockPosition(0, 20, 64, 30);
    private static final BlockSample DIRT = new BlockSample("minecraft:dirt", 0, null);
    private static final long TIME = 1_725_000_000_000L;

    @TempDir
    Path directory;
    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final List<Changes> synced = new ArrayList<>();
    private DirectoryWorldStorage storage;
    private QuestProgressLifecycle progress;
    private QuestEventBridge bridge;

    @BeforeEach
    void start() throws IOException {
        storage = new DirectoryWorldStorage(directory);
        progress = new QuestProgressLifecycle(storage, quests);
        progress.onServerStarted();
        bridge = new QuestEventBridge(quests, parties, progress, synced::add, () -> TIME);
    }

    @Test
    void repeatedBreakInSameTickCountsOnceEvenWithAnInterleavedBreak() {
        TaskBlockBreak task = blockTask(quest(QUEST), 5);
        assertEquals(1, bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true));
        assertEquals(1, task.getUsersProgress(PLAYER)[0]);
        assertEquals(1, bridge.onBlockBreak(breakAt(SURVIVOR, 32, new BlockPosition(0, 21, 64, 30)), true));
        assertEquals(0, bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true));
        assertEquals(2, task.getUsersProgress(PLAYER)[0]);
        assertEquals(2, synced.size());
    }

    @Test
    void matchingCoordinatesInAnotherDimensionOrTickCountSeparately() {
        TaskBlockBreak task = blockTask(quest(QUEST), 5);
        var source = new DatabaseQuestLineSource(quests, new QuestLineDatabase(), PLAYER);
        assertEquals(new Progress(0, 5, false, false), source.objectives(QUEST).orElseThrow().get(0).progress());
        bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true);
        bridge.onBlockBreak(breakAt(SURVIVOR, 32, new BlockPosition(-1, 20, 64, 30)), true);
        bridge.onBlockBreak(breakAt(SURVIVOR, 33, POSITION), true);
        assertEquals(3, task.getUsersProgress(PLAYER)[0]);
        assertEquals(new Progress(3, 5, false, false), source.objectives(QUEST).orElseThrow().get(0).progress());
    }

    @Test
    void unsuccessfulRemovalDoesNotAdvanceOrReserveThePosition() {
        TaskBlockBreak task = blockTask(quest(QUEST), 2);
        assertEquals(0, bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), false));
        assertEquals(0, task.getUsersProgress(PLAYER)[0]);
        assertTrue(progress.dirtyPlayersSnapshot().isEmpty());
        assertTrue(synced.isEmpty());
        assertEquals(1, bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true));
        assertEquals(1, task.getUsersProgress(PLAYER)[0]);
    }

    @Test
    void creativePlayerCannotAdvanceBlockTasks() {
        TaskBlockBreak task = blockTask(quest(QUEST), 2);
        assertEquals(0, bridge.onBlockBreak(breakAt(new Actor(PLAYER, true, true, false), 32, POSITION), true));
        assertEquals(0, task.getUsersProgress(PLAYER)[0]);
        assertTrue(progress.dirtyPlayersSnapshot().isEmpty());
        assertTrue(synced.isEmpty());
    }

    @Test
    void spectatorsUnresolvedAndDisconnectedPlayersCannotAdvance() {
        TaskBlockBreak task = blockTask(quest(QUEST), 2);
        bridge.onBlockBreak(breakAt(new Actor(PLAYER, true, false, true), 32, POSITION), true);
        bridge.onBlockBreak(breakAt(new Actor(null, true, false, false), 33, POSITION), true);
        bridge.onBlockBreak(breakAt(new Actor(PLAYER, false, false, false), 34, POSITION), true);
        assertEquals(0, task.getUsersProgress(PLAYER)[0]);
        assertTrue(progress.dirtyPlayersSnapshot().isEmpty());
        assertTrue(synced.isEmpty());
    }

    @Test
    void breakCreditsOnlyTheActorAndCurrentParty() {
        var party = parties.createNew(1);
        party.setStatus(PLAYER, EnumPartyStatus.OWNER);
        party.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
        var otherParty = parties.createNew(2);
        otherParty.setStatus(OUTSIDER, EnumPartyStatus.OWNER);
        TaskBlockBreak task = blockTask(quest(QUEST), 4);

        assertEquals(2, bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true));
        assertEquals(1, task.getUsersProgress(PLAYER)[0]);
        assertEquals(1, task.getUsersProgress(TEAMMATE)[0]);
        assertEquals(0, task.getUsersProgress(OUTSIDER)[0]);
        assertEquals(Set.of(PLAYER, TEAMMATE), progress.dirtyPlayersSnapshot());
        assertEquals(Map.of(PLAYER, Set.of(QUEST), TEAMMATE, Set.of(QUEST)), synced.get(0).players());

        party.kickUser(TEAMMATE);
        bridge.onBlockBreak(breakAt(SURVIVOR, 33, POSITION), true);
        assertEquals(2, task.getUsersProgress(PLAYER)[0]);
        assertEquals(1, task.getUsersProgress(TEAMMATE)[0]);
        assertEquals(Map.of(PLAYER, Set.of(QUEST)), synced.get(1).players());
    }

    @Test
    void blockSnapshotCarriesMetadataAndTileTags() {
        TaskBlockBreak task = blockTask(quest(QUEST), 2);
        var type = task.blockTypes.get(0);
        type.blockId = "minecraft:chest";
        type.meta = 3;
        type.tags.setString("CustomName", "Objective");
        var tags = new NBTTagCompound();
        tags.setString("CustomName", "Objective");
        tags.setInteger("x", POSITION.x());

        bridge.onBlockBreak(new BlockBreak(SURVIVOR, 32, POSITION, new BlockSample(type.blockId, 2, tags)), true);
        bridge.onBlockBreak(new BlockBreak(SURVIVOR, 33, POSITION, new BlockSample(type.blockId, 3, null)), true);
        assertEquals(0, task.getUsersProgress(PLAYER)[0]);
        bridge.onBlockBreak(new BlockBreak(SURVIVOR, 34, POSITION, new BlockSample(type.blockId, 3, tags)), true);
        assertEquals(1, task.getUsersProgress(PLAYER)[0]);
    }

    @Test
    void nativeBlockKeyMatchesSavedRegistryAliasesInSpecOrder() {
        TaskBlockBreak task = blockTask(quest(QUEST), 1);
        var second = new BlockTypeSpec();
        second.blockId = "mite:3";
        task.blockTypes.add(second);
        var tile = new BlockSample("tile.dirt", 0, null, MiteQuestEvents.blockIds("tile.dirt", 3));
        bridge.onBlockBreak(new BlockBreak(SURVIVOR, 32, POSITION, tile), true);
        bridge.onBlockBreak(new BlockBreak(SURVIVOR, 33, POSITION, tile), true);

        assertEquals(1, task.getUsersProgress(PLAYER)[0]);
        assertEquals(0, task.getUsersProgress(PLAYER)[1]);
        assertFalse(task.isComplete(PLAYER));
    }

    @Test
    void progressPersistsAndCompletionUnlocksBeforeSyncWithoutReplayingTheEvent() throws IOException {
        QuestInstance quest = quest(QUEST);
        TaskBlockBreak task = blockTask(quest, 2);
        QuestInstance next = quest(NEXT);
        next.setRequirements(List.of(QUEST));
        TaskBlockBreak nextTask = blockTask(next, 1);
        List<Boolean> unlockedOnSync = new ArrayList<>();
        bridge = new QuestEventBridge(quests, parties, progress,
            changes -> unlockedOnSync.add(quests.isUnlockedFor(next, PLAYER)), () -> TIME);

        bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true);
        assertEquals(1, task.getUsersProgress(PLAYER)[0]);
        assertEquals(Set.of(PLAYER), progress.dirtyPlayersSnapshot());
        assertFalse(quest.isComplete(PLAYER));
        progress.onWorldSave();

        QuestDatabase reloadedQuests = new QuestDatabase();
        TaskBlockBreak reloadedTask = blockTask((QuestInstance) reloadedQuests.createNew(QUEST), 2);
        QuestProgressLifecycle reloaded = new QuestProgressLifecycle(storage, reloadedQuests);
        reloaded.onServerStarted();
        assertEquals(1, reloadedTask.getUsersProgress(PLAYER)[0]);

        bridge.onBlockBreak(breakAt(SURVIVOR, 33, POSITION), true);
        assertTrue(task.isComplete(PLAYER));
        assertEquals(TIME, quest.getCompletionInfo(PLAYER).getLong("timestamp"));
        assertEquals(List.of(false, true), unlockedOnSync);
        assertEquals(0, nextTask.getUsersProgress(PLAYER)[0]);

        progress.onWorldSave();
        reloaded.onServerStarted();
        assertEquals(2, reloadedTask.getUsersProgress(PLAYER)[0]);
        assertTrue(reloadedQuests.get(QUEST).isComplete(PLAYER));
    }

    @Test
    void lockedProgressCompletesAfterThePrerequisiteWithoutCountingAgain() {
        QuestInstance prerequisite = quest(NEXT);
        QuestInstance locked = quest(QUEST);
        locked.setProperty(NativeProps.LOCKED_PROGRESS, true);
        locked.setRequirements(List.of(NEXT));
        TaskBlockBreak lockedTask = blockTask(locked, 1);
        TaskBlockBreak prerequisiteTask = blockTask(prerequisite, 1);
        prerequisiteTask.blockTypes.get(0).blockId = "minecraft:grass";

        bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true);
        assertTrue(lockedTask.isComplete(PLAYER));
        assertFalse(locked.isComplete(PLAYER));
        bridge.onBlockBreak(new BlockBreak(SURVIVOR, 33, POSITION, new BlockSample("minecraft:grass", 0, null)), true);
        assertTrue(prerequisite.isComplete(PLAYER));
        assertTrue(locked.isComplete(PLAYER));
        assertEquals(Map.of(PLAYER, Set.of(QUEST, NEXT)), synced.get(1).players());
    }

    @Test
    void globalCompletionIsSyncedWithoutGivingAnOutsidePlayerTaskProgress() {
        QuestInstance quest = quest(QUEST);
        quest.setProperty(NativeProps.GLOBAL, true);
        TaskBlockBreak task = blockTask(quest, 1);
        var party = parties.createNew(1);
        party.setStatus(PLAYER, EnumPartyStatus.OWNER);
        party.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
        bridge.onBlockBreak(breakAt(new Actor(TEAMMATE, true, false, false), 32, POSITION), true);

        assertTrue(quest.isComplete(OUTSIDER));
        assertEquals(0, task.getUsersProgress(OUTSIDER)[0]);
        assertEquals(TIME, quest.getCompletionInfo(TEAMMATE).getLong("timestamp"));
        assertEquals(Map.of(PLAYER, Set.of(QUEST), TEAMMATE, Set.of(QUEST)), synced.get(0).players());
        assertEquals(Set.of(QUEST), synced.get(0).globalQuests());
    }

    @Test
    void questResetForRepeatAllowsAnotherCompletion() {
        QuestInstance quest = quest(QUEST);
        quest.setProperty(NativeProps.REPEAT_TIME, 60);
        TaskBlockBreak task = blockTask(quest, 1);
        bridge.onBlockBreak(breakAt(SURVIVOR, 32, POSITION), true);
        quest.resetUser(PLAYER, false);
        assertEquals(0, quest.getCompletionInfo(PLAYER).getLong("timestamp"));
        assertFalse(task.isComplete(PLAYER));
        bridge.onBlockBreak(breakAt(SURVIVOR, 33, POSITION), true);
        assertTrue(task.isComplete(PLAYER));
        assertEquals(TIME, quest.getCompletionInfo(PLAYER).getLong("timestamp"));
        assertEquals(2, synced.size());
    }

    @Test
    void killKeepsPlayerPassiveAndHostileTargetsDistinct() {
        QuestInstance quest = quest(QUEST);
        TaskHunt player = hunt(quest, 0, "Player");
        TaskHunt passive = hunt(quest, 1, "Pig");
        TaskHunt hostile = hunt(quest, 2, "Zombie");
        TaskHunt subtype = hunt(quest, 3, "Zombie");
        subtype.subtypes = true;
        subtype.damageType = "arrow";

        bridge.onKill(kill("Pig", "player", "Pig"));
        assertEquals(1, passive.getUsersProgress(PLAYER));
        assertEquals(0, player.getUsersProgress(PLAYER));
        assertEquals(0, hostile.getUsersProgress(PLAYER));
        bridge.onKill(kill("Player", "player", "Player"));
        assertEquals(1, player.getUsersProgress(PLAYER));
        assertEquals(0, hostile.getUsersProgress(PLAYER));
        bridge.onKill(kill("Zombie", "player", "Zombie"));
        bridge.onKill(kill("ZombieSubclass", "arrow", "Zombie"));
        assertEquals(1, hostile.getUsersProgress(PLAYER));
        assertEquals(1, subtype.getUsersProgress(PLAYER));
        assertEquals(0, subtype.getUsersProgress(OUTSIDER));
    }

    @Test
    void heldItemInteractionUsesTheTaskClickModeAndBlockGate() {
        QuestInstance quest = quest(QUEST);
        TaskInteractItem use = new TaskInteractItem();
        use.required = 3;
        use.targetItem = new ItemTypeSpec();
        use.targetItem.itemId = "minecraft:stick";
        use.targetBlock.blockId = DIRT.id();
        quest.getTasks().add(0, use);
        TaskInteractItem hit = new TaskInteractItem();
        hit.required = 3;
        hit.onInteract = false;
        hit.onHit = true;
        quest.getTasks().add(1, hit);
        HeldItem stick = new HeldItem("glacier:stick", 0, false, null, "minecraft:stick"::equals);

        bridge.onInteract(new Interact(SURVIVOR, stick, new BlockSample(null, 0, null), false));
        bridge.onInteract(new Interact(SURVIVOR, stick, DIRT, true));
        assertEquals(0, use.getUsersProgress(PLAYER));
        assertEquals(1, hit.getUsersProgress(PLAYER));
        var tile = new BlockSample("tile.dirt", 0, null, MiteQuestEvents.blockIds("tile.dirt", 3));
        bridge.onInteract(new Interact(SURVIVOR, stick, tile, false));
        assertEquals(1, use.getUsersProgress(PLAYER));
        assertEquals(1, hit.getUsersProgress(PLAYER));
    }

    @Test
    void killAndInteractionCountersRestoreFromTheSamePlayerProgressFile() throws IOException {
        QuestInstance quest = quest(QUEST);
        TaskHunt hunt = hunt(quest, 0, "Pig");
        TaskInteractItem interact = new TaskInteractItem();
        interact.required = 3;
        quest.getTasks().add(1, interact);
        bridge.onKill(kill("Pig", "player", "Pig"));
        HeldItem stick = new HeldItem("minecraft:stick", 0, false, null, "minecraft:stick"::equals);
        bridge.onInteract(new Interact(SURVIVOR, stick, DIRT, false));
        progress.onWorldSave();

        progress.onServerStarted();
        assertEquals(1, hunt.getUsersProgress(PLAYER));
        assertEquals(1, interact.getUsersProgress(PLAYER));
        assertEquals(0, hunt.getUsersProgress(OUTSIDER));
        assertEquals(0, interact.getUsersProgress(OUTSIDER));
    }

    private QuestInstance quest(UUID id) {
        return (QuestInstance) quests.createNew(id);
    }

    private static TaskBlockBreak blockTask(QuestInstance quest, int amount) {
        TaskBlockBreak task = new TaskBlockBreak();
        BlockTypeSpec type = new BlockTypeSpec();
        type.blockId = DIRT.id();
        type.amount = amount;
        task.blockTypes.clear();
        task.blockTypes.add(type);
        quest.getTasks().add(0, task);
        return task;
    }

    private static TaskHunt hunt(QuestInstance quest, int taskId, String entityId) {
        TaskHunt task = new TaskHunt();
        task.idName = entityId;
        task.subtypes = false;
        task.required = 3;
        quest.getTasks().add(taskId, task);
        return task;
    }

    private static BlockBreak breakAt(Actor actor, int tick, BlockPosition position) {
        return new BlockBreak(actor, tick, position, DIRT);
    }

    private static Kill kill(String entityId, String damageType, String supertype) {
        return new Kill(SURVIVOR, entityId, damageType, supertype::equals, NBTTagCompound::new);
    }
}
