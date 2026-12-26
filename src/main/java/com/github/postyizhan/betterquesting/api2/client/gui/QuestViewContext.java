package com.github.postyizhan.betterquesting.api2.client.gui;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineDatabase;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.Item;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;

/**
 * Client-side view abstraction bridging upstream {@code api2.client.gui} quest widgets onto
 * either integrated-host databases or remote synced multiplayer snapshots, while remaining
 * 100% testable in headless JVM tests.
 */
public interface QuestViewContext {
    String LINE_ICON_DIR = "textures/gui/line_icons/";
    ResourceKey DEFAULT_LINE_ICON_TEX = new ResourceKey(
        BetterQuestingConstants.RESOURCE_DOMAIN, "textures/items/quest_book.png");

    QuestViewContext DEFAULT = new DefaultHostContext();

    static QuestViewContext live() {
        return LiveHolder.provider.get();
    }

    static void setLiveProvider(Supplier<QuestViewContext> provider) {
        LiveHolder.provider = Objects.requireNonNull(provider, "provider");
    }

    IQuestDatabase questDatabase();

    List<Map.Entry<UUID, IQuestLine>> questLines();

    @Nullable
    UUID viewerId();

    boolean isEditMode();

    boolean canUserEdit();

    List<UUID> bookmarkedQuestIds();

    default List<BookmarkRef> bookmarkRefs() {
        return bookmarkedQuestIds().stream().map(id -> new BookmarkRef(id, null)).toList();
    }

    default boolean isBookmarked(UUID questId) {
        return questId != null && bookmarkedQuestIds().contains(questId);
    }

    default boolean toggleBookmark(UUID questId, @Nullable UUID lineId, String lineName, String questTitle) {
        return false;
    }

