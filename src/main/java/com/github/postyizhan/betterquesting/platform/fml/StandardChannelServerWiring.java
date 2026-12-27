package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator.Session;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.operation.ThrottledRejectionReporter;
import com.github.postyizhan.betterquesting.network.standard.CheckboxClick;
import com.github.postyizhan.betterquesting.network.standard.CheckboxStatus;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload.ScoreSyncEntry;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelRules;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ClickRequest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.ScoreboardBQ;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.Score;
import net.minecraft.ScoreObjective;
import net.minecraft.Scoreboard;
import net.minecraft.ServerPlayer;

/** Handles both bq_standard channels on the server tick thread. */
final class StandardChannelServerWiring {
    private static final long SECOND = 1_000_000_000L;
    private static final String CHECKBOX_OPERATION = "task/checkbox";
    private static final StandardChannelServerWiring PRODUCTION = new StandardChannelServerWiring(
        System::nanoTime,
        new RejectionThrottle(SECOND, 4, 40, 256),
        new RejectionThrottle(SECOND, 8, 80, 256),
        new RejectionThrottle(ThrottledRejectionReporter.DEFAULT_WINDOW_NANOS,
            ThrottledRejectionReporter.DEFAULT_MAX_PER_WINDOW, ThrottledRejectionReporter.DEFAULT_MAX_GLOBAL_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_TRACKED_KEYS),
        (player, reason, suppressed, failure) -> BetterQuestingMod.LOGGER.warn(
            "BetterQuesting standard channel for " + player + " reported " + reason
                + " (" + suppressed + " suppressed)", failure),
        () -> Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE)));

    private final LongSupplier clock;
    private final RejectionThrottle scoreRequests;
    private final RejectionThrottle checkboxRequests;
    private final RejectionThrottle reports;
    private final Reporter reporter;
    private final BooleanSupplier editMode;

    StandardChannelServerWiring(LongSupplier clock, RejectionThrottle scoreRequests, RejectionThrottle checkboxRequests,
                                RejectionThrottle reports, Reporter reporter) {
        this(clock, scoreRequests, checkboxRequests, reports, reporter, () -> false);
    }

    StandardChannelServerWiring(LongSupplier clock, RejectionThrottle scoreRequests, RejectionThrottle checkboxRequests,
                                RejectionThrottle reports, Reporter reporter, BooleanSupplier editMode) {
        this.clock = clock;
        this.scoreRequests = scoreRequests;
        this.checkboxRequests = checkboxRequests;
        this.reports = reports;
        this.reporter = reporter;
        this.editMode = editMode;
    }

    static void registerReaders() {
        StandardChannelTransportPackets.registerServer(PRODUCTION::receiveScores, PRODUCTION::receiveClick);
    }

    static void sendOnLogin(ServerPlayer player) {
        Connection connection = currentConnection(player);
        if (connection != null && connection.token() != null) {
            PRODUCTION.sendScores(player, connection, connection.token());
        }
    }

    private static Connection currentConnection(ServerPlayer player) {
        var handler = player.playerNetServerHandler;
        var server = player.mcServer;
        if (server == null || handler == null || handler.playerEntity != player || handler.isConnectionClosed()) {
            return null;
        }
        Session session = MutationServerWiring.currentProductionSession(server, handler).orElse(null);
        String name = session == null ? "<unbound>" : session.playerIdentity().normalizedUsername();
        return new Connection(name, LoginSyncServerWiring.currentConnectionToken(server, handler).orElse(null), session);
    }

    private void receiveScores(EntityPlayer sender, UUID token) {
        if (sender instanceof ServerPlayer player) {
            Connection connection = currentConnection(player);
            if (connection != null) sendScores(player, connection, token);
        }
    }

    private void sendScores(ServerPlayer player, Connection connection, UUID token) {
        sendScores(connection, token, viewer -> {
            QuestDatabase quests = CommonBootstrap.questDatabaseActiveForSync(player.mcServer)
                ? QuestDatabase.INSTANCE : null;
            return visibleScores(player.getWorldScoreboard(), player.getCommandSenderName(), quests, viewer);
        }, packet -> Network.sendToClient(player, packet));
    }

    void sendScores(Connection connection, UUID token, Function<UUID, Map<String, Integer>> capture,
                    Consumer<Packet> send) {
        long now = clock.getAsLong();
        if (!scoreRequests.onRejection(connection.player(), now).shouldReport()) {
            report(connection, "score_sync RATE_LIMITED", now, null);
            return;
        }
        if (!connection.owns(token)) {
            report(connection, token == null ? "score_sync INVALID_REQUEST" : "score_sync FORBIDDEN", now, null);
            return;
        }
        UUID viewer = connection.session().playerIdentity().id();
        try {
            var page = new ArrayList<ScoreSyncEntry>();
            int budget = StandardChannelTransportPackets.SCORE_ENTRIES_BYTE_BUDGET;
            int remainingBytes = budget;
            boolean merge = false;
            for (var score : new TreeMap<>(capture.apply(viewer)).entrySet()) {
                String objective = score.getKey();
                int bytes = StandardChannelTransportPackets.scoreEntryBytes(objective);
                if (bytes > budget) {
                    report(connection, "score_sync objective name exceeds payload limit", now, null);
                    continue;
                }
                if (bytes > remainingBytes || page.size() == StandardChannelTransportPackets.MAX_SCORE_ENTRIES) {
                    send.accept(StandardChannelTransportPackets.scoreSnapshot(connection.token(), ScoreSyncPayload.of(page, merge)));
                    page.clear();
                    remainingBytes = budget;
                    merge = true;
                }
                page.add(ScoreboardBQ.entry(viewer, objective, score.getValue()));
                remainingBytes -= bytes;
            }
            send.accept(StandardChannelTransportPackets.scoreSnapshot(connection.token(), ScoreSyncPayload.of(page, merge)));
        } catch (RuntimeException | Error failure) {
            report(connection, "score_sync UNAVAILABLE", now, failure);
        }
    }

    static Map<String, Integer> visibleScores(Scoreboard board, String name, QuestDatabase quests, UUID viewer) {
        Map<?, ?> ownScores = board.func_96510_d(name);
        if (ownScores.isEmpty()) return Map.of();
        var visible = new HashSet<String>();
        for (int slot = 0; slot < 3; slot++) {
            ScoreObjective displayed = board.func_96539_a(slot);
            if (displayed != null) visible.add(displayed.getName());
        }
        if (quests != null) {
            for (var definition : quests.values()) {
                if (!(definition instanceof QuestInstance quest)) continue;
                EnumQuestVisibility visibility = quest.getProperty(NativeProps.VISIBILITY);
                if (visibility == EnumQuestVisibility.HIDDEN || (!quest.isComplete(viewer)
                    && (visibility == EnumQuestVisibility.COMPLETED || !quests.isUnlockedFor(quest, viewer)))) continue;
                for (var entry : quest.getTasks().getEntries()) {
                    if (entry.getValue() instanceof TaskScoreboard task) visible.add(task.scoreName);
                }
            }
        }
        var scores = new HashMap<String, Integer>();
        for (Object entry : ownScores.values()) {
            if (entry instanceof Score score && name.equals(score.getPlayerName())) {
                String objective = score.func_96645_d().getName();
                if (visible.contains(objective)) scores.put(objective, score.getScorePoints());
            }
        }
        return scores;
    }

    private void receiveClick(EntityPlayer sender, ClickRequest request) {
        if (!(sender instanceof ServerPlayer player)) return;
        Connection connection = currentConnection(player);
        if (connection == null) return;
        var progress = CommonBootstrap.writableQuestProgress(player.mcServer);
        handleClick(connection, request, QuestDatabase.INSTANCE, progress, packet -> Network.sendToClient(player, packet),
            MiteQuestEvents.stationBridge(player.mcServer));
    }

    void handleClick(Connection connection, ClickRequest request, QuestDatabase quests,
                     QuestProgressLifecycle progress, Consumer<Packet> send) {
        handleClick(connection, request, quests, progress, send, null);
    }

    void handleClick(Connection connection, ClickRequest request, QuestDatabase quests,
                     QuestProgressLifecycle progress, Consumer<Packet> send, QuestEventBridge events) {
        long now = clock.getAsLong();
        boolean allowed = checkboxRequests.onRejection(connection.player(), now).shouldReport();
        CheckboxStatus status;
        Throwable failure = null;
        try {
            if (!allowed) status = CheckboxStatus.RATE_LIMITED;
            else if (request == null || request.click() == null) status = CheckboxStatus.INVALID_REQUEST;
            else if (!connection.owns(request.token())) status = CheckboxStatus.FORBIDDEN;
            else if (progress == null) status = CheckboxStatus.UNAVAILABLE;
            else status = executeClick(connection, request, quests, progress, events, now);
        } catch (Exception | Error unexpectedFailure) {
            status = CheckboxStatus.SAVE_FAILED;
            failure = unexpectedFailure;
        }

        if (status != CheckboxStatus.CHECKED && status != CheckboxStatus.SAVE_PENDING) {
            report(connection, "task_checkbox " + status, now, failure);
        }
        if (request != null && connection.token() != null) {
            try {
                send.accept(StandardChannelTransportPackets.clickReply(connection.token(), request.id(), status));
            } catch (RuntimeException | Error sendFailure) {
                report(connection, "task_checkbox reply could not be sent", now, sendFailure);
            }
        }
    }

    private CheckboxStatus executeClick(Connection connection, ClickRequest request, QuestDatabase quests,
                                        QuestProgressLifecycle progress, QuestEventBridge events, long now) throws Exception {
        UUID player = connection.session().playerIdentity().id();
        try {
            var result = connection.session().execute("checkbox/" + request.id(), CHECKBOX_OPERATION, now, 1,
                () -> applyClick(connection, quests, progress, events, player, request.click(), now), ignored -> 1);
            return switch (result.outcome()) {
                case EXECUTED -> result.value().orElseThrow();
                case DUPLICATE -> CheckboxStatus.DUPLICATE;
                case REJECTED -> CheckboxStatus.OPERATION_REJECTED;
            };
        } catch (Refused refused) {
            return refused.status;
        }
    }

    private CheckboxStatus applyClick(Connection connection, QuestDatabase quests, QuestProgressLifecycle progress,
                                      QuestEventBridge events, UUID player, CheckboxClick click, long now)
        throws IOException, Refused {
        boolean isEditMode = editMode.getAsBoolean();
        var definition = quests.get(click.questId());
        ITask task = definition == null ? null : definition.getTasks().getValue(click.taskId());
        boolean clickable = task instanceof TaskCheckbox && definition instanceof QuestInstance quest
            && canClick(quests, quest, player, isEditMode);
        CheckboxStatus status = StandardChannelRules.checkboxDecision(task != null, task instanceof TaskCheckbox,
            click.taskId(), clickable, task != null && task.isComplete(player));
        if (status != CheckboxStatus.CHECKED) throw new Refused(status);

        Throwable pending;
        try {
            task.setComplete(player);
            pending = progress.savePlayerNow(player);
        } catch (IOException | RuntimeException | Error failure) {
            task.resetUser(player);
            throw failure;
        }
        if (events != null) events.onCheckboxClicked(player, click.questId(), click.taskId(), isEditMode);
        if (pending == null) return CheckboxStatus.CHECKED;
        report(connection, "task_checkbox SAVE_PENDING", now, pending);
        return CheckboxStatus.SAVE_PENDING;
    }

    private static boolean canClick(QuestDatabase quests, QuestInstance quest, UUID player, boolean isEditMode) {
        if (isEditMode) return true;
        EnumQuestVisibility visibility = quest.getProperty(NativeProps.VISIBILITY);
        boolean visible = visibility != EnumQuestVisibility.HIDDEN && visibility != EnumQuestVisibility.COMPLETED;
        boolean submittable = !quest.isComplete(player) || quest.canSubmit(player);
        boolean accessible = quests.isUnlockedFor(quest, player)
            || Boolean.TRUE.equals(quest.getProperty(NativeProps.LOCKED_PROGRESS));
        return visible && submittable && accessible;
    }

    private void report(Connection connection, String reason, long now, Throwable failure) {
        var decision = reports.onRejection(connection.player(), now);
        if (decision.shouldReport()) {
            try {
                reporter.warn(connection.player(), reason, decision.suppressedSincePreviousReport(), failure);
            } catch (RuntimeException | Error loggingFailure) {
                reports.restoreSuppressed(1 + decision.suppressedSincePreviousReport());
            }
        }
    }

    record Connection(String player, UUID token, Session session) {
        boolean owns(UUID requestedToken) {
            return token != null && token.equals(requestedToken) && session != null && !session.isClosed();
        }
    }

    @FunctionalInterface
    interface Reporter {
        void warn(String player, String reason, long suppressed, Throwable failure);
    }

    private static final class Refused extends Exception {
        private final CheckboxStatus status;

        Refused(CheckboxStatus status) {
            this.status = status;
        }
    }
}
