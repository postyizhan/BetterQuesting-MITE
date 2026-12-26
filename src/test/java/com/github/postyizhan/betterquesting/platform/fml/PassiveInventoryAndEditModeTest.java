package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Changes;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.ExperienceAccess;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.PlayerView;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.XpReading;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestTickDriver;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.Container;
import net.minecraft.CraftingResult;
import net.minecraft.EntityPlayer;
import net.minecraft.ICrafting;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.minecraft.SlotCrafting;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.misc.Unsafe;

class PassiveInventoryAndEditModeTest {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final UUID PREREQ = new UUID(0, 10);
    private static final UUID LOCKED_QUEST = new UUID(0, 11);
    private static final UUID UNLOCKED_QUEST = new UUID(0, 12);
    private static final HeldItem STICK = new HeldItem("item.stick", 0, false, null, "minecraft:stick"::equals);

    @TempDir
    Path directory;
    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final List<Changes> synced = new ArrayList<>();
    private QuestEventBridge bridge;
    private QuestPollingBridge polling;

    @BeforeEach
    void setUp() throws IOException {
        DirectoryWorldStorage storage = new DirectoryWorldStorage(directory);
        QuestProgressLifecycle progress = new QuestProgressLifecycle(storage, quests);
        progress.onServerStarted();
        bridge = new QuestEventBridge(quests, parties, progress, synced::add, () -> 100L);
        polling = new QuestPollingBridge(bridge);
    }

    @Test
    void editModeDetectIgnoreLockCompletesLockedNonConsumeRetrievalButNormalDetectDoesNot() {
        quests.createNew(PREREQ);
        QuestInstance locked = (QuestInstance) quests.createNew(LOCKED_QUEST);
        locked.setRequirements(List.of(PREREQ));
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(spec("minecraft:stick", 0, 2));
        task.consume = false;
        locked.getTasks().add(0, task);

        var observed = List.of(new TaskRetrieval.ObservedItem(STICK.matchesId(), 0, false, null, 2));
        assertEquals(0, bridge.onDetectSnapshot(PLAYER, 1, LOCKED_QUEST, observed, false));
        assertFalse(task.isComplete(PLAYER));
        assertFalse(locked.isComplete(PLAYER));
        assertTrue(synced.isEmpty());

        assertEquals(1, bridge.onDetectSnapshot(PLAYER, 2, LOCKED_QUEST, observed, true));
        assertTrue(task.isComplete(PLAYER));
        assertTrue(locked.isComplete(PLAYER));
        assertEquals(1, synced.size());
    }

    @Test
    void editModeDetectIgnoreLockCompletesLockedConsumeRetrievalButNormalDetectDoesNot() {
        quests.createNew(PREREQ);
        QuestInstance locked = (QuestInstance) quests.createNew(LOCKED_QUEST);
        locked.setRequirements(List.of(PREREQ));
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(spec("minecraft:stick", 0, 2));
        task.consume = true;
        locked.getTasks().add(0, task);

        var ref = bridge.findTask(LOCKED_QUEST, 0);
        var debit = new AtomicInteger();
        assertEquals(0, bridge.onSubmit(PLAYER, 1, ref, STICK, 2, debit::addAndGet, false));
        assertEquals(0, debit.get());
        assertFalse(locked.isComplete(PLAYER));

        assertEquals(2, bridge.onSubmit(PLAYER, 2, ref, STICK, 2, debit::addAndGet, true));
        assertEquals(2, debit.get());
        assertTrue(task.isComplete(PLAYER));
        assertTrue(locked.isComplete(PLAYER));
    }

