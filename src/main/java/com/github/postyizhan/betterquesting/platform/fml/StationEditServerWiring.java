package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.operation.ThrottledRejectionReporter;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload;
import com.github.postyizhan.betterquesting.network.station.StationEditRequest;
import com.github.postyizhan.betterquesting.network.station.StationEditRouter;
import com.github.postyizhan.betterquesting.network.station.StationEditRouter.Route;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationState;
import java.io.IOException;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.minecraft.AnvilChunkLoader;
import net.minecraft.Block;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Chunk;
import net.minecraft.ChunkPosition;
import net.minecraft.EntityPlayer;
import net.minecraft.MinecraftException;
import net.minecraft.NBTTagCompound;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.WorldServer;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.MarkerManager;

/** Validates and applies submit station edits on the server tick thread. */
final class StationEditServerWiring {
    private static final StationEditServerWiring PRODUCTION = new StationEditServerWiring(System::nanoTime,
        new RejectionThrottle(ThrottledRejectionReporter.DEFAULT_WINDOW_NANOS,
            ThrottledRejectionReporter.DEFAULT_MAX_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_GLOBAL_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_TRACKED_KEYS));

    private final LongSupplier clock;
    private final RejectionThrottle reports;

    StationEditServerWiring(LongSupplier clock, RejectionThrottle reports) {
        this.clock = clock;
        this.reports = reports;
    }

    static void registerReader() {
        registerReader(PRODUCTION::receive);
    }

    static void registerReader(MutationTransportPackets.RequestReceiver receiver) {
        MutationTransportPackets.registerServer(StationEditRequest.CHANNEL, receiver);
    }

    private void receive(EntityPlayer sender, MutationRequest request) {
        if (!(sender instanceof ServerPlayer player)) return;
        MinecraftServer server = player.mcServer;
        NetServerHandler handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player || handler.isConnectionClosed()) return;

