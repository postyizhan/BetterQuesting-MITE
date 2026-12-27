package com.github.postyizhan.betterquesting.client.gui2.standard.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterNumber;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.platform.fml.client.EditorLootClientWiring;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.text.DecimalFormat;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.lwjgl.input.Keyboard;

/**
 * Loot entry editor ported from upstream {@code bq_standard.client.gui.editors.GuiEditLootEntry}.
 */
public class GuiEditLootEntry extends GuiScreenCanvas
    implements IVolatileScreen, INeedsRefresh, IPEventListener {
    private static final int BTN_DONE = 0;
    private static final int BTN_NEW = 1;
    private static final int BTN_DROPS = 2;
    private static final int BTN_DELETE = 3;
    private static final int BTN_SELECT = 4;

    private final Supplier<LootRegistry> registrySupplier;
    private final Runnable sendChangesCallback;
    private final int groupID;
    private LootGroup lootGroup;

    private LootEntry selEntry;
    private int selectedID = -1;
    private boolean hasOrigEntry;
    private int origEntryWeight;

    private CanvasScrolling lootList;
    private PanelTextBox fieldName;
    private PanelTextField<Integer> fieldWeight;
    private PanelTextBox textWeight;

    private final DecimalFormat numFormat = new DecimalFormat("0.##");

    public GuiEditLootEntry(GuiScreen parent, LootGroup group) {
        super(parent);
        this.registrySupplier = EditorLootClientWiring::currentRegistry;
        this.sendChangesCallback = () -> EditorLootClientWiring.sendImport(registrySupplier.get());
        this.lootGroup = group;
        this.groupID = EditorLootClientWiring.currentRegistry().getID(group);
        this.setVolatile(true);
    }

    public GuiEditLootEntry(GuiScreen parent, LootRegistry registry, int groupId, @Nullable Runnable sendChanges) {
        super(parent);
        LootRegistry target = registry != null ? registry : new LootRegistry();
        this.registrySupplier = () -> target;
        this.sendChangesCallback = sendChanges != null ? sendChanges : () -> { };
        this.groupID = groupId;
        this.lootGroup = target.getValue(groupId);
        this.setVolatile(true);
    }

    public LootRegistry getRegistry() {
        LootRegistry registry = registrySupplier.get();
        return registry != null ? registry : new LootRegistry();
    }

    @Nullable
    public LootGroup getLootGroup() {
        return lootGroup;
    }

    public int getSelectedID() {
        return selectedID;
    }

    @Nullable
    public LootEntry getSelectedEntry() {
        return selEntry;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }
        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        lootGroup = groupID >= 0 ? getRegistry().getValue(groupID) : null;
        if (lootGroup == null) {
            selectedID = -1;
            selEntry = null;
            clearEntryBaseline();
            openScreen(this.parent);
            return;
        }
        if (selectedID >= 0) {
            LootEntry previous = selEntry;
            selEntry = lootGroup.getValue(selectedID);
            if (selEntry == null) {
                selectedID = -1;
                clearEntryBaseline();
            } else if (selEntry != previous) {
                captureEntryBaseline();
            }
        } else {
            selEntry = null;
            clearEntryBaseline();
        }

        CanvasTextured cvBackground = new CanvasTextured(new GuiTransform(), PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(16, 16, 16, -32), 0),
            QuestTranslation.translate("bq_standard.title.edit_loot_entries"))
            .setAlignment(1)
            .setColor(PresetColor.TEXT_HEADER.getColor()));

        // === LEFT SIDE ===
        CanvasEmpty cvLeft = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 8, 24), 0));
        cvBackground.addPanel(cvLeft);

        lootList = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 8, 24), 0));
        cvLeft.addPanel(lootList);

        PanelVScrollBar scList = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 0, 0, 24), 0));
        cvLeft.addPanel(scList);
        lootList.setScrollDriverY(scList);

        cvLeft.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_EDGE, new GuiPadding(0, -16, 0, 0), 0),
            BTN_NEW,
            QuestTranslation.translate("betterquesting.btn.new")));

        // === RIGHT SIDE ===
        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 24), 0));
        cvBackground.addPanel(cvRight);

        cvRight.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 4, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.name"))
            .setColor(PresetColor.TEXT_MAIN.getColor()));

        fieldName = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            selEntry != null ? "#" + selectedID : "#--")
            .setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(fieldName);

        cvRight.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 36, 0, -48), 0),
            QuestTranslation.translate("bq_standard.gui.weight"))
            .setColor(PresetColor.TEXT_MAIN.getColor()));

        fieldWeight = new PanelTextField<>(
            new GuiTransform(new GuiAnchor(0F, 0F, 0.5F, 0F), new GuiPadding(0, 48, 0, -64), 0),
            Integer.toString(selEntry != null ? Math.max(1, selEntry.weight) : 1),
            FieldFilterNumber.INT);
        fieldWeight.setCallback(value -> {
            if (selEntry == null) {
                return;
            }
            int raw = value == null ? 1 : value;
            int clamped = Math.max(1, raw);
            if (clamped != raw) {
                fieldWeight.setText(Integer.toString(clamped));
            }
            selEntry.weight = clamped;
            updateWeightText();
        });
        cvRight.addPanel(fieldWeight);

        textWeight = new PanelTextBox(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(4, 52, 0, -64), 0),
            "/1 (100%)")
            .setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(textWeight);

        cvRight.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_EDGE, new GuiPadding(0, -16, 0, 0), 0),
            BTN_DROPS,
            QuestTranslation.translate("bq_standard.btn.add_remove_drops")));

        // === MISC ===
        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            BTN_DONE,
            QuestTranslation.translate("gui.done")));

        // === DIVIDERS ===
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -24, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0,
            le0,
            PresetLine.GUI_DIVIDER.getLine(),
            1,
            PresetColor.GUI_DIVIDER.getColor(),
            1));

        updateSelectionFields();
        refreshEntries();
    }

    @Override
    public void refreshGui() {
        lootGroup = getRegistry().getValue(groupID);
        if (lootGroup == null) {
            openScreen(this.parent);
            return;
        }
        if (selectedID >= 0) {
            LootEntry previous = selEntry;
            selEntry = lootGroup.getValue(selectedID);
            if (selEntry == null) {
                selectedID = -1;
                clearEntryBaseline();
            } else if (selEntry != previous) {
                captureEntryBaseline();
            }
        }
        updateSelectionFields();
        refreshEntries();
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (!(event instanceof PEventButton buttonEvent)) {
            return;
        }
        int id = buttonEvent.getButton().getButtonID();
        switch (id) {
            case BTN_DONE -> {
                sendChanges();
                openScreen(this.parent);
            }
            case BTN_NEW -> createNewEntry();
            case BTN_DROPS -> openItemsEditor();
            case BTN_DELETE -> {
                if (buttonEvent.getButton() instanceof PanelButtonStorage<?> storage
                    && storage.getStoredValue() instanceof DBEntry<?> entry) {
                    deleteEntry(entry.getID());
                }
            }
            case BTN_SELECT -> {
                if (buttonEvent.getButton() instanceof PanelButtonStorage<?> storage
                    && storage.getStoredValue() instanceof DBEntry<?> entry) {
                    selectEntry(entry.getID());
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected void onConfirmedDiscard() {
        if (selEntry != null && hasOrigEntry) {
            selEntry.weight = origEntryWeight;
        }
        selectedID = -1;
        selEntry = null;
        clearEntryBaseline();
    }

    public int createNewEntry() {
        if (lootGroup == null) {
            return -1;
        }
        int nextId = lootGroup.nextID();
        lootGroup.add(nextId, new LootEntry());
        refreshEntries();
        updateWeightText();
        sendChanges();
        return nextId;
    }

    public boolean deleteEntry(int entryId) {
        if (lootGroup == null) {
            return false;
        }
        boolean removed = lootGroup.removeID(entryId);
        if (removed) {
            if (selectedID == entryId) {
                selectedID = -1;
                selEntry = null;
                clearEntryBaseline();
                updateSelectionFields();
            } else {
                updateWeightText();
            }
            refreshEntries();
            sendChanges();
        }
        return removed;
    }

    public void selectEntry(int entryId) {
        if (selEntry != null) {
            sendChanges();
        }
        if (lootGroup == null) {
            selectedID = -1;
            selEntry = null;
            clearEntryBaseline();
        } else {
            LootEntry entry = lootGroup.getValue(entryId);
            if (entry == null) {
                selectedID = -1;
                selEntry = null;
                clearEntryBaseline();
            } else {
                selectedID = entryId;
                selEntry = entry;
                captureEntryBaseline();
            }
        }
        updateSelectionFields();
    }

    public boolean applyItemsTag(int entryId, NBTTagList items) {
        if (items == null) {
            return false;
        }
        LootGroup group = getRegistry().getValue(groupID);
        LootEntry entry = group == null ? null : group.getValue(entryId);
        if (entry == null) {
            return false;
        }
        NBTTagCompound eTag = entry.writeToNBT(new NBTTagCompound());
        eTag.setTag("items", items.copy());
        entry.readFromNBT(eTag);
        this.lootGroup = group;
        if (this.selectedID == entryId) {
            this.selEntry = entry;
        }
        sendChanges();
        return true;
    }

    private void openItemsEditor() {
        if (selEntry == null) {
            return;
        }
        final int targetEntryId = selectedID;
        final NBTTagCompound eTag = selEntry.writeToNBT(new NBTTagCompound());
        final NBTTagList itemsList = NbtCompat.getListOrEmpty(eTag, "items");
        GuiScreen nbtEditor = ThemeRegistry.INSTANCE.getGui(
            PresetGUIs.EDIT_NBT,
            new GArgsNBT<>(this, itemsList, value -> {
                LootGroup group = getRegistry().getValue(groupID);
                LootEntry entry = group == null ? null : group.getValue(targetEntryId);
                if (entry != null) {
                    if (value instanceof NBTTagList updatedList) {
                        eTag.setTag("items", updatedList.copy());
                    }
                    entry.readFromNBT(eTag);
                    this.lootGroup = group;
                    if (this.selectedID == targetEntryId) {
                        this.selEntry = entry;
                    }
                    sendChanges();
                }
            }, null));
        if (nbtEditor != null) {
            openScreen(nbtEditor);
        }
    }

    public void sendChanges() {
        sendChangesCallback.run();
        captureEntryBaseline();
    }

    private void captureEntryBaseline() {
        if (selEntry != null) {
            hasOrigEntry = true;
            origEntryWeight = selEntry.weight;
        } else {
            clearEntryBaseline();
        }
    }

    private void clearEntryBaseline() {
        hasOrigEntry = false;
        origEntryWeight = 1;
    }

    public PanelTextField<Integer> getWeightField() {
        return fieldWeight;
    }

    public PanelTextBox getWeightText() {
        return textWeight;
    }

    private void updateSelectionFields() {
        if (fieldName != null) {
            fieldName.setText(selEntry != null ? "#" + selectedID : "#--");
        }
        if (fieldWeight != null) {
            fieldWeight.setText(Integer.toString(selEntry != null ? Math.max(1, selEntry.weight) : 1));
        }
        updateWeightText();
    }

    private void updateWeightText() {
        if (textWeight == null) {
            return;
        }
        if (selEntry == null || lootGroup == null) {
            textWeight.setText("/1 (100%)");
            return;
        }
        int totalWeight = Math.max(1, lootGroup.getTotalWeight());
        float chance = selEntry.weight / (float) totalWeight * 100F;
        textWeight.setText("/" + totalWeight + " (" + numFormat.format(chance) + "%)");
    }

    private void refreshEntries() {
        if (lootList == null || lootGroup == null) {
            return;
        }
        lootList.resetCanvas();
        int lWidth = Math.max(16, lootList.getTransform().getWidth());
        List<DBEntry<LootEntry>> entries = lootGroup.getEntries();
        for (int i = 0; i < entries.size(); i++) {
            DBEntry<LootEntry> entry = entries.get(i);
            lootList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, 16, 16, 0),
                BTN_DELETE,
                "",
                entry)
                .setIcon(PresetIcon.ICON_TRASH.getTexture()));
            lootList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(16, i * 16, lWidth - 16, 16, 0),
                BTN_SELECT,
                "#" + entry.getID(),
                entry));
        }
        lootList.refreshScrollBounds();
    }
}
