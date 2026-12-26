package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks.CallbackMulti;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks.CallbackNBTPrimitive;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks.CallbackNBTTagString;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterNumber;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiTextEditor;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback.NbtEntityCallback;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback.NbtItemCallback;
import java.util.List;
import net.minecraft.Entity;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.lwjgl.input.Keyboard;

/**
 * Scrollable NBT compound/list editing panel ported from upstream {@code PanelScrollingNBT}
 * for MITE 1.6.4 (uses {@link NbtCompat}, {@link NbtEditorHelpers}, and
 * {@link GuiScreenCanvas#openScreen(GuiScreen)}; omits Fluid dispatch; array tags are read-only).
 */
public class PanelScrollingNBT extends CanvasScrolling implements IPEventListener {
    private NBTBase nbt;
    private final int btnEdit;
    private final int btnAdv;
    private final int btnInsert;
    private final int btnDelete;

    public PanelScrollingNBT(IGuiRect rect, NBTTagCompound tag, int btnEdit, int btnAdv, int btnInsert, int btnDelete) {
        this(rect, btnEdit, btnAdv, btnInsert, btnDelete);
        this.setNBT(tag);
    }

    public PanelScrollingNBT(IGuiRect rect, NBTTagList tag, int btnEdit, int btnAdv, int btnInsert, int btnDelete) {
        this(rect, btnEdit, btnAdv, btnInsert, btnDelete);
        this.setNBT(tag);
    }

