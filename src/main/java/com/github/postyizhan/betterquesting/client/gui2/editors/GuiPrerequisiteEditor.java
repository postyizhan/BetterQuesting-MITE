package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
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
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Prerequisite editor ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiPrerequisiteEditor} (lines 1-309).
 */
public class GuiPrerequisiteEditor extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, INeedsRefresh {
    private final QuestViewContext viewContext;
    private final UUID questID;
    private IQuest quest;

    private CanvasQuestDatabase canvasDB;
    private CanvasScrolling canvasPreReq;

    public GuiPrerequisiteEditor(GuiScreen parent, IQuest quest) {
        this(parent, resolveQuestId(QuestViewContext.live(), quest), quest, QuestViewContext.live());
    }

    public GuiPrerequisiteEditor(GuiScreen parent, UUID questID, IQuest quest) {
        this(parent, questID, quest, QuestViewContext.live());
    }

    public GuiPrerequisiteEditor(
        GuiScreen parent,
        UUID questID,
        IQuest quest,
        QuestViewContext viewContext
    ) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.quest = quest;
        this.questID = questID != null ? questID : resolveQuestId(this.viewContext, quest);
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
        quest = questID == null ? null : viewContext.questDatabase().get(questID);

        if (quest == null) {
            openScreen(parent);
            return;
        }

        if (canvasDB != null) {
            canvasDB.refreshSearch();
        }
        if (canvasPreReq != null) {
            refreshReqCanvas();
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        if (questID != null) {
            IQuest refreshed = viewContext.questDatabase().get(questID);
            if (refreshed != null) {
                quest = refreshed;
            }
        }
        if (quest == null) {
            openScreen(parent);
            return;
        }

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
            QuestTranslation.translate("betterquesting.title.pre_requisites")
        ).setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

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
                btnAdd.setActive(!entry.getKey().equals(questID) && !containsReq(quest, entry.getKey()));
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

        // === LEFT SIDE ===
        CanvasEmpty cvLeft = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 8, 24), 0));
        cvBackground.addPanel(cvLeft);

        PanelTextBox txtQuest = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translateQuestName(questID, quest)
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor());
        cvLeft.addPanel(txtQuest);

        canvasPreReq = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 0), 0));
        cvLeft.addPanel(canvasPreReq);

        PanelVScrollBar scReq = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 16, 0, 0), 0));
        cvLeft.addPanel(scReq);
        canvasPreReq.setScrollDriverY(scReq);

        // === DIVIDERS ===
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -24, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0, le0, PresetLine.GUI_DIVIDER.getLine(), 1, PresetColor.GUI_DIVIDER.getColor(), 1));

        refreshReqCanvas();
    }

    private void refreshReqCanvas() {
        canvasPreReq.resetCanvas();
        int width = canvasPreReq.getTransform().getWidth();

        List<Map.Entry<UUID, IQuest>> arrReq = new ArrayList<>();
        for (UUID uuid : quest.getRequirements()) {
            arrReq.add(new AbstractMap.SimpleImmutableEntry<>(uuid, viewContext.questDatabase().get(uuid)));
        }

        for (int i = 0; i < arrReq.size(); i++) {
            Map.Entry<UUID, IQuest> reqEntry = arrReq.get(i);
            canvasPreReq.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, Math.max(0, width - 32), 16, 0),
                1,
                QuestTranslation.translateQuestName(reqEntry),
                reqEntry));

            PanelButtonStorage<Map.Entry<UUID, IQuest>> btnType = new PanelButtonStorage<>(
                new GuiRectangle(width - 32, i * 16, 16, 16, 0),
                6,
                "",
                reqEntry);
            RequirementType reqType = quest.getRequirementType(reqEntry.getKey());
            btnType.setIcon(requirementIcon(reqType));
            btnType.setTooltip(Collections.singletonList(QuestTranslation.translate(reqType.getTranslationKey())));
            canvasPreReq.addPanel(btnType);

            canvasPreReq.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(width - 16, i * 16, 16, 16, 0),
                3,
                "",
                reqEntry
            ).setIcon(PresetIcon.ICON_NEGATIVE.getTexture()));
        }
        canvasPreReq.refreshScrollBounds();
    }

    private static IGuiTexture requirementIcon(RequirementType type) {
        return switch (type) {
            case IMPLICIT -> PresetIcon.ICON_VISIBILITY_IMPLICIT.getTexture();
            case HIDDEN -> PresetIcon.ICON_VISIBILITY_HIDDEN.getTexture();
            case NORMAL -> PresetIcon.ICON_VISIBILITY_NORMAL.getTexture();
        };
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
                if (btn instanceof PanelButtonStorage<?> storage) {
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    if (!entry.getKey().equals(questID)) {
                        quest.getRequirements().add(entry.getKey());
                        sendChanges();
                    }
                }
            }
            case 3 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    quest.getRequirements().remove(entry.getKey());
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
                    Map.Entry<UUID, IQuest> entry = (Map.Entry<UUID, IQuest>) storage.getStoredValue();
                    quest.setRequirementType(entry.getKey(), quest.getRequirementType(entry.getKey()).next());
                    sendChanges();
                }
            }
            default -> {
            }
        }
    }

    private static boolean containsReq(IQuest quest, UUID uuid) {
        return quest != null && quest.getRequirements().contains(uuid);
    }

    private void sendChanges() {
        if (questID != null && quest != null) {
            viewContext.editQuests(Collections.singletonMap(questID, quest));
        }
    }
}
