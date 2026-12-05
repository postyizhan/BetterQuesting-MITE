package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.operation.ThrottledRejectionReporter;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Rejected;
import java.util.UUID;
import java.util.function.LongSupplier;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EntityPlayer;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/** Handles quest definition edits on the server tick thread using the sender's current connection. */
final class QuestEditServerWiring {
    private static final String OP_REQUIRED = "Only server operators and quest administrators may edit quests.";
    private static final QuestEditServerWiring PRODUCTION = new QuestEditServerWiring(System::nanoTime,
        new RejectionThrottle(ThrottledRejectionReporter.DEFAULT_WINDOW_NANOS,
            ThrottledRejectionReporter.DEFAULT_MAX_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_GLOBAL_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_TRACKED_KEYS));

    private final LongSupplier clock;
    private final RejectionThrottle rejections;

    QuestEditServerWiring(LongSupplier clock, RejectionThrottle rejections) {
        this.clock = clock;
        this.rejections = rejections;
    }

    static void registerReader() {
        registerReader(QuestEditServerWiring::receive);
    }

    static void registerReader(MutationTransportPackets.RequestReceiver receiver) {
        MutationTransportPackets.registerServer(QuestEditRequest.CHANNEL, receiver);
    }

    private static void receive(EntityPlayer sender, MutationRequest request) {
        if (!(sender instanceof ServerPlayer player)) return;
        MinecraftServer server = player.mcServer;
        NetServerHandler handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player || handler.isConnectionClosed()) return;

        var session = MutationServerWiring.currentProductionSession(server, handler).orElse(null);
        UUID token = LoginSyncServerWiring.currentConnectionToken(server, handler).orElse(null);
        QuestDatabaseLifecycle database = CommonBootstrap.writableQuestDatabase(server);
        UUID playerId = session == null ? null : session.playerIdentity().id();
        String reply = PRODUCTION.handle(request, isEditor(player, database, playerId), session, token, database);
        player.sendChatToPlayer(ChatMessageComponent.createFromText("[BetterQuesting] " + reply));
    }

    static boolean isEditor(ServerPlayer player, QuestDatabaseLifecycle database, UUID playerId) {
        MinecraftServer server = player.mcServer;
        String username = player.getCommandSenderName();
        var configuration = server.getConfigurationManager();
        boolean operator = configuration != null && configuration.isPlayerOpped(username);
        String owner = server.isDedicatedServer() ? null : server.getServerOwner();
        return isEditor(operator, username, owner, database, playerId);
    }

    static boolean isEditor(boolean operator, String username, String owner,
        QuestDatabaseLifecycle database, UUID playerId) {
        return operator || (owner != null && owner.equalsIgnoreCase(username))
            || (database != null && database.isQuestEditor(playerId));
    }

    String handle(MutationRequest request, boolean editor, OperationDeduplicator.Session session, UUID loginToken,
        QuestDatabaseLifecycle database) {
        long now = clock.getAsLong();
        String player = session == null ? "<unbound>" : session.playerIdentity().normalizedUsername();
        if (!editor) return reject(player, now, OP_REQUIRED, null);
        if (session == null || session.isClosed() || loginToken == null || !loginToken.equals(request.connectionToken())) {
            return reject(player, now, "Quest editing requires your current logged-in connection.", null);
        }
        if (database == null) return reject(player, now, Reason.DATABASE_UNAVAILABLE.message(), null);
        var decoded = QuestEditRequest.decode(request);
        if (decoded.isEmpty()) return reject(player, now, "Malformed quest edit request.", null);

        QuestEditRequest edit = decoded.get();
        try {
            var result = session.execute(request.operationId(), request.operationType(), now, Applied.MAX_BYTES, () -> {
                var saved = database.editQuests(edit.revision(), edit.edit());
                UUID createdId = saved.createdIds().size() == 1 ? saved.createdIds().get(0) : null;
                return new Applied(saved.revision(), createdId);
            }, ignored -> Applied.MAX_BYTES);
            if (result.outcome() == OperationDeduplicator.Outcome.REJECTED) {
                return reject(player, now, "The quest edit operation could not be reserved.", null);
            }
            Applied applied = result.value().orElseThrow();
            return "Quest edit saved at revision " + applied.revision() + "."
                + (applied.createdId() == null ? "" : " Created quest " + applied.createdId() + ".");
        } catch (Rejected rejected) {
            String message = rejected.getMessage();
            if (rejected.reason() == Reason.STALE_REVISION) {
                message += " The current revision is " + database.editRevision() + ".";
            }
            return reject(player, now, message, null);
        } catch (Exception failure) {
            return reject(player, now, "The quest edit could not be saved.", failure);
        }
    }

    private String reject(String player, long now, String reason, Throwable failure) {
        var decision = rejections.onRejection(player, now);
        if (decision.shouldReport()) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting refused quest edit from {} ({} suppressed). {}",
                player, decision.suppressedSincePreviousReport(), reason, failure);
        }
        return reason;
    }

    private record Applied(long revision, UUID createdId) {
        static final long MAX_BYTES = Long.BYTES * 3L;
    }
}
