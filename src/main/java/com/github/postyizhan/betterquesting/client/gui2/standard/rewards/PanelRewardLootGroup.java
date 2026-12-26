package com.github.postyizhan.betterquesting.client.gui2.standard.rewards;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.client.gui2.standard.BQSTextures;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec;
import com.github.postyizhan.betterquesting.platform.fml.client.LootSyncClientWiring;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;

/**
 * MITE-port loot group reward panel showing the chest icon, synced loot group name, and roll count.
 */
public class PanelRewardLootGroup extends CanvasMinimum {
    private final RewardLootGroup reward;
    private final IGuiRect initialRect;

    public PanelRewardLootGroup(IGuiRect rect, RewardLootGroup reward) {
        super(rect);
        this.reward = reward;
        this.initialRect = rect;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        this.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, 32, 17, 0),
            BQSTextures.LOOT_CHEST.getTexture()));

        String groupName = resolveGroupName(reward.groupId());
        String label = groupName + "\nx" + reward.rolls();
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_LEFT, 36, 0, Math.max(0, width - 36), 24, 0),
            label
        ).setColor(PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }

    private static String resolveGroupName(int groupId) {
        try {
            var view = LootSyncClientWiring.current().orElse(null);
            if (view != null) {
                for (LootSyncCodec.Group group : view.groups()) {
                    if (group.id() == groupId && group.name() != null && !group.name().isEmpty()) {
                        return group.name();
                    }
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return "Loot Group #" + groupId;
    }
}
