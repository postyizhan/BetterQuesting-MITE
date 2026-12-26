package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel.Roster;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.party.PartySyncEntry;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.fml.client.InviteSyncClientWiring.Invitation;
import com.github.postyizhan.betterquesting.storage.NameCache;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.gui.DrawContext;
import fi.dy.masa.malilib.interfaces.IRenderer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.GuiPlayerInfo;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;
import net.minecraft.ScaledResolution;
import org.lwjgl.input.Mouse;

/** Client-only party screen and HUD notification entry points. */
public final class MitePartyScreen extends GuiScreen {
    private static final String KEY = "betterquesting.gui.party.";
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();
    private static final PartyPanel HUD = new PartyPanel(new MiteCanvasDrawTarget(), I18n::getString);

    private final NetClientHandler connection;
    private final PartyPanel panel = new PartyPanel(new MiteCanvasDrawTarget(), I18n::getString);
    private Map<Integer, PartySyncEntry> displayedEntries;
    private Roster roster;
    private Invitation displayedInvite;
    private int offset;

    private MitePartyScreen(NetClientHandler connection) {
        this.connection = connection;
    }

    static void register() {
        RenderEventHandler.getInstance().registerGameOverlayRenderer(new IRenderer() {
            @Override
            public void onRenderGameOverlayPost(DrawContext context) {
                drawHud();
            }
        });
        TickHandler.getInstance().registerClientTickHandler(MitePartyScreen::tickConnection);
    }

    public static boolean open() {
        Minecraft client = Minecraft.getMinecraft();
        NetClientHandler connection = inGameConnection(client);
        if (connection == null) return false;
        client.displayGuiScreen(new MitePartyScreen(connection));
        return true;
    }

    private static NetClientHandler inGameConnection(Minecraft client) {
        return client == null || client.theWorld == null || client.thePlayer == null ? null : client.getNetHandler();
    }

    private static void tickConnection(Minecraft client) {
        NetClientHandler connection = inGameConnection(client);
        var invites = InviteSyncClientWiring.current(connection);
        if (invites != null) invites.notification();
        var parties = PartySyncClientWiring.current(connection);
        if (parties != null && LoginSyncClientWiring.currentConnectionToken(connection) != null) {
            boolean open = client.currentScreen instanceof MitePartyScreen screen && screen.connection == connection;
            parties.refreshWhenReady(open);
        }
    }

    private static void drawHud() {
        Minecraft client = Minecraft.getMinecraft();
        NetClientHandler connection = inGameConnection(client);
        if (connection == null || client.currentScreen != null || client.gameSettings == null) return;
        var invites = InviteSyncClientWiring.current(connection);
        Invitation invitation = invites == null ? null : invites.notification();
        if (invitation == null) return;
        var size = new ScaledResolution(client.gameSettings, client.displayWidth, client.displayHeight);
        CanvasRect bounds = PartyPanel.invitationBounds(size.getScaledWidth());
        if (bounds != null && size.getScaledHeight() >= bounds.y() + bounds.height()) {
            String keys = QuestListHotkeys.partyKeys();
            String hint = keys.isEmpty() ? I18n.getString(KEY + "invite.open_party")
                : I18n.getStringParams(KEY + "invite.hotkey", keys);
            HUD.drawInvitation(bounds, invitationTitle(connection, invitation), hint, -1, -1);
        }
    }

    private static String invitationTitle(NetClientHandler connection, Invitation invitation) {
        var parties = PartySyncClientWiring.current(connection);
        var entry = parties == null ? null : parties.entries().get(invitation.partyId());
        if (entry != null) {
            var config = entry.config();
            String name = config.getString("name");
            if (!name.isBlank() && config.getLong(PartySyncSnapshot.INVITE_EXPIRY) == invitation.expiryMillis()) {
                return I18n.getStringParams(KEY + "invite.from_party", name);
            }
        }
        return I18n.getStringParams(KEY + "invite.for_id", invitation.partyId());
    }

    private NetClientHandler activeConnection() {
        return inGameConnection(mc) == connection ? connection : null;
    }

    private static UUID playerId(String name) {
        return name == null ? null : IDENTITIES.resolveUsername(name).identity().map(PlayerIdentity::id).orElse(null);
    }

    @Override
    public void updateScreen() {
        refreshRoster(PartySyncClientWiring.current(activeConnection()));
    }

    private void refreshRoster(PartySyncClientWiring parties) {
        if (parties == null) {
            displayedEntries = null;
            roster = null;
            return;
        }
        String name = mc.thePlayer.getEntityName();
        UUID viewer = playerId(name);
        Map<UUID, String> online = new HashMap<>();
        if (viewer != null) online.put(viewer, name);
        for (Object player : connection.playerInfoList) {
            if (player instanceof GuiPlayerInfo info) {
                UUID id = playerId(info.name);
                if (id != null) online.putIfAbsent(id, info.name);
            }
        }
        displayedEntries = parties.entries();
        roster = parties.roster(viewer, online,
            mc.isIntegratedServerRunning() ? NameCache.INSTANCE::getName : NameSyncClientWiring::cachedName);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        NetClientHandler active = activeConnection();
        var parties = PartySyncClientWiring.current(active);
        var invites = InviteSyncClientWiring.current(active);
        displayedInvite = invites == null ? null : invites.notification();
        if (parties == null || parties.entries() != displayedEntries) refreshRoster(parties);

        CanvasRect bounds = PartyPanel.bounds(width, height);
        if (bounds != null) {
            offset = Math.min(offset, PartyPanel.maxOffset(bounds, roster));
            String status = parties == null ? KEY + "disconnected" : parties.panelStatus();
            panel.draw(bounds, roster, offset, status, invites == null ? null : invites.answerStatus());
        }
        CanvasRect toast = PartyPanel.invitationBounds(width);
        if (displayedInvite != null && toast != null && height >= toast.y() + toast.height()) {
            panel.drawInvitation(toast, invitationTitle(active, displayedInvite), null, mouseX, mouseY);
        } else {
            displayedInvite = null;
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (button != 0 || displayedInvite == null) return;
        var invites = InviteSyncClientWiring.current(activeConnection());
        var action = PartyPanel.invitationAction(PartyPanel.invitationBounds(width), x, y);
        if (invites == null || action == null) return;
        switch (action) {
            case ACCEPT -> invites.answer(displayedInvite, true);
            case DECLINE -> invites.answer(displayedInvite, false);
            case IGNORE -> invites.dismiss(displayedInvite);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        CanvasRect bounds = PartyPanel.bounds(width, height);
        if (wheel == 0 || roster == null || bounds == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (PartyPanel.rosterBounds(bounds).contains(x, y)) {
            offset = Math.max(0, Math.min(PartyPanel.maxOffset(bounds, roster), offset - Integer.signum(wheel)));
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