    @Test
    void editModeManualDetectCompletesLockedZeroTaskAndPreSatisfiedQuests() {
        quests.createNew(PREREQ);
        QuestInstance zeroTask = (QuestInstance) quests.createNew(LOCKED_QUEST);
        zeroTask.setRequirements(List.of(PREREQ));

        UUID preSatId = new UUID(0, 13);
        QuestInstance preSatisfied = (QuestInstance) quests.createNew(preSatId);
        preSatisfied.setRequirements(List.of(PREREQ));
        TaskCheckbox done = new TaskCheckbox();
        done.setComplete(PLAYER);
        preSatisfied.getTasks().add(0, done);

        // Unrelated unlocked LOCKED_PROGRESS quest already completed and claimed must NOT be re-completed!
        UUID unrelatedId = new UUID(0, 14);
        QuestInstance unrelated = (QuestInstance) quests.createNew(unrelatedId);
        unrelated.setProperty(NativeProps.LOCKED_PROGRESS, true);
        TaskCheckbox unrelatedDone = new TaskCheckbox();
        unrelatedDone.setComplete(PLAYER);
        unrelated.getTasks().add(0, unrelatedDone);
        NBTTagCompound claimed = new NBTTagCompound();
        claimed.setBoolean("claimed", true);
        claimed.setLong("timestamp", 50L);
        unrelated.setCompletionInfo(PLAYER, claimed);

        // Normal mode keeps both locked.
        assertEquals(0, bridge.onManualDetectCompleteCheck(PLAYER, 1, List.of(LOCKED_QUEST, preSatId), false));
        assertFalse(zeroTask.isComplete(PLAYER));
        assertFalse(preSatisfied.isComplete(PLAYER));
        assertTrue(unrelated.hasClaimed(PLAYER));
        assertTrue(synced.isEmpty());

        // EDIT_MODE completes both even without any task advancing during this click.
        assertEquals(1, bridge.onManualDetectCompleteCheck(PLAYER, 2, List.of(LOCKED_QUEST, preSatId), true));
        assertTrue(zeroTask.isComplete(PLAYER));
        assertTrue(preSatisfied.isComplete(PLAYER));
        assertTrue(unrelated.hasClaimed(PLAYER), "unrelated claimed LOCKED_PROGRESS quest must stay claimed");
        assertEquals(1, synced.size());
        assertFalse(synced.get(0).players().get(PLAYER).contains(unrelatedId));
    }

    @Test
    void editModePollNowIgnoreLockEvaluatesLockedLocationTask() {
        quests.createNew(PREREQ);
        QuestInstance locked = (QuestInstance) quests.createNew(LOCKED_QUEST);
        locked.setRequirements(List.of(PREREQ));
        TaskLocation loc = new TaskLocation();
        loc.dim = 0;
        loc.x = 0;
        loc.y = 64;
        loc.z = 0;
        loc.range = 5;
        locked.getTasks().add(0, loc);

        var tasks = QuestTickDriver.pollTasks(quests);
        var xp = new ExperienceAccess(() -> new XpReading(0, 0), p -> 0, l -> 0, c -> {});
        var view = new PlayerView(new Actor(PLAYER, true, true, false), new Object(), 0, 0, 64, 0,
            xp, Map::of, name -> null, t -> true, t -> 0);

        assertFalse(polling.pollNow(1, tasks, view, false));
        assertFalse(loc.isComplete(PLAYER));
        assertFalse(locked.isComplete(PLAYER));

        assertTrue(polling.pollNow(2, tasks, view, true));
        assertTrue(loc.isComplete(PLAYER));
        assertTrue(locked.isComplete(PLAYER));
    }

    @Test
    void passiveDetectSnapshotAllHandles40TasksSynchronouslyWithoutBudgetOverflow() {
        for (int i = 0; i < 40; i++) {
            QuestInstance q = (QuestInstance) quests.createNew(new UUID(0, 100 + i));
            TaskRetrieval t = new TaskRetrieval();
            t.requiredItems.add(spec("minecraft:stick", 0, 1));
            t.consume = false;
            q.getTasks().add(0, t);
        }
        // Also add an autoConsume task and confirm budget was NOT starved by the 40 snapshot tasks.
        QuestInstance consumeQuest = (QuestInstance) quests.createNew(UNLOCKED_QUEST);
        TaskRetrieval consumeTask = new TaskRetrieval();
        consumeTask.requiredItems.add(spec("minecraft:stick", 0, 1));
        consumeTask.consume = true;
        consumeTask.autoConsume = true;
        consumeQuest.getTasks().add(0, consumeTask);

        assertTrue(bridge.hasEligibleDetectTask(PLAYER));
        var observed = List.of(new TaskRetrieval.ObservedItem(STICK.matchesId(), 0, false, null, 1));
        assertEquals(1, bridge.onDetectSnapshotAll(PLAYER, 1, observed));

        for (int i = 0; i < 40; i++) {
            assertTrue(quests.get(new UUID(0, 100 + i)).isComplete(PLAYER), "quest " + i + " must complete immediately");
        }
        assertFalse(bridge.hasEligibleDetectTask(PLAYER));

        var debit = new AtomicInteger();
        var ref = bridge.findTask(UNLOCKED_QUEST, 0);
        assertEquals(1, bridge.onSubmit(PLAYER, 1, ref, STICK, 1, debit::addAndGet, false));
        assertEquals(1, debit.get());
        assertTrue(consumeQuest.isComplete(PLAYER));
    }