        var session = MutationServerWiring.currentProductionSession(server, handler).orElse(null);
        UUID token = LoginSyncServerWiring.currentConnectionToken(server, handler).orElse(null);
        UUID playerId = session == null ? null : session.playerIdentity().id();
        var database = CommonBootstrap.writableQuestDatabase(server);
        boolean editor = QuestEditServerWiring.isEditor(player, database, playerId);
        PartyManager parties = CommonBootstrap.partyManagerActiveForSync(server) ? PartyManager.INSTANCE : null;
        QuestDatabase quests = database == null ? null : QuestDatabase.INSTANCE;
        String reply = handle(request, session, token, editor, parties, quests, edit -> findStation(player, edit));
        player.sendChatToPlayer(ChatMessageComponent.createFromText("[BetterQuesting] " + reply));
    }

    String handle(MutationRequest request, OperationDeduplicator.Session session, UUID token, boolean editor,
                  PartyManager parties, QuestDatabase quests, Function<StationEditPayload, Target> findStation) {
        long now = clock.getAsLong();
        String player = session == null ? "<unbound>" : session.playerIdentity().normalizedUsername();
        if (session == null || session.isClosed() || token == null || !token.equals(request.connectionToken())) {
            return report(player, now, "Submit station editing requires your current logged-in connection.", null);
        }
        var decoded = StationEditRequest.decode(request);
        if (decoded.isEmpty()) return report(player, now, "Malformed submit station edit request.", null);

        try {
            var result = session.execute(request.operationId(), request.operationType(), now, 1,
                () -> apply(decoded.get(), session.playerIdentity().id(), editor, parties, quests, findStation, player, now),
                ignored -> 1);
            if (result.outcome() == OperationDeduplicator.Outcome.REJECTED) {
                return report(player, now, "The submit station edit operation could not be reserved.", null);
            }
            return result.value().orElseThrow() == Route.SETUP ? "Submit station binding saved." : "Submit station reset.";
        } catch (Refused refused) {
            return report(player, now, refused.getMessage(), null);
        } catch (Exception failure) {
            return report(player, now, "The submit station edit could not be saved.", failure);
        }
    }

    private Route apply(StationEditPayload edit, UUID playerId, boolean editor, PartyManager parties,
                        QuestDatabase quests, Function<StationEditPayload, Target> findStation, String player,
                        long now) throws Exception {
        Target target = findStation.apply(edit);
        if (target == null) throw new Refused("No usable submit station at those coordinates.");
        TileSubmitStation station = target.station();
        if (station.xCoord != edit.x() || station.yCoord != edit.y() || station.zCoord != edit.z()) {
            throw new Refused("Submit station coordinates do not match the request.");
        }
        if (!editor && !isAuthorizedStationOwner(parties, station.stationOwner(), playerId)) {
            throw new Refused("Only quest editors and the submit station's party leader may edit it.");
        }
        if (station.hasItems()) throw new Refused("Empty both submit station slots before editing it.");

        boolean setup = edit.action() == StationEditPayload.Action.SETUP;
        if (setup && quests == null) throw new Refused("The quest database is unavailable.");
        var quest = setup ? quests.get(edit.questId()) : null;
        var task = quest == null || edit.taskId() < 0 ? null : quest.getTasks().getValue(edit.taskId());
        boolean unlockedAndComplete = task != null && quest instanceof QuestInstance instance
            && instance.isUnlocked(playerId, id -> {
                var prerequisite = quests.get(id);
                return prerequisite != null && prerequisite.isComplete(playerId);
            }) && task.isComplete(playerId);
        var outcome = StationEditRouter.decide(edit, true, task != null, unlockedAndComplete);
        if (outcome.route() == Route.IGNORE) throw new Refused("The requested quest or task does not exist.");
        if (outcome.warnSuspicious() && reports.onRejection(player, now).shouldReport()) {
            BetterQuestingMod.LOGGER.warn(MarkerManager.getMarker("SuspiciousPackets"),
                "BetterQuesting station edit from {} requested a locked or incomplete task.", player);
        }

        station.editBinding(outcome.route() == Route.SETUP ? playerId : null,
            edit.questId(), edit.taskId(), target.save());
        if (station.getWorldObj() instanceof WorldServer world) {
            SubmitStationWindow.syncOpenViewers(world, station);
        }
        return outcome.route();
    }

    private static boolean isAuthorizedStationOwner(PartyManager parties, UUID stationOwner, UUID playerId) {
        if (stationOwner == null || playerId == null) return false;
        boolean partiesEnabled = Boolean.TRUE.equals(
            com.github.postyizhan.betterquesting.storage.QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE));
        if (partiesEnabled && parties == null) {
            return false;
        }
        var party = parties == null ? null : parties.getParty(stationOwner);
        if (party != null) {
            return party.getValue().getStatus(playerId) == EnumPartyStatus.OWNER;
        }
        return stationOwner.equals(playerId);
    }

    private static Target findStation(ServerPlayer player, StationEditPayload edit) {
        if (!(player.worldObj instanceof WorldServer world) || world.isRemote
            || world.getMinecraftServer() != player.mcServer || !player.isEntityAlive()) return null;
        int x = edit.x();
        int y = edit.y();
        int z = edit.z();
        if (!(player.getDistanceSq(x, y, z) < SubmitStationState.USE_DISTANCE_SQ) || !world.blockExists(x, y, z)) {
            return null;
        }
        Chunk chunk = world.getChunkFromBlockCoordsIfItExists(x, z);
        if (chunk == null || chunk.isEmpty() || !(Block.getBlock(chunk.getBlockID(x & 15, y, z & 15))
            instanceof BlockSubmitStation)) return null;
        // The vanilla TileEntity getter can create a missing tile during lookup.
        Object tile = chunk.chunkTileEntityMap.get(new ChunkPosition(x & 15, y, z & 15));
        if (!(tile instanceof TileSubmitStation station) || station.getWorldObj() != world || station.isInvalid()) {
            return null;
        }
        return new Target(station, () -> saveChunk(world, chunk));
    }

    private static void saveChunk(WorldServer world, Chunk chunk) throws IOException, MinecraftException {
        var provider = world.theChunkProviderServer;
        if (!provider.canSave() || !(provider.currentChunkLoader instanceof AnvilChunkLoader loader)) {
            throw new IOException("Submit station chunk saving is unavailable");
        }
        world.checkSessionLock();
        var root = new NBTTagCompound();
        var level = new NBTTagCompound();
        root.setTag("Level", level);
        // The vanilla saveChunk wrapper swallows serialization failures. Let them reach the station edit.
        loader.writeChunkToNBT(chunk, world, level);
        loader.addChunkToPending(chunk.getChunkCoordIntPair(), root);
        chunk.setChunkModified();
    }

    private String report(String player, long now, String message, Throwable failure) {
        var decision = reports.onRejection(player, now);
        if (decision.shouldReport()) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting station edit from " + player + " ("
                + decision.suppressedSincePreviousReport() + " suppressed). " + message, failure);
        }
        return message;
    }

    record Target(TileSubmitStation station, TileSubmitStation.ChunkSave save) {}

    private static final class Refused extends Exception {
        Refused(String message) {
            super(message);
        }
    }
}
