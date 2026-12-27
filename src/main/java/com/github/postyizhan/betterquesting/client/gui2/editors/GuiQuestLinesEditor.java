package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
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
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.GuiDesigner;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Chapter list & metadata editor ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiQuestLinesEditor} (lines 1-406).
 *
 * <p>Fixes two upstream defects:
 * <ul>
 *   <li>Cycling {@code btnVis} immediately dispatches {@link QuestViewContext#editChapter}.</li>
 *   <li>{@code btnDesign} is placed below {@code btnManage} instead of overlapping {@code btnVis}.</li>
 * </ul>
 */
public class GuiQuestLinesEditor extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, INeedsRefresh {
    private final QuestViewContext viewContext;

    private CanvasScrolling lineList;
    private PanelTextField<String> tfName;
    private PanelTextField<String> tfDesc;

    private PanelButton btnDesign;
    private PanelButton btnVis;
    private PanelButton btnIcon;
    private PanelButton btnManage;
    private PanelButton btnTextEditor;

    private IQuestLine selected;
    private UUID selID = null;
    private boolean suppressNextSync;
    private boolean discarding = false;

    public GuiQuestLinesEditor(GuiScreen parent) {
        this(parent, QuestViewContext.live());
    }

    public GuiQuestLinesEditor(GuiScreen parent, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Nullable
    private IQuestLine findLineById(@Nullable UUID id) {
        if (id == null) return null;
        for (Map.Entry<UUID, IQuestLine> entry : viewContext.questLines()) {
            if (id.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private int findOrderIndex(@Nullable UUID id) {
        if (id == null) return -1;
        List<Map.Entry<UUID, IQuestLine>> entries = viewContext.questLines();
        for (int i = 0; i < entries.size(); i++) {
            if (id.equals(entries.get(i).getKey())) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void refreshGui() {
        suppressNextSync = false;
        syncSelectedState();
        reloadList();
    }

    private void syncSelectedState() {
        if (selID == null) {
            selected = null;
            updateDetailButtons(false);
            return;
        }
        if (!suppressNextSync || selected == null) {
            selected = findLineById(selID);
        }
        if (selected == null) {
            selID = null;
            suppressNextSync = false;
            updateDetailButtons(false);
            if (tfName != null) tfName.setText("");
            if (tfDesc != null) tfDesc.setText("");
        } else {
            updateDetailButtons(true);
            if (btnVis != null) {
                btnVis.setText(visibilityLabel(selected));
            }
            if (tfName != null && !tfName.isFocused()) {
                tfName.setText(selected.getUnlocalisedName());
            }
            if (tfDesc != null && !tfDesc.isFocused()) {
                tfDesc.setText(selected.getUnlocalisedDescription());
            }
        }
    }

    private void updateDetailButtons(boolean active) {
        if (btnDesign != null) btnDesign.setActive(active);
        if (btnIcon != null) btnIcon.setActive(active);
        if (btnVis != null) btnVis.setActive(active);
        if (btnManage != null) btnManage.setActive(active);
        if (btnTextEditor != null) btnTextEditor.setActive(active);
        if (tfName != null) tfName.setActive(active);
        if (tfDesc != null) tfDesc.setActive(active);
    }

    private static String visibilityLabel(@Nullable IQuestLine line) {
        EnumQuestVisibility vis = line == null ? EnumQuestVisibility.NORMAL : line.getProperty(NativeProps.VISIBILITY);
        if (vis == null) vis = EnumQuestVisibility.NORMAL;
        return QuestTranslation.translate("betterquesting.btn.show") + ": " + vis;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        discarding = false;

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.edit_line1")
        ).setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        // Left side
        lineList = new CanvasScrolling(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 16, 48), 0));
        cvBackground.addPanel(lineList);

        PanelVScrollBar scList = new PanelVScrollBar(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(-16, 32, 8, 48), 0));
        cvBackground.addPanel(scList);
        lineList.setScrollDriverY(scList);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(0F, 1F, 0.25F, 1F), new GuiPadding(16, -40, 0, 24), 0),
            1,
            QuestTranslation.translate("betterquesting.btn.new")));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(0.25F, 1F, 0.5F, 1F), new GuiPadding(0, -40, 16, 24), 0),
            2,
            QuestTranslation.translate("betterquesting.btn.import")));

        // Right side
        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 24), 0));
        cvBackground.addPanel(cvRight);

        PanelTextBox txtName = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 4, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.name"));
        txtName.setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(txtName);

        tfName = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            "",
            FieldFilterString.INSTANCE);
        tfName.setMaxLength(Integer.MAX_VALUE);
        cvRight.addPanel(tfName);

        PanelTextBox txtDesc = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 36, 0, -48), 0),
            QuestTranslation.translate("betterquesting.gui.description"));
        txtDesc.setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(txtDesc);

        tfDesc = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 48, 16, -64), 0),
            "",
            FieldFilterString.INSTANCE);
        tfDesc.setMaxLength(Integer.MAX_VALUE);
        cvRight.addPanel(tfDesc);

        btnIcon = new PanelButton(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 80, 0, -96), 0),
            -1,
            QuestTranslation.translate("betterquesting.btn.icon"));
        btnIcon.setClickAction(b -> openIconEditor());
        btnIcon.setActive(selected != null);
        cvRight.addPanel(btnIcon);

        btnVis = new PanelButton(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 96, 0, -112), 0),
            9,
            visibilityLabel(selected));
        btnVis.setClickAction(b -> cycleVisibility());
        btnVis.setActive(selected != null);
        cvRight.addPanel(btnVis);

        btnManage = new PanelButton(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 112, 0, -128), 0),
            3,
            QuestTranslation.translate("betterquesting.btn.add_remove_quests"));
        btnManage.setActive(selected != null);
        cvRight.addPanel(btnManage);

        btnDesign = new PanelButton(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 128, 0, -144), 0),
            4,
            QuestTranslation.translate("betterquesting.btn.designer"));
        btnDesign.setActive(selected != null);
        cvRight.addPanel(btnDesign);

        btnTextEditor = new PanelButton(
            new GuiTransform(GuiAlign.TOP_RIGHT, new GuiPadding(-16, 48, 0, -64), 0),
            8,
            "Aa");
        btnTextEditor.setActive(selected != null);
        cvRight.addPanel(btnTextEditor);

        // Dividers
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -24, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0, le0, PresetLine.GUI_DIVIDER.getLine(), 1, PresetColor.GUI_DIVIDER.getColor(), 1));

        syncSelectedState();
        reloadList();
    }

    private void openIconEditor() {
        if (selected == null) return;
        GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
            PresetGUIs.EDIT_ITEM,
            new GArgsCallback<>(this, selected.getProperty(NativeProps.ICON), value -> {
                if (value == null) {
                    selected.removeProperty(NativeProps.ICON);
                } else {
                    selected.setProperty(NativeProps.ICON, value);
                }
                suppressNextSync = true;
                viewContext.editChapter(selID, selected);
            }));
        if (editor != null) {
            openScreen(editor);
        } else {
            openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
        }
    }

    private void cycleVisibility() {
        if (selected == null || selID == null) return;
        EnumQuestVisibility[] visList = EnumQuestVisibility.values();
        EnumQuestVisibility vis = selected.getProperty(NativeProps.VISIBILITY);
        if (vis == null) vis = EnumQuestVisibility.NORMAL;
        vis = visList[(vis.ordinal() + 1) % visList.length];
        selected.setProperty(NativeProps.VISIBILITY, vis);
        if (btnVis != null) {
            btnVis.setText(visibilityLabel(selected));
        }
        viewContext.editChapter(selID, selected);
    }

    private void savePendingTextChanges() {
        if (selected == null || selID == null || tfName == null || tfDesc == null) return;
        boolean changed = false;

        String nameVal = tfName.getValue();
        if (nameVal != null && !nameVal.equals(selected.getUnlocalisedName())) {
            selected.setProperty(NativeProps.NAME, nameVal);
            changed = true;
        }

        String descVal = tfDesc.getValue();
        if (descVal != null && !descVal.equals(selected.getUnlocalisedDescription())) {
            selected.setProperty(NativeProps.DESC, descVal);
            changed = true;
        }

        if (changed) {
            viewContext.editChapter(selID, selected);
        }
    }

    @Override
    protected void onConfirmedDiscard() {
        discarding = true;
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        boolean result = super.onMouseClick(mx, my, click);
        if (!discarding && !hasActivePopup()) {
            savePendingTextChanges();
        }
        return result;
    }

    @Override
    public void onGuiClosed() {
        if (!discarding) {
            savePendingTextChanges();
        }
        super.onGuiClosed();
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
            case 0 -> {
                savePendingTextChanges();
                openScreen(this.parent);
            }
            case 1 -> viewContext.createChapter(null, null);
            case 2 -> openScreen(new GuiImporters(this, viewContext));
            case 3 -> {
                if (selected != null) {
                    savePendingTextChanges();
                    openScreen(new GuiQuestLineAddRemove(this, selID, selected, viewContext));
                }
            }
            case 4 -> {
                if (selected != null) {
                    savePendingTextChanges();
                    openScreen(new GuiDesigner(this, selID, selected, viewContext));
                }
            }
            case 5 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    savePendingTextChanges();
                    Map.Entry<UUID, IQuestLine> entry = (Map.Entry<UUID, IQuestLine>) storage.getStoredValue();
                    suppressNextSync = false;
                    selected = entry.getValue();
                    selID = entry.getKey();
                    if (tfName != null) tfName.setText(selected.getUnlocalisedName());
                    if (tfDesc != null) tfDesc.setText(selected.getUnlocalisedDescription());
                    updateDetailButtons(true);
                    if (btnVis != null) btnVis.setText(visibilityLabel(selected));
                    reloadList();
                }
            }
            case 6 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    UUID questLineId = ((Map.Entry<UUID, IQuestLine>) storage.getStoredValue()).getKey();
                    viewContext.deleteChapters(Collections.singletonList(questLineId));
                }
            }
            case 7 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    Map.Entry<UUID, IQuestLine> entry = (Map.Entry<UUID, IQuestLine>) storage.getStoredValue();
                    int order = findOrderIndex(entry.getKey());
                    if (order > 0) {
                        sendReorder(order);
                    }
                }
            }
            case 8 -> {
                if (selected != null) {
                    openScreen(new GuiTextEditor(this, tfDesc == null ? "" : tfDesc.getRawText(), value -> {
                        if (selected != null && selID != null) {
                            if (tfDesc != null) tfDesc.setText(value);
                            selected.setProperty(NativeProps.DESC, value);
                            suppressNextSync = true;
                            viewContext.editChapter(selID, selected);
                        }
                    }));
                }
            }
            default -> {
            }
        }
    }

    private void reloadList() {
        if (lineList == null) return;
        lineList.resetCanvas();

        int w = lineList.getTransform().getWidth();
        int i = 0;

        for (Map.Entry<UUID, IQuestLine> entry : viewContext.questLines()) {
            PanelButtonStorage<Map.Entry<UUID, IQuestLine>> btnSel = new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, Math.max(0, w - 32), 16, 0),
                5,
                QuestTranslation.translateQuestLineName(entry),
                entry);
            btnSel.setActive(!entry.getKey().equals(selID));
            lineList.addPanel(btnSel);

            lineList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(w - 32, i * 16, 16, 16, 0),
                6,
                "",
                entry
            ).setIcon(PresetIcon.ICON_TRASH.getTexture()));

            lineList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(w - 16, i * 16, 16, 16, 0),
                7,
                "",
                entry
            ).setIcon(PresetIcon.ICON_UP.getTexture()));
            i++;
        }
        lineList.refreshScrollBounds();
    }

    private void sendReorder(int indexToShift) {
        if (indexToShift <= 0) return;
        List<Map.Entry<UUID, IQuestLine>> entries = viewContext.questLines();
        if (indexToShift >= entries.size()) return;

        List<UUID> chapterIDs = new ArrayList<>(entries.size());
        for (Map.Entry<UUID, IQuestLine> entry : entries) {
            chapterIDs.add(entry.getKey());
        }

        UUID tmp = chapterIDs.get(indexToShift);
        chapterIDs.set(indexToShift, chapterIDs.get(indexToShift - 1));
        chapterIDs.set(indexToShift - 1, tmp);

        viewContext.reorderChapters(chapterIDs);
    }
}
