package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartyAction;
import com.github.postyizhan.betterquesting.network.party.PartyActionCodec;
import com.github.postyizhan.betterquesting.network.party.PartyActionMessage;
import com.github.postyizhan.betterquesting.network.party.PartyActionRouter;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyAccess;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations.Membership;
import com.github.postyizhan.betterquesting.questing.party.PartyJoin;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.questing.party.PartyQuestSync;
import com.github.postyizhan.betterquesting.questing.party.PartyRemoval;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * Server-side handler for bidirectional {@code betterquesting:party_action} channel.
 * Mirrors upstream {@code NetPartyAction} with strict server-side identity, whitelisted
 * property edits, rate limiting, and unified {@link PartyJoin}/{@link PartyQuestSync} execution.
 */
final class PartyActionServerWiring {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final String DEFAULT_PARTY_NAME = "New Party";
    private static final String DOMAIN = NativeProps.NAME.getKey().getResourceDomain();
    private static final String KEY_NAME = NativeProps.NAME.getKey().getResourcePath();
    private static final String KEY_SHARE_REWARDS = PartyInstance.SHARE_REWARDS.getKey().getResourcePath();

    private static final PartyActionServerWiring PRODUCTION = new PartyActionServerWiring(System::nanoTime);

    private final LongSupplier nanoClock;
    private RejectionThrottle throttle = newThrottle();

    interface TargetResolver {
        TargetInfo resolve(String username);
    }

    record TargetInfo(UUID uuid, boolean online, boolean operator) {}

    interface ServerEffects {
        default boolean canAcceptJoin() {
            return true;
        }
        void pushSyncTo(UUID playerId);
        void broadcastAction(PartyActionMessage notice);
        void sendActionTo(UUID playerId, PartyActionMessage notice);
        void pushInviteInbox(UUID playerId);
        void resetAndSyncJoiner(UUID playerId, IParty party);
    }

    PartyActionServerWiring(LongSupplier nanoClock) {
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
    }

