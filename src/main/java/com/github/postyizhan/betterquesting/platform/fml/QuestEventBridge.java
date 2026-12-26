package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.platform.fml.PartyRewardDistribution.Payout;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestTickDriver.TaskRef;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.NBTTagCompound;

/** Dispatches server gameplay snapshots for one server session. */
final class QuestEventBridge {
    static final int TASKS_PER_PLAYER_TICK = 32;
    private final QuestDatabase quests;
    private final PartyManager parties;
    private final DirtyPlayerSink dirtyPlayers;
    private final Consumer<Changes> sync;
    private final LongSupplier clock;
    private final PartyRewardDistribution partyRewards;
    private final Set<BlockPosition> brokenThisTick = new HashSet<>();
    private final Map<UUID, Integer> taskCounts = new HashMap<>();
    private final Map<UUID, ArrayDeque<PendingTask>> pending = new HashMap<>();
    private int breakTick;
    private int budgetTick;

    QuestEventBridge(QuestDatabase quests, PartyManager parties, DirtyPlayerSink dirtyPlayers,
                     Consumer<Changes> sync, LongSupplier clock) {
        this(quests, parties, dirtyPlayers, sync, clock, null);
    }

    QuestEventBridge(QuestDatabase quests, PartyManager parties, DirtyPlayerSink dirtyPlayers,
                     Consumer<Changes> sync, LongSupplier clock, PartyRewardDistribution partyRewards) {
        this.quests = quests;
        this.parties = parties;
        this.dirtyPlayers = dirtyPlayers;
        this.sync = sync;
        this.clock = clock;
        this.partyRewards = partyRewards;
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

    void onCrafted(Actor actor, int tick, HeldItem item, int amount) {
        if (!actor.canProgress() || amount <= 0) return;
        Batch batch = new Batch(tick, actor.id());
        quests.orderedEntries().forEach(entry -> {
            if (!(entry.getValue() instanceof QuestInstance quest)) return;
            for (var entryTask : quest.getTasks().getEntries()) {
                if (!(entryTask.getValue() instanceof TaskCrafting task) || !task.allowCraft) continue;
                var ref = new TaskRef(entry.getKey(), quest, entryTask.getID(), task);
                batch.share(ref, player -> task.applyCrafted(player, item.matchesId(), item.meta(),
                    item.damageable(), item.tags(), amount), false);
            }
        });
        batch.finish();
    }

    TaskRef findTask(UUID questId, int index) {
        if (questId == null || index < 0 || !(quests.get(questId) instanceof QuestInstance quest)) return null;
        ITask task = quest.getTasks().getValue(index);
        return task == null ? null : new TaskRef(questId, quest, index, task);
    }

    int onDetectSnapshot(UUID owner, int tick, UUID questId, List<TaskRetrieval.ObservedItem> observed) {
        if (owner == null || questId == null || observed == null || observed.isEmpty()) return 0;
        if (!(quests.get(questId) instanceof QuestInstance quest) || !canProgress(quest, owner)) return 0;
        Batch batch = new Batch(tick, owner);
        for (var entryTask : quest.getTasks().getEntries()) {
            if (!(entryTask.getValue() instanceof TaskRetrieval task) || task.consume) continue;
            var ref = new TaskRef(questId, quest, entryTask.getID(), task);
            batch.share(ref, player -> task.retrieveItems(player, observed), false);
        }
        batch.finish();
        return batch.changed.size();
    }

    int onSubmit(UUID owner, int tick, TaskRef ref, HeldItem item, int amount, IntConsumer debit) {
        if (ref == null || !(ref.task() instanceof TaskRetrieval task) || !eligible(ref, owner)
            || !reserve(tick, owner)) return 0;
        int taken = task.submitItem(owner, item.matchesId(), item.meta(), item.damageable(), item.tags(), amount);
        if (taken == 0) return 0;
        debit.accept(taken);
        Batch batch = new Batch(tick, owner);
        batch.record(owner, ref.questId());
        batch.share(ref, player -> !player.equals(owner) && task.submitItem(player, item.matchesId(),
            item.meta(), item.damageable(), item.tags(), taken) > 0, true);
        batch.finish();
        return taken;
    }

    boolean skipOptional(Actor actor, int tick, UUID questId, int index) {
        if (!actor.canProgress()) return false;
        TaskRef ref = findTask(questId, index);
        UUID player = actor.id();
        if (ref == null || !(ref.task() instanceof TaskOptionalRetrieval task) || !eligible(ref, player)
            || !quests.isUnlockedFor(ref.quest(), player) || !reserve(tick, player) || !task.skip(player)) return false;
        onTaskChanged(player, questId);
        return true;
    }

    void onTaskChanged(UUID player, UUID questId) {
        Map<UUID, Set<UUID>> changed = new HashMap<>();
        recordChange(changed, player, questId);
        finish(changed, Set.of(player), quests.orderedEntries().toList(), player);
    }

    /** Publishes an already committed quest change without scheduling another save. */
    void onQuestProgressCommitted(UUID player, UUID questId, boolean globalCompletion) {
        sync.accept(new Changes(Map.of(player, Set.of(questId)), globalCompletion ? Set.of(questId) : Set.of()));
    }

    boolean reserve(int tick, UUID player) {
        if (budgetTick != tick) {
            budgetTick = tick;
            taskCounts.clear();
        }
        int count = taskCounts.getOrDefault(player, 0);
        if (count >= TASKS_PER_PLAYER_TICK) return false;
        taskCounts.put(player, count + 1);
        return true;
    }

    void drainPending(int tick) {
        if (pending.isEmpty()) return;
        Map<UUID, Map<UUID, Set<UUID>>> changedBySource = new LinkedHashMap<>();
        var playerQueues = pending.entrySet().iterator();
        while (playerQueues.hasNext()) {
            var entry = playerQueues.next();
            UUID player = entry.getKey();
            ArrayDeque<PendingTask> queue = entry.getValue();
            while (!queue.isEmpty() && reserve(tick, player)) {
                PendingTask update = queue.removeFirst();
                TaskRef ref = update.ref();
                if (quests.get(ref.questId()) != ref.quest() || ref.quest().getTasks().getValue(ref.index()) != ref.task()
                    || !participants(update.source()).contains(player) || !eligible(ref, player)) continue;
                if (update.apply().test(player)) {
                    recordChange(changedBySource.computeIfAbsent(update.source(), id -> new HashMap<>()),
                        player, ref.questId());
                }
            }
            if (queue.isEmpty()) playerQueues.remove();
        }
        if (changedBySource.isEmpty()) return;
        var definitions = quests.orderedEntries().toList();
        changedBySource.forEach((source, changed) -> {
            var participants = new LinkedHashSet<UUID>();
            if (changed.containsKey(source)) participants.add(source);
            participants.addAll(changed.keySet());
            finish(changed, participants, definitions, source);
        });
    }

    boolean eligible(TaskRef ref, UUID player) {
        return !ref.task().isComplete(player) && canProgress(ref.quest(), player);
    }

    private Set<UUID> participants(UUID source) {
        Set<UUID> participants = new LinkedHashSet<>();
        participants.add(source);
        var party = parties == null ? null : parties.getParty(source);
        if (party != null) participants.addAll(party.getValue().getMembers());
        return participants;
    }

    private int apply(Actor actor, BiPredicate<ITask, UUID> applyTask) {
        Set<UUID> participants = participants(actor.id());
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
        return finish(changed, participants, definitions, actor.id());
    }

    private int finish(Map<UUID, Set<UUID>> changed, Set<UUID> participants,
                       List<Map.Entry<UUID, IQuest>> definitions, UUID source) {
        if (changed.isEmpty()) return 0;
        Set<UUID> global = new HashSet<>();
        Set<QuestPlayer> completedThisEvent = new HashSet<>();
        List<Payout> payouts = new ArrayList<>();
        var party = partyRewards == null || parties == null ? null : parties.getParty(source);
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
                    boolean firstCompletion = quest.getCompletionInfo(player) == null;
                    if (player.equals(source)) {
                        boolean ownsNewCompletion = firstCompletion || quest.isPartyRewardExcluded(player);
                        quest.setComplete(player, completedAt);
                        if (ownsNewCompletion && party != null) {
                            var recipients = partyRewards.select(party.getValue(), source, entry.getKey(), quest, completedAt);
                            for (Payout payout : recipients) {
                                payouts.add(payout);
                                completedThisEvent.add(new QuestPlayer(entry.getKey(), payout.player()));
                                recordChange(changed, payout.player(), entry.getKey());
                            }
                        }
                    } else {
                        if (!firstCompletion) continue;
                        quest.setPartyProgressComplete(player, completedAt);
                    }
                    completedThisEvent.add(questPlayer);
                    recordChange(changed, player, entry.getKey());
                    if (quest.getProperty(NativeProps.GLOBAL)) global.add(entry.getKey());
                    completed = true;
                }
            }
        } while (completed);

        if (!payouts.isEmpty()) partyRewards.issue(payouts);
        Map<UUID, Set<UUID>> completedMap = new HashMap<>();
        for (QuestPlayer qp : completedThisEvent) {
            completedMap.computeIfAbsent(qp.player(), ignored -> new HashSet<>()).add(qp.quest());
        }
        sync.accept(new Changes(changed, global, completedMap));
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

    final class Batch {
        private final int tick;
        private final UUID source;
        private final Set<UUID> participants;
        private final Map<UUID, Set<UUID>> changed = new HashMap<>();

        Batch(int tick, UUID source) {
            this.tick = tick;
            this.source = source;
            this.participants = participants(source);
        }

        boolean hasEligibleRecipient(TaskRef ref) {
            return participants.stream().anyMatch(player -> eligible(ref, player));
        }

        void share(TaskRef ref, Predicate<UUID> apply, boolean sourceReserved) {
            for (UUID player : participants) {
                if (!eligible(ref, player)) continue;
                if ((sourceReserved && player.equals(source)) || reserve(tick, player)) {
                    if (apply.test(player)) record(player, ref.questId());
                } else {
                    pending.computeIfAbsent(player, ignored -> new ArrayDeque<>())
                        .addLast(new PendingTask(source, ref, apply));
                }
            }
        }

        private void record(UUID player, UUID quest) {
            recordChange(changed, player, quest);
        }

        void finish() {
            if (!changed.isEmpty()) QuestEventBridge.this.finish(changed, participants, quests.orderedEntries().toList(), source);
        }
    }

    private record PendingTask(UUID source, TaskRef ref, Predicate<UUID> apply) {}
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
    record Changes(Map<UUID, Set<UUID>> players, Set<UUID> globalQuests, Map<UUID, Set<UUID>> completedQuests) {
        Changes(Map<UUID, Set<UUID>> players, Set<UUID> globalQuests) {
            this(players, globalQuests, Map.of());
        }
    }
}