    default boolean isPartyEnabled() {
        return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE));
    }

    default HomeSplash homeSplash() {
        return new HomeSplash(
            QuestSettings.INSTANCE.getProperty(NativeProps.HOME_IMAGE),
            QuestSettings.INSTANCE.getProperty(NativeProps.HOME_ANC_X),
            QuestSettings.INSTANCE.getProperty(NativeProps.HOME_ANC_Y),
            QuestSettings.INSTANCE.getProperty(NativeProps.HOME_OFF_X),
            QuestSettings.INSTANCE.getProperty(NativeProps.HOME_OFF_Y));
    }

    record HomeSplash(String image, float anchorX, float anchorY, int offsetX, int offsetY) {
    }

    default boolean isRewardClaimable(@Nullable UUID questId, @Nullable IQuest quest, @Nullable UUID playerId) {
        return quest != null && canClaimBasically(quest, playerId);
    }

    default void requestClaim(UUID questId, Map<Integer, Integer> choiceSelections) {
    }

    default void requestClaimAll(List<UUID> questIds, boolean forceChoice) {
    }

    default void requestDetect(List<UUID> questIds) {
    }

    default void openParty() {
    }

    default void editQuests(Map<UUID, IQuest> quests) {
    }

    default void deleteQuests(Collection<UUID> questIds) {
    }

    default void createQuests(Map<UUID, IQuest> templates) {
    }

    default void completeQuests(Collection<UUID> questIds, boolean complete) {
    }

    default void editChapter(UUID lineId, IQuestLine line) {
    }

    default void editChapterNbt(UUID lineId, NBTTagCompound config) {
    }

    default void deleteChapters(Collection<UUID> lineIds) {
    }

    default void reorderChapters(List<UUID> orderedLineIds) {
    }

    default void createChapter(@Nullable UUID requestedId, @Nullable NBTTagCompound config) {
    }

    default void importQuests(IQuestDatabase quests, IQuestLineDatabase lines) {
    }

    default void editSettings(NBTTagCompound settingsTag) {
    }

    default NBTTagCompound questSettingsSnapshot() {
        return QuestSettings.INSTANCE.writeToNBT(new NBTTagCompound());
    }

    default int bookmarkIndex(UUID questId) {
        return questId == null ? -1 : bookmarkedQuestIds().indexOf(questId);
    }

    default boolean isQuestComplete(@Nullable UUID questId, @Nullable IQuest quest, @Nullable UUID playerId) {
        return quest != null && quest.isComplete(playerId);
    }

    default Predicate<UUID> prerequisiteCompletePredicate(UUID playerId) {
        IQuestDatabase db = questDatabase();
        return id -> isQuestComplete(id, db.get(id), playerId);
    }

    default EnumQuestState resolveState(IQuest quest, UUID playerId) {
        return resolveState(quest == null ? null : questDatabase().lookupKey(quest), quest, playerId);
    }

    default EnumQuestState resolveState(@Nullable UUID questId, IQuest quest, UUID playerId) {
        if (quest == null) return EnumQuestState.LOCKED;
        if (isQuestComplete(questId, quest, playerId)) {
            if (canClaimBasically(quest, playerId)) return EnumQuestState.UNCLAIMED;
            if (quest.getProperty(NativeProps.REPEAT_TIME) > -1 && !quest.hasClaimed(playerId)) {
                return EnumQuestState.REPEATABLE;
            }
            return EnumQuestState.COMPLETED;
        }
        return isUnlocked(quest, playerId) ? EnumQuestState.UNLOCKED : EnumQuestState.LOCKED;
    }

    default boolean isUnlocked(IQuest quest, UUID playerId) {
        if (quest == null) return false;
        Predicate<UUID> completed = prerequisiteCompletePredicate(playerId);
        if (quest instanceof QuestInstance instance) {
            return instance.isUnlocked(playerId, completed);
        }
        for (UUID reqId : quest.getRequirements()) {
            if (!completed.test(reqId)) return false;
        }
        return true;
    }

    default boolean canClaimBasically(IQuest quest, UUID playerId) {
        if (quest instanceof QuestInstance instance) {
            return instance.canClaimBasically(playerId);
        }
        return quest != null && quest.isComplete(playerId) && !quest.hasClaimed(playerId);
    }

    default boolean canClaimAll(IQuest quest, UUID playerId) {
        if (quest instanceof QuestInstance instance) {
            return instance.canClaimAll(playerId);
        }
        return canClaimBasically(quest, playerId);
    }

    /**
     * Visibility rules matching upstream {@code QuestCache.isQuestShown}
     * ({@code BetterQuesting/src/main/java/betterquesting/api2/cache/QuestCache.java:273-313}),
     * with cycle-safe traversal for {@link EnumQuestVisibility#CHAIN}.
     */
    default boolean isQuestShown(IQuest quest, UUID playerId) {
        return isQuestShown(quest == null ? null : questDatabase().lookupKey(quest), quest, playerId);
    }

    default boolean isQuestShown(@Nullable UUID questId, IQuest quest, UUID playerId) {
        return isQuestShownInternal(questId, quest, playerId, new HashSet<>());
    }

    private boolean isQuestShownInternal(@Nullable UUID questId, IQuest quest, UUID playerId, Set<UUID> visiting) {
        if (quest == null) return false;

        EnumQuestVisibility vis = quest.getProperty(NativeProps.VISIBILITY);
        if (vis == null) vis = EnumQuestVisibility.NORMAL;

        if (canUserEdit() || vis == EnumQuestVisibility.ALWAYS) {
            return true;
        }
        if (vis == EnumQuestVisibility.HIDDEN) {
            return false;
        }
        boolean completed = isQuestComplete(questId, quest, playerId);
        if (vis == EnumQuestVisibility.SECRET) {
            return completed || isUnlocked(quest, playerId);
        }
        if (BQ_Settings.viewMode) {
            return true;
        }
        boolean unlocked = isUnlocked(quest, playerId);
        if (vis == EnumQuestVisibility.UNLOCKED) {
            return completed || unlocked;
        }
        if (vis == EnumQuestVisibility.NORMAL) {
            if (completed || unlocked) {
                return true;
            }
            IQuestDatabase db = questDatabase();
            for (UUID reqId : quest.getRequirements()) {
                IQuest req = db.get(reqId);
                if (req != null && !isUnlocked(req, playerId)) {
                    return false;
                }
            }
            return true;
        }
        if (vis == EnumQuestVisibility.COMPLETED) {
            return completed;
        }
        if (vis == EnumQuestVisibility.CHAIN) {
            if (quest.getRequirements().isEmpty()) {
                return true;
            }
            UUID guardKey = questId != null ? questId : questDatabase().lookupKey(quest);
            if (guardKey != null && !visiting.add(guardKey)) {
                return false;
            }
            try {
                IQuestDatabase db = questDatabase();
                for (UUID reqId : quest.getRequirements()) {
                    IQuest req = db.get(reqId);
                    if (req != null && isQuestShownInternal(reqId, req, playerId, visiting)) {
                        return true;
                    }
                }
                return false;
            } finally {
                if (guardKey != null) visiting.remove(guardKey);
            }
        }
        return true;
    }

    @Nullable
    default BigItemStack resolveQuestIcon(IQuest quest) {
        if (quest == null) return null;
        BigItemStack icon = quest.getProperty(NativeProps.ICON);
        if (icon != null) return icon;
        return fallbackStarIcon();
    }

    @Nullable
    default BigItemStack resolveLineIcon(IQuestLine line) {
        if (line == null) return null;
        BigItemStack icon = line.getProperty(NativeProps.ICON);
        if (icon != null) return icon;
        String iconId = line.getProperty(QuestLine.ICON_ID);
        if (iconId != null && !iconId.isEmpty() && !isBundledLineTexture(iconId)) {
            Item item = MiteItemLookup.findTaskItem(iconId);
            if (item != null) return new BigItemStack(item);
        }
        return fallbackStarIcon();
    }

    default IGuiTexture resolveLineIconTexture(IQuestLine line) {
        if (line != null) {
            BigItemStack stackIcon = line.getProperty(NativeProps.ICON);
            if (stackIcon != null) {
                return PanelButtonQuest.buildIconTexture(stackIcon);
            }
            String iconId = line.getProperty(QuestLine.ICON_ID);
            if (iconId != null && !iconId.isEmpty() && isBundledLineTexture(iconId)) {
                return new SimpleTexture(ResourceKey.parse(iconId), new GuiRectangle(0, 0, 16, 16));
            }
        }
        return PanelButtonQuest.buildIconTexture(resolveLineIcon(line));
    }

    private static boolean isBundledLineTexture(String id) {
        ResourceKey key = ResourceKey.parse(id);
        String path = key.getPath();
        return DEFAULT_LINE_ICON_TEX.equals(key)
            || (BetterQuestingConstants.RESOURCE_DOMAIN.equals(key.getDomain())
                && path.startsWith(LINE_ICON_DIR)
                && path.endsWith(".png")
                && path.indexOf('/', LINE_ICON_DIR.length()) < 0);
    }

    @Nullable
    private static BigItemStack fallbackStarIcon() {
        try {
            // Avoid touching Item.netherStar before Minecraft bootstraps (triggers StatList.<clinit>).
            if (Minecraft.getMinecraft() == null) {
                return null;
            }
            return Item.netherStar != null ? new BigItemStack(Item.netherStar) : null;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    record BookmarkRef(UUID questId, @Nullable UUID lineId) {
    }

    final class LiveHolder {
        private static volatile Supplier<QuestViewContext> provider = () -> DEFAULT;

        private LiveHolder() {
        }
    }

    final class DefaultHostContext implements QuestViewContext {
        @Override
        public IQuestDatabase questDatabase() {
            return QuestDatabase.INSTANCE;
        }

        @Override
        public List<Map.Entry<UUID, IQuestLine>> questLines() {
            return QuestLineDatabase.INSTANCE.copyForDefinitionEdit().getOrderedEntries();
        }

        @Override
        public UUID viewerId() {
            return null;
        }

        @Override
        public boolean isEditMode() {
            return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE));
        }

        @Override
        public boolean canUserEdit() {
            return false;
        }

        @Override
        public List<UUID> bookmarkedQuestIds() {
            return List.of();
        }
    }
}
