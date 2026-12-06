package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.operation.ThrottledRejectionReporter;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.sync.LoginSyncProtocol;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Rejected;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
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
        Response response = PRODUCTION.handle(request, isEditor(player, database, playerId), session, token, database);
        if (response.chat() != null) {
            player.sendChatToPlayer(ChatMessageComponent.createFromText("[BetterQuesting] " + response.chat()));
        }
        if (response.result() != null && token != null && token.equals(request.connectionToken())) {
            boolean includeChapterIcons = LoginSyncServerWiring.supportsFeature(server, handler, LoginSyncProtocol.CHAPTER_ICONS);
            for (var packet : new QuestEditReply(token, request.operationId(), response.result()).packets(includeChapterIcons)) {
                Network.sendToClient(player, packet);
            }
        }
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

    Response handle(MutationRequest request, boolean editor, OperationDeduplicator.Session session, UUID loginToken,
        QuestDatabaseLifecycle database) {
        boolean loggedIn = session != null && !session.isClosed() && loginToken != null
            && loginToken.equals(request.connectionToken());
        if (QuestEditRequest.INSPECT_OPERATION_TYPE.equals(request.operationType())) {
            return new Response(null, inspect(request, editor, loggedIn, database));
        }
        if (QuestEditRequest.TREE_INSPECT_OPERATION_TYPE.equals(request.operationType())) {
            return new Response(null, inspectTree(request, editor, loggedIn, database));
        }
        if (QuestLineEditRequest.INSPECT_OPERATION_TYPE.equals(request.operationType())
            || QuestLineEditRequest.EDIT_OPERATION_TYPE.equals(request.operationType())) {
            return new Response(null, editLines(request, editor, loggedIn, session, database));
        }
        long now = clock.getAsLong();
        String player = session == null ? "<unbound>" : session.playerIdentity().normalizedUsername();
        boolean fields = QuestEditRequest.GUI_OPERATION_TYPE.equals(request.operationType());
        boolean tree = QuestEditRequest.TREE_EDIT_OPERATION_TYPE.equals(request.operationType());
        boolean gui = fields || tree;
        if (!editor) return reject(gui, Status.DENIED, player, now, OP_REQUIRED, null);
        if (!loggedIn) {
            return reject(gui, Status.FAILED, player, now, "Quest editing requires your current logged-in connection.", null);
        }
        if (database == null) return reject(gui, Status.DENIED, player, now, Reason.DATABASE_UNAVAILABLE.message(), null);
        var decoded = QuestEditRequest.decode(request);
        if (decoded.isEmpty()) return reject(gui, Status.FAILED, player, now, "Malformed quest edit request.", null);

        QuestEditRequest edit = decoded.get();
        if (fields && (edit.edit().action() != Action.EDIT || edit.edit().entries().size() != 1)) {
            return reject(true, Status.FAILED, player, now, "The quest edit GUI requires a single quest edit.", null);
        }
        if (tree && edit.edit().action() == Action.CREATE && edit.edit().entries().stream().anyMatch(entry -> entry.questId() == null)) {
            return reject(true, Status.FAILED, player, now, "The quest tree requires explicit IDs for new quests.", null);
        }
        Applied applied;
        try {
            // Both write forms use the same operation ID and deduplication namespace.
            var result = session.execute(request.operationId(), QuestEditRequest.OPERATION_TYPE, now, Applied.MAX_BYTES, () -> {
                var saved = database.editQuests(edit.revision(), edit.edit());
                UUID createdId = saved.createdIds().size() == 1 ? saved.createdIds().get(0) : null;
                UUID editedId = edit.edit().action() == Action.EDIT && edit.edit().entries().size() == 1
                    ? edit.edit().entries().get(0).questId() : null;
                return new Applied(saved.revision(), createdId, editedId);
            }, ignored -> Applied.MAX_BYTES);
            if (result.outcome() == OperationDeduplicator.Outcome.REJECTED) {
                return reject(gui, Status.FAILED, player, now, "The quest edit operation could not be reserved.", null);
            }
            applied = result.value().orElseThrow();
        } catch (Rejected rejected) {
            String message = rejected.getMessage();
            boolean stale = rejected.reason() == Reason.STALE_REVISION;
            if (stale) {
                message += " The current revision is " + database.editRevision() + ".";
            }
            Response response = reject(gui, stale ? Status.STALE : Status.FAILED, player, now, message, null);
            return tree ? new Response(null, Result.treeRejected(rejected.reason())) : response;
        } catch (Exception failure) {
            return reject(gui, Status.FAILED, player, now, "The quest edit could not be saved.", failure);
        }

        String chat = "Quest edit saved at revision " + applied.revision() + "."
            + (applied.createdId() == null ? "" : " Created quest " + applied.createdId() + ".");
        if (tree) return new Response(null, Result.treeSaved(applied.revision()));
        return fields ? new Response(null, snapshot(database, applied.editedId(), Status.SAVED, Status.REFRESH_FAILED))
            : new Response(chat, null);
    }

    private static Result inspect(MutationRequest request, boolean editor, boolean loggedIn, QuestDatabaseLifecycle database) {
        if (!editor || !loggedIn || database == null) return new Result(Status.DENIED);
        byte[] payload = request.payload();
        if (payload.length == 0) return new Result(Status.ALLOWED);
        if (payload.length != 2 * Long.BYTES) return new Result(Status.FAILED);
        ByteBuffer id = ByteBuffer.wrap(payload);
        return snapshot(database, new UUID(id.getLong(), id.getLong()), Status.READY, Status.FAILED);
    }

    private static Result snapshot(QuestDatabaseLifecycle database, UUID id, Status success, Status unavailable) {
        try {
            var snapshot = database.editSnapshot(id);
            return snapshot == null ? new Result(unavailable) : new Result(success, snapshot);
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Could not read the quest definition {} for the editor", id, failure);
            return new Result(unavailable);
        }
    }

    private static Result inspectTree(MutationRequest request, boolean editor, boolean loggedIn,
        QuestDatabaseLifecycle database) {
        if (!editor || !loggedIn || database == null) return new Result(Status.DENIED);
        byte[] payload = request.payload();
        if (payload.length != 0 && payload.length != 2 * Long.BYTES) return new Result(Status.FAILED);
        ByteBuffer id = ByteBuffer.wrap(payload);
        UUID lineId = payload.length == 0 ? null : new UUID(id.getLong(), id.getLong());
        try {
            return Result.treeReady(database.editTreeSnapshot(lineId));
        } catch (Rejected rejected) {
            return Result.treeRejected(rejected.reason());
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Could not read the quest tree for the editor", failure);
            return new Result(Status.FAILED);
        }
    }

    private Result editLines(MutationRequest request, boolean editor, boolean loggedIn,
        OperationDeduplicator.Session session, QuestDatabaseLifecycle database) {
        if (!editor) return new Result(Status.DENIED);
        if (!loggedIn) return Result.lineRejected(Reason.NOT_LOGGED_IN);
        if (database == null) return Result.lineRejected(Reason.DATABASE_UNAVAILABLE);
        if (QuestLineEditRequest.INSPECT_OPERATION_TYPE.equals(request.operationType())) {
            if (request.payload().length != 0) return Result.lineRejected(Reason.MALFORMED_REQUEST);
            try {
                return Result.lineReady(database.editLineCatalog());
            } catch (Rejected rejected) {
                return Result.lineRejected(rejected.reason());
            } catch (RuntimeException failure) {
                return lineFailure(session, Reason.CATALOG_UNAVAILABLE, failure);
            }
        }

        var edit = QuestLineEditRequest.decode(request).orElse(null);
        if (edit == null) return Result.lineRejected(Reason.MALFORMED_REQUEST);
        try {
            var result = session.execute(request.operationId(), QuestLineEditRequest.EDIT_OPERATION_TYPE,
                clock.getAsLong(), Applied.MAX_BYTES, () -> {
                    var saved = database.editLines(edit);
                    UUID created = saved.createdIds().isEmpty() ? null : saved.createdIds().get(0);
                    BetterQuestingMod.LOGGER.info("BetterQuesting saved quest line edit action={} line={} revision={}",
                        edit.action(), created == null ? edit.lineId() : created, saved.revision());
                    return new Applied(saved.revision(), created, null);
                }, ignored -> Applied.MAX_BYTES);
            if (result.outcome() == OperationDeduplicator.Outcome.REJECTED) {
                return Result.lineRejected(Reason.OPERATION_UNAVAILABLE);
            }
            Applied applied = result.value().orElseThrow();
            return Result.lineSaved(applied.revision(), applied.createdId());
        } catch (Rejected rejected) {
            return Result.lineRejected(rejected.reason());
        } catch (Exception failure) {
            return lineFailure(session, Reason.SAVE_FAILED, failure);
        }
    }

    private Result lineFailure(OperationDeduplicator.Session session, Reason reason, Throwable failure) {
        reject(true, Status.FAILED, session.playerIdentity().normalizedUsername(), clock.getAsLong(), reason.message(), failure);
        return Result.lineRejected(reason);
    }

    private Response reject(boolean gui, Status status, String player, long now, String reason, Throwable failure) {
        var decision = rejections.onRejection(player, now);
        if (decision.shouldReport()) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting refused quest edit from {} ({} suppressed). {}",
                player, decision.suppressedSincePreviousReport(), reason, failure);
        }
        return gui ? new Response(null, new Result(status)) : new Response(reason, null);
    }

    record Response(String chat, Result result) {}

    private record Applied(long revision, UUID createdId, UUID editedId) {
        // At most one of createdId and editedId is populated.
        static final long MAX_BYTES = Long.BYTES * 3L;
    }
}