    @Test
    void passiveDetectSnapshotAllAdvancesUnlockedNonConsumeOnlyAndSkipsLockedAndConsume() {
        quests.createNew(PREREQ);
        QuestInstance locked = (QuestInstance) quests.createNew(LOCKED_QUEST);
        locked.setRequirements(List.of(PREREQ));
        TaskRetrieval lockedTask = new TaskRetrieval();
        lockedTask.requiredItems.add(spec("minecraft:stick", 0, 1));
        lockedTask.consume = false;
        locked.getTasks().add(0, lockedTask);

        QuestInstance unlocked = (QuestInstance) quests.createNew(UNLOCKED_QUEST);
        TaskRetrieval detectTask = new TaskRetrieval();
        detectTask.requiredItems.add(spec("minecraft:stick", 0, 2));
        detectTask.consume = false;
        TaskRetrieval consumeTask = new TaskRetrieval();
        consumeTask.requiredItems.add(spec("minecraft:stick", 0, 1));
        consumeTask.consume = true;
        consumeTask.autoConsume = true;
        unlocked.getTasks().add(0, detectTask);
        unlocked.getTasks().add(1, consumeTask);

        var observed = List.of(new TaskRetrieval.ObservedItem(STICK.matchesId(), 0, false, null, 2));
        assertEquals(1, bridge.onDetectSnapshotAll(PLAYER, 1, observed));
        assertTrue(detectTask.isComplete(PLAYER));
        assertFalse(consumeTask.isComplete(PLAYER));
        assertFalse(lockedTask.isComplete(PLAYER));
    }

    @Test
    void inventoryListenerFiltersSlotsDeduplicatesReattachesOnContainerChangeAndRemovesPlayer() throws Exception {
        MiteInventoryListener listener = new MiteInventoryListener();
        ICrafting crafting = listener.createListenerForTest(PLAYER);

        crafting.sendSlotContents(null, 0, null);
        crafting.sendSlotContents(null, 8, null);
        crafting.sendSlotContents(null, 45, null);
        assertFalse(listener.isPending(PLAYER));
        assertTrue(listener.drainScheduled().isEmpty());

        crafting.sendSlotContents(null, 9, null);
        crafting.sendSlotContents(null, 44, null);
        crafting.sendContainerAndContentsToPlayer(null, List.of());
        assertEquals(List.of(PLAYER), listener.drainScheduled());
        assertTrue(listener.drainScheduled().isEmpty());

        // Container replacement & removePlayer using fake Containers (no MC boot).
        RecordingContainer c1 = new RecordingContainer();
        RecordingContainer c2 = new RecordingContainer();
        ServerPlayer player = allocate(ServerPlayer.class);
        player.inventoryContainer = c1;

        listener.ensureAttached(PLAYER, player);
        assertEquals(1, c1.added);
        assertEquals(1, listener.listenerCount());
        // Calling again with same container must NOT re-add.
        listener.ensureAttached(PLAYER, player);
        assertEquals(1, c1.added);

        // Respawn / dimension change with new container detaches old and attaches new.
        player.inventoryContainer = c2;
        listener.ensureAttached(PLAYER, player);
        assertEquals(1, c1.removed);
        assertEquals(1, c2.added);
        assertEquals(1, listener.listenerCount());

        listener.removePlayer(player);
        assertEquals(1, c2.removed);
        assertEquals(0, listener.listenerCount());
        assertFalse(listener.isPending(PLAYER));
    }

