package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.help.HelpRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.help.HelpTopic;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import net.minecraft.GuiScreen;

/**
 * Help guide screen ported from upstream {@code betterquesting.client.gui2.GuiQuestHelp} (lines 22-107).
 */
public class GuiQuestHelp extends GuiScreenCanvas {
    public GuiQuestHelp(GuiScreen parent) {
        super(parent);
    }

    @Override
    public void initPanel() {
        super.initPanel();

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("item.betterquesting.guide.name")
        ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor()));

        PanelButton btnBack = new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back"));
        btnBack.setClickAction(b -> displayParent());
        cvBackground.addPanel(btnBack);

        CanvasScrolling cvTopics = new CanvasScrolling(
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(16, 32, -108, 24), 0));
        cvBackground.addPanel(cvTopics);

        PanelVScrollBar scTopic = new PanelVScrollBar(
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(108, 32, -116, 24), 0));
        cvBackground.addPanel(scTopic);
        cvTopics.setScrollDriverY(scTopic);

        CanvasScrolling cvDesc = new CanvasScrolling(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(124, 48, 24, 24), 0)).enableBlocking(false);
        cvBackground.addPanel(cvDesc);

        PanelVScrollBar scDesc = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-24, 48, 16, 24), 0));
        cvBackground.addPanel(scDesc);
        cvDesc.setScrollDriverY(scDesc);

        PanelTextBox txtTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(124, 36, 16, -48), 0),
            ""
        ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txtTitle);

        PanelTextBox txtDesc = new PanelTextBox(
            new GuiRectangle(0, 0, Math.max(0, cvDesc.getTransform().getWidth()), 16, 0),
            "",
            true
        ).setColor(PresetColor.TEXT_MAIN.getColor());
        cvDesc.addPanel(txtDesc);

        int width = cvTopics.getTransform().getWidth();
        HelpTopic[] topics = HelpRegistry.INSTANCE.getTopics();
        for (int i = 0; i < topics.length; i++) {
            HelpTopic ht = topics[i];
            cvTopics.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, width, 16, 0), -1, ht.getTitle(), ht
            ).setCallback(value -> {
                txtTitle.setText(value.getTitle());
                txtDesc.setText(value.getDescription());
                cvDesc.refreshScrollBounds();
            }));
        }
    }
}
