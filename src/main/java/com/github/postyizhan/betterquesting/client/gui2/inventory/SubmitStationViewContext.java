package com.github.postyizhan.betterquesting.client.gui2.inventory;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestPanelRegistry;
import com.github.postyizhan.betterquesting.platform.fml.client.StationEditClientWiring;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Headless-testable context bridging {@link GuiSubmitStation} to live quest views and
 * {@code betterquesting:station_edit} C2S senders.
 */
public interface SubmitStationViewContext {
    static SubmitStationViewContext live() {
        return new LiveContext();
    }

    QuestViewContext questContext();

    @Nullable
    default IGuiPanel createTaskPanel(IGuiRect rect, Map.Entry<UUID, IQuest> quest, int taskId, ITask task) {
        return ClientQuestPanelRegistry.createTaskPanel(rect, quest, taskId, task, questContext());
    }

    boolean sendSetup(int x, int y, int z, UUID questId, int taskId);

    boolean sendReset(int x, int y, int z);

    final class LiveContext implements SubmitStationViewContext {
        @Override
        public QuestViewContext questContext() {
            return QuestViewContext.live();
        }

        @Override
        public boolean sendSetup(int x, int y, int z, UUID questId, int taskId) {
            return StationEditClientWiring.sendSetup(x, y, z, questId, taskId);
        }

        @Override
        public boolean sendReset(int x, int y, int z) {
            return StationEditClientWiring.sendReset(x, y, z);
        }
    }
}
