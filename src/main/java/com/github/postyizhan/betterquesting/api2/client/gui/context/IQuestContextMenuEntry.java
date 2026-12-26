package com.github.postyizhan.betterquesting.api2.client.gui.context;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import java.util.UUID;

/**
 * Provides additional entries for the quest right-click context menu.
 */
public interface IQuestContextMenuEntry {
    String getLabel(UUID questId, IQuest quest);

    Runnable getAction(UUID questId, IQuest quest);
}