    @Test
    void craftCaptureSupportsDrainedShiftClickPartialShiftClickAndRejectsStaleFallback() throws Exception {
        ItemStack live = new ItemStack(1, 4, 0);
        ItemStack partial = new ItemStack(1, 2, 0);
        ItemStack depleted = new ItemStack(1, 0, 0);
        ItemStack fallback = new ItemStack(1, 4, 0);
        ItemStack wrongItemEmpty = new ItemStack(2, 0, 0);

        RecordingContainer container = new RecordingContainer();
        ServerPlayer player = allocate(ServerPlayer.class);
        player.openContainer = container;

        final ItemStack[] currentSlotStack = new ItemStack[] { live };
        SlotCrafting slot = new SlotCrafting(null, null, null, 0, 0, 0) {
            @Override
            public ItemStack getStack() {
                return currentSlotStack[0];
            }
        };
        slot.setContainer(container);
        slot.crafting_result = new CraftingResult(fallback, 0F, new int[0], null);

        AtomicBoolean liveCheckCalled = new AtomicBoolean();
        AtomicBoolean drainedCheckCalled = new AtomicBoolean();

        // Normal click uses liveCanCraft.
        assertSame(live, MiteQuestEvents.captureCraftStack(player, slot, live,
            () -> { liveCheckCalled.set(true); return true; },
            s -> { drainedCheckCalled.set(true); return true; }));
        assertTrue(liveCheckCalled.get());
        assertFalse(drainedCheckCalled.get());

        // Partial shift-click (stackSize > 0, slot still holds partial stack).
        currentSlotStack[0] = partial;
        liveCheckCalled.set(false);
        assertSame(partial, MiteQuestEvents.captureCraftStack(player, slot, partial,
            () -> { liveCheckCalled.set(true); return true; },
            s -> { drainedCheckCalled.set(true); return true; }));
        assertTrue(liveCheckCalled.get());
        assertFalse(drainedCheckCalled.get());

        // Full-drain shift-click: slot.getStack() is null -> bypasses dead canPlayerCraftItem, uses drainedCanCraft!
        currentSlotStack[0] = null;
        liveCheckCalled.set(false);
        drainedCheckCalled.set(false);
        assertSame(fallback, MiteQuestEvents.captureCraftStack(player, slot, depleted,
            () -> { liveCheckCalled.set(true); return false; },
            s -> { drainedCheckCalled.set(true); return true; }));
        assertFalse(liveCheckCalled.get());
        assertTrue(drainedCheckCalled.get());

        // Stale crafting_result with mismatched itemID is rejected.
        assertNull(MiteQuestEvents.captureCraftStack(player, slot, wrongItemEmpty,
            () -> true, s -> true));

        // Drained check returning false blocks capture.
        assertNull(MiteQuestEvents.captureCraftStack(player, slot, depleted,
            () -> true, s -> false));

        // Mismatched openContainer blocks capture.
        player.openContainer = new RecordingContainer();
        assertNull(MiteQuestEvents.captureCraftStack(player, slot, depleted,
            () -> true, s -> true));

        // Uninteractable container blocks capture.
        player.openContainer = container;
        container.interactable = false;
        assertNull(MiteQuestEvents.captureCraftStack(player, slot, depleted,
            () -> true, s -> true));
    }

    private static ItemTypeSpec spec(String id, int meta, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        spec.meta = meta;
        spec.amount = amount;
        return spec;
    }

    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (T) ((Unsafe) f.get(null)).allocateInstance(type);
    }

    private static final class RecordingContainer extends Container {
        int added;
        int removed;
        boolean interactable = true;

        RecordingContainer() {
            super(null);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return interactable;
        }

        @Override
        public void addCraftingToCrafters(ICrafting listener) {
            added++;
        }

        @Override
        public void removeCraftingFromCrafters(ICrafting listener) {
            removed++;
        }
    }
}
