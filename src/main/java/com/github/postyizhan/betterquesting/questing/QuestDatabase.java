package com.github.postyizhan.betterquesting.questing;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.storage.UuidDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class QuestDatabase extends UuidDatabase<IQuest> implements IQuestDatabase {
    private static final Logger LOGGER = LogManager.getLogger(QuestDatabase.class);
    public static final QuestDatabase INSTANCE = new QuestDatabase();
    private final Set<UUID> retiredQuestIds = new HashSet<>();
    private DirtyPlayerSink dirtyPlayers;

    public QuestDatabase() {
        this(DirtyPlayerSink.NO_OP);
    }

    public QuestDatabase(DirtyPlayerSink dirtyPlayers) {
        this.dirtyPlayers = dirtyPlayers == null ? DirtyPlayerSink.NO_OP : dirtyPlayers;
    }

    public synchronized void setDirtyPlayerSink(DirtyPlayerSink dirtyPlayers) {
        this.dirtyPlayers = dirtyPlayers == null ? DirtyPlayerSink.NO_OP : dirtyPlayers;
        values().forEach(quest -> {
            if (quest instanceof QuestInstance instance) instance.setDirtyPlayerSink(this.dirtyPlayers);
        });
    }

    public synchronized QuestDatabase copyForDefinitionEdit() {
        QuestDatabase copy = new QuestDatabase();
        copy.putAll(this);
        copy.retiredQuestIds.addAll(retiredQuestIds);
        return copy;
    }

    public void replaceDefinitions(QuestDatabase definitions) {
        synchronized (this) {
            Set<UUID> priorRetired = new HashSet<>(retiredQuestIds);
            for (Map.Entry<UUID, IQuest> entry : super.entrySet()) {
                UUID id = entry.getKey();
                if (id != null && !definitions.containsKey(id)) {
                    priorRetired.add(id);
                }
            }
            clear();
            putAll(definitions);
            retiredQuestIds.addAll(priorRetired);
            retiredQuestIds.addAll(definitions.retiredQuestIds);
            retiredQuestIds.removeIf(super::containsKey);
            setDirtyPlayerSink(dirtyPlayers);
        }
    }

    /**
     * Replaces definitions while retiring removed quest IDs and marking players who held progress
     * on any removed quest dirty (used by direct callers outside {@code QuestEditTransaction}).
     */
    public void replaceDefinitionsAndMarkDirty(QuestDatabase definitions) {
        Set<UUID> affectedPlayers = new HashSet<>();
        synchronized (this) {
            for (Map.Entry<UUID, IQuest> entry : super.entrySet()) {
                UUID id = entry.getKey();
                if (id != null && !definitions.containsKey(id)) {
                    affectedPlayers.addAll(progressUsers(entry.getValue()));
                }
            }
            replaceDefinitions(definitions);
        }
        markDefinitionProgressDirty(affectedPlayers);
    }

    public void retireAllAndClear() {
        Set<UUID> affectedPlayers = new HashSet<>();
        DirtyPlayerSink sink;
        synchronized (this) {
            for (Map.Entry<UUID, IQuest> entry : entrySet()) {
                UUID questId = entry.getKey();
                if (questId != null) retiredQuestIds.add(questId);
                affectedPlayers.addAll(progressUsers(entry.getValue()));
            }
            super.clear();
            sink = dirtyPlayers;
        }
        if (!affectedPlayers.isEmpty()) sink.markDirty(affectedPlayers);
    }

    public synchronized void retireQuest(UUID id) {
        super.remove(id);
        retiredQuestIds.add(id);
    }

    public synchronized boolean isQuestRetired(UUID id) {
        return retiredQuestIds.contains(id);
    }

    public synchronized boolean isUnlockedFor(QuestInstance quest, UUID player) {
        return quest.isUnlocked(player, id -> {
            IQuest prerequisite = get(id);
            return prerequisite != null && prerequisite.isComplete(player);
        });
    }

    public synchronized Set<UUID> retiredQuestIds() {
        return Set.copyOf(retiredQuestIds);
    }

    @Override
    public synchronized void clear() {
        super.clear();
        retiredQuestIds.clear();
    }

    public void markDefinitionProgressDirty(Set<UUID> affectedPlayers) {
        if (affectedPlayers.isEmpty()) return;
        try {
            dirtyPlayers.markDirty(affectedPlayers);
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not mark progress affected by a saved quest edit", failure);
        }
    }

    @Override
    public synchronized IQuest createNew(UUID questId) {
        IQuest quest = new QuestInstance(dirtyPlayers);
        put(questId, quest);
        return quest;
    }

    @Override
    public IQuest remove(Object key) {
        if (!(key instanceof UUID questId)) return null;
        Removal removal;
        synchronized (this) {
            removal = removeLocked(questId);
        }
        removal.dirtyPlayers().markDirty(removal.affectedPlayers());
        return removal.quest();
    }

    @Override
    public UUID removeValue(IQuest value) {
        UUID questId;
        Removal removal;
        synchronized (this) {
            questId = lookupKey(value);
            if (questId == null || !containsKey(questId)) return null;
            removal = removeLocked(questId);
        }
        removal.dirtyPlayers().markDirty(removal.affectedPlayers());
        return questId;
    }

    private Removal removeLocked(UUID questId) {
        Set<UUID> affectedPlayers = progressUsers(get(questId));
        IQuest removed = super.remove(questId);
        if (removed != null) {
            retiredQuestIds.add(questId);
            values().forEach(quest -> removeRequirement(quest, questId));
        }
        return new Removal(removed, affectedPlayers, dirtyPlayers);
    }

    private Set<UUID> progressUsers(IQuest quest) {
        Set<UUID> players = new HashSet<>();
        if (quest instanceof QuestInstance instance) instance.getUsersWithProgressData(players);
        return players;
    }

    private void removeRequirement(IQuest quest, UUID questId) {
        if (quest != null) {
            synchronized (quest) {
                quest.getRequirements().remove(questId);
            }
        }
    }

    private record Removal(IQuest quest, Set<UUID> affectedPlayers, DirtyPlayerSink dirtyPlayers) {
    }

    @Override
    public synchronized NBTTagList writeToNBT(NBTTagList nbt, List<UUID> subset) {
        orderedEntries().forEach(entry -> {
            if (subset != null && !subset.contains(entry.getKey())) return;
            if (entry.getValue() == null) return;
            NBTTagCompound tag = entry.getValue().writeToNBT(new NBTTagCompound());
            UuidValueType.QUEST.writeId(entry.getKey(), tag);
            nbt.appendTag(tag);
        });
        return nbt;
    }

    @Override
    public synchronized void readFromNBT(NBTTagList nbt, boolean merge) {
        if (!merge) clear();
        readDefinitions(nbt, (id, tag) -> createNew(id).readFromNBT(tag));
    }

    /** Restores definitions into a new database for publication after storage validation. */
    public static QuestDatabase readDefinitions(NBTTagList nbt) {
        QuestDatabase restored = new QuestDatabase();
        restored.readDefinitions(nbt, (id, tag) ->
            restored.put(id, QuestInstance.readDefinition(restored.dirtyPlayers, tag)));
        return restored;
    }

    private void readDefinitions(NBTTagList nbt, BiConsumer<UUID, NBTTagCompound> readNewQuest) {
        for (int i = 0; i < nbt.tagCount(); i++) {
            NBTTagCompound tag = NbtCompat.getCompoundAt(nbt, i);
            if (tag == null) continue;
            UUID questId = readQuestId(tag);
            if (questId == null) continue;
            IQuest quest = get(questId);
            if (quest == null) {
                readNewQuest.accept(questId, tag);
            } else {
                quest.readFromNBT(tag);
            }
        }
    }

    @Override
    public synchronized NBTTagList writeProgressToNBT(NBTTagList nbt, List<UUID> users) {
        for (Map.Entry<UUID, IQuest> entry : orderedEntries().toList()) {
            if (entry.getValue() == null) continue;
            NBTTagCompound tag = entry.getValue().writeProgressToNBT(new NBTTagCompound(), users);
            if (NbtCompat.getListOrEmpty(tag, "completed").tagCount() == 0
                && NbtCompat.getListOrEmpty(tag, "tasks").tagCount() == 0
                && !tag.hasKey(QuestInstance.COMMAND_PROGRESS_TAG)) continue;
            UuidValueType.QUEST.writeId(entry.getKey(), tag);
            nbt.appendTag(tag);
        }
        return nbt;
    }

    @Override
    public synchronized void readProgressFromNBT(NBTTagList nbt, boolean merge) {
        for (int i = 0; i < nbt.tagCount(); i++) {
            NBTTagCompound tag = NbtCompat.getCompoundAt(nbt, i);
            if (tag == null) continue;
            UUID questId = readQuestId(tag);
            if (questId == null) continue;
            IQuest quest = get(questId);
            if (quest != null) quest.readProgressFromNBT(tag, merge);
        }
    }

    private static UUID readQuestId(NBTTagCompound tag) {
        Optional<UUID> current = UuidValueType.QUEST.tryReadId(tag);
        if (current.isPresent()) return current.get();
        if (NbtCompat.getTagId(tag, "questID") != 3) return null;
        try {
            return UuidConverter.convertLegacyId(tag.getInteger("questID"));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
