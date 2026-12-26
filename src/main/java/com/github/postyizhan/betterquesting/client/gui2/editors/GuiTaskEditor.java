package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasSearch;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestEditorRegistry;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;

/**
 * Task list & factory browser editor ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiTaskEditor} (lines 1-263).
 */
public class GuiTaskEditor extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, INeedsRefresh {
    private final QuestViewContext viewContext;
    private final UUID qID;
    private IQuest quest;

    private CanvasScrolling qtList;

    public GuiTaskEditor(GuiScreen parent, IQuest quest) {
        this(parent, resolveQuestId(QuestViewContext.live(), quest), quest, QuestViewContext.live());
    }

    public GuiTaskEditor(GuiScreen parent, UUID qID, IQuest quest) {
        this(parent, qID, quest, QuestViewContext.live());
    }

    public GuiTaskEditor(GuiScreen parent, UUID qID, IQuest quest, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.quest = quest;
        this.qID = qID != null ? qID : resolveQuestId(this.viewContext, quest);
    }

    @Nullable
    private static UUID resolveQuestId(QuestViewContext context, @Nullable IQuest target) {
        if (target == null) return null;
        if (context != null) {
            UUID key = context.questDatabase().lookupKey(target);
            if (key != null) return key;
        }
        return QuestDatabase.INSTANCE.lookupKey(target);
    }

    @Override
    public void refreshGui() {
        quest = qID == null ? null : viewContext.questDatabase().get(qID);

        if (quest == null) {
            openScreen(this.parent);
            return;
        }

        if (qtList != null) {
            refreshTasks();
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        if (qID != null) {
            IQuest refreshed = viewContext.questDatabase().get(qID);
            if (refreshed != null) {
                quest = refreshed;
            }
        }
        if (qID == null || quest == null) {
            openScreen(this.parent);
            return;
        }

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.edit_tasks")
        ).setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        CanvasSearch<IFactoryData<ITask, NBTTagCompound>, IFactoryData<ITask, NBTTagCompound>> cvRegSearch =
            new CanvasSearch<>(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 48, 24, 32), 0)) {
                @Override
                protected Iterator<IFactoryData<ITask, NBTTagCompound>> getIterator() {
                    List<IFactoryData<ITask, NBTTagCompound>> list = TaskRegistry.INSTANCE.getAll();
                    list.sort(Comparator.comparing(o -> o.getRegistryName().toString().toLowerCase(Locale.ROOT)));
                    return list.iterator();
                }

                @Override
                protected void queryMatches(
                    IFactoryData<ITask, NBTTagCompound> value,
                    String query,
                    ArrayDeque<IFactoryData<ITask, NBTTagCompound>> results
                ) {
                    if (value.getRegistryName().toString().toLowerCase(Locale.ROOT)
                        .contains(query.toLowerCase(Locale.ROOT))) {
                        results.add(value);
                    }
                }

                @Override
                protected boolean addResult(IFactoryData<ITask, NBTTagCompound> entry, int index, int cachedWidth) {
                    this.addBatchPanel(new PanelButtonStorage<>(
                        new GuiRectangle(0, index * 16, cachedWidth, 16, 0),
                        1,
                        entry.getRegistryName().toString(),
                        entry));
                    return true;
                }
            };
        cvBackground.addPanel(cvRegSearch);

        PanelVScrollBar scReg = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-24, 48, 16, 32), 0));
        cvBackground.addPanel(scReg);
        cvRegSearch.setScrollDriverY(scReg);

        PanelTextField<String> tfSearch = new PanelTextField<>(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(8, 32, 16, -48), 0),
            "",
            FieldFilterString.INSTANCE);
        tfSearch.setCallback(cvRegSearch::setSearchFilter);
        tfSearch.setWatermark("Search...");
        cvBackground.addPanel(tfSearch);

        qtList = new CanvasScrolling(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 16, 32), 0));
        cvBackground.addPanel(qtList);

        PanelVScrollBar scTsk = new PanelVScrollBar(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(-16, 32, 8, 32), 0));
        cvBackground.addPanel(scTsk);
        qtList.setScrollDriverY(scTsk);

        // === DIVIDERS ===
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -32, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0, le0, PresetLine.GUI_DIVIDER.getLine(), 1, PresetColor.GUI_DIVIDER.getColor(), 1));

        refreshTasks();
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
                if (btn instanceof PanelButtonStorage<?> storage) {
                    IFactoryData<ITask, NBTTagCompound> fact =
                        (IFactoryData<ITask, NBTTagCompound>) storage.getStoredValue();
                    quest.getTasks().add(quest.getTasks().nextID(), fact.createNew());
                    sendChanges();
                }
            }
            case 2 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    ITask task = (ITask) storage.getStoredValue();
                    if (quest.getTasks().removeValue(task)) {
                        sendChanges();
                    }
                }
            }
            case 3 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    ITask task = (ITask) storage.getStoredValue();
                    if (task instanceof TaskCheckbox) {
                        openPopup(new PopMessage(QuestTranslation.translate("bq_standard.msg.checkbox_no_config")));
                        return;
                    }
                    GuiScreen editor = ClientQuestEditorRegistry.createTaskEditor(this, qID, quest, task);
                    if (editor != null) {
                        openScreen(editor);
                        return;
                    }
                    GuiScreen nbtEditor = ThemeRegistry.INSTANCE.getGui(
                        PresetGUIs.EDIT_NBT,
                        new GArgsNBT<>(this, task.writeToNBT(new NBTTagCompound()), value -> {
                            if (value instanceof NBTTagCompound compound) {
                                task.readFromNBT(compound);
                                sendChanges();
                            }
                        }, null));
                    if (nbtEditor != null) {
                        openScreen(nbtEditor);
                    } else {
                        openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                    }
                }
            }
            default -> {
            }
        }
    }

    private void refreshTasks() {
        List<DBEntry<ITask>> dbTsk = quest.getTasks().getEntries();

        qtList.resetCanvas();
        int w = qtList.getTransform().getWidth();

        for (int i = 0; i < dbTsk.size(); i++) {
            ITask task = dbTsk.get(i).getValue();
            qtList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, Math.max(0, w - 16), 16, 0),
                3,
                QuestTranslation.translate(task.getUnlocalisedName()),
                task));
            qtList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(w - 16, i * 16, 16, 16, 0),
                2,
                "" + EnumChatFormatting.RED + EnumChatFormatting.BOLD + "x",
                task));
        }
        qtList.refreshScrollBounds();
    }

    private void sendChanges() {
        if (qID != null && quest != null) {
            viewContext.editQuests(Collections.singletonMap(qID, quest));
        }
    }
}