    private PanelScrollingNBT(IGuiRect rect, int btnEdit, int btnAdv, int btnInsert, int btnDelete) {
        super(rect);
        this.btnEdit = btnEdit;
        this.btnAdv = btnAdv;
        this.btnInsert = btnInsert;
        this.btnDelete = btnDelete;

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }
    }

    public PanelScrollingNBT setNBT(NBTTagCompound tag) {
        this.nbt = tag;
        refreshList();
        return this;
    }

    public PanelScrollingNBT setNBT(NBTTagList list) {
        this.nbt = list;
        refreshList();
        return this;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        this.refreshList();
    }

    private void refreshList() {
        this.resetCanvas();
        if (this.nbt == null) {
            return;
        }

        int preSX = getScrollX();
        int preSY = getScrollY();
        int width = getTransform().getWidth();
        int lw = (int) (width / 3F);
        int rw = width - lw;

        if (nbt.getId() == 10) {
            NBTTagCompound tag = (NBTTagCompound) nbt;
            List<String> sortedKeys = NbtCompat.sortedKeys(tag);
            int i = 0;

            for (String k : sortedKeys) {
                NBTBase entry = tag.getTag(k);
                if (entry == null) {
                    continue;
                }

                PanelTextBox name = new PanelTextBox(new GuiRectangle(0, i * 16 + 4, lw - 8, 12, 0), k).setAlignment(2);
                name.setColor(PresetColor.TEXT_MAIN.getColor());
                this.addPanel(name);

                addEntryRow(entry, tag, null, k, i, lw, rw, width);
                addInsertButton(width - 32, i * 16, k);
                addDeleteButton(width - 16, i * 16, k);
                i++;
            }

            this.addPanel(new PanelGeneric(new GuiRectangle(0, i * 16, width - 32, 16, 0), null));
            addInsertButton(width - 32, i * 16, "");
        } else if (nbt.getId() == 9) {
            NBTTagList list = (NBTTagList) nbt;
            List<NBTBase> tagList = NbtCompat.elements(list);
            int i = 0;

            for (; i < tagList.size(); i++) {
                NBTBase entry = tagList.get(i);
                PanelTextBox name = new PanelTextBox(new GuiRectangle(0, i * 16 + 4, lw - 8, 16, 0), "#" + i)
                    .setAlignment(2);
                name.setColor(PresetColor.TEXT_MAIN.getColor());
                this.addPanel(name);

                addEntryRow(entry, null, list, i, i, lw, rw, width);
                addInsertButton(width - 32, i * 16, i);
                addDeleteButton(width - 16, i * 16, i);
            }

            this.addPanel(new PanelGeneric(new GuiRectangle(0, i * 16, width - 32, 16, 0), null));
            addInsertButton(width - 32, i * 16, i);
        }

        this.setScrollX(preSX);
        this.setScrollY(preSY);
    }

    private <K> void addEntryRow(NBTBase entry, NBTTagCompound compound, NBTTagList list, K key,
        int row, int lw, int rw, int width) {
        int y = row * 16;
        byte id = entry.getId();

        if (id == 10) {
            NBTTagCompound sub = (NBTTagCompound) entry;
            this.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(lw, y, rw - 48, 16, 0),
                btnEdit,
                getButtonTitle(sub),
                key));
            this.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(width - 48, y, 16, 16, 0),
                btnAdv,
                "...",
                key));
        } else if (id == 9) {
            this.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(lw, y, rw - 32, 16, 0),
                btnEdit,
                "List...",
                key));
        } else if (id == 8) {
            String value = ((NBTTagString) entry).data;
            PanelTextField<String> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw - 48, 16, 0),
                value == null ? "" : value,
                FieldFilterString.INSTANCE);
            text.setCallback(compound != null
                ? new CallbackNBTTagString(compound, (String) key)
                : new CallbackNBTTagString(list, (Integer) key))
                .setMaxLength(Integer.MAX_VALUE);
            this.addPanel(text);

            this.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(width - 48, y, 16, 16, 0),
                btnEdit,
                "Aa",
                key));
        } else if (id == 1) {
            byte byteVal = ((NBTTagByte) entry).data;
            PanelTextField<Byte> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw / 2, 16, 0),
                Byte.toString(byteVal),
                FieldFilterNumber.BYTE);
            PanelButtonStorage<K> btn = new PanelButtonStorage<>(
                new GuiRectangle(lw + rw / 2, y, (int) Math.ceil(rw / 2F) - 32, 16, 0),
                btnEdit,
                byteVal > 0 ? "true" : "false",
                key);
            this.addPanel(text);
            this.addPanel(btn);

            CallbackNBTPrimitive<Byte> primitiveCb = compound != null
                ? new CallbackNBTPrimitive<>(compound, (String) key, Byte.class)
                : new CallbackNBTPrimitive<>(list, (Integer) key, Byte.class);
            text.setMaxLength(Integer.MAX_VALUE)
                .setCallback(new CallbackMulti<>(
                    primitiveCb,
                    value -> btn.setText(value != null && value > 0 ? "true" : "false")));
            btn.setCallback(k -> {
                boolean flag;
                if (compound != null) {
                    String sk = (String) k;
                    flag = compound.getByte(sk) > 0;
                    compound.setByte(sk, flag ? (byte) 0 : (byte) 1);
                } else {
                    int idx = (Integer) k;
                    NBTBase live = list.tagAt(idx);
                    flag = live instanceof NBTTagByte b && b.data > 0;
                    NbtCompat.setTagAt(list, idx, new NBTTagByte("", flag ? (byte) 0 : (byte) 1));
                }
                text.setText(flag ? "0" : "1");
                btn.setText(flag ? "false" : "true");
            });
        } else if (id == 2) {
            PanelTextField<Short> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw - 32, 16, 0),
                Short.toString(((NBTTagShort) entry).data),
                FieldFilterNumber.SHORT);
            text.setCallback(compound != null
                ? new CallbackNBTPrimitive<>(compound, (String) key, Short.class)
                : new CallbackNBTPrimitive<>(list, (Integer) key, Short.class))
                .setMaxLength(Integer.MAX_VALUE);
            this.addPanel(text);
        } else if (id == 3) {
            PanelTextField<Integer> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw - 32, 16, 0),
                Integer.toString(((NBTTagInt) entry).data),
                FieldFilterNumber.INT);
            text.setCallback(compound != null
                ? new CallbackNBTPrimitive<>(compound, (String) key, Integer.class)
                : new CallbackNBTPrimitive<>(list, (Integer) key, Integer.class))
                .setMaxLength(Integer.MAX_VALUE);
            this.addPanel(text);
        } else if (id == 4) {
            PanelTextField<Long> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw - 32, 16, 0),
                Long.toString(((NBTTagLong) entry).data),
                FieldFilterNumber.LONG);
            text.setCallback(compound != null
                ? new CallbackNBTPrimitive<>(compound, (String) key, Long.class)
                : new CallbackNBTPrimitive<>(list, (Integer) key, Long.class))
                .setMaxLength(Integer.MAX_VALUE);
            this.addPanel(text);
        } else if (id == 5) {
            PanelTextField<Float> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw - 32, 16, 0),
                Float.toString(((NBTTagFloat) entry).data),
                FieldFilterNumber.FLOAT);
            text.setCallback(compound != null
                ? new CallbackNBTPrimitive<>(compound, (String) key, Float.class)
                : new CallbackNBTPrimitive<>(list, (Integer) key, Float.class))
                .setMaxLength(Integer.MAX_VALUE);
            this.addPanel(text);
        } else if (id == 6) {
            PanelTextField<Double> text = new PanelTextField<>(
                new GuiRectangle(lw, y, rw - 32, 16, 0),
                Double.toString(((NBTTagDouble) entry).data),
                FieldFilterNumber.DOUBLE);
            text.setCallback(compound != null
                ? new CallbackNBTPrimitive<>(compound, (String) key, Double.class)
                : new CallbackNBTPrimitive<>(list, (Integer) key, Double.class))
                .setMaxLength(Integer.MAX_VALUE);
            this.addPanel(text);
        } else {
            PanelTextBox err = new PanelTextBox(
                new GuiRectangle(lw, y + 4, rw - 48, 12, 0),
                entry.getClass().getSimpleName() + " Not Supported Yet")
                .setAlignment(1);
            err.setColor(PresetColor.TEXT_MAIN.getColor());
            this.addPanel(err);
        }
    }

    private <K> void addInsertButton(int x, int y, K key) {
        PanelButtonStorage<K> btnI = new PanelButtonStorage<>(
            new GuiRectangle(x, y, 16, 16, 0),
            btnInsert,
            "+",
            key);
        btnI.setTextHighlight(
            new GuiColorStatic(128, 128, 128, 255),
            new GuiColorStatic(0, 255, 0, 255),
            new GuiColorStatic(0, 255, 0, 255));
        this.addPanel(btnI);
    }

    private <K> void addDeleteButton(int x, int y, K key) {
        PanelButtonStorage<K> btnD = new PanelButtonStorage<>(
            new GuiRectangle(x, y, 16, 16, 0),
            btnDelete,
            "x",
            key);
        btnD.setTextHighlight(
            new GuiColorStatic(128, 128, 128, 255),
            new GuiColorStatic(255, 0, 0, 255),
            new GuiColorStatic(255, 0, 0, 255));
        this.addPanel(btnD);
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    @SuppressWarnings("unchecked")
    private void onButtonPress(PEventButton event) {
        if (nbt == null) {
            return;
        }
        IPanelButton btn = event.getButton();
        if (!(btn instanceof PanelButtonStorage<?> storage)) {
            return;
        }
        int id = btn.getButtonID();
        if (id != btnEdit && id != btnAdv && id != btnInsert && id != btnDelete) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen currentScreen = mc == null ? null : mc.currentScreen;
        NBTBase entry;

        if (nbt.getId() == 10) {
            if (!(storage.getStoredValue() instanceof String key)) {
                return;
            }
            entry = ((NBTTagCompound) nbt).getTag(key);
            handleAction(id, currentScreen, entry, key, -1);
        } else if (nbt.getId() == 9) {
            if (!(storage.getStoredValue() instanceof Integer idx)) {
                return;
            }
            NBTTagList list = (NBTTagList) nbt;
            entry = (idx < 0 || idx >= list.tagCount()) ? null : list.tagAt(idx);
            handleAction(id, currentScreen, entry, null, idx);
        }
    }

    private void handleAction(int id, GuiScreen currentScreen, NBTBase entry, String sKey, int iKey) {
        if (id == btnEdit && entry != null) {
            if (entry.getId() == 10) {
                NBTTagCompound tag = (NBTTagCompound) entry;
                if (NbtEditorHelpers.isItemCompound(tag)) {
                    GuiScreenCanvas.openScreen(new GuiItemSelection(currentScreen, tag, new NbtItemCallback(tag)));
                } else if (NbtEditorHelpers.isEntityCompound(tag)) {
                    GuiScreenCanvas.openScreen(new GuiEntitySelection(currentScreen, tag, new NbtEntityCallback(tag)));
                } else {
                    GuiScreenCanvas.openScreen(new GuiNbtEditor(currentScreen, tag, null));
                }
            } else if (entry.getId() == 9) {
                GuiScreenCanvas.openScreen(new GuiNbtEditor(currentScreen, (NBTTagList) entry, null));
            } else if (entry.getId() == 8) {
                String currentText = ((NBTTagString) entry).data;
                if (nbt.getId() == 10) {
                    GuiScreenCanvas.openScreen(new GuiTextEditor(
                        currentScreen,
                        currentText,
                        new CallbackNBTTagString((NBTTagCompound) nbt, sKey)));
                } else {
                    GuiScreenCanvas.openScreen(new GuiTextEditor(
                        currentScreen,
                        currentText,
                        new CallbackNBTTagString((NBTTagList) nbt, iKey)));
                }
            }
            // Arrays and unsupported tag types remain safely read-only.
        } else if (id == btnAdv && entry != null) {
            if (entry.getId() == 10) {
                GuiScreenCanvas.openScreen(new GuiNbtType(currentScreen, (NBTTagCompound) entry));
            } else if (entry.getId() == 9) {
                GuiScreenCanvas.openScreen(new GuiNbtEditor(currentScreen, (NBTTagList) entry, null));
            }
        } else if (id == btnInsert) {
            if (nbt.getId() == 10) {
                GuiScreenCanvas.openScreen(new GuiNbtAdd(currentScreen, (NBTTagCompound) nbt));
            } else if (nbt.getId() == 9) {
                NBTTagList list = (NBTTagList) nbt;
                if (Keyboard.isCreated()
                    && (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT))
                    && (list.tagCount() == 0 || list.tagAt(0).getId() == 10)) {
                    NbtEditorHelpers.insertListTagAt(list, iKey, NbtEditorHelpers.createDefaultItemNbt());
                    refreshList();
                    return;
                }
                GuiScreenCanvas.openScreen(new GuiNbtAdd(currentScreen, list, iKey));
            }
        } else if (id == btnDelete && entry != null) {
            if (nbt.getId() == 10) {
                ((NBTTagCompound) nbt).removeTag(sKey);
                refreshList();
            } else if (nbt.getId() == 9) {
                NbtEditorHelpers.removeListTagAt((NBTTagList) nbt, iKey);
                refreshList();
            }
        }
    }

    private String getButtonTitle(NBTTagCompound tag) {
        if (NbtEditorHelpers.isItemCompound(tag)) {
            BigItemStack stack = NbtEditorHelpers.nbtToItemStack(tag);
            String label = stack == null || stack.getBaseStack() == null
                ? "NULL"
                : stack.getBaseStack().getDisplayName();
            return QuestTranslation.translate("betterquesting.btn.item") + ": " + label;
        }
        if (NbtEditorHelpers.isEntityCompound(tag)) {
            Entity entity = NbtEditorHelpers.nbtToEntity(tag);
            String label = entity != null ? entity.getTranslatedEntityName() : tag.getString("id");
            return QuestTranslation.translate("betterquesting.btn.entity") + ": " + label;
        }
        return "Object...";
    }
}
