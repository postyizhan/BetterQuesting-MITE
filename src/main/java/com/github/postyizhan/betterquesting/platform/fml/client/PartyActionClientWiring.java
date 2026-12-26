package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.party.PartyAction;
import com.github.postyizhan.betterquesting.network.party.PartyActionMessage;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets.ActionNotice;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets.ServerUpdate;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets.SyncPush;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.storage.PropertyContainer;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;

/**
 * Client-side sender and S2C push receiver for {@code betterquesting:party_action}.
 */
public final class PartyActionClientWiring {
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();

    private PartyActionClientWiring() {
    }

    static void registerReader() {
        PartyActionTransportPackets.registerClient((player, update) -> {
            if (player instanceof EntityClientPlayerMP clientPlayer) {
                UUID viewerId = resolvePlayerId(clientPlayer.getEntityName());
                handleUpdate(clientPlayer.sendQueue, viewerId, update);
            }
        });
    }

    static void handleUpdate(Object connection, UUID viewerId, ServerUpdate update) {
        if (connection == null || update == null) return;
        if (update instanceof SyncPush push) {
            PartySyncClientWiring.applyServerPush(connection, push.reply());
        } else if (update instanceof ActionNotice notice) {
            PartyActionMessage message = notice.action();
            if (message.action() == PartyAction.DELETE) {
                PartySyncClientWiring.handleServerDelete(connection, message.partyId());
                InviteSyncClientWiring.revokeLocal(connection, message.partyId());
            } else if (message.action() == PartyAction.KICK) {
                PartySyncClientWiring.handleServerKick(connection, message.partyId(), viewerId);
            }
        }
    }

    public static boolean requestCreate(String name) {
        String safeName = name == null ? "" : name.trim();
        if (safeName.isEmpty()) safeName = "New Party";
        return send(PartyActionMessage.create(safeName));
    }

    public static boolean requestDelete(int partyId) {
        if (partyId < 0) return false;
        return send(PartyActionMessage.delete(partyId));
    }

    public static boolean requestEdit(int partyId, String name, boolean shareRewards) {
        if (partyId < 0) return false;
        PropertyContainer props = new PropertyContainer();
        if (name != null) {
            props.setProperty(NativeProps.NAME, name.trim().isEmpty() ? "New Party" : name.trim());
        }
        props.setProperty(PartyInstance.SHARE_REWARDS, shareRewards);
        return send(PartyActionMessage.edit(partyId, props.writeToNBT(new NBTTagCompound())));
    }

    public static boolean requestInvite(int partyId, String username, long durationMillis) {
        if (partyId < 0 || username == null || username.isBlank()) return false;
        return send(PartyActionMessage.invite(partyId, username.trim(), durationMillis));
    }

    public static boolean requestAcceptInvite(int partyId) {
        if (partyId < 0) return false;
        return send(PartyActionMessage.acceptInvite(partyId));
    }

    public static boolean requestKick(int partyId, String username) {
        if (partyId < 0 || username == null || username.isBlank()) return false;
        return send(PartyActionMessage.kick(partyId, username.trim()));
    }

    private static boolean send(PartyActionMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || mc.getNetHandler() == null) {
            return false;
        }
        try {
            Network.sendToServer(PartyActionTransportPackets.c2s(message));
            return true;
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not send party_action request {}",
                message.action(), failure);
            return false;
        }
    }

    private static UUID resolvePlayerId(String username) {
        if (username == null) return null;
        return IDENTITIES.resolveUsername(username).identity().map(PlayerIdentity::id).orElse(null);
    }
}
