package com.github.postyizhan.betterquesting.client.gui2.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import java.util.AbstractMap;

/**
 * Quest-completion reward panel ported from upstream
 * {@code bq_standard.client.gui.rewards.PanelRewardQuestCompletion} (lines 19-51).
 */
public class PanelRewardQuestCompletion extends CanvasMinimum {
    private final RewardQuestCompletion reward;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelRewardQuestCompletion(IGuiRect rect, RewardQuestCompletion reward, QuestViewContext viewContext) {
        super(rect);
        this.reward = reward;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        IQuest quest = reward.questNum == null ? null : viewContext.questDatabase().get(reward.questNum);
        this.addPanel(new PanelButtonQuest(
            new GuiRectangle(0, 0, 18, 18, 0),
            -1,
            "",
            quest == null ? null : new AbstractMap.SimpleImmutableEntry<>(reward.questNum, quest),
            viewContext));
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 36, 2, Math.max(0, width - 36), 16, 0),
            QuestTranslation.translate("bq_standard.gui.questcompletion")
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }
}
