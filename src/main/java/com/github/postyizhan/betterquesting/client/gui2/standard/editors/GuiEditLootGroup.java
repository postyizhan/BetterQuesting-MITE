package com.github.postyizhan.betterquesting.client.gui2.standard.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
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
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.platform.fml.client.EditorLootClientWiring;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.text.DecimalFormat;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Loot group editor ported from upstream {@code bq_standard.client.gui.editors.GuiEditLootGroup}.
 */
public class GuiEditLootGroup extends GuiScreenCanvas
    implements IVolatileScreen, INeedsRefresh, IPEventListener {
    private static final int BTN_DONE = 0;
    private static final int BTN_NEW = 1;
    private static final int BTN_DROPS = 2;
    private static final int BTN_DELETE = 3;
    private static final int BTN_SELECT = 4;

    private final Supplier<LootRegistry> registrySupplier;
    private final Runnable sendChangesCallback;
    private final boolean liveMode;
    private boolean syncRequested;

    private LootGroup selGroup;
    private int selectedID = -1;
    private boolean hasOrigGroup;
    private String origGroupName;
    private int origGroupWeight;

    private CanvasScrolling lootList;
    private PanelTextField<String> fieldName;
    private PanelTextField<Integer> fieldWeight;
    private PanelTextBox textWeight;

    private final DecimalFormat numFormat = new DecimalFormat("0.##");

    public GuiEditLootGroup(GuiScreen parent) {
        super(parent);
        this.registrySupplier = EditorLootClientWiring::currentRegistry;
        this.sendChangesCallback = () -> EditorLootClientWiring.sendImport(registrySupplier.get());
        this.liveMode = true;
        this.setVolatile(true);
    }

    public GuiEditLootGroup(GuiScreen parent, LootRegistry registry, @Nullable Runnable sendChanges) {
        super(parent);
        LootRegistry target = registry != null ? registry : new LootRegistry();
        this.registrySupplier = () -> target;
        this.sendChangesCallback = sendChanges != null ? sendChanges : () -> { };
        this.liveMode = false;
        this.setVolatile(true);
    }

    public LootRegistry getRegistry() {
        LootRegistry registry = registrySupplier.get();
        return registry != null ? registry : new LootRegistry();
    }

    public int getSelectedID() {
        return selectedID;
    }

    @Nullable
    public LootGroup getSelectedGroup() {
        return selGroup;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }
        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        if (liveMode && !syncRequested) {
            syncRequested = true;
            EditorLootClientWiring.requestSync();
        }
        if (selectedID >= 0) {
            LootGroup previous = selGroup;
            selGroup = getRegistry().getValue(selectedID);
            if (selGroup == null) {
                selectedID = -1;
                clearGroupBaseline();
            } else if (selGroup != previous) {
                captureGroupBaseline();
            }
        } else {
            selGroup = null;
            clearGroupBaseline();
        }

        CanvasTextured cvBackground = new CanvasTextured(new GuiTransform(), PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(16, 16, 16, -32), 0),
            QuestTranslation.translate("bq_standard.title.edit_loot_groups"))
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

        fieldName = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            selGroup != null ? selGroup.name : "",
            FieldFilterString.INSTANCE);
        fieldName.setCallback(value -> {
            if (selGroup == null) {
                return;
            }
            selGroup.name = value == null ? "" : value;
            refreshGroups();
        });
        cvRight.addPanel(fieldName);

        cvRight.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 36, 0, -48), 0),
            QuestTranslation.translate("bq_standard.gui.weight"))
            .setColor(PresetColor.TEXT_MAIN.getColor()));

        fieldWeight = new PanelTextField<>(
            new GuiTransform(new GuiAnchor(0F, 0F, 0.5F, 0F), new GuiPadding(0, 48, 0, -64), 0),
            Integer.toString(selGroup != null ? Math.max(1, selGroup.weight) : 1),
            FieldFilterNumber.INT);
        fieldWeight.setCallback(value -> {
            if (selGroup == null) {
                return;
            }
            int raw = value == null ? 1 : value;
            int clamped = Math.max(1, raw);
            if (clamped != raw) {
                fieldWeight.setText(Integer.toString(clamped));
            }
            selGroup.weight = clamped;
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
        refreshGroups();
    }

    @Override
    public void refreshGui() {
        LootRegistry registry = getRegistry();
        if (selectedID >= 0) {
            LootGroup previous = selGroup;
            selGroup = registry.getValue(selectedID);
            if (selGroup == null) {
                selectedID = -1;
                clearGroupBaseline();
            } else if (selGroup != previous) {
                captureGroupBaseline();
            }
        }
        updateSelectionFields();
        refreshGroups();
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
            case BTN_NEW -> createNewGroup();
            case BTN_DROPS -> {
                if (selGroup != null && selectedID >= 0) {
                    sendChanges();
                    GuiEditLootEntry child = liveMode
                        ? new GuiEditLootEntry(this, selGroup)
                        : new GuiEditLootEntry(this, getRegistry(), selectedID, sendChangesCallback);
                    openScreen(child);
                }
            }
            case BTN_DELETE -> {
                if (buttonEvent.getButton() instanceof PanelButtonStorage<?> storage
                    && storage.getStoredValue() instanceof DBEntry<?> entry) {
                    deleteGroup(entry.getID());
                }
            }
            case BTN_SELECT -> {
                if (buttonEvent.getButton() instanceof PanelButtonStorage<?> storage
                    && storage.getStoredValue() instanceof DBEntry<?> entry) {
                    selectGroup(entry.getID());
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected void onConfirmedDiscard() {
        if (selGroup != null && hasOrigGroup) {
            selGroup.name = origGroupName;
            selGroup.weight = origGroupWeight;
        }
        selectedID = -1;
        selGroup = null;
        clearGroupBaseline();
    }

    public int createNewGroup() {
        LootRegistry registry = getRegistry();
        int nextId = registry.nextID();
        LootGroup group = new LootGroup();
        registry.add(nextId, group);
        refreshGroups();
        updateWeightText();
        sendChanges();
        return nextId;
    }

    public boolean deleteGroup(int groupId) {
        LootRegistry registry = getRegistry();
        boolean removed = registry.removeID(groupId);
        if (removed) {
            if (selectedID == groupId) {
                selectedID = -1;
                selGroup = null;
                clearGroupBaseline();
                updateSelectionFields();
            } else {
                updateWeightText();
            }
            refreshGroups();
            sendChanges();
        }
        return removed;
    }

    public void selectGroup(int groupId) {
        if (selGroup != null) {
            sendChanges();
        }
        LootRegistry registry = getRegistry();
        LootGroup group = registry.getValue(groupId);
        if (group == null) {
            selectedID = -1;
            selGroup = null;
            clearGroupBaseline();
        } else {
            selectedID = groupId;
            selGroup = group;
            captureGroupBaseline();
        }
        updateSelectionFields();
    }

    public void sendChanges() {
        sendChangesCallback.run();
        captureGroupBaseline();
    }

    private void captureGroupBaseline() {
        if (selGroup != null) {
            hasOrigGroup = true;
            origGroupName = selGroup.name;
            origGroupWeight = selGroup.weight;
        } else {
            clearGroupBaseline();
        }
    }

    private void clearGroupBaseline() {
        hasOrigGroup = false;
        origGroupName = null;
        origGroupWeight = 1;
    }

    public PanelTextField<String> getNameField() {
        return fieldName;
    }

    public PanelTextField<Integer> getWeightField() {
        return fieldWeight;
    }

    public PanelTextBox getWeightText() {
        return textWeight;
    }

    private void updateSelectionFields() {
        if (fieldName != null) {
            fieldName.setText(selGroup != null && selGroup.name != null ? selGroup.name : "");
        }
        if (fieldWeight != null) {
            fieldWeight.setText(Integer.toString(selGroup != null ? Math.max(1, selGroup.weight) : 1));
        }
        updateWeightText();
    }

    private void updateWeightText() {
        if (textWeight == null) {
            return;
        }
        if (selGroup == null) {
            textWeight.setText("/1 (100%)");
            return;
        }
        int totalWeight = Math.max(1, getRegistry().getTotalWeight());
        float chance = selGroup.weight / (float) totalWeight * 100F;
        textWeight.setText("/" + totalWeight + " (" + numFormat.format(chance) + "%)");
    }

    private void refreshGroups() {
        if (lootList == null) {
            return;
        }
        lootList.resetCanvas();
        int lWidth = Math.max(16, lootList.getTransform().getWidth());
        List<DBEntry<LootGroup>> groups = getRegistry().getEntries();
        for (int i = 0; i < groups.size(); i++) {
            DBEntry<LootGroup> entry = groups.get(i);
            lootList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, 16, 16, 0),
                BTN_DELETE,
                "",
                entry)
                .setIcon(PresetIcon.ICON_TRASH.getTexture()));
            lootList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(16, i * 16, lWidth - 16, 16, 0),
                BTN_SELECT,
                entry.getValue().name == null ? "" : entry.getValue().name,
                entry));
        }
        lootList.refreshScrollBounds();
    }
}
