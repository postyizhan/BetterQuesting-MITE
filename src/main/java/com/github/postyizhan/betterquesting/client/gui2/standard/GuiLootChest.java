package com.github.postyizhan.betterquesting.client.gui2.standard;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.network.loot.LootClaimFrame;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Loot chest reward display screen ported from upstream
 * {@code bq_standard.client.gui.GuiLootChest} (lines 19-68).
 * Fixes upstream's {@code "randmom.chestopen"} typo to {@code "random.chestopen"}.
 */
public class GuiLootChest extends GuiScreenCanvas {
    public static final int MAX_COLUMNS = 8;

    private final List<BigItemStack> rewards;
    private final String title;
    private final List<PanelItemSlot> rewardSlots = new ArrayList<>();

    public GuiLootChest(@Nullable GuiScreen parent, @Nullable List<BigItemStack> rewards, @Nullable String title) {
        super(parent);
        this.rewards = rewards == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(rewards));
        this.title = title == null ? "" : title;
    }

    public static GuiLootChest fromFrame(@Nullable GuiScreen parent, LootClaimFrame frame) {
        List<BigItemStack> resolved = new ArrayList<>();
        if (frame != null) {
            for (ItemTypeSpec spec : frame.rewards()) {
                BigItemStack stack = ItemSpecResolver.resolveItem(spec);
                if (stack != null) {
                    resolved.add(stack);
                }
            }
        }
        return new GuiLootChest(parent, resolved, frame == null ? "" : frame.title());
    }

    @Override
    public void initPanel() {
        super.initPanel();
        rewardSlots.clear();

        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.sndManager != null) {
            mc.sndManager.playSoundFX("random.chestopen", 1.0F, 1.0F);
        }

        // Chest graphic centered below reward rows
        this.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.MID_CENTER, -64, 0, 128, 68, 0),
            BQSTextures.LOOT_CHEST.getTexture()));

        // Centered translated title below chest
        this.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -64, 40, 128, 56, 0),
            QuestTranslation.translate(title)
        ).setAlignment(1).setColor(new GuiColorStatic(0xFFFFFFFF)));

        int rowMax = (int) Math.ceil(rewards.size() / (double) MAX_COLUMNS);
        for (int row = 0; row < rowMax; row++) {
            int rowStart = row * MAX_COLUMNS;
            int rowLen = Math.min(MAX_COLUMNS, rewards.size() - rowStart);
            int rowY = -36 - row * 36;
            int startX = -(rowLen * 36) / 2;

            for (int col = 0; col < rowLen; col++) {
                int x = startX + col * 36;
                BigItemStack stack = rewards.get(rowStart + col);

                this.addPanel(new PanelGeneric(
                    new GuiTransform(GuiAlign.MID_CENTER, x + 2, rowY, 32, 32, 0),
                    BQSTextures.LOOT_GLOW.getTexture()));

                PanelItemSlot slot = new PanelItemSlot(
                    new GuiTransform(GuiAlign.MID_CENTER, x + 10, rowY + 8, 16, 16, 0),
                    -1,
                    stack,
                    true);
                slot.setTextures(null, null, null);
                this.addPanel(slot);
                rewardSlots.add(slot);
            }
        }
    }

    public List<PanelItemSlot> getRewardSlots() {
        return List.copyOf(rewardSlots);
    }

    public String getTitle() {
        return title;
    }

    public static int computeRowCount(int rewardCount) {
        return rewardCount <= 0 ? 0 : (int) Math.ceil(rewardCount / (double) MAX_COLUMNS);
    }
}
