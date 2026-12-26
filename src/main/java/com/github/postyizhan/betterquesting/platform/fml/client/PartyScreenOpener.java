package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.client.gui2.party.GuiPartyCreate;
import com.github.postyizhan.betterquesting.client.gui2.party.GuiPartyInvite;
import com.github.postyizhan.betterquesting.client.gui2.party.GuiPartyManage;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.platform.fml.client.InviteSyncClientWiring.Invitation;
import fi.dy.masa.malilib.event.TickHandler;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/**
 * Centralized opener and client tick/notification coordinator for the {@code api2}/{@code gui2}
 * party screens ({@link GuiPartyCreate}, {@link GuiPartyManage}, {@link GuiPartyInvite}).
 */
public final class PartyScreenOpener {
    private static final String KEY = "betterquesting.gui.party.";
    private static boolean registered;

    private PartyScreenOpener() {
    }

    static void register() {
        if (registered) return;
        registered = true;
        InviteSyncClientWiring.setInviteNotifier(PartyScreenOpener::notifyInvite);
        TickHandler.getInstance().registerClientTickHandler(PartyScreenOpener::tickConnection);
    }

    public static boolean open() {
        Minecraft client = Minecraft.getMinecraft();
        return open(client == null ? null : client.currentScreen);
    }

    public static boolean open(GuiScreen parent) {
        Minecraft client = Minecraft.getMinecraft();
        NetClientHandler connection = inGameConnection(client);
        if (connection == null || !ClientPartyViewBridge.current().isPartyEnabled()) {
            return false;
        }
        if (!client.isIntegratedServerRunning()) {
            PartySyncClientWiring.request(PartySyncRequest.everything());
        }
        GuiScreen screen = ClientPartyViewBridge.current().currentParty() != null
            ? new GuiPartyManage(parent)
            : new GuiPartyCreate(parent);
        client.displayGuiScreen(screen);
        return true;
    }

    private static NetClientHandler inGameConnection(Minecraft client) {
        return client == null || client.theWorld == null || client.thePlayer == null ? null : client.getNetHandler();
    }

    private static void tickConnection(Minecraft client) {
        NetClientHandler connection = inGameConnection(client);
        var invites = InviteSyncClientWiring.current(connection);
        if (invites != null) {
            invites.notification();
        }
        var parties = PartySyncClientWiring.current(connection);
        if (parties != null && LoginSyncClientWiring.currentConnectionToken(connection) != null) {
            boolean open = isPartyScreen(client.currentScreen);
            parties.refreshWhenReady(open);
        }
    }

    private static void notifyInvite(Invitation invitation) {
        Minecraft client = Minecraft.getMinecraft();
        NetClientHandler connection = inGameConnection(client);
        if (connection == null || invitation == null || isPartyScreen(client.currentScreen)) {
            return;
        }
        String title = invitationTitle(connection, invitation);
        String keys = QuestListHotkeys.partyKeys();
        String hint = keys.isEmpty()
            ? I18n.getString(KEY + "invite.open_party")
            : I18n.getStringParams(KEY + "invite.hotkey", keys);
        NoticeConfig config = new NoticeConfig();
        config.style = "classic";
        QuestNotification.scheduleNotice(title, hint, null, "random.orb", config);
    }

    private static boolean isPartyScreen(GuiScreen screen) {
        return screen instanceof GuiPartyCreate
            || screen instanceof GuiPartyManage
            || screen instanceof GuiPartyInvite;
    }

    private static String invitationTitle(NetClientHandler connection, Invitation invitation) {
        var parties = PartySyncClientWiring.current(connection);
        var entry = parties == null ? null : parties.entries().get(invitation.partyId());
        if (entry != null) {
            var config = entry.config();
            if (NbtCompat.getTagId(config, "name") == 8
                && NbtCompat.getTagId(config, PartySyncSnapshot.INVITE_EXPIRY) == 4
                && config.getLong(PartySyncSnapshot.INVITE_EXPIRY) == invitation.expiryMillis()) {
                String name = config.getString("name");
                if (name != null && !name.isBlank()) {
                    return I18n.getStringParams(KEY + "invite.from_party", name);
                }
            }
        }
        return I18n.getStringParams(KEY + "invite.for_id", invitation.partyId());
    }
}
