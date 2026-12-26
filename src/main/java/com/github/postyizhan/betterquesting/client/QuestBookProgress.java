package com.github.postyizhan.betterquesting.client;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Computes global quest-book completion and per-chapter visibility matching upstream
 * {@code betterquesting.client.QuestBookProgress} (lines 20-79), driven by {@link QuestViewContext}
 * so singleplayer and remote multiplayer behave identically.
 */
public final class QuestBookProgress {
    private final QuestViewContext viewContext;
    private final UUID playerId;
    private final Set<UUID> seen = new HashSet<>();
    private int completed;
    private int total;

    public QuestBookProgress(QuestViewContext viewContext, UUID playerId) {
        this.viewContext = viewContext;
        this.playerId = playerId;
    }

    public static QuestBookProgress forContext(QuestViewContext ctx) {
        UUID viewer = ctx.viewerId();
        boolean canEdit = ctx.canUserEdit();
        QuestBookProgress progress = new QuestBookProgress(ctx, viewer);
        for (Map.Entry<UUID, IQuestLine> entry : ctx.questLines()) {
            IQuestLine chapter = entry.getValue();
            if (includesChapter(chapter, ctx, viewer, canEdit)) {
                progress.addChapter(chapter);
            }
        }
        return progress;
    }

    public static boolean includesChapter(IQuestLine chapter, QuestViewContext ctx, UUID playerId, boolean canEdit) {
        if (chapter == null) return false;
        if (canEdit) return true;
        EnumQuestVisibility visibility = chapter.getProperty(NativeProps.VISIBILITY);
        if (visibility == EnumQuestVisibility.HIDDEN) return false;
        if (visibility == EnumQuestVisibility.UNLOCKED && BQ_Settings.viewModeAllQuestLine) return true;
        if (visibility != EnumQuestVisibility.UNLOCKED && visibility != EnumQuestVisibility.COMPLETED) return true;

        IQuestDatabase db = ctx.questDatabase();
        for (UUID id : chapter.keySet()) {
            IQuest quest = db.get(id);
            if (quest == null) continue;
            if (visibility == EnumQuestVisibility.UNLOCKED
                ? ctx.isUnlocked(quest, playerId)
                : ctx.isQuestComplete(id, quest, playerId)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isQuestCompletedForQuestline(QuestViewContext ctx, UUID playerId, UUID questId, IQuest q) {
        if (q == null) return true;
        if (ctx.isQuestComplete(questId, q, playerId)) return true;
        EnumQuestVisibility vis = q.getProperty(NativeProps.VISIBILITY);
        if (vis == EnumQuestVisibility.HIDDEN || vis == EnumQuestVisibility.SECRET) return true;
        if (!Boolean.TRUE.equals(q.getProperty(NativeProps.COUNT_AS_QUEST))) return true;
        if (q.getProperty(NativeProps.LOGIC_QUEST) == EnumLogic.XOR) {
            IQuestDatabase db = ctx.questDatabase();
            int reqCount = 0;
            for (UUID reqId : q.getRequirements()) {
                IQuest req = db.get(reqId);
                if (req != null && ctx.isQuestComplete(reqId, req, playerId)) {
                    reqCount++;
                    if (reqCount >= 2) return true;
                }
            }
        }
        return false;
    }

    public void addChapter(IQuestLine chapter) {
        if (chapter == null) return;
        IQuestDatabase db = viewContext.questDatabase();
        for (UUID id : chapter.keySet()) {
            if (!seen.add(id)) continue;
            IQuest quest = db.get(id);
            if (quest == null || !Boolean.TRUE.equals(quest.getProperty(NativeProps.COUNT_AS_QUEST))) continue;
            EnumQuestVisibility visibility = quest.getProperty(NativeProps.VISIBILITY);
            if (visibility == EnumQuestVisibility.HIDDEN || visibility == EnumQuestVisibility.SECRET) continue;
            total++;
            if (isQuestCompleteOrUnunlockable(viewContext, playerId, id, quest)) {
                completed++;
            }
        }
    }

    public static boolean isQuestCompleteOrUnunlockable(QuestViewContext ctx, UUID playerId, UUID questId, IQuest quest) {
        if (ctx.isQuestComplete(questId, quest, playerId)) {
            return true;
        }
        if (quest instanceof QuestInstance instance) {
            return !instance.isUnlockable(playerId, ctx.prerequisiteCompletePredicate(playerId));
        }
        return false;
    }

    public int completed() {
        return completed;
    }

    public int total() {
        return total;
    }
}
