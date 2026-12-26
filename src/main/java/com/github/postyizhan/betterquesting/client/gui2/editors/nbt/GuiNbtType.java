package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback.NbtEntityCallback;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback.NbtItemCallback;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;

/**
 * Type-dispatch menu for editing an {@link NBTTagCompound} as raw NBT, Item, or Entity.
 * Fluid editing is omitted on MITE.
 */
public class GuiNbtType extends GuiScreenCanvas implements IPEventListener, IVolatileScreen {
    private final NBTTagCompound tagCompound;

    public GuiNbtType(GuiScreen parent, NBTTagCompound tagCompound) {
        super(parent);
        this.tagCompound = tagCompound;
    }

    @Override
    public void initPanel() {
        super.initPanel();

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.json_object"))
            .setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -24, 200, 16, 0),
            1,
            QuestTranslation.translate("betterquesting.btn.raw_nbt")));
        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -8, 200, 16, 0),
            2,
            QuestTranslation.translate("betterquesting.btn.item")));
        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 8, 200, 16, 0),
            4,
            QuestTranslation.translate("betterquesting.btn.entity")));
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    private void onButtonPress(PEventButton event) {
        IPanelButton btn = event.getButton();
        switch (btn.getButtonID()) {
            case 0 -> openScreen(this.parent);
            case 1 -> openScreen(new GuiNbtEditor(this.parent, tagCompound, null));
            case 2 -> openScreen(new GuiItemSelection(this.parent, tagCompound, new NbtItemCallback(tagCompound)));
            case 4 -> openScreen(new GuiEntitySelection(this.parent, tagCompound, new NbtEntityCallback(tagCompound)));
            default -> {
            }
        }
    }
}
