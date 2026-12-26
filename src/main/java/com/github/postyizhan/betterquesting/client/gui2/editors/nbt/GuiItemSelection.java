package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterNumber;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasItemDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import net.minecraft.GuiScreen;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;
import org.lwjgl.input.Keyboard;

/**
 * Item picker screen ported from upstream {@code GuiItemSelection} for MITE 1.6.4 (no Forge
 * {@code OreDictionary}; wildcard button sets {@link BigItemStack#setWildcardMetadata(boolean)}
 * to {@code true} so non-damageable MITE items retain {@link BigItemStack#WILDCARD_METADATA}).
 */
public class GuiItemSelection extends GuiScreenCanvas implements IPEventListener, IVolatileScreen {
    private final ICallback<BigItemStack> callback;
    private BigItemStack itemStack;

    private PanelTextField<Integer> fieldSize;
    private PanelItemSlot itemPreview;
    private PanelButton btnOre;

    public GuiItemSelection(GuiScreen parent, NBTTagCompound tag, ICallback<BigItemStack> callback) {
        this(parent, NbtEditorHelpers.nbtToItemStack(tag), callback);
    }

    public GuiItemSelection(GuiScreen parent, BigItemStack stack, ICallback<BigItemStack> callback) {
        super(parent);
        this.callback = callback;
        this.itemStack = stack == null ? null : stack.copy();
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
            QuestTranslation.translate("betterquesting.title.select_item"))
            .setAlignment(1);
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        // === RIGHT PANEL ===
        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 32), 0));
        cvBackground.addPanel(cvRight);

        CanvasItemDatabase cvDatabase = new CanvasItemDatabase(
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

        // === TOP LEFT PANEL ===
        CanvasEmpty cvTopLeft = new CanvasEmpty(
            new GuiTransform(new GuiAnchor(0F, 0F, 0.5F, 0.4F), new GuiPadding(16, 32, 8, 8), 0));
        cvBackground.addPanel(cvTopLeft);

        PanelTextBox txSelection = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.selection"));
        txSelection.setColor(PresetColor.TEXT_MAIN.getColor());
        cvTopLeft.addPanel(txSelection);

        itemPreview = new PanelItemSlot(
            new GuiTransform(GuiAlign.TOP_LEFT, 0, 16, 36, 36, 0),
            99,
            itemStack,
            false,
            true);
        cvTopLeft.addPanel(itemPreview);

        PanelTextBox txMulti = new PanelTextBox(new GuiTransform(GuiAlign.TOP_LEFT, 36, 20, 16, 12, 0), "x")
            .setAlignment(1);
        txMulti.setColor(PresetColor.TEXT_MAIN.getColor());
        cvTopLeft.addPanel(txMulti);

        fieldSize = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(52, 16, 0, -32), 0),
            itemStack == null ? "1" : Integer.toString(itemStack.stackSize),
            FieldFilterNumber.INT);
        cvTopLeft.addPanel(fieldSize);
        fieldSize.setCallback(value -> {
            if (itemStack != null && value != null) {
                itemStack.stackSize = Math.max(1, value);
            }
        });

        String oreName = (itemStack != null && itemStack.hasOreDict()) ? itemStack.getOreDict() : "NONE";
        btnOre = new PanelButton(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(52, 36, 24, -52), 0),
            2,
            "Ore: " + oreName);
        cvTopLeft.addPanel(btnOre);

        PanelButton btnWild = new PanelButton(new GuiTransform(GuiAlign.TOP_RIGHT, -16, 36, 16, 16, 0), 3, "*");
        btnWild.setClickAction(b -> {
            if (itemStack != null) {
                itemStack.setWildcardMetadata(true);
                itemPreview.setStoredValue(itemStack);
            }
        });
        cvTopLeft.addPanel(btnWild);

        // === BOTTOM LEFT PANEL ===
        CanvasEmpty cvBottomLeft = new CanvasEmpty(
            new GuiTransform(new GuiAnchor(0F, 0.4F, 0.5F, 1F), new GuiPadding(16, 8, 8, 32), 0));
        cvBackground.addPanel(cvBottomLeft);

        PanelTextBox txInvo = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("container.inventory"));
        txInvo.setColor(PresetColor.TEXT_MAIN.getColor());
        cvBottomLeft.addPanel(txInvo);

        Minecraft mc = this.mc != null ? this.mc : Minecraft.getMinecraft();
        if (mc != null && mc.thePlayer != null && mc.thePlayer.inventory != null) {
            IInventory inventory = mc.thePlayer.inventory;
            float iScale = Math.min(
                cvBottomLeft.getTransform().getWidth() / 162F,
                (cvBottomLeft.getTransform().getHeight() - 20) / 72F);
            int slotSize = Math.max(1, (int) Math.floor(18 * iScale));

            for (int i = 0; i < 27; i++) {
                int x = (i % 9) * slotSize;
                int y = (i / 9) * slotSize + 16;
                ItemStack tmp = inventory.getStackInSlot(i + 9);
                BigItemStack invoStack = tmp == null ? null : new BigItemStack(tmp);
                cvBottomLeft.addPanel(new PanelItemSlot(
                    new GuiTransform(GuiAlign.TOP_LEFT, x, y, slotSize, slotSize, 0),
                    1,
                    invoStack,
                    true));
            }

            for (int i = 0; i < 9; i++) {
                int x = (i % 9) * slotSize;
                ItemStack tmp = inventory.getStackInSlot(i);
                BigItemStack invoStack = tmp == null ? null : new BigItemStack(tmp);
                cvBottomLeft.addPanel(new PanelItemSlot(
                    new GuiTransform(GuiAlign.TOP_LEFT, x, 20 + (3 * slotSize), slotSize, slotSize, 0),
                    1,
                    invoStack,
                    true));
            }
        }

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
            if (itemStack != null && itemStack.stackSize < 1) {
                itemStack.stackSize = 1;
            }
            if (callback != null) {
                callback.setValue(itemStack);
            }
            openScreen(this.parent);
        } else if (btn.getButtonID() == 1 && btn instanceof PanelButtonStorage<?> storage) {
            BigItemStack tmp = ((PanelButtonStorage<BigItemStack>) storage).getStoredValue();
            if (tmp != null) {
                itemStack = tmp.copy();
                itemPreview.setStoredValue(itemStack);
                btnOre.setText("Ore: " + (itemStack.hasOreDict() ? itemStack.getOreDict() : "NONE"));
                fieldSize.setText(Integer.toString(itemStack.stackSize));
            }
        } else if (btn.getButtonID() == 2 && itemStack != null) {
            itemStack.setOreDict("");
            btnOre.setText("Ore: NONE");
            itemPreview.setStoredValue(itemStack);
        }
    }
}
