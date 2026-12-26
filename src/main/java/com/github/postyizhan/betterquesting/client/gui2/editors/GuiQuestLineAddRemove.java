package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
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
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.util.AbstractMap;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Add/remove quests in a chapter, ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiQuestLineAddRemove} (lines 1-323).
 */
public class GuiQuestLineAddRemove extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, INeedsRefresh {
    private final QuestViewContext viewContext;
    @Nullable
    private IQuestLine questLine;
    private final UUID lineID;

    private CanvasQuestDatabase canvasDB;
    private CanvasScrolling canvasQL;

    public GuiQuestLineAddRemove(GuiScreen parent, @Nullable IQuestLine questLine) {
        this(parent, resolveLineId(QuestViewContext.live(), questLine), questLine, QuestViewContext.live());
    }

    public GuiQuestLineAddRemove(GuiScreen parent, @Nullable UUID lineID, @Nullable IQuestLine questLine) {
        this(parent, lineID, questLine, QuestViewContext.live());
    }

    public GuiQuestLineAddRemove(
        GuiScreen parent,
        @Nullable UUID lineID,
        @Nullable IQuestLine questLine,
        QuestViewContext viewContext
    ) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.questLine = questLine;
        this.lineID = lineID != null ? lineID : resolveLineId(this.viewContext, questLine);
    }

    @Nullable
    private static UUID resolveLineId(QuestViewContext context, @Nullable IQuestLine line) {
        if (line == null) return null;
        if (context != null) {
            for (Map.Entry<UUID, IQuestLine> entry : context.questLines()) {
                if (entry.getValue() == line) {
                    return entry.getKey();
                }
            }
        }
        return QuestLineDatabase.INSTANCE.lookupKey(line);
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

    @Override
    public void refreshGui() {
        questLine = findLineById(lineID);
        if (canvasDB != null) {
            canvasDB.refreshSearch();
        }
        if (questLine != null && canvasQL != null) {
            refreshQuestList();
        }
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

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate(
                "betterquesting.title.edit_line2",
                questLine == null ? "" : QuestTranslation.translateQuestLineName(lineID, questLine))
        ).setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        // === LEFT SIDE ===
        CanvasEmpty cvLeft = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 8, 24), 8));
        cvBackground.addPanel(cvLeft);

        if (questLine != null) {
            PanelTextBox txtQuest = new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
                QuestTranslation.translateQuestLineName(lineID, questLine)
            ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor());
            cvLeft.addPanel(txtQuest);
        }

        canvasQL = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 0), 0));
        cvLeft.addPanel(canvasQL);

        PanelVScrollBar scReq = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 16, 0, 0), 0));
        cvLeft.addPanel(scReq);
        canvasQL.setScrollDriverY(scReq);

        // === RIGHT SIDE ===
        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 24), 0));
        cvBackground.addPanel(cvRight);

        PanelTextBox txtDb = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.database")
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(txtDb);

        PanelTextField<String> searchBox = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 8, -32), 0),
            "",
            FieldFilterString.INSTANCE);
        searchBox.setWatermark("Search...");
        cvRight.addPanel(searchBox);

        canvasDB = new CanvasQuestDatabase(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 32, 8, 24), 0),
            viewContext
        ) {
            @Override
            protected boolean addResult(Map.Entry<UUID, IQuest> entry, int index, int width) {
                PanelButtonStorage<Map.Entry<UUID, IQuest>> btnAdd = new PanelButtonStorage<>(
                    new GuiRectangle(0, index * 16, 16, 16, 0),
                    2,
                    "",
                    entry);
                btnAdd.setIcon(PresetIcon.ICON_POSITIVE.getTexture());
                btnAdd.setActive(questLine != null && questLine.get(entry.getKey()) == null);
                this.addBatchPanel(btnAdd);

                PanelButtonStorage<Map.Entry<UUID, IQuest>> btnEdit = new PanelButtonStorage<>(
                    new GuiRectangle(16, index * 16, Math.max(0, width - 32), 16, 0),
                    1,
                    QuestTranslation.translateQuestName(entry),
                    entry);
                this.addBatchPanel(btnEdit);

                PanelButtonStorage<Map.Entry<UUID, IQuest>> btnDel = new PanelButtonStorage<>(
                    new GuiRectangle(width - 16, index * 16, 16, 16, 0),
                    4,
                    "",
                    entry);
                btnDel.setIcon(PresetIcon.ICON_TRASH.getTexture());
                this.addBatchPanel(btnDel);

                return true;
            }
        };
        cvRight.addPanel(canvasDB);

        searchBox.setCallback(canvasDB::setSearchFilter);

        PanelVScrollBar scDb = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 32, 0, 24), 0));
        cvRight.addPanel(scDb);
        canvasDB.setScrollDriverY(scDb);

        cvRight.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_EDGE, new GuiPadding(0, -16, 0, 0), 0),
            5,
            QuestTranslation.translate("betterquesting.btn.new")));

        // === DIVIDERS ===
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -24, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0, le0, PresetLine.GUI_DIVIDER.getLine(), 1, PresetColor.GUI_DIVIDER.getColor(), 1));

        refreshQuestList();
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
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    openScreen(new GuiQuest(this, entry.getKey(), viewContext));
                }
            }
            case 2 -> {
                if (questLine != null && btn instanceof PanelButtonStorage<?> storage) {
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    IQuestLineEntry qe = new QuestLineEntry(0, 0);
                    int x1 = 0;
                    int y1 = 0;

                    topLoop: while (true) {
                        for (IQuestLineEntry qle : questLine.values()) {
                            int x2 = qle.getPosX();
                            int y2 = qle.getPosY();
                            int s2 = Math.max(1, qle.getSize());

                            if (x1 >= x2 && x1 < x2 + s2 && y1 >= y2 && y1 < y2 + s2) {
                                x1 += s2;
                                y1 += s2;
                                continue topLoop;
                            }
                        }
                        break;
                    }

                    qe.setPosition(x1, y1);
                    questLine.put(entry.getKey(), qe);
                    sendChanges();
                }
            }
            case 3 -> {
                if (questLine != null && btn instanceof PanelButtonStorage<?> storage) {
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    questLine.remove(entry.getKey());
                    sendChanges();
                }
            }
            case 4 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    viewContext.deleteQuests(Collections.singletonList(entry.getKey()));
                }
            }
            case 5 -> viewContext.createQuests(Collections.singletonMap(UUID.randomUUID(), new QuestInstance()));
            case 6 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    UUID missingId = (UUID) storage.getStoredValue();
                    if (questLine != null && questLine.remove(missingId) != null) {
                        sendChanges();
                    }
                    viewContext.deleteQuests(Collections.singletonList(missingId));
                }
            }
            default -> {
            }
        }
    }

    private void refreshQuestList() {
        if (canvasQL == null) return;
        canvasQL.resetCanvas();

        if (questLine == null) return;

        int width = canvasQL.getTransform().getWidth();
        int i = 0;

        for (Map.Entry<UUID, IQuestLineEntry> entry : questLine.entrySet()) {
            IQuest quest = viewContext.questDatabase().get(entry.getKey());

            if (quest == null) {
                PanelButtonStorage<UUID> btnErr = new PanelButtonStorage<>(
                    new GuiRectangle(width - 16, i * 16, 16, 16, 0),
                    6,
                    "[ERROR]",
                    entry.getKey());
                btnErr.setActive(true);
                canvasQL.addPanel(btnErr);
                i++;
                continue;
            }

            Map.Entry<UUID, IQuest> questEntry = new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), quest);
            canvasQL.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, Math.max(0, width - 16), 16, 0),
                1,
                QuestTranslation.translateQuestName(questEntry),
                questEntry));

            canvasQL.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(width - 16, i * 16, 16, 16, 0),
                3,
                "",
                questEntry
            ).setIcon(PresetIcon.ICON_NEGATIVE.getTexture()));
            i++;
        }
        canvasQL.refreshScrollBounds();
    }

    private void sendChanges() {
        if (questLine != null && lineID != null) {
            viewContext.editChapter(lineID, questLine);
        }
    }
}