    static void registerReader() {
        PartyActionTransportPackets.registerServer(PRODUCTION::receive);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server channel {}",
            PartyActionTransportPackets.CHANNEL);
    }

    static void reset() {
        PRODUCTION.throttle = newThrottle();
    }

    private static RejectionThrottle newThrottle() {
        return new RejectionThrottle(5_000_000_000L, 10, 20, 256);
    }

    boolean allows(Object connection) {
        String key = Integer.toHexString(System.identityHashCode(connection));
        return throttle.onRejection(key, nanoClock.getAsLong()).shouldReport();
    }

    private void receive(EntityPlayer sender, PartyActionMessage message) {
        if (!(sender instanceof ServerPlayer player) || message == null) return;
        MinecraftServer server = player.mcServer;
        NetServerHandler handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player || handler.isConnectionClosed()
            || LoginSyncServerWiring.currentConnectionToken(server, handler).isEmpty()
            || !allows(handler)
            || !CommonBootstrap.partyManagerActiveForSync(server)
            || !QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE)) {
            return;
        }
        var config = server.getConfigurationManager();
        if (config == null) return;

        UUID senderId = resolvePlayerId(server, player);
        if (senderId == null) return;
        boolean senderOp = config.isPlayerOpped(player.getCommandSenderName());

        PartyManager parties = PartyManager.INSTANCE;
        QuestDatabase quests = CommonBootstrap.questProgressActiveForPartySync(server) ? QuestDatabase.INSTANCE : null;
        ILifeDatabase lives = CommonBootstrap.lifeDatabaseActiveForSync(server) ? LifeDatabase.INSTANCE : null;

        TargetResolver targets = username -> {
            ServerPlayer target = config.getPlayerForUsername(username);
            if (target != null) {
                UUID id = resolvePlayerId(server, target);
                boolean op = config.isPlayerOpped(target.getCommandSenderName());
                return id == null ? null : new TargetInfo(id, true, op);
            }
            UUID cached = NameCache.INSTANCE.getUUID(username);
            return cached == null ? null : new TargetInfo(cached, false, false);
        };

        ServerEffects effects = new ServerEffects() {
            @Override
            public boolean canAcceptJoin() {
                return quests != null && CommonBootstrap.questDatabaseActiveForSync(server);
            }

            @Override
            public void pushSyncTo(UUID playerId) {
                ServerPlayer target = findOnline(server, playerId);
                if (target != null) {
                    sendSyncSnapshot(target, playerId, parties, quests, lives);
                }
            }

            @Override
            public void broadcastAction(PartyActionMessage notice) {
                Packet packet = PartyActionTransportPackets.s2cAction(notice);
                for (Object entry : config.playerEntityList) {
                    if (entry instanceof ServerPlayer online && isReady(server, online)) {
                        Network.sendToClient(online, packet);
                        if (notice.action() == PartyAction.DELETE) {
                            InviteSyncServerWiring.pushRevokedToPlayer(online, notice.partyId());
                        }
                    }
                }
            }

            @Override
            public void sendActionTo(UUID playerId, PartyActionMessage notice) {
                ServerPlayer target = findOnline(server, playerId);
                if (target != null && isReady(server, target)) {
                    Network.sendToClient(target, PartyActionTransportPackets.s2cAction(notice));
                }
            }

            @Override
            public void pushInviteInbox(UUID playerId) {
                ServerPlayer target = findOnline(server, playerId);
                if (target != null) {
                    InviteSyncServerWiring.pushInboxToPlayer(server, target);
                }
            }

            @Override
            public void resetAndSyncJoiner(UUID playerId, IParty party) {
                ServerPlayer target = findOnline(server, playerId);
                applyJoinProgressSync(server, target, playerId, party, quests);
            }
        };

        handleMessage(message, senderId, senderOp, parties, targets,
            username -> config.getBannedPlayers().isBanned(username), effects);
    }

    /**
     * Unified post-consumption hook called by {@link InviteSyncServerWiring} after it consumes
     * a valid invite for {@code playerId}. Executes the upstream {@link PartyJoin#accept} sequence.
     */
    static void afterInviteAccepted(MinecraftServer server, ServerPlayer player, UUID playerId,
                                    int partyId, PartyManager parties) {
        if (server == null || playerId == null || parties == null) return;
        IParty party = parties.getValue(partyId);
        if (party == null || party.getMembers().isEmpty()) return;
        QuestDatabase quests = CommonBootstrap.questProgressActiveForPartySync(server) ? QuestDatabase.INSTANCE : null;
        ILifeDatabase lives = CommonBootstrap.lifeDatabaseActiveForSync(server) ? LifeDatabase.INSTANCE : null;
        applyJoinProgressSync(server, player, playerId, party, quests);
        pushPartyMembersSync(server, party, parties, quests, lives);
    }

    private static void applyJoinProgressSync(MinecraftServer server, ServerPlayer player, UUID playerId,
                                              IParty party, QuestDatabase quests) {
        boolean dbActive = server != null && quests != null && CommonBootstrap.questDatabaseActiveForSync(server);
        Set<UUID> resetIds = new LinkedHashSet<>();
        List<QuestInstance> allQuests = new ArrayList<>();
        if (dbActive) {
            for (Map.Entry<UUID, com.github.postyizhan.betterquesting.api.questing.IQuest> entry : quests.entrySet()) {
                if (entry.getValue() instanceof QuestInstance qi) {
                    allQuests.add(qi);
                    // Include every quest because resetUser also wipes uncompleted partial task progress.
                    resetIds.add(entry.getKey());
                    qi.resetUser(playerId, true);
                }
            }
            if (player != null && !resetIds.isEmpty()) {
                QuestSyncServerWiring.sendProgress(player, resetIds);
            }
        }

        party.setStatus(playerId, EnumPartyStatus.MEMBER);

        if (dbActive && !allQuests.isEmpty()) {
            Set<UUID> beforeIncomplete = new LinkedHashSet<>();
            for (Map.Entry<UUID, com.github.postyizhan.betterquesting.api.questing.IQuest> entry : quests.entrySet()) {
                if (entry.getValue() instanceof QuestInstance qi && !qi.isComplete(playerId)) {
                    beforeIncomplete.add(entry.getKey());
                }
            }
            PartyQuestSync.apply(allQuests, party.getMembers(), List.of(playerId), true);
            Set<UUID> syncedIds = new LinkedHashSet<>();
            for (UUID questId : beforeIncomplete) {
                com.github.postyizhan.betterquesting.api.questing.IQuest q = quests.get(questId);
                if (q != null && q.isComplete(playerId)) {
                    syncedIds.add(questId);
                }
            }
            if (player != null && !syncedIds.isEmpty()) {
                QuestSyncServerWiring.sendProgress(player, syncedIds);
            }
        }
    }

    static boolean handleMessage(PartyActionMessage message, UUID senderId, boolean senderOp,
                                 PartyManager parties, TargetResolver targets,
                                 java.util.function.Predicate<String> isBanned, ServerEffects effects) {
        if (message == null || senderId == null || parties == null || effects == null) return false;
        int partyId = message.partyId();
        IParty party = partyId >= 0 ? parties.getValue(partyId) : null;
        boolean partyExists = party != null && !party.getMembers().isEmpty();
        int senderLevel = PartyAccess.levelOf(partyExists ? party.getStatus(senderId) : null, senderOp);
        boolean alreadyInParty = parties.getParty(senderId) != null;

        PartyActionRouter.Route route = PartyActionRouter.decide(
            message, new PartyActionRouter.Context(partyExists, senderLevel, alreadyInParty));

        return switch (route) {
            case CREATE -> handleCreate(message, senderId, alreadyInParty, parties, effects);
            case DELETE -> handleDelete(partyId, parties, effects);
            case EDIT -> handleEdit(message, party, senderLevel, effects);
            case INVITE -> handleInvite(message, partyId, party, senderId, parties, targets, isBanned, effects);
            case ACCEPT_INVITE -> handleAcceptInvite(partyId, senderId, alreadyInParty, parties, effects);
            case KICK -> handleKick(message, partyId, party, senderId, senderLevel, parties, targets, effects);
            case IGNORED -> false;
        };
    }

    private static boolean handleCreate(PartyActionMessage message, UUID senderId, boolean alreadyInParty,
                                        PartyManager parties, ServerEffects effects) {
        PartyJoin.Result plan = PartyJoin.create(alreadyInParty);
        if (plan.outcome() == PartyJoin.Outcome.ALREADY_IN_PARTY) {
            effects.pushSyncTo(senderId);
            return false;
        }
        int id = parties.nextID();
        IParty created = parties.createNew(id);
        created.getProperties().setProperty(NativeProps.NAME, sanitizePartyName(message.name()));
        created.setStatus(senderId, EnumPartyStatus.OWNER);
        effects.pushSyncTo(senderId);
        return true;
    }

    private static boolean handleDelete(int partyId, PartyManager parties, ServerEffects effects) {
        parties.removeID(partyId);
        parties.invitations().purgeParty(partyId);
        effects.broadcastAction(PartyActionMessage.delete(partyId));
        return true;
    }

    private static boolean handleEdit(PartyActionMessage message, IParty party, int senderLevel,
                                      ServerEffects effects) {
        if (party == null) return false;
        NBTTagCompound data = message.data();
        // Whitelist ONLY editable party properties to prevent clients from overwriting arbitrary NBT keys.
        NBTTagCompound domain = NbtCompat.getTagId(data, DOMAIN) == 10 ? data.getCompoundTag(DOMAIN) : null;
        if (domain == null) return false;

        boolean changed = false;
        if (senderLevel >= 3 && NbtCompat.getTagId(domain, KEY_NAME) == 8) {
            String nextName = sanitizePartyName(domain.getString(KEY_NAME));
            if (!nextName.equals(party.getProperties().getProperty(NativeProps.NAME))) {
                party.getProperties().setProperty(NativeProps.NAME, nextName);
                changed = true;
            }
        }
        if (senderLevel >= 2 && NbtCompat.getTagId(domain, KEY_SHARE_REWARDS) == 1) {
            boolean nextShare = domain.getBoolean(KEY_SHARE_REWARDS);
            if (!Boolean.valueOf(nextShare).equals(party.getProperties().getProperty(PartyInstance.SHARE_REWARDS))) {
                party.getProperties().setProperty(PartyInstance.SHARE_REWARDS, nextShare);
                changed = true;
            }
        }
        if (changed) {
            for (UUID member : party.getMembers()) {
                effects.pushSyncTo(member);
            }
        }
        return changed;
    }

    private static boolean handleInvite(PartyActionMessage message, int partyId, IParty party, UUID senderId,
                                        PartyManager parties, TargetResolver targets,
                                        java.util.function.Predicate<String> isBanned, ServerEffects effects) {
        if (party == null || targets == null) return false;
        String username = message.username();
        if (username == null || !USERNAME.matcher(username).matches()) return false;
        if (isBanned != null && isBanned.test(username)) return false;

        TargetInfo target = targets.resolve(username);
        if (target == null || target.uuid() == null) return false;
        UUID targetId = target.uuid();
        if (targetId.equals(senderId) || party.getStatus(targetId) != null) return false;

        PartyInvitations book = parties.invitations();
        if (book.statusOf(targetId, partyId) == PartyInvitations.Status.MISSING
            && book.invitesFor(targetId).size() >= InviteSyncTransportPackets.MAX_INBOX_ENTRIES) {
            return false;
        }
        long expiry = message.expiry();
        long duration = (expiry <= 0L || expiry > InviteSyncTransportPackets.MAX_DURATION_MILLIS)
            ? InviteSyncTransportPackets.MAX_DURATION_MILLIS : expiry;
        boolean posted = book.postInvite(targetId, partyId, duration,
            (id, playerId) -> Membership.of(party.getStatus(playerId)));
        if (!posted) return false;

        if (target.online()) {
            effects.pushInviteInbox(targetId);
            effects.pushSyncTo(targetId);
        }
        return true;
    }

    private static boolean handleAcceptInvite(int partyId, UUID senderId, boolean alreadyInParty,
                                              PartyManager parties, ServerEffects effects) {
        if (!effects.canAcceptJoin()) {
            return false;
        }
        IParty party = partyId >= 0 ? parties.getValue(partyId) : null;
        PartyInvitations book = parties.invitations();
        PartyJoin.Result plan = PartyJoin.accept(alreadyInParty,
            () -> book.consumeInvite(senderId, partyId) == PartyInvitations.Status.PENDING);
        if (plan.outcome() != PartyJoin.Outcome.JOINED || party == null || party.getMembers().isEmpty()) {
            effects.pushInviteInbox(senderId);
            return false;
        }
        effects.resetAndSyncJoiner(senderId, party);
        for (UUID member : party.getMembers()) {
            effects.pushSyncTo(member);
        }
        effects.pushInviteInbox(senderId);
        return true;
    }

    private static boolean handleKick(PartyActionMessage message, int partyId, IParty party,
                                      UUID senderId, int senderLevel, PartyManager parties,
                                      TargetResolver targets, ServerEffects effects) {
        if (party == null || targets == null) return false;
        String username = message.username();
        if (username == null || username.isBlank()) return false;
        TargetInfo target = targets.resolve(username);
        UUID targetId = target == null ? null : target.uuid();
        int targetLevel = targetId == null ? 0
            : PartyAccess.levelOf(party.getStatus(targetId), target.online() && target.operator());
        boolean targetOnline = target != null && target.online();

        PartyRemoval.Result result = PartyRemoval.remove(party, senderId, senderLevel, targetId, targetLevel, targetOnline);
        if (result.partyDeleted()) {
            parties.removeID(partyId);
            parties.invitations().purgeParty(partyId);
            effects.broadcastAction(PartyActionMessage.delete(partyId));
            return true;
        }
        boolean removed = result.outcome() == PartyRemoval.Outcome.LEFT
            || result.outcome() == PartyRemoval.Outcome.REMOVED;
        if (removed && result.syncParty()) {
            for (UUID member : party.getMembers()) {
                effects.pushSyncTo(member);
            }
        }
        if (removed && result.notifyTarget() && targetId != null) {
            effects.sendActionTo(targetId, PartyActionMessage.kick(partyId, username));
            effects.pushSyncTo(targetId);
        }
        return removed;
    }

    static String sanitizePartyName(String raw) {
        if (raw == null) return DEFAULT_PARTY_NAME;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return DEFAULT_PARTY_NAME;
        return trimmed.length() > PartyActionCodec.MAX_NAME_CHARS
            ? trimmed.substring(0, PartyActionCodec.MAX_NAME_CHARS) : trimmed;
    }

    private static void pushPartyMembersSync(MinecraftServer server, IParty party, PartyManager parties,
                                             QuestDatabase quests, ILifeDatabase lives) {
        for (UUID member : party.getMembers()) {
            ServerPlayer online = findOnline(server, member);
            if (online != null) {
                sendSyncSnapshot(online, member, parties, quests, lives);
            }
        }
    }

    private static void sendSyncSnapshot(ServerPlayer target, UUID viewer, PartyManager parties,
                                         QuestDatabase quests, ILifeDatabase lives) {
        if (!isReady(target.mcServer, target)) return;
        PartySyncReply reply = PartySyncSnapshot.capture(parties, quests, lives, viewer, PartySyncRequest.everything());
        try {
            Network.sendToClient(target, PartyActionTransportPackets.s2cSync(reply));
        } catch (IllegalArgumentException tooLarge) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting rejected party_action sync push for {} ({})",
                viewer, tooLarge.getMessage());
            Network.sendToClient(target, PartyActionTransportPackets.s2cSync(
                PartySyncReply.empty(PartySyncReply.Status.TOO_LARGE, PartySyncRequest.everything())));
        }
    }

    private static boolean isReady(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null || player.mcServer != server) return false;
        NetServerHandler handler = player.playerNetServerHandler;
        return handler != null && handler.playerEntity == player && !handler.isConnectionClosed()
            && LoginSyncServerWiring.currentConnectionToken(server, handler).isPresent();
    }

    private static ServerPlayer findOnline(MinecraftServer server, UUID id) {
        var config = server.getConfigurationManager();
        if (config == null || id == null) return null;
        for (Object entry : config.playerEntityList) {
            if (entry instanceof ServerPlayer player && isReady(server, player)) {
                UUID playerId = resolvePlayerId(server, player);
                if (id.equals(playerId)) return player;
            }
        }
        return null;
    }

    private static UUID resolvePlayerId(MinecraftServer server, ServerPlayer player) {
        var identities = ServerIdentityContext.current(server).orElse(null);
        if (identities == null) return null;
        return new MitePlayerIdentityAdapter(identities).resolve(player)
            .identity().map(id -> id.id()).orElse(null);
    }
}
