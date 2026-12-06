package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.questing.lives.ExtraLifeRules;
import com.github.postyizhan.betterquesting.questing.lives.HardcoreLifeService;
import com.github.postyizhan.betterquesting.questing.lives.HardcoreLives;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EnumSignal;
import net.minecraft.NetHandler;
import net.minecraft.NetServerHandler;
import net.minecraft.Packet;
import net.minecraft.Packet0KeepAlive;
import net.minecraft.Packet10Flying;
import net.minecraft.Packet204ClientInfo;
import net.minecraft.Packet205ClientCommand;
import net.minecraft.Packet255KickDisconnect;
import net.minecraft.Packet85SimpleSignal;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/** Connects the world-owned life database to server-side player actions. */
public final class MiteHardcoreLives {
    private static final String STORAGE_ERROR = "BetterQuesting life data could not be saved or read.";

    private MiteHardcoreLives() {}

    /** State on the server-side entity. Packet threads only read the observer flag. */
    public interface Observer {
        boolean bq$isObserver();
        void bq$setObserver(boolean observing);
    }

    public static boolean enabled() {
        return QuestSettings.INSTANCE.getProperty(NativeProps.HARDCORE);
    }

    static UUID playerId(MinecraftServer server, String username) {
        return ServerIdentityContext.current(server)
            .flatMap(identities -> identities.resolveUsername(username).identity())
            .map(identity -> identity.id())
            .orElse(null);
    }

    private static PlayerLives resolve(ServerPlayer player) {
        return resolve(player.mcServer, player.getEntityName());
    }

    private static PlayerLives resolve(MinecraftServer server, String username) {
        LifeDatabaseLifecycle lifecycle = CommonBootstrap.writableLifeDatabase(server);
        UUID id = playerId(server, username);
        return lifecycle == null || id == null ? null : new PlayerLives(lifecycle, id);
    }

    public static boolean recordDeath(ServerPlayer player) {
        if (isObserver(player)) return true;
        try {
            var state = resolve(player);
            if (state == null) throw new IOException(STORAGE_ERROR);
            state.lifecycle().recordDeath(state.id());
            return true;
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not commit hardcore death for {}", player.getEntityName(), failure);
            player.setHealth(1.0F);
            send(player, "betterquesting.lives.save_failed");
            return false;
        }
    }

    public static void afterDeath(ServerPlayer player) {
        var state = resolve(player);
        if (state != null && state.restriction() == LifeDatabase.ZeroLifeAction.KICK) {
            player.playerNetServerHandler.kickPlayerFromServer(HardcoreLives.MESSAGE_GAME_OVER);
        }
    }

    public static boolean canRespawn(ServerPlayer player) {
        if (!enabled()) return true;
        var state = resolve(player);
        if (state == null) {
            send(player, "betterquesting.lives.save_failed");
            return false;
        }
        var restriction = state.restriction();
        if (restriction == LifeDatabase.ZeroLifeAction.KICK) {
            player.playerNetServerHandler.kickPlayerFromServer(HardcoreLives.MESSAGE_GAME_OVER);
            return false;
        }
        if (restriction == LifeDatabase.ZeroLifeAction.BLOCK_RESPAWN) {
            send(player, "betterquesting.lives.respawn_blocked");
            return false;
        }
        return true;
    }

    public static void afterRespawn(ServerPlayer player, boolean conqueredEnd) {
        if (!enabled()) return;
        var state = resolve(player);
        if (state == null) return;
        if (state.restriction() == LifeDatabase.ZeroLifeAction.SPECTATE) {
            observe(player);
        } else {
            HardcoreLifeService.planRespawn(state.lifecycle().lives(), state.id(), true, conqueredEnd,
                player.mcServer.isSinglePlayer(), player.getEntityName().equals(player.mcServer.getServerOwner()))
                .ifPresent(plan -> player.addChatMessage(plan.message()));
        }
    }

    public static String loginRejection(MinecraftServer server, String username) {
        if (!enabled()) return null;
        var state = resolve(server, username);
        return loginRejection(state);
    }

    public static void afterLogin(ServerPlayer player) {
        if (!enabled()) return;
        var state = resolve(player);
        String rejection = loginRejection(state);
        if (rejection != null) {
            player.playerNetServerHandler.kickPlayerFromServer(rejection);
        } else if (state.restriction() == LifeDatabase.ZeroLifeAction.SPECTATE && player.getHealth() > 0) {
            observe(player);
        }
    }

    private static String loginRejection(PlayerLives state) {
        if (state == null) return STORAGE_ERROR;
        var restriction = state.restriction();
        return restriction == LifeDatabase.ZeroLifeAction.BLOCK_RESPAWN
            || restriction == LifeDatabase.ZeroLifeAction.KICK ? HardcoreLives.MESSAGE_GAME_OVER : null;
    }

    static void onAdminLifeChange(ServerPlayer player) {
        if (!enabled()) return;
        var state = resolve(player);
        if (state == null) return;
        var restriction = state.restriction();
        if (restriction == null) {
            ((Observer) (Object) player).bq$setObserver(false);
        } else if (restriction == LifeDatabase.ZeroLifeAction.SPECTATE) {
            if (player.getHealth() > 0) observe(player);
        } else if (restriction == LifeDatabase.ZeroLifeAction.KICK || player.getHealth() > 0) {
            player.playerNetServerHandler.kickPlayerFromServer(HardcoreLives.MESSAGE_GAME_OVER);
        }
    }

    static ExtraLifeRules.Outcome useHeart(ServerPlayer player, UUID heartId) throws IOException {
        var state = resolve(player);
        if (state == null) throw new IOException(STORAGE_ERROR);
        return state.lifecycle().redeemHeart(state.id(), heartId, 0, player.capabilities.isCreativeMode);
    }

    static void send(ServerPlayer player, String key, Object... args) {
        player.sendChatToPlayer(ChatMessageComponent.createFromTranslationWithSubstitutions(key, args));
    }

    public static boolean isObserver(Object player) {
        return player instanceof Observer observer && observer.bq$isObserver();
    }

    private static void observe(ServerPlayer player) {
        Observer observer = (Observer) (Object) player;
        if (observer.bq$isObserver()) return;
        player.closeScreen();
        player.mountEntity(null);
        observer.bq$setObserver(true);
        send(player, "betterquesting.lives.spectating");
    }

    /** Used by both native connection transports before handling incoming packets. */
    public static void dispatchObserverSafe(Packet packet, NetHandler handler) {
        if (!(handler instanceof NetServerHandler server) || !isObserver(server.playerEntity)
            || observerPacketAllowed(packet)) {
            packet.processPacket(handler);
        }
    }

    static boolean observerPacketAllowed(Packet packet) {
        return packet instanceof Packet10Flying || packet instanceof Packet0KeepAlive
            || packet instanceof Packet255KickDisconnect || packet instanceof Packet204ClientInfo
            || packet instanceof Packet205ClientCommand
            || (packet instanceof Packet85SimpleSignal signal && signal.signal_type == EnumSignal.respawn_screen);
    }

    static LifeDatabase.ZeroLifeAction restriction(LifeDatabase lives, UUID id) {
        return lives.peekLives(id) <= 0 ? lives.zeroLifeAction() : null;
    }

    private record PlayerLives(LifeDatabaseLifecycle lifecycle, UUID id) {
        LifeDatabase.ZeroLifeAction restriction() {
            return MiteHardcoreLives.restriction(lifecycle.lives(), id);
        }
    }
}
