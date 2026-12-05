package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.NBTTagCompound;

/** Dispatches server gameplay snapshots for one server session. */
final class QuestEventBridge {
    private final QuestDatabase quests;
    private final PartyManager parties;
    private final DirtyPlayerSink dirtyPlayers;
    private final Consumer<Changes> sync;
    private final LongSupplier clock;
    private final Set<BlockPosition> brokenThisTick = new HashSet<>();
    private int breakTick;

    QuestEventBridge(QuestDatabase quests, PartyManager parties, DirtyPlayerSink dirtyPlayers,
                     Consumer<Changes> sync, LongSupplier clock) {
        this.quests = quests;
        this.parties = parties;
        this.dirtyPlayers = dirtyPlayers;
        this.sync = sync;
        this.clock = clock;
    }

    int onBlockBreak(BlockBreak event, boolean removed) {
        if (!removed || !event.actor().canProgress()) return 0;
        if (event.tick() != breakTick) {
            brokenThisTick.clear();
            breakTick = event.tick();
        }
        if (!brokenThisTick.add(event.position())) return 0;
        BlockSample block = event.block();
        return apply(event.actor(), (task, player) -> task instanceof TaskBlockBreak target
            && target.applyBlockBreak(player, block.meta(), block.tags(), block.matchesId()));
    }

    void onKill(Kill event) {
        if (!event.actor().canProgress()) return;
        apply(event.actor(), (task, player) -> task instanceof TaskHunt target
            && target.applyKill(player, event.entityId(),
                target.subtypes && event.subtypeOf().test(target.idName), event.damageType(),
                target.ignoreNBT ? null : event.tags().get()));
    }

    void onInteract(Interact event) {
        if (!event.actor().canProgress()) return;
        BlockSample block = event.block();
        apply(event.actor(), (task, player) -> {
            if (!(task instanceof TaskInteractItem target)) return false;
            HeldItem item = event.item();
            String itemId = item.id();
            if (target.targetItem != null && item.matchesId().test(target.targetItem.itemId)) {
                itemId = target.targetItem.itemId;
            }
            String blockId = block.matchesId().test(target.targetBlock.blockId) ? target.targetBlock.blockId : block.id();
            return target.applyInteract(player, itemId, item.meta(), item.damageable(), false, item.tags(),
                blockId, block.meta(), false, block.tags(), event.hit());
        });
    }

    private int apply(Actor actor, BiPredicate<ITask, UUID> applyTask) {
        Set<UUID> participants = new LinkedHashSet<>();
        participants.add(actor.id());
        var party = parties == null ? null : parties.getParty(actor.id());
        if (party != null) participants.addAll(party.getValue().getMembers());

        Map<UUID, Set<UUID>> changed = new HashMap<>();
        var definitions = quests.orderedEntries().toList();
        for (var entry : definitions) {
            if (!(entry.getValue() instanceof QuestInstance quest)) continue;
            for (UUID player : participants) {
                if (!canProgress(quest, player)) continue;
                for (var task : quest.getTasks().getEntries()) {
                    if (applyTask.test(task.getValue(), player)) {
                        recordChange(changed, player, entry.getKey());
                    }
                }
            }
        }
        if (changed.isEmpty()) return 0;

        Set<UUID> global = new HashSet<>();
        Set<QuestPlayer> completedThisEvent = new HashSet<>();
        long completedAt = clock.getAsLong();
        // Apply the event to all eligible tasks before completing quests. A prerequisite completed
        // by this event must not give a second credit to a task that was locked when it happened.
        boolean completed;
        do {
            completed = false;
            for (var entry : definitions) {
                if (!(entry.getValue() instanceof QuestInstance quest)) continue;
                for (UUID player : participants) {
                    Set<UUID> updates = changed.get(player);
                    boolean advanced = updates != null && updates.contains(entry.getKey());
                    boolean prefilled = quest.getProperty(NativeProps.LOCKED_PROGRESS) && quest.taskLogicDone(player) > 0;
                    var questPlayer = new QuestPlayer(entry.getKey(), player);
                    if ((!advanced && !prefilled) || completedThisEvent.contains(questPlayer)
                        || (quest.isComplete(player) && (!advanced || quest.getCompletionInfo(player) == null))
                        || !quests.isUnlockedFor(quest, player) || !quest.isTaskLogicSatisfied(player)) continue;
                    quest.setComplete(player, completedAt);
                    completedThisEvent.add(questPlayer);
                    recordChange(changed, player, entry.getKey());
                    if (quest.getProperty(NativeProps.GLOBAL)) global.add(entry.getKey());
                    completed = true;
                }
            }
        } while (completed);

        sync.accept(new Changes(changed, global));
        return changed.size();
    }

    private void recordChange(Map<UUID, Set<UUID>> changed, UUID player, UUID quest) {
        changed.computeIfAbsent(player, id -> {
            dirtyPlayers.markDirty(id);
            return new HashSet<>();
        }).add(quest);
    }

    private boolean canProgress(QuestInstance quest, UUID player) {
        return quest.canSubmit(player) && (!quest.isComplete(player) || quest.getCompletionInfo(player) != null)
            && (quest.getProperty(NativeProps.LOCKED_PROGRESS) || quests.isUnlockedFor(quest, player));
    }

    private record QuestPlayer(UUID quest, UUID player) {}

    record Actor(UUID id, boolean connected, boolean creative, boolean spectator) {
        boolean canProgress() {
            return id != null && connected && !creative && !spectator;
        }
    }

    record BlockPosition(int dimension, int x, int y, int z) {}
    record BlockSample(String id, int meta, NBTTagCompound tags, Predicate<String> matchesId) {
        BlockSample(String id, int meta, NBTTagCompound tags) {
            this(id, meta, tags, configured -> id != null && id.equals(configured));
        }
    }
    record HeldItem(String id, int meta, boolean damageable, NBTTagCompound tags, Predicate<String> matchesId) {}
    record BlockBreak(Actor actor, int tick, BlockPosition position, BlockSample block) {}
    record Kill(Actor actor, String entityId, String damageType, Predicate<String> subtypeOf,
                Supplier<NBTTagCompound> tags) {}
    record Interact(Actor actor, HeldItem item, BlockSample block, boolean hit) {}
    record Changes(Map<UUID, Set<UUID>> players, Set<UUID> globalQuests) {}
}
