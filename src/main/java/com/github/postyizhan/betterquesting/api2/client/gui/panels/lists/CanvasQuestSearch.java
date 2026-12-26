package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonCustom;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.misc.QuestSearchEntry;
import java.util.AbstractMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public class CanvasQuestSearch extends CanvasSearch<QuestSearchEntry, QuestSearchEntry> {
    private final QuestViewContext viewContext;
    private final UUID questingUUID;
    private List<QuestSearchEntry> questList;
    private Consumer<QuestSearchEntry> questOpenCallback;
    private Consumer<QuestSearchEntry> questHighlightCallback;

    public CanvasQuestSearch(IGuiRect rect) {
        this(rect, QuestViewContext.live());
    }

    public CanvasQuestSearch(IGuiRect rect, QuestViewContext viewContext) {
        super(rect, false);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.questingUUID = this.viewContext.viewerId();
    }

    @Override
    public void refreshSearch() {
        this.questList = null;
        super.refreshSearch();
    }

    @Override
    protected Iterator<QuestSearchEntry> getIterator() {
        if (questList == null) {
            questList = collectQuests();
        }
        return questList.iterator();
    }

    private List<QuestSearchEntry> collectQuests() {
        List<QuestSearchEntry> entries = new ArrayList<>();
        for (Map.Entry<UUID, IQuestLine> lineEntry : viewContext.questLines()) {
            for (Map.Entry<UUID, IQuestLineEntry> nodeEntry : lineEntry.getValue().entrySet()) {
                UUID questId = nodeEntry.getKey();
                IQuest quest = viewContext.questDatabase().get(questId);
                if (quest != null) {
                    entries.add(new QuestSearchEntry(
                        new AbstractMap.SimpleImmutableEntry<>(questId, quest), lineEntry));
                }
            }
        }
        return entries;
    }

    @Override
    protected void queryMatches(QuestSearchEntry entry, String query, ArrayDeque<QuestSearchEntry> results) {
        try {
            IQuest quest = entry.getQuest().getValue();
            if (quest == null) return;

            if ("@complete".startsWith(query) && query.length() > 1) {
                if (viewContext.isQuestComplete(entry.getQuest().getKey(), quest, questingUUID)
                    && viewContext.canClaimAll(quest, questingUUID)) {
                    results.add(entry);
                }
                return;
            }

            if (containsLower(UuidConverter.encodeUuid(entry.getQuest().getKey()), query)
                || containsLower(quest.getProperty(NativeProps.NAME), query)
                || containsLower(QuestTranslation.translateQuestName(entry.getQuest()), query)
                || containsLower(quest.getProperty(NativeProps.DESC), query)
                || containsLower(QuestTranslation.translateQuestDescription(entry.getQuest()), query)) {
                results.add(entry);
                return;
            }

            for (DBEntry<ITask> task : quest.getTasks().getEntries()) {
                List<String> texts = task.getValue() == null ? null : task.getValue().getTextsForSearch();
                if (texts == null) continue;
                for (String text : texts) {
                    if (containsLower(text, query)) {
                        results.add(entry);
                        return;
                    }
                }
            }
        } catch (Throwable t) {
            BetterQuestingMod.LOGGER.error(
                "Unexpected exception while checking quest '{}' in line '{}' against query '{}'",
                UuidConverter.encodeUuid(entry.getQuest().getKey()).toLowerCase(Locale.ROOT),
                UuidConverter.encodeUuid(entry.getQuestLine().getKey()).toLowerCase(Locale.ROOT),
                query,
                t);
            throw new RuntimeException("Unexpected exception while checking if quest matched query", t);
        }
    }

    private static boolean containsLower(String text, String lowerQuery) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    @Override
    protected boolean addResult(QuestSearchEntry entry, int index, int cachedWidth) {
        if (entry.getQuest() == null || entry.getQuest().getValue() == null) return false;

        PanelButtonCustom buttonContainer = createContainerButton(entry, index, cachedWidth);
        addTextBox(cachedWidth, buttonContainer, 56, 6, QuestTranslation.translateQuestLineName(entry.getQuestLine()));
        addTextBox(cachedWidth, buttonContainer, 36, 20, QuestTranslation.translateQuestName(entry.getQuest()));
        return true;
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

    private static void addTextBox(int cachedWidth, PanelButtonCustom container, int xOffset, int yOffset, String text) {
        container.addPanel(new PanelTextBox(
            new GuiRectangle(xOffset, yOffset, Math.max(0, cachedWidth - xOffset), 16),
            QuestTranslation.translate(text)));
    }

    public void setQuestHighlightCallback(Consumer<QuestSearchEntry> questHighlightCallback) {
        this.questHighlightCallback = questHighlightCallback;
    }

    public void setQuestOpenCallback(Consumer<QuestSearchEntry> questOpenCallback) {
        this.questOpenCallback = questOpenCallback;
    }
}
