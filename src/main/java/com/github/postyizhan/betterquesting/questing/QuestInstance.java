package com.github.postyizhan.betterquesting.questing;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.IPropertyType;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.storage.IDatabaseNBT;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.questing.rewards.RewardStorage;
import com.github.postyizhan.betterquesting.questing.tasks.TaskStorage;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import com.github.postyizhan.betterquesting.storage.PropertyContainer;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class QuestInstance implements IQuest {
    public static final String COMMAND_PROGRESS_TAG = "commandProgress";
    public static final int COMMAND_PROGRESS_COMPLETE = 100;
    private static final Logger LOGGER = LogManager.getLogger("BetterQuesting/QuestInstance");
    private static final String PARTY_REWARD = "bqPartyReward";
    private static final byte PROGRESS_ONLY = 1;
    private static final byte SHARED_REWARD = 2;

    private final TaskStorage tasks;
    private final RewardStorage rewards;
    private final Map<UUID, NBTTagCompound> completeUsers;
    private final Map<UUID, Integer> commandProgress;
    private Set<UUID> preRequisites = new HashSet<>();
    private final Map<UUID, RequirementType> prereqTypes = new HashMap<>();
    private final PropertyContainer qInfo = new PropertyContainer();
    private DirtyPlayerSink dirtyPlayers;

    public QuestInstance() {
        this(DirtyPlayerSink.NO_OP);
    }

    public QuestInstance(DirtyPlayerSink dirtyPlayers) {
        this(dirtyPlayers, true);
    }

    private QuestInstance(DirtyPlayerSink dirtyPlayers, boolean initializeDefaults) {
        tasks = new TaskStorage();
        rewards = new RewardStorage();
        completeUsers = new HashMap<>();
        commandProgress = new HashMap<>();
        this.dirtyPlayers = dirtyPlayers == null ? DirtyPlayerSink.NO_OP : dirtyPlayers;
        if (initializeDefaults) setupProps();
    }

    static QuestInstance readDefinition(DirtyPlayerSink dirtyPlayers, NBTTagCompound nbt) {
        // readFromNBT replaces the properties before applying their defaults.
        QuestInstance quest = new QuestInstance(dirtyPlayers, false);
        quest.readFromNBT(nbt);
        return quest;
    }

    private QuestInstance(QuestInstance source, TaskStorage tasks, RewardStorage rewards) {
        this.tasks = tasks;
        this.rewards = rewards;
        completeUsers = source.completeUsers;
        commandProgress = source.commandProgress;
        dirtyPlayers = source.dirtyPlayers;
        qInfo.readFromNBT(source.writeProperties());
        preRequisites.addAll(source.preRequisites);
        prereqTypes.putAll(source.prereqTypes);
    }

    /** Copies quest properties and requirements, sharing the runtime state. */
    public QuestInstance copyForDefinitionEdit() {
        return copyForDefinitionEdit(null, null);
    }

    /** Uses staged replacement tables where provided, sharing the other runtime state. */
    public QuestInstance copyForDefinitionEdit(TaskStorage tasks, RewardStorage rewards) {
        return new QuestInstance(this, tasks == null ? this.tasks : tasks, rewards == null ? this.rewards : rewards);
    }

    public NBTTagCompound writeProperties() {
        return qInfo.writeToNBT(new NBTTagCompound());
    }

    public void setDirtyPlayerSink(DirtyPlayerSink dirtyPlayers) {
        this.dirtyPlayers = dirtyPlayers == null ? DirtyPlayerSink.NO_OP : dirtyPlayers;
    }

    private void setupProps() {
        setupValue(NativeProps.NAME, "New Quest");
        setupValue(NativeProps.DESC, "No Description");
        setupValue(NativeProps.SOUND_COMPLETE);
        setupValue(NativeProps.SOUND_UPDATE);
        setupValue(NativeProps.COMPLETION_PARTICLE);
        setupValue(NativeProps.COMPLETION_ANIMATION);
        setupValue(NativeProps.PARTICLE_COUNT);
        setupValue(NativeProps.NOTIFICATION_STYLE);
        setupValue(NativeProps.NOTIFICATION_SHOW_ICON);
        setupValue(NativeProps.NOTIFICATION_TITLE);
        setupValue(NativeProps.NOTIFICATION_SUBTITLE);
        setupValue(NativeProps.NOTIFICATION_DURATION);
        setupValue(NativeProps.NOTIFICATION_FADE_IN);
        setupValue(NativeProps.NOTIFICATION_FADE_OUT);
        setupValue(NativeProps.NOTIFICATION_TITLE_SCALE);
        setupValue(NativeProps.NOTIFICATION_SUBTITLE_SCALE);
        setupValue(NativeProps.NOTIFICATION_ICON_SCALE);
        setupValue(NativeProps.NOTIFICATION_ICON_OFFSET_Y);
        setupValue(NativeProps.NOTIFICATION_POS_X);
        setupValue(NativeProps.NOTIFICATION_POS_Y);
        setupValue(NativeProps.NOTIFICATION_EFFECT);
        setupValue(NativeProps.LOGIC_QUEST, EnumLogic.AND);
        setupValue(NativeProps.LOGIC_TASK, EnumLogic.AND);
        setupValue(NativeProps.REPEAT_TIME, -1);
        setupValue(NativeProps.REPEAT_REL, true);
        setupValue(NativeProps.LOCKED_PROGRESS, false);
        setupValue(NativeProps.AUTO_CLAIM, false);
        setupValue(NativeProps.SILENT, false);
        setupValue(NativeProps.MAIN, false);
        setupValue(NativeProps.GLOBAL_SHARE, false);
        setupValue(NativeProps.SIMULTANEOUS, false);
        setupValue(NativeProps.COUNT_AS_QUEST, true);
        setupValue(NativeProps.VISIBILITY, EnumQuestVisibility.NORMAL);
    }

    private <T> void setupValue(IPropertyType<T> property) {
        setupValue(property, property.getDefault());
    }

    private <T> void setupValue(IPropertyType<T> property, T defaultValue) {
        qInfo.setProperty(property, qInfo.getProperty(property, defaultValue));
    }

    @Override
    public boolean hasClaimed(UUID uuid) {
        if (rewards.size() <= 0) return true;
        synchronized (completeUsers) {
            NBTTagCompound entry = getCompletionInfo(uuid);
            boolean ownClaimed = entry != null && entry.getBoolean("claimed");
            if (ownClaimed || partyReward(entry) != 0) return ownClaimed;
            if (qInfo.getProperty(NativeProps.GLOBAL) && !qInfo.getProperty(NativeProps.GLOBAL_SHARE)) {
                return completeUsers.values().stream().anyMatch(other -> other != null && other.getBoolean("claimed"));
            }
            return false;
        }
    }

    @Override
    public void setComplete(UUID uuid, long timestamp) {
        recordCompletion(uuid, timestamp, (byte) 0);
    }

    /** Copies completion earned through another member's event. */
    public void setPartyProgressComplete(UUID uuid, long timestamp) {
        recordCompletion(uuid, timestamp, PROGRESS_ONLY);
    }

    /** Records an eligible party beneficiary while preserving an existing claim and completion time. */
    public void setPartyRewardComplete(UUID uuid, long timestamp) {
        recordCompletion(uuid, timestamp, SHARED_REWARD);
    }

    public boolean isPartyRewardExcluded(UUID uuid) {
        return partyReward(getCompletionInfo(uuid)) == PROGRESS_ONLY;
    }

    private static byte partyReward(NBTTagCompound entry) {
        return entry != null && NbtCompat.getTagId(entry, PARTY_REWARD) == 1 ? entry.getByte(PARTY_REWARD) : 0;
    }

    private void recordCompletion(UUID uuid, long timestamp, byte partyReward) {
        if (uuid == null) return;
        boolean keepCompletion;
        synchronized (completeUsers) {
            NBTTagCompound entry = getCompletionInfo(uuid);
            if (entry != null && partyReward == PROGRESS_ONLY) return;
            keepCompletion = entry != null && partyReward == SHARED_REWARD;
            if (entry == null) {
                entry = new NBTTagCompound();
                completeUsers.put(uuid, entry);
            }
            if (partyReward != 0) entry.setByte(PARTY_REWARD, partyReward);
            else if (partyReward(entry) == PROGRESS_ONLY) entry.removeTag(PARTY_REWARD);
            if (!keepCompletion) {
                entry.setBoolean("claimed", false);
                entry.setLong("timestamp", timestamp);
            }
            commandProgress.remove(uuid);
        }
        dirtyPlayers.markDirty(uuid);
        if (keepCompletion) return;
        for (DBEntry<ITask> entry : tasks.getEntries()) {
            ITask task = entry.getValue();
            if (task != null && task.ignored(uuid)) task.setComplete(uuid);
        }
    }

    @Override
    public boolean isComplete(UUID uuid) {
        if (qInfo.getProperty(NativeProps.GLOBAL)) {
            synchronized (completeUsers) {
                return completeUsers.containsKey(uuid)
                    || completeUsers.values().stream().anyMatch(entry -> partyReward(entry) != PROGRESS_ONLY);
            }
        }
        return getCompletionInfo(uuid) != null;
    }

    @Override
    public NBTTagCompound getCompletionInfo(UUID uuid) {
        synchronized (completeUsers) {
            return completeUsers.get(uuid);
        }
    }

    @Override
    public void setCompletionInfo(UUID uuid, NBTTagCompound nbt) {
        if (uuid == null) return;
        synchronized (completeUsers) {
            if (nbt == null) completeUsers.remove(uuid);
            else {
                completeUsers.put(uuid, nbt);
                commandProgress.remove(uuid);
            }
        }
        dirtyPlayers.markDirty(uuid);
    }

    @Override
    public void resetUser(UUID uuid, boolean fullReset) {
        Set<UUID> dirty;
        synchronized (completeUsers) {
            dirty = new HashSet<>();
            if (uuid == null) dirty.addAll(completeUsers.keySet()); else dirty.add(uuid);
            if (uuid == null) {
                dirty.addAll(commandProgress.keySet());
                commandProgress.clear();
            } else {
                commandProgress.remove(uuid);
            }
            if (fullReset) {
                if (uuid == null) completeUsers.clear(); else completeUsers.remove(uuid);
            } else if (uuid == null) {
                completeUsers.values().forEach(value -> {
                    value.setBoolean("claimed", false);
                    value.setLong("timestamp", 0);
                });
            } else {
                NBTTagCompound entry = getCompletionInfo(uuid);
                if (entry != null) {
                    entry.setBoolean("claimed", false);
                    entry.setLong("timestamp", 0);
                }
            }
        }
        tasks.getEntries().forEach(entry -> entry.getValue().resetUser(uuid));
        dirtyPlayers.markDirty(dirty);
    }

    public int getCommandProgress(UUID uuid) {
        synchronized (completeUsers) {
            return commandProgress.getOrDefault(uuid, 0);
        }
    }

    /** Records partial progress. Completion is represented by the normal quest completion record. */
    public void setCommandProgress(UUID uuid, int value) {
        if (uuid == null || value < 0 || value >= COMMAND_PROGRESS_COMPLETE) {
            throw new IllegalArgumentException("Invalid partial command progress");
        }
        synchronized (completeUsers) {
            if (value == 0) commandProgress.remove(uuid);
            else if (!completeUsers.containsKey(uuid)) commandProgress.put(uuid, value);
        }
        dirtyPlayers.markDirty(uuid);
    }

    private TaskLogicCounts countTaskLogic(UUID uuid) {
        int done = 0;
        int numTasks = tasks.size();
        for (DBEntry<ITask> entry : tasks.getEntries()) {
            ITask task = entry.getValue();
            if (task == null) continue;
            if (task.isComplete(uuid)) done++;
            if (task.ignored(uuid)) {
                // values are only used for logic checking
                numTasks--;
                if (task.isComplete(uuid)) done--;
            }
        }
        return new TaskLogicCounts(done, numTasks);
    }

    /**
     * Number of tasks counted as complete for the task logic of one player, following the counting loop of
     * upstream {@code betterquesting.questing.QuestInstance.update(EntityPlayer)} (QuestInstance.java:171-196)
     * without the {@code detect} / {@code update} side effects.
     * <p>
     * This differs from the count used by {@link #canSubmit(UUID)}: {@code canSubmit} counts an ignored task as
     * done ({@code isComplete || ignored}) over the full {@code tasks.size()}; here an ignored task is removed
     * from both the numerator and the denominator, exactly as upstream {@code update} does for its logic check.
     * Because of that the returned value is not "how many tasks the player finished": an ignored and completed
     * task is not counted here.
     * <p>
     * A {@code null} task entry is skipped: it is neither counted as done nor removed from the total, matching
     * the {@code task != null} guard of {@link #canSubmit(UUID)} (upstream would throw here).
     * <p>
     * {@code uuid == null} is not rejected; it is forwarded to {@code isComplete}, so the result depends on the
     * task implementations (which generally report {@code false} for {@code null}).
     *
     * @param uuid the player to count completed tasks for, may be {@code null}
     * @return the number of tasks counted as complete for the task logic, never negative
     */
    public int taskLogicDone(UUID uuid) {
        return countTaskLogic(uuid).done();
    }

    /**
     * Number of tasks that take part in the task logic of one player, following the counting loop of upstream
     * {@code betterquesting.questing.QuestInstance.update(EntityPlayer)} (QuestInstance.java:171-196): the
     * total task count minus every task that is {@link ITask#ignored(UUID)} for the player.
     * <p>
     * This differs from {@link #canSubmit(UUID)}, which always evaluates the logic over the full
     * {@code tasks.size()} regardless of ignored tasks. Upstream {@code update} uses this reduced count.
     * <p>
     * {@code uuid == null} is not rejected; it is forwarded to {@code ignored}, so the result depends on the task
     * implementations (which generally report {@code false} for {@code null}, leaving every task counted).
     * A {@code null} task entry is skipped and stays in the total.
     *
     * @param uuid the player to count tasks for, may be {@code null}
     * @return the number of tasks participating in the task logic, never negative
     */
    public int taskLogicTotal(UUID uuid) {
        return countTaskLogic(uuid).total();
    }

    /**
     * Whether the task logic ({@link NativeProps#LOGIC_TASK}) is satisfied for one player, following upstream
     * {@code betterquesting.questing.QuestInstance.update(EntityPlayer)} (QuestInstance.java:198-199):
     * {@code numTasks <= 0 || LOGIC_TASK.getResult(done, numTasks)}.
     * <p>
     * {@code done} / {@code numTasks} are the values of {@link #taskLogicDone(UUID)} and
     * {@link #taskLogicTotal(UUID)}, taken from a single pass over the tasks, so the two counts are always
     * consistent with each other. A quest without tasks, or one whose tasks are all ignored for the player, is
     * always satisfied.
     * <p>
     * This is <em>not</em> the same check as the one inside {@link #canSubmit(UUID)}: {@code canSubmit} counts
     * ignored tasks as complete and keeps them in the total; here they are removed from both counts. Prerequisite
     * quests, completion / claim state and rewards are not considered.
     *
     * @param uuid the player to evaluate the task logic for, may be {@code null}
     * @return whether the task logic is satisfied
     */
    public boolean isTaskLogicSatisfied(UUID uuid) {
        TaskLogicCounts counts = countTaskLogic(uuid);
        return counts.total() <= 0 || qInfo.getProperty(NativeProps.LOGIC_TASK).getResult(counts.done(), counts.total());
    }

    private record TaskLogicCounts(int done, int total) {
    }

    /**
     * Applies one already-collected player snapshot to the poll-driven tasks of this quest, i.e. the
     * task types upstream advances from its living-update tick handler
     * ({@code bq_standard.handlers.EventHandler.onEntityLiving}, EventHandler.java:251-271) rather
     * than from a game event. Upstream dispatches {@code ITaskTickable.tickTask} there every tick
     * per player. This value-only overload keeps its original cumulative-XP contract. The server
     * uses {@link QuestTickDriver#visitTasks} to dispatch bounded samples and handles XP and
     * scoreboard baselines, edit mode, party eligibility and dirty marking at the bridge.
     * <p>
     * Dispatch is by task type; every other task type is skipped, because it is driven by game
     * events and takes no part in tick polling:
     * <ul>
     *     <li>{@link TaskLocation}: {@link TaskLocation#applyPosition}{@code (player, dimension, x, y, z)}.</li>
     *     <li>{@link TaskXP}: {@link TaskXP#applyPlayerXp}{@code (player, playerXp, task.requiredXp())}.
     *     {@code playerXp} is the player's <em>cumulative</em> XP; the target in raw XP is computed
     *     by the task itself from its own {@code levels} / {@code amount} settings through
     *     {@link TaskXP#requiredXp()}, the caller never passes it in.</li>
     *     <li>{@link TaskScoreboard}: {@code scoreboardPoints.getOrDefault(task.scoreName, 0)},
     *     then {@link TaskScoreboard#applyScore}{@code (player, points)}. The map key must be the
     *     <em>normalised</em> {@code scoreName}, exactly as it is stored on the task: upstream and
     *     this port replace every space with an underscore when the task reads its NBT
     * (TaskScoreboard.java:47-48), so a task configured as {@code "my score"} looks itself up
     *     under {@code "my_score"}. A caller keying by the raw objective display name with spaces
     *     silently scores {@code 0} for that task.</li>
     * </ul>
     * Each task is applied to exactly one player and the tasks keep their own per-player state, so
     * different players neither share nor influence each other's progress.
     * <p>
     * {@code player == null} returns {@code false} and applies nothing. {@code scoreboardPoints
     * == null} is treated as an empty map: the call does not throw and every scoreboard task
     * receives {@code 0} points.
     *
     * @param player the player the snapshot belongs to; {@code null} applies nothing
     * @param dimension the player's current dimension id
     * @param x the player's current x coordinate
     * @param y the player's current y coordinate
     * @param z the player's current z coordinate
     * @param playerXp the player's cumulative XP (total XP, not the current level's fraction)
     * @param scoreboardPoints scoreboard points by normalised {@code scoreName}; {@code null} is an
     *        empty map
     * @return {@code true} when at least one poll-driven task reported a change (stored progress or
     *         completion) for {@code player}, {@code false} when nothing changed
     */
    public boolean applyPlayerTick(UUID player, int dimension, double x, double y, double z,
                                    long playerXp, Map<String, Integer> scoreboardPoints) {
        if (player == null) return false;

        boolean changed = false;
        for (DBEntry<ITask> entry : tasks.getEntries()) {
            ITask task = entry.getValue();
            if (task instanceof TaskLocation location) {
                changed |= location.applyPosition(player, dimension, x, y, z);
            } else if (task instanceof TaskXP xp) {
                changed |= xp.applyPlayerXp(player, playerXp, xp.requiredXp());
            } else if (task instanceof TaskScoreboard scoreboard) {
                Integer points = scoreboardPoints == null ? null : scoreboardPoints.get(scoreboard.scoreName);
                changed |= scoreboard.applyScore(player, points == null ? 0 : points);
            }
        }
        return changed;
    }

    /**
     * Submit / reset check for one player, without needing a player object.
     * <p>
     * This is <em>not</em> an "are the tasks satisfied" check. It follows upstream
     * {@code betterquesting.questing.QuestInstance.canSubmit(EntityPlayer)} (QuestInstance.java:296-326) exactly,
     * taking a UUID instead of a player:
     * <ol>
     *     <li>{@code uuid == null} returns {@code false} (upstream: {@code player == null}).</li>
     *     <li>No completion entry for the player returns {@code true}: the quest has never been completed, so it
     *     may be submitted / detected at any time regardless of task state.</li>
     *     <li>Otherwise the quest is already completed. It is only still submittable when the entry is unclaimed
     *     and {@link NativeProps#REPEAT_TIME} is {@code >= 0} ("complete but repeatable"). In that case a quest with
     *     no tasks returns {@code true}; otherwise the task logic result over
     *     {@code task.isComplete(uuid) || task.ignored(uuid)} is <em>negated</em>, so {@code true} means the tasks
     *     are currently <em>not</em> satisfied. A repeatable quest is submitted by resetting it, which requires the
     *     task side to be incomplete (e.g. after {@link #resetUser(UUID, boolean)} or a time-based reset).</li>
     *     <li>Every other completed state (already claimed, or not repeatable) returns {@code false}.</li>
     * </ol>
     * Because of the negation, {@code true} for a completed quest does not mean its tasks are done: a completed,
     * unclaimed, repeatable quest whose tasks are all satisfied returns {@code false}.
     * <p>
     * Prerequisite quests (see {@link #isUnlocked(UUID, Predicate)}), rewards and online state are not considered;
     * callers in stages 6/7 must apply those themselves.
     */
    public boolean canSubmit(UUID uuid) {
        if (uuid == null) return false;

        synchronized (completeUsers) {
            NBTTagCompound entry = getCompletionInfo(uuid);
            if (entry == null) return true;

            if (!entry.getBoolean("claimed") && qInfo.getProperty(NativeProps.REPEAT_TIME) >= 0) {
                if (tasks.size() <= 0) return true;

                int done = 0;
                for (DBEntry<ITask> taskEntry : tasks.getEntries()) {
                    ITask task = taskEntry.getValue();
                    if (task != null && (task.isComplete(uuid) || task.ignored(uuid))) done++;
                }

                return !qInfo.getProperty(NativeProps.LOGIC_TASK).getResult(done, tasks.size());
            }

            return false;
        }
    }

    /**
     * Whether the prerequisite logic of this quest is satisfied, following upstream
     * {@code betterquesting.questing.QuestInstance.isUnlocked(UUID)} (QuestInstance.java:328-339).
     * <p>
     * Upstream looks up every prerequisite in the {@code QuestDatabase} singleton and counts the ones complete for
     * {@code uuid}. Here the cross-quest completion query is injected by the caller instead, so that
     * {@code QuestInstance} does not depend on the {@code QuestDatabase} global singleton: for each UUID in
     * {@link #getRequirements()} the predicate is asked whether that quest counts as complete.
     * <p>
     * A quest without prerequisites is always unlocked. Otherwise the result is
     * {@code LOGIC_QUEST.getResult(complete, requirements)}.
     * <p>
     * {@code uuid} is not inspected by this method and may be {@code null}; upstream only forwards it to the
     * prerequisite quests' completion lookup. If the given predicate is player-specific, handling a {@code null}
     * {@code uuid} is the caller's responsibility.
     *
     * @param uuid the player the prerequisite completion is evaluated for, may be {@code null}
     * @param otherQuestComplete answers whether a given quest ID is complete; must not be {@code null}
     * @return whether the prerequisite logic is satisfied
     * @throws IllegalArgumentException if {@code otherQuestComplete} is {@code null}. This is a programming error
     *         (the caller forgot to supply the lookup), not a runtime data problem.
     */
    public boolean isUnlocked(UUID uuid, Predicate<UUID> otherQuestComplete) {
        if (otherQuestComplete == null) throw new IllegalArgumentException("otherQuestComplete == null");

        if (preRequisites.isEmpty()) return true;

        int complete = 0;
        for (UUID requirement : preRequisites) {
            if (otherQuestComplete.test(requirement)) complete++;
        }

        return qInfo.getProperty(NativeProps.LOGIC_QUEST).getResult(complete, preRequisites.size());
    }

    /**
     * Whether this quest could still become unlocked, following upstream
     * {@code betterquesting.questing.QuestInstance.isUnlockable(UUID)} (QuestInstance.java:368-386).
     * <p>
     * As with {@link #isUnlocked(UUID, Predicate)}, the cross-quest completion query is injected by the caller so
     * that {@code QuestInstance} does not depend on the {@code QuestDatabase} global singleton.
     * <p>
     * A quest without prerequisites is always unlockable, and so is one whose {@code LOGIC_QUEST} is trivial
     * ({@link EnumLogic#isTrivial()}, i.e. AND or OR: it can never become permanently unreachable). Otherwise the
     * result is {@code LOGIC_QUEST.isUnlockable(complete, requirements)}. Like upstream, prerequisites are not
     * resolved recursively.
     * <p>
     * {@code uuid} is not inspected by this method and may be {@code null}; if the given predicate is
     * player-specific, handling a {@code null} {@code uuid} is the caller's responsibility.
     *
     * @param uuid the player the prerequisite completion is evaluated for, may be {@code null}
     * @param otherQuestComplete answers whether a given quest ID is complete; must not be {@code null}
     * @return whether the quest can still be unlocked
     * @throws IllegalArgumentException if {@code otherQuestComplete} is {@code null}. This is a programming error
     *         (the caller forgot to supply the lookup), not a runtime data problem.
     */
    public boolean isUnlockable(UUID uuid, Predicate<UUID> otherQuestComplete) {
        if (otherQuestComplete == null) throw new IllegalArgumentException("otherQuestComplete == null");

        if (preRequisites.isEmpty()) return true;

        EnumLogic logic = qInfo.getProperty(NativeProps.LOGIC_QUEST);
        if (logic.isTrivial()) return true;

        int complete = 0;
        for (UUID requirement : preRequisites) {
            if (otherQuestComplete.test(requirement)) complete++;
        }

        return logic.isUnlockable(complete, preRequisites.size());
    }

    @Override
    public IDatabaseNBT<ITask, NBTTagList, NBTTagList> getTasks() {
        return tasks;
    }

    /**
     * Whether the basic claim precondition holds for one player, following upstream
     * {@code betterquesting.questing.QuestInstance.canClaimBasically(EntityPlayer)} (QuestInstance.java:235-240):
     * the player must have a completion entry that is not yet claimed, and the quest must not be submittable.
     * <p>
     * Because {@link #hasClaimed(UUID)} is {@code true} whenever the quest has no rewards, this method is
     * always {@code false} for a reward-less quest.
     */
    public boolean canClaimBasically(UUID uuid) {
        NBTTagCompound entry = getCompletionInfo(uuid);
        if (entry == null || hasClaimed(uuid)) return false;
        byte ownership = partyReward(entry);
        return ownership == SHARED_REWARD || (ownership != PROGRESS_ONLY && !canSubmit(uuid));
    }

    /**
     * Whether the player may claim every reward of this quest, following upstream
     * {@code betterquesting.questing.QuestInstance.canClaim(EntityPlayer, boolean)} (QuestInstance.java:243-253)
     * with a UUID instead of a player and without the {@code forceChoice} / {@code RewardChoice} branch: the
     * basic claim precondition ({@link #canClaimBasically(UUID)}) must hold and every stored reward must
     * answer {@link IReward#canClaim(UUID)} with {@code true}.
     * <p>
     * A quest without rewards is never claimable through this method: {@link #hasClaimed(UUID)} is {@code true}
     * there, so {@code canClaimBasically} is {@code false} and the result is {@code false}, exactly as upstream.
     * A {@code null} reward entry is skipped (upstream would throw here).
     *
     * @param playerId the player to check, may be {@code null}
     * @return whether all rewards may be claimed by the player right now
     */
    public boolean canClaimAll(UUID playerId) {
        if (!canClaimBasically(playerId)) return false;
        for (DBEntry<IReward> entry : rewards.getEntries()) {
            IReward reward = entry.getValue();
            if (reward != null && !reward.canClaim(playerId)) return false;
        }
        return true;
    }

    /**
     * Hands out every reward of this quest to the player and marks the quest as claimed, the claim-side
     * counterpart of upstream {@code betterquesting.questing.QuestInstance.claimReward(EntityPlayer, boolean)}
     * (QuestInstance.java:256-293) with a UUID instead of a player, without {@code forceChoice}, party
     * ({@code syncQuestRewards}) expansion and quest-cache dirtying, and with a per-reward result.
     * <ol>
     *     <li>{@code playerId == null} or {@code target == null} returns {@code false} and grants nothing.</li>
     *     <li>{@link #canClaimAll(UUID)} being {@code false} returns {@code false} <em>before</em> anything is
     *     handed out: no reward's {@code claim} is called at all.</li>
     *     <li>Otherwise every stored reward's {@link IReward#claim(UUID, RewardClaimTarget)} is called once, in
     *     storage order. A {@code false} result is recorded but does <em>not</em> stop the loop, matching upstream,
     *     which neither checks the results nor rolls anything back. {@code null} entries are skipped.</li>
     *     <li>The quest is only marked claimed ({@link #setClaimed(UUID, long)} with
     *     {@link RewardClaimTarget#nowMillis()}) when every reward reported success; that is also the only case
     *     returning {@code true}.</li>
     * </ol>
     * <b>Risk:</b> on a partial failure the quest is <em>not</em> marked claimed, so the player sees the quest as
     * unclaimed and may retry, yet the rewards that already succeeded are not rolled back and will be handed out
     * again on that retry. Callers that cannot tolerate this must pre-validate the payout or handle the failure
     * themselves.
     *
     * @param playerId the claiming player, must not be {@code null}
     * @param target the player-side capabilities used for the payout, must not be {@code null}
     * @return {@code true} only when every reward was handed out in full and the quest is now claimed
     */
    public boolean claimRewards(UUID playerId, RewardClaimTarget target) {
        if (playerId == null || target == null) return false;
        if (!canClaimAll(playerId)) return false;
        if (rewards.getEntries().stream().anyMatch(entry -> entry.getValue() instanceof RewardLootGroup)) return false;

        if (!grantRewards(playerId, target)) return false;
        setClaimed(playerId, target.nowMillis());
        return true;
    }

    private boolean grantRewards(UUID playerId, RewardClaimTarget target) {
        boolean allClaimed = true;
        for (DBEntry<IReward> entry : rewards.getEntries()) {
            IReward reward = entry.getValue();
            if (reward != null && !reward.claim(playerId, target)) allClaimed = false;
        }
        return allClaimed;
    }

    /**
     * Resolves the display state of this quest for one player, following upstream
     * {@code betterquesting.questing.QuestInstance.getState(EntityPlayer)} (QuestInstance.java:401-415) with the
     * prerequisite completion lookup injected by the caller (see {@link #isUnlocked(UUID, Predicate)}).
     * <ol>
     *     <li>Complete and {@link #canClaimBasically(UUID)}: {@link EnumQuestState#UNCLAIMED}.</li>
     *     <li>Complete, {@code REPEAT_TIME > -1} and not claimed: {@link EnumQuestState#REPEATABLE}.</li>
     *     <li>Otherwise complete: {@link EnumQuestState#COMPLETED}.</li>
     *     <li>Not complete but unlocked: {@link EnumQuestState#UNLOCKED}; else {@link EnumQuestState#LOCKED}.</li>
     * </ol>
     * A quest without rewards never reports {@code UNCLAIMED} or {@code REPEATABLE}: {@link #hasClaimed(UUID)}
     * is {@code true} there, so a completed reward-less quest is always {@code COMPLETED}.
     * A {@code null} {@code uuid} is never complete ({@code canSubmit(null)} is {@code false}, and
     * {@link #isComplete(UUID)} only consults the completion map), so it resolves to {@code UNLOCKED} or
     * {@code LOCKED} depending on the prerequisites.
     * <p>
     * The predicate is only consulted on the "not complete" branch, but {@link #isUnlocked(UUID, Predicate)}
     * null-checks it before its empty-prerequisites early return, so a {@code null} predicate is rejected for
     * every incomplete quest, even one without prerequisites. A completed quest never looks at the predicate.
     *
     * @param uuid the player to resolve the state for
     * @param otherQuestComplete answers whether a given quest ID is complete; must not be {@code null} unless
     *        the quest is already complete for {@code uuid}
     * @return the state of this quest for the player
     * @throws IllegalArgumentException if {@code otherQuestComplete} is {@code null} and the quest is not
     *        complete for {@code uuid} (see {@link #isUnlocked(UUID, Predicate)})
     */
    public EnumQuestState getState(UUID uuid, Predicate<UUID> otherQuestComplete) {
        if (isComplete(uuid)) {
            if (canClaimBasically(uuid)) return EnumQuestState.UNCLAIMED;
            if (qInfo.getProperty(NativeProps.REPEAT_TIME) > -1 && !hasClaimed(uuid)) return EnumQuestState.REPEATABLE;
            return EnumQuestState.COMPLETED;
        } else if (isUnlocked(uuid, otherQuestComplete)) {
            return EnumQuestState.UNLOCKED;
        }
        return EnumQuestState.LOCKED;
    }

    @Override
    public IDatabaseNBT<IReward, NBTTagList, NBTTagList> getRewards() {
        return rewards;
    }

    @Override
    public Set<UUID> getRequirements() {
        return preRequisites;
    }

    @Override
    public void setRequirements(Iterable<UUID> requirements) {
        preRequisites.clear();
        requirements.forEach(preRequisites::add);
        prereqTypes.keySet().removeIf(key -> !preRequisites.contains(key));
    }

    @Override
    public RequirementType getRequirementType(UUID requirement) {
        return prereqTypes.getOrDefault(requirement, RequirementType.NORMAL);
    }

    @Override
    public void setRequirementType(UUID requirement, RequirementType type) {
        if (type == RequirementType.NORMAL) prereqTypes.remove(requirement); else prereqTypes.put(requirement, type);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setTag("properties", writeProperties());
        nbt.setTag("tasks", tasks.writeToNBT(new NBTTagList(), null));
        nbt.setTag("rewards", rewards.writeToNBT(new NBTTagList(), null));
        NBTTagList requirements = new NBTTagList();
        for (UUID requirement : preRequisites) {
            NBTTagCompound tag = UuidValueType.QUEST.writeId(requirement);
            if (prereqTypes.containsKey(requirement)) tag.setByte("type", prereqTypes.get(requirement).id());
            requirements.appendTag(tag);
        }
        nbt.setTag("preRequisites", requirements);
        return nbt;
    }

    @Override
    public synchronized void readFromNBT(NBTTagCompound nbt) {
        qInfo.readFromNBT(NbtCompat.getTagId(nbt, "properties") == 10 ? nbt.getCompoundTag("properties") : new NBTTagCompound());
        qInfo.setProperty(NativeProps.COUNT_AS_QUEST, qInfo.getProperty(NativeProps.COUNT_AS_QUEST));
        tasks.readFromNBT(NbtCompat.getListOrEmpty(nbt, "tasks"), false);
        rewards.readFromNBT(NbtCompat.getListOrEmpty(nbt, "rewards"), false);
        // Deliberate deviation: upstream never resets prereqTypes here, so re-reading NBT into an existing
        // instance leaves a stale type for a requirement whose "type" field is now absent, silently reporting
        // HIDDEN/IMPLICIT where the saved data means NORMAL. Clearing first makes the read a full replace.
        prereqTypes.clear();
        Map<Integer, UUID> legacyIndex = new HashMap<>();
        if (NbtCompat.getTagId(nbt, "preRequisites") == 9) {
            preRequisites = new HashSet<>();
            NBTTagList list = NbtCompat.getListOrEmpty(nbt, "preRequisites");
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound tag = NbtCompat.getCompoundAt(list, i);
                if (tag == null) continue;
                Optional<UUID> requirement = UuidValueType.QUEST.tryReadId(tag);
                if (requirement.isEmpty()) continue;
                preRequisites.add(requirement.get());
                if (NbtCompat.isNumeric(tag, "type")) {
                    setRequirementType(requirement.get(), RequirementType.from(NbtNumbers.readAsByte(tag.getTag("type"))));
                }
            }
        } else if (NbtCompat.getTagId(nbt, "preRequisites") == 11) {
            preRequisites = new HashSet<>();
            int[] ids = nbt.getIntArray("preRequisites");
            for (int i = 0; i < ids.length; i++) {
                UUID requirement = UuidConverter.convertLegacyId(ids[i]);
                preRequisites.add(requirement);
                legacyIndex.put(i, requirement);
            }
        }
        if (NbtCompat.getTagId(nbt, "preRequisiteTypes") == 7) {
            byte[] types = nbt.getByteArray("preRequisiteTypes");
            for (int i = 0; i < types.length; i++) {
                UUID requirement = legacyIndex.get(i);
                if (requirement != null) setRequirementType(requirement, RequirementType.from(types[i]));
            }
        }
        setupProps();
    }

    @Override
    public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) {
        synchronized (completeUsers) {
            NBTTagList completed = new NBTTagList();
            completeUsers.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .filter(entry -> users == null || users.contains(entry.getKey()))
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(UUID::toString)))
                .forEach(entry -> {
                    NBTTagCompound tag = (NBTTagCompound) entry.getValue().copy();
                    tag.setString("uuid", entry.getKey().toString());
                    completed.appendTag(tag);
                });
            nbt.setTag("completed", completed);
            nbt.setTag("tasks", tasks.writeProgressToNBT(new NBTTagList(), users));
            NBTTagCompound progress = new NBTTagCompound();
            commandProgress.forEach((player, value) -> {
                if (users == null || users.contains(player)) progress.setInteger(player.toString(), value);
            });
            if (!progress.hasNoTags()) nbt.setTag(COMMAND_PROGRESS_TAG, progress);
            else nbt.removeTag(COMMAND_PROGRESS_TAG);
            return nbt;
        }
    }

    @Override
    public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) {
        synchronized (completeUsers) {
            if (!merge) {
                completeUsers.clear();
                commandProgress.clear();
            }
            NBTTagList completed = NbtCompat.getListOrEmpty(nbt, "completed");
            for (int i = 0; i < completed.tagCount(); i++) {
                NBTTagCompound item = NbtCompat.getCompoundAt(completed, i);
                if (item == null) continue;
                NBTTagCompound entry = (NBTTagCompound) item.copy();
                try {
                    UUID player = UUID.fromString(entry.getString("uuid"));
                    completeUsers.put(player, entry);
                    commandProgress.remove(player);
                } catch (Exception exception) {
                    // Matches upstream: one corrupt record must not abort the whole progress file. The broad
                    // catch is deliberate because the failure modes are untrusted save data, not logic errors.
                    LOGGER.error("Unable to load UUID for quest progress record {}", i, exception);
                }
            }
            NBTTagCompound progress = NbtCompat.getTagId(nbt, COMMAND_PROGRESS_TAG) == 10
                ? nbt.getCompoundTag(COMMAND_PROGRESS_TAG) : new NBTTagCompound();
            for (String id : NbtCompat.sortedKeys(progress)) {
                try {
                    UUID player = UUID.fromString(id);
                    if (!player.toString().equals(id) || NbtCompat.getTagId(progress, id) != 3) continue;
                    int value = progress.getInteger(id);
                    if (value == 0) commandProgress.remove(player);
                    else if (value > 0 && value < COMMAND_PROGRESS_COMPLETE && !completeUsers.containsKey(player)) {
                        commandProgress.put(player, value);
                    }
                } catch (IllegalArgumentException invalidUuid) {
                    // Progress merges may contain other valid players.
                }
            }
            tasks.readProgressFromNBT(NbtCompat.getListOrEmpty(nbt, "tasks"), merge);
        }
    }

    @Override
    public void setClaimed(UUID uuid, long timestamp) {
        if (uuid == null) return;
        synchronized (completeUsers) {
            NBTTagCompound entry = getCompletionInfo(uuid);
            if (entry == null) {
                entry = new NBTTagCompound();
                completeUsers.put(uuid, entry);
            }
            entry.setBoolean("claimed", true);
            entry.setLong("timestamp", timestamp);
            commandProgress.remove(uuid);
        }
        dirtyPlayers.markDirty(uuid);
    }

    public void getUsersWithCompletionData(Set<UUID> target) {
        synchronized (completeUsers) {
            target.addAll(completeUsers.keySet());
        }
    }

    public void getUsersWithProgressData(Set<UUID> target) {
        synchronized (completeUsers) {
            target.addAll(completeUsers.keySet());
            target.addAll(commandProgress.keySet());
            tasks.getUsersWithProgressData(target);
        }
    }

    @Override public <T> T getProperty(IPropertyType<T> property) { return qInfo.getProperty(property); }
    @Override public <T> T getProperty(IPropertyType<T> property, T defaultValue) { return qInfo.getProperty(property, defaultValue); }
    @Override public boolean hasProperty(IPropertyType<?> property) { return qInfo.hasProperty(property); }
    @Override public <T> void setProperty(IPropertyType<T> property, T value) { qInfo.setProperty(property, value); }
    @Override public void removeProperty(IPropertyType<?> property) { qInfo.removeProperty(property); }
    @Override public void removeAllProps() { qInfo.removeAllProps(); }
}
