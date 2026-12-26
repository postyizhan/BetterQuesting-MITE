package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import java.util.AbstractMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public abstract class CanvasQuestDatabase extends CanvasSearch<Map.Entry<UUID, IQuest>, Map.Entry<UUID, IQuest>> {
    private final QuestViewContext viewContext;

    public CanvasQuestDatabase(IGuiRect rect) {
        this(rect, QuestViewContext.live());
    }

    public CanvasQuestDatabase(IGuiRect rect, QuestViewContext viewContext) {
        super(rect);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    protected Iterator<Map.Entry<UUID, IQuest>> getIterator() {
        List<Map.Entry<UUID, IQuest>> snapshot = new ArrayList<>();
        for (Map.Entry<UUID, IQuest> entry : viewContext.questDatabase().entrySet()) {
            snapshot.add(new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), entry.getValue()));
        }
        return snapshot.iterator();
    }

    @Override
    protected void queryMatches(Map.Entry<UUID, IQuest> entry, String query,
        final ArrayDeque<Map.Entry<UUID, IQuest>> results) {
        String name = entry.getValue().getProperty(NativeProps.NAME);
        if (UuidConverter.encodeUuid(entry.getKey()).toLowerCase(Locale.ROOT).contains(query)
            || (name != null && name.toLowerCase(Locale.ROOT).contains(query))
            || QuestTranslation.translateQuestName(entry).toLowerCase(Locale.ROOT).contains(query)) {
            results.add(entry);
        }
    }
}
