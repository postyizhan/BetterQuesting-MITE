package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonCustom;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.misc.QuestSearchEntry;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Bookmark list canvas ported from upstream {@code CanvasQuestBookmarks}, replacing the stale
 * static cache with an instance-scoped refresh backed by {@link QuestViewContext}.
 */
public class CanvasQuestBookmarks extends CanvasScrolling {
    private final QuestViewContext viewContext;
    private final UUID questingUUID;
    private Consumer<QuestSearchEntry> questOpenCallback;
    private Consumer<QuestSearchEntry> questHighlightCallback;

    public CanvasQuestBookmarks(IGuiRect rect) {
        this(rect, QuestViewContext.live());
    }

    public CanvasQuestBookmarks(IGuiRect rect, QuestViewContext viewContext) {
        super(rect);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.questingUUID = this.viewContext.viewerId();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int resultWidth = this.getTransform().getWidth();
        List<QuestSearchEntry> bookmarked = getBookmarkedQuests();
        for (int i = 0; i < bookmarked.size(); i++) {
            addResult(bookmarked.get(i), i, resultWidth);
        }
    }

    protected List<QuestSearchEntry> getBookmarkedQuests() {
        List<QuestSearchEntry> resolved = new ArrayList<>();
        List<Map.Entry<UUID, IQuestLine>> lines = viewContext.questLines();
        for (QuestViewContext.BookmarkRef ref : viewContext.bookmarkRefs()) {
            IQuest quest = viewContext.questDatabase().get(ref.questId());
            if (quest == null) continue;
            Map.Entry<UUID, IQuestLine> matched = null;
            for (Map.Entry<UUID, IQuestLine> lineEntry : lines) {
                if (!lineEntry.getValue().containsKey(ref.questId())) continue;
                if (lineEntry.getKey().equals(ref.lineId())) {
                    matched = lineEntry;
                    break;
                }
                if (matched == null) {
                    matched = lineEntry;
                }
            }
            if (matched != null) {
                resolved.add(new QuestSearchEntry(
                    new AbstractMap.SimpleImmutableEntry<>(ref.questId(), quest), matched));
            }
        }
        return resolved;
    }

    public void setQuestHighlightCallback(Consumer<QuestSearchEntry> questHighlightCallback) {
        this.questHighlightCallback = questHighlightCallback;
    }

    public void setQuestOpenCallback(Consumer<QuestSearchEntry> questOpenCallback) {
        this.questOpenCallback = questOpenCallback;
    }

    protected void addResult(QuestSearchEntry entry, int index, int cachedWidth) {
        PanelButtonCustom buttonContainer = createContainerButton(entry, index, cachedWidth);
        addTextBox(cachedWidth, buttonContainer, 56, 6, QuestTranslation.translateQuestLineName(entry.getQuestLine()));
        addTextBox(cachedWidth, buttonContainer, 36, 20, QuestTranslation.translateQuestName(entry.getQuest()));
    }

    private static void addTextBox(int cachedWidth, PanelButtonCustom container, int xOffset, int yOffset, String text) {
        container.addPanel(new PanelTextBox(
            new GuiRectangle(xOffset, yOffset, Math.max(0, cachedWidth - xOffset), 16),
            QuestTranslation.translate(text)));
    }

    private PanelButtonCustom createContainerButton(QuestSearchEntry entry, int index, int cachedWidth) {
        PanelButtonCustom buttonContainer = new PanelButtonCustom(
            new GuiRectangle(0, index * 32, cachedWidth, 32, 0), 2);
        buttonContainer.setCallback(btn -> {
            if (!buttonContainer.isActive()) return;
            if (questHighlightCallback != null) questHighlightCallback.accept(entry);
        });
        boolean shown = viewContext.isQuestShown(entry.getQuest().getKey(), entry.getQuest().getValue(), questingUUID);
        buttonContainer.setActive(shown);
        this.addPanel(buttonContainer);

        PanelButtonQuest questButton = new PanelButtonQuest(
            new GuiRectangle(2, 2, 28, 28), 0, "", entry.getQuest(), viewContext);
        questButton.setActive(shown && questButton.isActive());
        questButton.setCallback(value -> {
            if (!shown || !questButton.isActive()) return;
            if (questOpenCallback != null) questOpenCallback.accept(entry);
        });
        buttonContainer.addPanel(questButton);

        buttonContainer.addPanel(new PanelGeneric(
            new GuiRectangle(36, 2, 14, 14, 0),
            viewContext.resolveLineIconTexture(entry.getQuestLine().getValue())));
        return buttonContainer;
    }

    public PanelButtonQuest getButtonAt(int mx, int my) {
        if (!getTransform().contains(mx, my)) {
            return null;
        }
        for (IGuiPanel panel : getChildren()) {
            if (panel instanceof PanelButtonCustom custom) {
                int smx = mx - getTransform().getX() + getScrollX();
                int smy = my - getTransform().getY() + getScrollY();
                if (panel.getTransform().contains(smx, smy)) {
                    for (IGuiPanel btn : custom.getChildren()) {
                        if (btn instanceof PanelButtonQuest questBtn) {
                            return questBtn;
                        }
                    }
                }
            }
        }
        return null;
    }
}
