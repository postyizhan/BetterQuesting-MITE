package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.ValueFuncIO;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelEntityPreview;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasEntityDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;
import org.lwjgl.input.Keyboard;

/**
 * Entity picker screen ported from upstream {@code GuiEntitySelection} for MITE 1.6.4.
 */
public class GuiEntitySelection extends GuiScreenCanvas implements IPEventListener, IVolatileScreen {
    private final ICallback<Entity> callback;
    private Entity selEntity;
    private PanelEntityPreview pnPreview;

    public GuiEntitySelection(GuiScreen parent, NBTTagCompound tag, ICallback<Entity> callback) {
        this(parent, NbtEditorHelpers.nbtToEntity(tag), callback);
    }

    public GuiEntitySelection(GuiScreen parent, Entity entity, ICallback<Entity> callback) {
        super(parent);
        this.selEntity = entity;
        this.callback = callback;
    }

    @Override
    public void initPanel() {
        super.initPanel();

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.done")));

        PanelTextBox txTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.select_entity"))
            .setAlignment(1);
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        // === RIGHT PANEL ===
        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 32), 0));
        cvBackground.addPanel(cvRight);

        CanvasEntityDatabase cvDatabase = new CanvasEntityDatabase(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 0), 0),
            1);
        cvRight.addPanel(cvDatabase);

        PanelTextField<String> searchBox = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 8, -16), 0),
            "",
            FieldFilterString.INSTANCE);
        searchBox.setCallback(cvDatabase::setSearchFilter)
            .setWatermark("Search...");
        cvRight.addPanel(searchBox);

        PanelVScrollBar scEdit = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 16, 0, 0), 0));
        cvDatabase.setScrollDriverY(scEdit);
        cvRight.addPanel(scEdit);

        // === LEFT PANEL ===
        pnPreview = new PanelEntityPreview(
            new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 8, 32), 0),
            selEntity);
        cvBackground.addPanel(pnPreview);

        pnPreview.setRotationDriven(
            new ValueFuncIO<>(() -> 15F),
            new ValueFuncIO<>(() -> (float) (Minecraft.getSystemTime() % 30000L / 30000D * 360D)));

        // === DIVIDER ===
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -32, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0,
            le0,
            PresetLine.GUI_DIVIDER.getLine(),
            1,
            PresetColor.GUI_DIVIDER.getColor(),
            1));
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    @SuppressWarnings("unchecked")
    private void onButtonPress(PEventButton event) {
        IPanelButton btn = event.getButton();

        if (btn.getButtonID() == 0) {
            try {
                if (callback != null) {
                    callback.setValue(selEntity);
                }
            } catch (Exception e) {
                BetterQuestingMod.LOGGER.error("Unable to return entity selection!", e);
            }
            openScreen(this.parent);
        } else if (btn.getButtonID() == 1 && btn instanceof PanelButtonStorage<?> storage) {
            Minecraft mc = this.mc != null ? this.mc : Minecraft.getMinecraft();
            if (mc == null || mc.theWorld == null) {
                return;
            }
            Entity entity = EntityList.createEntityByName(
                ((PanelButtonStorage<String>) storage).getStoredValue(),
                mc.theWorld);
            if (entity != null) {
                selEntity = entity;
                pnPreview.setEntity(selEntity);
            }
        }
    }
}
