package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.client.gui.QuestBookmarks;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.client.state.ClientChapterState;
import com.github.postyizhan.betterquesting.client.state.ClientQuestSettingsState;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/**
 * Production {@link QuestViewContext} wired into {@link BetterQuestingClientMod}. Transparently
 * switches between integrated-host databases (using non-mutating copies) and remote synced
 * multiplayer snapshots, and shares {@link QuestListScreenOpener}'s bookmark store.
 */
public final class ClientQuestViewBridge implements QuestViewContext {
    private static final ClientQuestViewBridge INSTANCE = new ClientQuestViewBridge();

    private ClientQuestViewBridge() {
    }

    public static QuestViewContext current() {
        return INSTANCE;
    }

    private static boolean isRemoteMultiplayer() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.theWorld != null && mc.getNetHandler() != null && !mc.isIntegratedServerRunning();
    }

    @Override
    public IQuestDatabase questDatabase() {
        return QuestSyncClientWiring.activeDatabase();
    }

    @Override
    public boolean isQuestComplete(@Nullable UUID questId, @Nullable IQuest quest, @Nullable UUID playerId) {
        if (questId != null && isRemoteMultiplayer()) {
            Minecraft mc = Minecraft.getMinecraft();
            NetClientHandler handler = mc == null ? null : mc.getNetHandler();
            if (handler != null) {
                Boolean synced = QuestSyncClientWiring.currentQuestCompletion(handler, questId, playerId);
                if (synced != null) {
                    return synced;
                }
            }
        }
        return quest != null && quest.isComplete(playerId);
    }

    @Override
    public List<Map.Entry<UUID, IQuestLine>> questLines() {
        if (!isRemoteMultiplayer()) {
            return QuestLineDatabase.INSTANCE.copyForDefinitionEdit().getOrderedEntries();
        }
        Optional<LoginChapterSnapshot> snapshot = ClientChapterState.INSTANCE.current();
        if (snapshot.isEmpty()) {
            return List.of();
        }
        List<Map.Entry<UUID, IQuestLine>> lines = new ArrayList<>(snapshot.get().chapters().size());
        for (LoginChapterSnapshot.Chapter chapter : snapshot.get().chapters()) {
            QuestLine line = new QuestLine();
            line.setProperty(NativeProps.NAME, chapter.name());
            line.setProperty(NativeProps.DESC, chapter.description());
            line.setProperty(NativeProps.VISIBILITY, chapter.visibility());
            line.setProperty(NativeProps.BG_IMAGE, chapter.backgroundImage());
            line.setProperty(NativeProps.BG_SIZE, chapter.backgroundSize());
            line.setProperty(QuestLine.ICON_ID, chapter.iconId());
            List<UUID> order = new ArrayList<>(chapter.nodes().size());
            for (LoginChapterSnapshot.Node node : chapter.nodes()) {
                IQuestLineEntry entry = new QuestLineEntry(node.x(), node.y(), node.sizeX(), node.sizeY());
                line.put(node.questId(), entry);
                order.add(node.questId());
            }
            line.setQuestOrder(order);
            lines.add(new AbstractMap.SimpleImmutableEntry<>(chapter.chapterId(), line));
        }
        return lines;
    }

    @Override
    public UUID viewerId() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null ? null : MiteQuestTooltips.viewerId(mc.thePlayer);
    }

    @Override
    public boolean isEditMode() {
        if (!isRemoteMultiplayer()) {
            return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE));
        }
        return ClientQuestSettingsState.INSTANCE.current()
            .map(LoginSettingsSnapshot::editMode)
            .orElse(false);
    }

    @Override
    public boolean canUserEdit() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) return false;
        QuestEditClientWiring edits = QuestEditClientWiring.current(mc.getNetHandler());
        return edits != null && edits.allowed();
    }

    @Override
    public List<UUID> bookmarkedQuestIds() {
        QuestBookmarks.Profile profile = activeBookmarkProfile();
        if (profile == null) return List.of();
        return profile.entries().stream().map(QuestBookmarks.Entry::questId).toList();
    }

    @Override
    public List<BookmarkRef> bookmarkRefs() {
        QuestBookmarks.Profile profile = activeBookmarkProfile();
        if (profile == null) return List.of();
        return profile.entries().stream().map(e -> new BookmarkRef(e.questId(), e.lineId())).toList();
    }

    @Override
    public boolean toggleBookmark(UUID questId, @Nullable UUID lineId, String lineName, String questTitle) {
        QuestBookmarks.Profile profile = activeBookmarkProfile();
        if (profile == null || questId == null) return false;
        profile.toggle(new QuestBookmarks.Entry(
            questId,
            lineId,
            lineName == null ? "" : lineName,
            questTitle == null ? "" : questTitle));
        return profile.contains(questId);
    }

    @Override
    public boolean isPartyEnabled() {
        if (!isRemoteMultiplayer()) {
            return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE));
        }
        return ClientQuestSettingsState.INSTANCE.current()
            .map(LoginSettingsSnapshot::partyEnabled)
            .orElse(false);
    }

    @Override
    public HomeSplash homeSplash() {
        if (!isRemoteMultiplayer()) {
            return QuestViewContext.super.homeSplash();
        }
        return ClientQuestSettingsState.INSTANCE.current()
            .map(s -> new HomeSplash(s.homeImage(), s.homeAnchorX(), s.homeAnchorY(), s.homeOffsetX(), s.homeOffsetY()))
            .orElseGet(QuestViewContext.super::homeSplash);
    }

    @Override
    public boolean isRewardClaimable(@Nullable UUID questId, @Nullable IQuest quest, @Nullable UUID playerId) {
        if (questId == null || quest == null || quest.getRewards().size() == 0) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        NetClientHandler handler = mc == null ? null : mc.getNetHandler();
        QuestClaimSession claims = RewardClaimClientWiring.current(handler);
        if (claims != null && isRemoteMultiplayer()) {
            QuestClaimSession.State state = claims.state(questId);
            if (state == QuestClaimSession.State.UNKNOWN && isQuestComplete(questId, quest, playerId)) {
                claims.refresh(questId);
                return true;
            }
            if (state == QuestClaimSession.State.READY
                || state == QuestClaimSession.State.CHOICE_REQUIRED
                || state.canClaim()) {
                return true;
            }
            if (state.claimed()
                || state == QuestClaimSession.State.INTERRUPTED
                || state == QuestClaimSession.State.INCOMPLETE
                || state == QuestClaimSession.State.PENDING) {
                return false;
            }
        }
        return canClaimBasically(quest, playerId);
    }

    @Override
    public void requestClaim(UUID questId, Map<Integer, Integer> choiceSelections) {
        if (questId == null) return;
        Map<Integer, Integer> selections = choiceSelections == null ? Map.of() : choiceSelections;
        Minecraft mc = Minecraft.getMinecraft();
        NetClientHandler handler = mc == null ? null : mc.getNetHandler();
        QuestClaimSession claims = RewardClaimClientWiring.current(handler);
        if (claims != null) {
            QuestClaimSession.State state = claims.state(questId);
            if (!selections.isEmpty() && state == QuestClaimSession.State.CHOICE_REQUIRED) {
                claims.choose(questId, selections);
                return;
            }
            if (selections.isEmpty() && state.canClaim()) {
                claims.claim(questId);
                return;
            }
        }
        RewardClaimClientWiring.sendRequest(new RewardClaimRequest(questId, selections));
    }

    @Override
    public void requestClaimAll(List<UUID> questIds, boolean forceChoice) {
        QuestActionClientWiring.requestClaimAll(questIds, forceChoice);
    }

    @Override
    public void requestDetect(List<UUID> questIds) {
        QuestActionClientWiring.requestDetect(questIds);
    }

    @Override
    public void openParty() {
        PartyScreenOpener.open();
    }

    private static QuestBookmarks.Profile activeBookmarkProfile() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || mc.getNetHandler() == null) {
            return null;
        }
        return QuestListScreenOpener.bookmarks(mc, mc.getNetHandler(), mc.isIntegratedServerRunning());
    }
}
