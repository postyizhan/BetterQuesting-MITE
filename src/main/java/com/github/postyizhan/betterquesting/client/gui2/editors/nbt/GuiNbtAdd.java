package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import net.minecraft.World;
import org.lwjgl.input.Keyboard;

/**
 * Add-entry dialog for {@link NBTTagCompound} and {@link NBTTagList}, ported from upstream
 * {@code GuiNbtAdd} without Fluid presets.
 */
public class GuiNbtAdd extends GuiScreenCanvas implements IPEventListener, IVolatileScreen {
    private final NBTBase nbt;
    private final int index;
    private final int requiredListTagId;

    private PanelTextField<String> flKey;
    private PanelTextBox txKeyTitle;
    private final List<PanelButtonStorage<NBTBase>> options = new ArrayList<>();
    private NBTBase selected = null;
    private PanelButton btnConfirm;

    public GuiNbtAdd(GuiScreen parent, NBTTagCompound compoundTag) {
        super(parent);
        this.nbt = compoundTag;
        this.index = -1;
        this.requiredListTagId = 0;
    }

    public GuiNbtAdd(GuiScreen parent, NBTTagList list, int index) {
        super(parent);
        this.nbt = list;
        this.index = index;
        this.requiredListTagId = (list != null && list.tagCount() > 0) ? list.tagAt(0).getId() : 0;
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
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 100, 16, 0),
            0,
            QuestTranslation.translate("gui.cancel")));

        btnConfirm = new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -16, 100, 16, 0),
            1,
            QuestTranslation.translate("gui.done"));
        cvBackground.addPanel(btnConfirm);

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.json_add"))
            .setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        if (nbt != null && nbt.getId() == 10) {
            btnConfirm.setActive(false);

            txKeyTitle = new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_CENTER, -100, 36, 200, 12, 0),
                EnumChatFormatting.RED + QuestTranslation.translate("betterquesting.gui.no_key"));
            txKeyTitle.setColor(PresetColor.TEXT_MAIN.getColor());
            cvBackground.addPanel(txKeyTitle);

            flKey = new PanelTextField<>(
                new GuiTransform(GuiAlign.TOP_CENTER, -100, 48, 200, 16, 0),
                "",
                FieldFilterString.INSTANCE);
            cvBackground.addPanel(flKey);

            flKey.setCallback(value -> {
                updateKeyValidation(value);
                updateConfirm();
            });
        } else {
            txKeyTitle = null;
            flKey = null;
            btnConfirm.setActive(false);
        }

        options.clear();
        Minecraft mc = this.mc != null ? this.mc : Minecraft.getMinecraft();
        World world = mc == null ? null : mc.theWorld;

        int n = 0;
        // Standard objects (Fluid intentionally excluded on MITE)
        options.add(new PanelButtonStorage<>(
            new GuiTransform(GuiAlign.MID_CENTER, 0, n++ * 16, 192, 16, 0),
            2,
            QuestTranslation.translate("betterquesting.btn.item"),
            NbtEditorHelpers.createDefaultItemNbt()));
        options.add(new PanelButtonStorage<>(
            new GuiTransform(GuiAlign.MID_CENTER, 0, n++ * 16, 192, 16, 0),
            2,
            QuestTranslation.translate("betterquesting.btn.entity"),
            NbtEditorHelpers.createDefaultEntityNbt(world)));

        // Raw NBT types
        options.add(option(n++, NBTTagString.class.getSimpleName(), new NBTTagString("", "")));
        options.add(option(n++, NBTTagCompound.class.getSimpleName(), new NBTTagCompound("")));
        options.add(option(n++, NBTTagList.class.getSimpleName(), new NBTTagList("")));
        options.add(option(n++, NBTTagByte.class.getSimpleName(), new NBTTagByte("", (byte) 0)));
        options.add(option(n++, NBTTagShort.class.getSimpleName(), new NBTTagShort("", (short) 0)));
        options.add(option(n++, NBTTagInt.class.getSimpleName(), new NBTTagInt("", 0)));
        options.add(option(n++, NBTTagLong.class.getSimpleName(), new NBTTagLong("", 0L)));
        options.add(option(n++, NBTTagFloat.class.getSimpleName(), new NBTTagFloat("", 0F)));
        options.add(option(n++, NBTTagDouble.class.getSimpleName(), new NBTTagDouble("", 0D)));
        options.add(option(n++, NBTTagByteArray.class.getSimpleName(), new NBTTagByteArray("", new byte[0])));
        options.add(option(n, NBTTagIntArray.class.getSimpleName(), new NBTTagIntArray("", new int[0])));

        CanvasScrolling cvOptions = new CanvasScrolling(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(-100, 64, -92, 32), 0));
        cvBackground.addPanel(cvOptions);

        selected = null;
        PanelButtonStorage<NBTBase> preselected = null;
        for (PanelButtonStorage<NBTBase> btn : options) {
            boolean allowed = isOptionAllowed(btn.getStoredValue());
            btn.setActive(allowed);
            if (allowed && requiredListTagId != 0 && preselected == null) {
                preselected = btn;
            }
            cvOptions.addPanel(btn);
        }
        if (preselected != null) {
            selected = preselected.getStoredValue();
            preselected.setActive(false);
        }
        updateConfirm();

        PanelVScrollBar scOptions = new PanelVScrollBar(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(92, 64, -100, 32), 0));
        cvBackground.addPanel(scOptions);
        cvOptions.setScrollDriverY(scOptions);
    }

    private static PanelButtonStorage<NBTBase> option(int row, String label, NBTBase value) {
        return new PanelButtonStorage<>(
            new GuiTransform(GuiAlign.MID_CENTER, 0, row * 16, 192, 16, 0),
            2,
            label,
            value);
    }

    private void updateKeyValidation(String value) {
        if (txKeyTitle == null) {
            return;
        }
        String key = value == null ? "" : value;
        if (key.isEmpty()) {
            txKeyTitle.setText(EnumChatFormatting.RED + QuestTranslation.translate("betterquesting.gui.no_key"));
        } else if (((NBTTagCompound) nbt).hasKey(key)) {
            txKeyTitle.setText(EnumChatFormatting.RED + QuestTranslation.translate("betterquesting.gui.duplicate_key"));
        } else {
            txKeyTitle.setText(QuestTranslation.translate("betterquesting.gui.key"));
        }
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

        switch (btn.getButtonID()) {
            case 0 -> openScreen(this.parent);
            case 1 -> {
                if (selected == null || nbt == null) {
                    return;
                }
                if (nbt.getId() == 10) {
                    String key = flKey == null ? "" : flKey.getValue();
                    NBTTagCompound compound = (NBTTagCompound) nbt;
                    if (key == null || key.isEmpty() || compound.hasKey(key)) {
                        updateKeyValidation(key);
                        updateConfirm();
                        return;
                    }
                    NBTBase copy = selected.copy();
                    copy.setName(key);
                    compound.setTag(key, copy);
                } else if (nbt.getId() == 9) {
                    NBTBase copy = selected.copy();
                    copy.setName("");
                    if (!NbtEditorHelpers.insertListTagAt((NBTTagList) nbt, index, copy)) {
                        return;
                    }
                }
                openScreen(this.parent);
            }
            case 2 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    NBTBase candidate = ((PanelButtonStorage<NBTBase>) storage).getStoredValue();
                    if (!isOptionAllowed(candidate)) {
                        return;
                    }
                    selected = candidate;
                    for (PanelButtonStorage<NBTBase> b : options) {
                        b.setActive(isOptionAllowed(b.getStoredValue()));
                    }
                    btn.setActive(false);
                    updateConfirm();
                }
            }
            default -> {
            }
        }
    }

    private boolean isOptionAllowed(NBTBase value) {
        return value != null && (requiredListTagId == 0 || value.getId() == requiredListTagId);
    }

    private void updateConfirm() {
        if (btnConfirm == null) {
            return;
        }
        if (!isOptionAllowed(selected)) {
            btnConfirm.setActive(false);
            return;
        }
        if (flKey == null) {
            btnConfirm.setActive(true);
            return;
        }
        String key = flKey.getValue();
        btnConfirm.setActive(key != null && !key.isEmpty() && !((NBTTagCompound) nbt).hasKey(key));
    }
}
