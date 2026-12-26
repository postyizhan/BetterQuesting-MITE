package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.client.gui2.party.PartyViewContext;
import com.github.postyizhan.betterquesting.client.state.ClientLifeState;
import com.github.postyizhan.betterquesting.client.state.ClientQuestSettingsState;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.sync.LoginLifeSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.fml.MiteExtraLifeItem;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.GuiPlayerInfo;
import net.minecraft.Item;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/**
 * Production {@link PartyViewContext} seamlessly switching between integrated-host live databases
 * and remote multiplayer synced snapshots.
 */
public final class ClientPartyViewBridge implements PartyViewContext {
    private static final ClientPartyViewBridge INSTANCE = new ClientPartyViewBridge();
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();

    private ClientPartyViewBridge() {
    }

    public static ClientPartyViewBridge current() {
        return INSTANCE;
    }

    private static boolean isRemoteMultiplayer() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.theWorld != null && mc.getNetHandler() != null && !mc.isIntegratedServerRunning();
    }

    private static UUID playerId(String name) {
        if (name == null || name.isBlank()) return null;
        return IDENTITIES.resolveUsername(name).identity().map(PlayerIdentity::id).orElse(null);
    }

    @Override
    public UUID viewerId() {
        return playerId(viewerName());
    }

    @Override
    public String viewerName() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null || mc.thePlayer == null || mc.thePlayer.getEntityName() == null
            ? "" : mc.thePlayer.getEntityName();
    }

    @Override
    public int viewerLives() {
        if (isRemoteMultiplayer()) {
            return ClientLifeState.INSTANCE.current().map(LoginLifeSnapshot::lives).orElse(0);
        }
        UUID id = viewerId();
        return id == null ? 0 : LifeDatabase.INSTANCE.getLives(id);
    }

    @Override
    public boolean isHardcore() {
        if (isRemoteMultiplayer()) {
            return ClientQuestSettingsState.INSTANCE.current()
                .map(LoginSettingsSnapshot::hardcore).orElse(false);
        }
        return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.HARDCORE));
    }

    @Override
    public boolean isPartyEnabled() {
        if (isRemoteMultiplayer()) {
            return ClientQuestSettingsState.INSTANCE.current()
                .map(LoginSettingsSnapshot::partyEnabled).orElse(false);
        }
        return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE));
    }

    @Override
    public boolean isOperator() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) return false;
        if (mc.isIntegratedServerRunning()) {
            UUID id = viewerId();
            return id != null && NameCache.INSTANCE.isOP(id);
        }
        UUID id = viewerId();
        if (id != null && NameSyncClientWiring.isOperator(id)) {
            return true;
        }
        return ClientQuestViewBridge.current().canUserEdit();
    }

    @Override
    public PartyData currentParty() {
        UUID viewer = viewerId();
        if (viewer == null) return null;
        if (!isRemoteMultiplayer()) {
            DBEntry<IParty> entry = PartyManager.INSTANCE.getParty(viewer);
            if (entry == null) return null;
            IParty party = entry.getValue();
            Map<UUID, String> online = onlineByUuid();
            List<MemberData> members = new ArrayList<>();
            for (UUID id : party.getMembers()) {
                String name = resolveDisplayName(id, online, NameCache.INSTANCE::getName);
                EnumPartyStatus status = party.getStatus(id);
                if (status == null) status = EnumPartyStatus.MEMBER;
                members.add(new MemberData(id, name, status, LifeDatabase.INSTANCE.getLives(id)));
            }
            return new PartyData(
                entry.getID(),
                party.getProperties().getProperty(NativeProps.NAME),
                Boolean.TRUE.equals(party.getProperties().getProperty(PartyInstance.SHARE_REWARDS)),
                members);
        }

        Minecraft mc = Minecraft.getMinecraft();
        PartySyncClientWiring parties = mc == null ? null : PartySyncClientWiring.current(mc.getNetHandler());
        if (parties == null) return null;
        Optional<PartySyncClientWiring.ActiveParty> activeOpt = parties.activeParty(viewer);
        if (activeOpt.isEmpty()) return null;
        PartySyncClientWiring.ActiveParty active = activeOpt.get();
        PartyInstance party = active.party();
        Map<UUID, String> online = onlineByUuid();
        List<MemberData> members = new ArrayList<>();
        for (UUID id : party.getMembers()) {
            String name = resolveDisplayName(id, online, NameSyncClientWiring::cachedName);
            EnumPartyStatus status = party.getStatus(id);
            if (status == null) status = EnumPartyStatus.MEMBER;
            int lives = active.memberLives().getOrDefault(
                id, id.equals(viewer) ? viewerLives() : 0);
            members.add(new MemberData(id, name, status, lives));
        }
        return new PartyData(
            active.partyId(),
            party.getProperties().getProperty(NativeProps.NAME),
            Boolean.TRUE.equals(party.getProperties().getProperty(PartyInstance.SHARE_REWARDS)),
            members);
    }

    @Override
    public List<InviteData> pendingInvites() {
        UUID viewer = viewerId();
        if (viewer == null) return List.of();
        List<InviteData> result = new ArrayList<>();
        if (!isRemoteMultiplayer()) {
            for (var invite : PartyManager.INSTANCE.invitations().activeInvitesFor(viewer)) {
                IParty party = PartyManager.INSTANCE.getValue(invite.partyId());
                if (party == null || party.getMembers().isEmpty()) continue;
                String name = party.getProperties().getProperty(NativeProps.NAME);
                result.add(new InviteData(
                    invite.partyId(),
                    name == null || name.isBlank() ? "Unknown (" + invite.partyId() + ")" : name,
                    invite.expiryMillis()));
            }
        } else {
            Minecraft mc = Minecraft.getMinecraft();
            NetClientHandler handler = mc == null ? null : mc.getNetHandler();
            InviteSyncClientWiring invites = InviteSyncClientWiring.current(handler);
            PartySyncClientWiring parties = PartySyncClientWiring.current(handler);
            if (invites != null) {
                for (Map.Entry<Integer, Long> entry : invites.inbox().entrySet()) {
                    int partyId = entry.getKey();
                    String name = parties == null ? "Unknown (" + partyId + ")"
                        : parties.invitePreviewName(partyId).orElse("Unknown (" + partyId + ")");
                    result.add(new InviteData(partyId, name, entry.getValue()));
                }
            }
        }
        result.sort(Comparator.comparingLong(InviteData::expiryMillis));
        return result;
    }

    @Override
    public List<String> onlinePlayerNames() {
        List<String> names = new ArrayList<>();
        Minecraft mc = Minecraft.getMinecraft();
        NetClientHandler handler = mc == null ? null : mc.getNetHandler();
        if (handler != null && handler.playerInfoList != null) {
            for (Object obj : handler.playerInfoList) {
                if (obj instanceof GuiPlayerInfo info && info.name != null && !info.name.isBlank()) {
                    if (!names.contains(info.name)) names.add(info.name);
                }
            }
        }
        String self = viewerName();
        if (!self.isBlank() && !names.contains(self)) {
            names.add(self);
        }
        return names;
    }

    @Override
    public BigItemStack heartIcon(int count) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) return null;
        Item heart = MiteExtraLifeItem.registeredItem();
        return heart == null ? null : new BigItemStack(heart, Math.max(1, count));
    }

    @Override
    public void requestCreate(String name) {
        PartyActionClientWiring.requestCreate(name);
    }

    @Override
    public void requestEdit(int partyId, String name, boolean shareRewards) {
        PartyActionClientWiring.requestEdit(partyId, name, shareRewards);
    }

    @Override
    public void requestInvite(int partyId, String username, long durationMillis) {
        PartyActionClientWiring.requestInvite(partyId, username, durationMillis);
    }

    @Override
    public void requestAcceptInvite(int partyId) {
        PartyActionClientWiring.requestAcceptInvite(partyId);
    }

    @Override
    public void requestDeclineInvite(int partyId) {
        InviteSyncClientWiring.decline(partyId);
    }

    @Override
    public void requestKick(int partyId, String username) {
        PartyActionClientWiring.requestKick(partyId, username);
    }

    private Map<UUID, String> onlineByUuid() {
        Map<UUID, String> map = new LinkedHashMap<>();
        String self = viewerName();
        UUID selfId = playerId(self);
        if (selfId != null) map.put(selfId, self);
        Minecraft mc = Minecraft.getMinecraft();
        NetClientHandler handler = mc == null ? null : mc.getNetHandler();
        if (handler != null && handler.playerInfoList != null) {
            for (Object obj : handler.playerInfoList) {
                if (obj instanceof GuiPlayerInfo info && info.name != null) {
                    UUID id = playerId(info.name);
                    if (id != null) map.putIfAbsent(id, info.name);
                }
            }
        }
        return map;
    }

    private static String resolveDisplayName(UUID id, Map<UUID, String> online,
                                             java.util.function.Function<UUID, String> cached) {
        String name = online.get(id);
        if (name != null && !name.isBlank()) return name;
        String fromCache = cached.apply(id);
        return fromCache != null && !fromCache.isBlank() ? fromCache : id.toString();
    }
}
