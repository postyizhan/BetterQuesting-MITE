package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.context.IQuestContextMenuEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestContextMenuRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasHoverTray;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopChoiceExt;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopContextMenuHoverSub;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.GuiTextureColored;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import com.github.postyizhan.betterquesting.client.QuestBookProgress;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiQuestLinesEditor;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.GuiDesigner;
import com.github.postyizhan.betterquesting.client.util.GuiTextToggles;
import com.github.postyizhan.betterquesting.misc.QuestSearchEntry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Primary quest-line viewer ported from upstream
 * {@code betterquesting.client.gui2.GuiQuestLines} (lines 87-1262).
 * Uses {@link QuestViewContext} so integrated hosts, remote multiplayer clients, and headless
 * tests all share the same logic. M4 editor/designer buttons are omitted until M4.
 */
public class GuiQuestLines extends GuiScreenCanvas implements IPEventListener, INeedsRefresh {
    private static final DecimalFormat PERCENT_FORMAT = new DecimalFormat("0.00");

    public static UUID selectedLineId = null;

    private final QuestViewContext viewContext;
    private final List<ChapterEntry> visChapters = new ArrayList<>();
    private final List<PanelButtonStorage<Map.Entry<UUID, IQuestLine>>> btnListRef = new ArrayList<>();
    private final List<Integer> btnVisibilityRef = new ArrayList<>();

    private IQuestLine selectedLine;
    private int chapterScrollY;
    private int descScrollY;
    private float savedZoom = 1F;
    private int savedScrollX = 0;
    private int savedScrollY = 0;
    private boolean hasSavedViewport = false;

    private GuiQuestSearch searchGui;
    private GuiBookmarks bookmarksGui;

    private PanelTextBox txTitle;
    private PanelTextBox completionText;
    private PanelGeneric icoChapter;
    private PanelTextBox txGlobalCompletion;
    private PanelTextBox txDesc;
    private CanvasHoverTray cvFrame;
    private CanvasHoverTray cvChapterTray;
    private CanvasHoverTray cvDescTray;
    private CanvasScrolling cvLines;
    private PanelVScrollBar scLines;
    private CanvasScrolling cvDesc;
    private PanelVScrollBar scDesc;
    private CanvasQuestLine cvQuest;
    private PanelButton claimAll;

    public GuiQuestLines(GuiScreen parent) {
        this(parent, QuestViewContext.live());
    }

    public GuiQuestLines(GuiScreen parent, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    public static void resetSessionState() {
        selectedLineId = null;
    }

    @Override
    public void refreshGui() {
        if (cvChapterTray == null || cvQuest == null) {
            return;
        }
        saveViewport();
        resolveSelectedLine();
        refreshChapterVisibility();
        refreshContent();
    }

    @Override
    public void initPanel() {
        super.initPanel();

        GuiHome.bookmark = this;
        if (!BQ_Settings.skipHome) {
            BQ_Settings.skipHome = true;
            ClientSettingsStorage.save();
        }

        resolveSelectedLine();
        boolean firstQuestView = selectedLineId == null && !hasCompletedQuest() && selectFirstQuestLine();
        boolean preOpen = BQ_Settings.lockTray || firstQuestView;

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        // === BOTTOM-LEFT SIDEBAR ===
        PanelButton btnExit = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 8, -24, 32, 16, 0), -1, "")
            .setIcon(PresetIcon.ICON_PG_PREV.getTexture());
        btnExit.setClickAction(b -> displayParent());
        btnExit.setTooltip(Collections.singletonList(QuestTranslation.translate("gui.back")));
        cvBackground.addPanel(btnExit);

        if (this.searchGui == null) {
            this.searchGui = initSearchPanel();
        }
        PanelButton btnSearch = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 8, -40, 32, 16, 0), -1, "")
            .setIcon(PresetIcon.ICON_ZOOM.getTexture());
        btnSearch.setClickAction(b -> openScreen(this.searchGui));
        btnSearch.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.gui.search")));
        cvBackground.addPanel(btnSearch);

        if (this.bookmarksGui == null) {
            this.bookmarksGui = initBookmarksPanel();
        }
        PanelButton btnBookmarks = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 8, -56, 32, 16, 0), -1, "")
            .setIcon(PresetIcon.ICON_BOOKMARK.getTexture());
        btnBookmarks.setClickAction(b -> openScreen(this.bookmarksGui));
        btnBookmarks.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.gui.bookmarks")));
        cvBackground.addPanel(btnBookmarks);

        boolean canEdit = viewContext.canUserEdit();
        if (canEdit) {
            PanelButton btnEdit = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 8, -72, 16, 16, 0), -1, "")
                .setIcon(PresetIcon.ICON_GEAR.getTexture());
            btnEdit.setClickAction(b -> openScreen(new GuiQuestLinesEditor(this, viewContext)));
            btnEdit.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.edit")));
            cvBackground.addPanel(btnEdit);

            PanelButton btnDesign = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 24, -72, 16, 16, 0), -1, "")
                .setIcon(PresetIcon.ICON_SORT.getTexture());
            btnDesign.setClickAction(b -> {
                if (selectedLine != null) {
                    openScreen(new GuiDesigner(this, selectedLineId, selectedLine, viewContext));
                }
            });
            btnDesign.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.designer")));
            cvBackground.addPanel(btnDesign);
        }

        int helpY = canEdit ? -88 : -72;
        PanelButton btnHelp = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 8, helpY, 32, 16, 0), -1, "")
            .setIcon(PresetIcon.ICON_BOOKS.getTexture());
        btnHelp.setClickAction(b -> openScreen(new GuiQuestHelp(this)));
        btnHelp.setTooltip(Collections.singletonList(QuestTranslation.translate("item.betterquesting.guide.name")));
        cvBackground.addPanel(btnHelp);

        int notifY = canEdit ? -104 : -88;
        PanelButton btnNotif = new PanelButton(new GuiTransform(GuiAlign.BOTTOM_LEFT, 8, notifY, 32, 16, 0), -1, "");
        if (BQ_Settings.notificationHintSeen) {
            btnNotif.setIcon(PresetIcon.ICON_NOTICE.getTexture());
        } else {
            btnNotif.setIcon(PresetIcon.ICON_NOTICE.getTexture(), new GuiColorStatic(0xFFFFCC00), 0);
        }
        btnNotif.setClickAction(b -> openScreen(new GuiNotificationSettings(this)));
        btnNotif.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.notification.settings")));
        cvBackground.addPanel(btnNotif);

        // === TOP HEADER ===
        icoChapter = new PanelGeneric(new GuiTransform(GuiAlign.TOP_LEFT, 40, 8, 16, 16, 0), null);
        cvBackground.addPanel(icoChapter);

        txTitle = new PanelTextBox(
            new GuiTransform(new GuiAnchor(0F, 0F, 0.5F, 0F), new GuiPadding(60, 12, 0, -24), 0), "");
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        completionText = new PanelTextBox(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(8, 12, 16, -24), 0), "").setAlignment(2);
        completionText.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(completionText);

        // === MAIN FRAME & HOVER TRAYS ===
        cvFrame = new CanvasHoverTray(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(40 + 150 + 24, 24, 8, 8), 0),
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(40, 24, 8, 8), 0),
            PresetTexture.AUX_FRAME_0.getTexture());
        cvFrame.setManualOpen(true);
        cvBackground.addPanel(cvFrame);
        cvFrame.setTrayState(!preOpen, 1);

        boolean descTrayOpened = !firstQuestView && BQ_Settings.lockTray && cvDescTray != null && cvDescTray.isTrayOpen();
        boolean chapterTrayOpened = firstQuestView || (preOpen && !descTrayOpened);

        // Chapter tray
        cvChapterTray = new CanvasHoverTray(
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(40, 24, -24, 8), -1),
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(40, 24, -40 - 150 - 24, 8), -1),
            PresetTexture.PANEL_INNER.getTexture());
        cvChapterTray.setManualOpen(true);
        cvChapterTray.setOpenAction(() -> {
            if (cvDescTray != null) cvDescTray.setTrayState(false, 200);
            if (cvFrame != null) cvFrame.setTrayState(false, 200);
            buildChapterList();
        });
        cvBackground.addPanel(cvChapterTray);

        txGlobalCompletion = new PanelTextBox(
            new GuiTransform(new GuiAnchor(0F, 0F, 1F, 0F), new GuiPadding(8, 8, 36, -20), 0), "");
        txGlobalCompletion.setColor(PresetColor.TEXT_HEADER.getColor());
        cvChapterTray.getCanvasOpen().addPanel(txGlobalCompletion);

        cvLines = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(8, 22, 16, 8), 0));
        cvChapterTray.getCanvasOpen().addPanel(cvLines);

        scLines = new PanelVScrollBar(new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-16, 22, 8, 8), 0));
        cvLines.setScrollDriverY(scLines);
        cvChapterTray.getCanvasOpen().addPanel(scLines);

        PanelButton btnTrayLock = new PanelButton(new GuiTransform(GuiAlign.TOP_RIGHT, -22, 3, 16, 16, -2), -1, "");
        Runnable updateLockIcon = () -> {
            btnTrayLock.setIcon((BQ_Settings.lockTray ? PresetIcon.ICON_LOCKED : PresetIcon.ICON_UNLOCKED).getTexture());
            btnTrayLock.setTooltip(Collections.singletonList(QuestTranslation.translate(
                BQ_Settings.lockTray ? "betterquesting.tooltip.lock_tray.true" : "betterquesting.tooltip.lock_tray.false")));
        };
        updateLockIcon.run();
        btnTrayLock.setClickAction(b -> {
            BQ_Settings.lockTray = !BQ_Settings.lockTray;
            ClientSettingsStorage.save();
            updateLockIcon.run();
        });
        cvChapterTray.getCanvasOpen().addPanel(btnTrayLock);

        // Description tray
        cvDescTray = new CanvasHoverTray(
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(40, 24, -24, 8), -1),
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(40, 24, -40 - 150 - 24, 8), -1),
            PresetTexture.PANEL_INNER.getTexture());
        cvDescTray.setManualOpen(true);
        cvDescTray.setOpenAction(() -> {
            if (cvChapterTray != null) cvChapterTray.setTrayState(false, 200);
            if (cvFrame != null) cvFrame.setTrayState(false, 200);
            updateDescription();
        });
        cvBackground.addPanel(cvDescTray);

        cvDesc = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(8, 8, 16, 8), 0));
        cvDescTray.getCanvasOpen().addPanel(cvDesc);
        txDesc = new PanelTextBox(
            new GuiRectangle(0, 0, Math.max(0, cvDesc.getTransform().getWidth()), 16, 0),
            "",
            true
        ).setColor(PresetColor.TEXT_MAIN.getColor());
        cvDesc.addPanel(txDesc);

        scDesc = new PanelVScrollBar(new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-16, 8, 8, 8), 0));
        cvDesc.setScrollDriverY(scDesc);
        cvDescTray.getCanvasOpen().addPanel(scDesc);

        // === TOP-LEFT SIDEBAR ===
        int yOff = 24;
        PanelButton btnTrayToggle = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, 0), -1, "");
        btnTrayToggle.setIcon(
            PresetIcon.ICON_QUEST.getTexture(),
            selectedLineId == null && !chapterTrayOpened
                ? new GuiColorPulse(0xFFFFFFFF, 0xFF444444, 2F, 0F)
                : new GuiColorStatic(0xFFFFFFFF),
            0);
        btnTrayToggle.setClickAction(b -> {
            boolean willOpen = !cvChapterTray.isTrayOpen();
            cvChapterTray.setTrayState(willOpen, 200);
            if (willOpen) cvDescTray.setTrayState(false, 200);
            cvFrame.setTrayState(!willOpen && !cvDescTray.isTrayOpen(), 200);
            btnTrayToggle.setIcon(PresetIcon.ICON_QUEST.getTexture());
        });
        btnTrayToggle.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.title.quest_lines")));
        cvBackground.addPanel(btnTrayToggle);
        yOff += 16;

        PanelButton btnDescToggle = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, 0), -1, "")
            .setIcon(PresetIcon.ICON_DESC.getTexture());
        btnDescToggle.setClickAction(b -> {
            boolean willOpen = !cvDescTray.isTrayOpen();
            cvDescTray.setTrayState(willOpen, 200);
            if (willOpen) cvChapterTray.setTrayState(false, 200);
            cvFrame.setTrayState(!willOpen && !cvChapterTray.isTrayOpen(), 200);
        });
        btnDescToggle.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.gui.description")));
        cvBackground.addPanel(btnDescToggle);
        yOff += 16;

        claimAll = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), -1, "");
        claimAll.setIcon(PresetIcon.ICON_CHEST_ALL.getTexture());
        claimAll.setClickAction(b -> onClaimAllClicked());
        claimAll.setTooltip(List.of(
            QuestTranslation.translate("betterquesting.btn.claim_all"),
            QuestTranslation.translate("betterquesting.btn.claim_all_detailed")));
        cvBackground.addPanel(claimAll);
        yOff += 16;

        PanelButton fitView = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), 5, "");
        fitView.setIcon(PresetIcon.ICON_BOX_FIT.getTexture());
        fitView.setClickAction(b -> {
            if (cvQuest != null && cvQuest.getQuestLine() != null) {
                cvQuest.fitToWindow();
            }
        });
        fitView.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.zoom_fit")));
        cvBackground.addPanel(fitView);
        yOff += 16;

        PanelButton btnHideLocked = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), -1, "");
        Runnable updateHideLocked = () -> btnHideLocked.setIcon(
            PresetIcon.ICON_QUEST_LINES_SHOWN.getTexture(),
            BQ_Settings.hideLockedQuestLines ? new GuiColorStatic(0xFF444444) : new GuiColorStatic(0xFFFFFFFF),
            0);
        updateHideLocked.run();
        btnHideLocked.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.hide_locked_quest_lines")));
        btnHideLocked.setClickAction(b -> {
            BQ_Settings.hideLockedQuestLines = !BQ_Settings.hideLockedQuestLines;
            ClientSettingsStorage.save();
            updateHideLocked.run();
            if (cvChapterTray.isTrayOpen()) buildChapterList();
        });
        cvBackground.addPanel(btnHideLocked);
        yOff += 16;

        if (BQ_Settings.viewModeBtn) {
            PanelButton btnViewMode = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), -1, "");
            Runnable updateViewMode = () -> btnViewMode.setIcon(
                (BQ_Settings.viewMode ? PresetIcon.ICON_VIEW_MODE_ON : PresetIcon.ICON_VIEW_MODE_OFF).getTexture());
            updateViewMode.run();
            btnViewMode.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.view_mode")));
            btnViewMode.setClickAction(b -> {
                BQ_Settings.viewMode = !BQ_Settings.viewMode;
                ClientSettingsStorage.save();
                updateViewMode.run();
                refreshGui();
            });
            cvBackground.addPanel(btnViewMode);
            yOff += 16;
        }

        PanelButton btnImplicit = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), -1, "");
        Runnable updateImplicit = () -> btnImplicit.setIcon(
            (BQ_Settings.alwaysDrawImplicit ? PresetIcon.ICON_VISIBILITY_IMPLICIT : PresetIcon.ICON_VISIBILITY_NORMAL).getTexture());
        updateImplicit.run();
        btnImplicit.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.always_draw_implicit")));
        btnImplicit.setClickAction(b -> {
            BQ_Settings.alwaysDrawImplicit = !BQ_Settings.alwaysDrawImplicit;
            ClientSettingsStorage.save();
            updateImplicit.run();
            refreshGui();
        });
        cvBackground.addPanel(btnImplicit);
        yOff += 16;

        PanelButton btnArrows = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), -1, "");
        Runnable updateArrows = () -> btnArrows.setIcon(
            PresetIcon.ICON_TWO_WAY.getTexture(),
            BQ_Settings.showDependencyArrows ? new GuiColorStatic(0xFFFFFFFF) : new GuiColorStatic(0xFF444444),
            0);
        updateArrows.run();
        btnArrows.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.show_dependency_arrows")));
        btnArrows.setClickAction(b -> {
            BQ_Settings.showDependencyArrows = !BQ_Settings.showDependencyArrows;
            ClientSettingsStorage.save();
            updateArrows.run();
            refreshGui();
        });
        cvBackground.addPanel(btnArrows);
        yOff += 16;

        PanelButton btnMono = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 8, yOff, 32, 16, -2), -1, "");
        Runnable updateMono = () -> btnMono.setIcon(
            PresetIcon.ICON_PAINT.getTexture(),
            BQ_Settings.forceMonochromeText ? new GuiColorStatic(0xFFAAAAAA) : new GuiColorStatic(0xFFFFFFFF),
            0);
        updateMono.run();
        btnMono.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.force_monochrome")));
        btnMono.setClickAction(b -> {
            BQ_Settings.forceMonochromeText = !BQ_Settings.forceMonochromeText;
            ClientSettingsStorage.save();
            updateMono.run();
            refreshGui();
        });
        cvBackground.addPanel(btnMono);

        // === QUEST CANVAS ===
        cvQuest = new CanvasQuestLine(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0), 2, viewContext);
        cvFrame.addPanel(cvQuest);
        cvFrame.addPanel(createContextMenuOverlay());

        refreshChapterVisibility();
        if (chapterTrayOpened) {
            cvChapterTray.setTrayState(true, 1);
            buildChapterList();
        } else if (descTrayOpened) {
            cvDescTray.setTrayState(true, 1);
        }

        refreshContent();
    }

    private CanvasEmpty createContextMenuOverlay() {
        return new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0)) {
            @Override
            public boolean onMouseClick(int mx, int my, int click) {
                if (cvQuest == null || cvQuest.getQuestLine() == null || !this.getTransform().contains(mx, my) || click != 1) {
                    return false;
                }
                PanelButtonQuest btnQuest = cvQuest.getButtonAt(mx, my);
                if (btnQuest == null || btnQuest.getStoredValue() == null) {
                    return false;
                }
                UUID questId = btnQuest.getStoredValue().getKey();
                IQuest theQuest = btnQuest.getStoredValue().getValue();
                Minecraft mc = Minecraft.getMinecraft();
                FontRenderer fr = mc == null ? null : mc.fontRenderer;
                boolean bookmarked = viewContext.isBookmarked(questId);
                String pinLabel = QuestTranslation.translate(
                    bookmarked ? "betterquesting.btn.unbookmark_quest" : "betterquesting.btn.bookmark_quest");
                String shareLabel = QuestTranslation.translate("betterquesting.btn.share_quest");
                String copyLabel = QuestTranslation.translate("betterquesting.btn.copy_quest");
                String depsLabel = QuestTranslation.translate("betterquesting.btn.view_dependencies") + " \u25b6";
                String dependantsLabel = QuestTranslation.translate("betterquesting.btn.view_dependants") + " \u25b6";
                int maxWidth = fr == null ? 120 : Math.max(
                    RenderUtils.getStringWidth(pinLabel, fr),
                    Math.max(RenderUtils.getStringWidth(shareLabel, fr),
                        Math.max(RenderUtils.getStringWidth(copyLabel, fr),
                            Math.max(RenderUtils.getStringWidth(depsLabel, fr),
                                RenderUtils.getStringWidth(dependantsLabel, fr)))));
                if (fr != null) {
                    for (IQuestContextMenuEntry ext : QuestContextMenuRegistry.getEntries()) {
                        maxWidth = Math.max(maxWidth, RenderUtils.getStringWidth(ext.getLabel(questId, theQuest), fr));
                    }
                }

                int menuItems = 5 + QuestContextMenuRegistry.getEntries().size();
                PopContextMenuHoverSub popup = new PopContextMenuHoverSub(
                    new GuiRectangle(mx, my, maxWidth + 24, menuItems * 16), true);

                popup.addButton(
                    pinLabel,
                    null,
                    () -> {
                        String lineName = selectedLine == null ? "" : QuestTranslation.translateQuestLineName(selectedLineId, selectedLine);
                        String title = QuestTranslation.translateQuestName(questId, theQuest);
                        boolean nowBookmarked = viewContext.toggleBookmark(questId, selectedLineId, lineName, title);
                        btnQuest.setBookmarked(nowBookmarked);
                        closePopup();
                    });

                popup.addButton(shareLabel, null, () -> {
                    if (mc != null && mc.thePlayer != null) {
                        mc.thePlayer.sendChatMessage("betterquesting.msg.sharequest:" + UuidConverter.encodeUuid(questId));
                    }
                    closePopup();
                });

                popup.addButton(copyLabel, null, () -> {
                    String encoded = UuidConverter.encodeUuid(questId);
                    GuiScreen.setClipboardString(encoded);
                    if (mc != null && mc.thePlayer != null) {
                        mc.thePlayer.addChatMessage(QuestTranslation.translate("betterquesting.msg.copy_quest_copied"));
                        mc.thePlayer.addChatMessage("  " + EnumChatFormatting.AQUA + encoded);
                    }
                    closePopup();
                });

                if (theQuest != null) {
                    UUID viewer = viewContext.viewerId();
                    IQuestDatabase db = viewContext.questDatabase();

                    List<PopContextMenuHoverSub.SubMenuEntry> depEntries = new ArrayList<>();
                    for (UUID reqId : theQuest.getRequirements()) {
                        IQuest req = db.get(reqId);
                        if (req != null && viewContext.isQuestShown(reqId, req, viewer)) {
                            String name = QuestTranslation.translateQuestName(reqId, req);
                            depEntries.add(new PopContextMenuHoverSub.SubMenuEntry(name, () -> {
                                closePopup();
                                navigateToQuest(reqId);
                            }));
                        }
                    }
                    popup.addSubMenu(QuestTranslation.translate("betterquesting.btn.view_dependencies"), depEntries);

                    List<PopContextMenuHoverSub.SubMenuEntry> dependantEntries = new ArrayList<>();
                    for (Map.Entry<UUID, IQuest> entry : db.entrySet()) {
                        if (entry.getValue() != null && entry.getValue().getRequirements().contains(questId)
                            && viewContext.isQuestShown(entry.getKey(), entry.getValue(), viewer)) {
                            String name = QuestTranslation.translateQuestName(entry.getKey(), entry.getValue());
                            dependantEntries.add(new PopContextMenuHoverSub.SubMenuEntry(name, () -> {
                                closePopup();
                                navigateToQuest(entry.getKey());
                            }));
                        }
                    }
                    popup.addSubMenu(QuestTranslation.translate("betterquesting.btn.view_dependants"), dependantEntries);
                }

                for (IQuestContextMenuEntry ext : QuestContextMenuRegistry.getEntries()) {
                    popup.addButton(ext.getLabel(questId, theQuest), null, () -> {
                        ext.getAction(questId, theQuest).run();
                        closePopup();
                    });
                }

                openPopup(popup);
                return true;
            }
        };
    }

    private void onClaimAllClicked() {
        ClaimSummary summary = getAllPossibleClaims();
        if (summary.questIds.isEmpty()) {
            return;
        }
        if (BQ_Settings.claimAllConfirmation || isShiftKeyDown()) {
            PopChoiceExt popup = new PopChoiceExt(
                QuestTranslation.translate("betterquesting.gui.claim_all_warning") + "\n\n"
                    + QuestTranslation.translate("betterquesting.gui.claim_all_confirm") + "\n\n"
                    + QuestTranslation.translate("betterquesting.gui.claim_all_quest_count", summary.questIds.size()) + "\n"
                    + QuestTranslation.translate("betterquesting.gui.claim_all_choice_quest_count", summary.choiceCount),
                PresetIcon.ICON_CHEST_ALL.getTexture());
            popup.addOption(QuestTranslation.translate("gui.yes"),
                btn -> viewContext.requestClaimAll(summary.questIds, BQ_Settings.claimAllRandomChoice), true);
            popup.addOption(QuestTranslation.translate("betterquesting.gui.yes_always"), btn -> {
                BQ_Settings.claimAllConfirmation = false;
                ClientSettingsStorage.save();
                viewContext.requestClaimAll(summary.questIds, BQ_Settings.claimAllRandomChoice);
            }, true);
            popup.addOption(QuestTranslation.translate("gui.no"), null, true);
            popup.addOption(getForceChoiceString(), btn -> {
                BQ_Settings.claimAllRandomChoice = !BQ_Settings.claimAllRandomChoice;
                ClientSettingsStorage.save();
                btn.setText(getForceChoiceString());
            }, false,
                QuestTranslation.translate("betterquesting.gui.force_choice_detailed_1"),
                QuestTranslation.translate("betterquesting.gui.force_choice_detailed_2"));
            openPopup(popup);
        } else {
            viewContext.requestClaimAll(summary.questIds, BQ_Settings.claimAllRandomChoice);
        }
    }

    private static String getForceChoiceString() {
        return QuestTranslation.translate(BQ_Settings.claimAllRandomChoice
            ? "betterquesting.gui.force_choice_yes"
            : "betterquesting.gui.force_choice_no");
    }

    private ClaimSummary getAllPossibleClaims() {
        List<UUID> ids = new ArrayList<>();
        int choiceCount = 0;
        UUID viewer = viewContext.viewerId();
        IQuestDatabase db = viewContext.questDatabase();
        for (ChapterEntry ch : visChapters) {
            if ((ch.flags & 4) != 0) continue;
            for (UUID qId : ch.entry.getValue().keySet()) {
                if (ids.contains(qId)) continue;
                IQuest q = db.get(qId);
                if (q == null || !viewContext.isRewardClaimable(qId, q, viewer)) continue;
                boolean hasChoice = false;
                for (DBEntry<IReward> r : q.getRewards().getEntries()) {
                    if (r.getValue() instanceof RewardChoice) {
                        hasChoice = true;
                        break;
                    }
                }
                if (hasChoice) choiceCount++;
                ids.add(qId);
            }
        }
        return new ClaimSummary(ids, choiceCount);
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent && buttonEvent.getButton().getButtonID() == 2) {
            if (buttonEvent.getButton() instanceof PanelButtonQuest questBtn && questBtn.getStoredValue() != null) {
                GuiHome.bookmark = new GuiQuest(this, questBtn.getStoredValue().getKey(), viewContext);
                openScreen(GuiHome.bookmark);
            }
        }
    }

    private void resolveSelectedLine() {
        selectedLine = null;
        if (selectedLineId == null) return;
        for (Map.Entry<UUID, IQuestLine> entry : viewContext.questLines()) {
            if (entry.getKey().equals(selectedLineId)) {
                selectedLine = entry.getValue();
                return;
            }
        }
        selectedLineId = null;
    }

    private boolean hasCompletedQuest() {
        UUID viewer = viewContext.viewerId();
        for (Map.Entry<UUID, IQuest> entry : viewContext.questDatabase().entrySet()) {
            if (entry.getValue() != null && viewContext.isQuestComplete(entry.getKey(), entry.getValue(), viewer)) {
                return true;
            }
        }
        return false;
    }

    private boolean selectFirstQuestLine() {
        UUID viewer = viewContext.viewerId();
        boolean canEdit = viewContext.canUserEdit();
        for (Map.Entry<UUID, IQuestLine> entry : viewContext.questLines()) {
            if (QuestBookProgress.includesChapter(entry.getValue(), viewContext, viewer, canEdit)) {
                selectedLineId = entry.getKey();
                selectedLine = entry.getValue();
                return true;
            }
        }
        return false;
    }

    private void refreshChapterVisibility() {
        boolean canEdit = viewContext.canUserEdit();
        UUID viewer = viewContext.viewerId();
        IQuestDatabase db = viewContext.questDatabase();
        visChapters.clear();

        for (Map.Entry<UUID, IQuestLine> entry : viewContext.questLines()) {
            IQuestLine ql = entry.getValue();
            if (!QuestBookProgress.includesChapter(ql, viewContext, viewer, canEdit)) continue;

            boolean show = canEdit || BQ_Settings.viewMode;
            boolean allComplete = true;
            boolean pendingClaim = false;

            for (UUID qId : ql.keySet()) {
                IQuest q = db.get(qId);
                if (q == null) continue;
                if (allComplete && !QuestBookProgress.isQuestCompletedForQuestline(viewContext, viewer, qId, q)) {
                    allComplete = false;
                }
                if (!pendingClaim && viewContext.isRewardClaimable(qId, q, viewer)) {
                    pendingClaim = true;
                }
                if (!show && viewContext.isQuestShown(qId, q, viewer)) {
                    show = true;
                }
                if (show && pendingClaim && !allComplete) break;
            }

            int flags = (pendingClaim ? 1 : 0) | (allComplete ? 2 : 0) | (!show ? 4 : 0);
            visChapters.add(new ChapterEntry(entry, flags));
        }

        if (cvChapterTray != null && cvChapterTray.isTrayOpen()) {
            buildChapterList();
        }
        computeGlobalCompletion();
    }

    private void buildChapterList() {
        if (cvLines == null) return;
        chapterScrollY = cvLines.getScrollY();
        cvLines.resetCanvas();
        btnListRef.clear();
        btnVisibilityRef.clear();

        int listW = Math.max(32, cvLines.getTransform().getWidth());
        int row = 0;
        for (ChapterEntry ch : visChapters) {
            if (BQ_Settings.hideLockedQuestLines && (ch.flags & 4) != 0) continue;
            Map.Entry<UUID, IQuestLine> entry = ch.entry;
            int y = row * 16;

            cvLines.addPanel(new PanelGeneric(
                new GuiRectangle(0, y, 16, 16, 0),
                viewContext.resolveLineIconTexture(entry.getValue())));

            if ((ch.flags & 1) != 0) {
                cvLines.addPanel(new PanelGeneric(
                    new GuiRectangle(8, y + 8, 8, 8, -1),
                    new GuiTextureColored(PresetIcon.ICON_NOTICE.getTexture(), new GuiColorStatic(0xFFFFFF00))));
            } else if ((ch.flags & 2) != 0) {
                cvLines.addPanel(new PanelGeneric(
                    new GuiRectangle(8, y + 8, 8, 8, -1),
                    new GuiTextureColored(PresetIcon.ICON_TICK.getTexture(), new GuiColorStatic(0xFF00FF00))));
            }

            PanelButtonStorage<Map.Entry<UUID, IQuestLine>> btnLine = new PanelButtonStorage<>(
                new GuiRectangle(16, y, Math.max(0, listW - 16), 16, 0),
                1,
                GuiTextToggles.applyMonochromeIfEnabled(QuestTranslation.translateQuestLineName(entry)),
                entry);
            btnLine.setTextAlignment(0);
            btnLine.setActive((ch.flags & 4) == 0 && !entry.getKey().equals(selectedLineId));
            btnLine.setCallback(this::openQuestLine);
            cvLines.addPanel(btnLine);
            btnListRef.add(btnLine);
            btnVisibilityRef.add(ch.flags);
            row++;
        }
        cvLines.refreshScrollBounds();
        cvLines.setScrollY(chapterScrollY);
        if (scLines != null) {
            scLines.setEnabled(cvLines.getScrollBounds().getHeight() > 0);
        }
    }

    private void openQuestLine(Map.Entry<UUID, IQuestLine> entry) {
        if (entry == null) return;
        for (ChapterEntry ch : visChapters) {
            if (ch.entry.getKey().equals(entry.getKey()) && (ch.flags & 4) != 0) {
                return;
            }
        }
        selectedLineId = entry.getKey();
        selectedLine = entry.getValue();
        hasSavedViewport = false;
        refreshContent();
        if (cvChapterTray != null && !BQ_Settings.lockTray) {
            cvChapterTray.setTrayState(false, 200);
            if (cvFrame != null) cvFrame.setTrayState(true, 200);
        }
        for (int i = 0; i < btnListRef.size(); i++) {
            PanelButtonStorage<Map.Entry<UUID, IQuestLine>> btn = btnListRef.get(i);
            int flags = i < btnVisibilityRef.size() ? btnVisibilityRef.get(i) : 0;
            if (btn.getStoredValue() != null) {
                btn.setActive((flags & 4) == 0 && !btn.getStoredValue().getKey().equals(selectedLineId));
            }
        }
    }

    private void refreshContent() {
        if (cvQuest == null) return;
        if (selectedLine != null) {
            icoChapter.setTexture(viewContext.resolveLineIconTexture(selectedLine), null);
            txTitle.setText(GuiTextToggles.applyMonochromeIfEnabled(
                QuestTranslation.translateQuestLineName(selectedLineId, selectedLine)));
            cvQuest.setQuestLine(selectedLine);
            if (hasSavedViewport) {
                cvQuest.setZoom(savedZoom);
                cvQuest.setScrollX(savedScrollX);
                cvQuest.setScrollY(savedScrollY);
                cvQuest.updatePanelScroll();
            } else {
                cvQuest.fitToWindow();
            }
            updateChapterCompletion();
            if (cvDescTray != null && cvDescTray.isTrayOpen()) {
                updateDescription();
            }
        } else {
            icoChapter.setTexture(null, null);
            txTitle.setText("");
            completionText.setText("");
            cvQuest.setQuestLine(null);
        }
        updateClaimAllButton();
    }

    private void updateDescription() {
        if (txDesc == null || cvDesc == null) return;
        String desc = selectedLine == null
            ? ""
            : GuiTextToggles.applyMonochromeIfEnabled(
                QuestTranslation.translateQuestLineDescription(selectedLineId, selectedLine));
        txDesc.setText(desc);
        cvDesc.refreshScrollBounds();
        cvDesc.setScrollY(descScrollY);
        if (scDesc != null) {
            scDesc.setEnabled(cvDesc.getScrollBounds().getHeight() > 0);
        }
    }

    private void computeGlobalCompletion() {
        if (txGlobalCompletion == null) return;
        QuestBookProgress progress = QuestBookProgress.forContext(viewContext);
        String pct = progress.total() == 0 ? "0.00" : PERCENT_FORMAT.format(progress.completed() * 100.0 / progress.total());
        txGlobalCompletion.setText(progress.completed() + "/" + progress.total() + " (" + pct + "%)");
    }

    private void updateChapterCompletion() {
        if (completionText == null || selectedLine == null) return;
        UUID viewer = viewContext.viewerId();
        IQuestDatabase db = viewContext.questDatabase();
        int done = 0;
        int total = 0;
        for (UUID qId : selectedLine.keySet()) {
            IQuest q = db.get(qId);
            if (q == null || !Boolean.TRUE.equals(q.getProperty(NativeProps.COUNT_AS_QUEST))) continue;
            EnumQuestVisibility vis = q.getProperty(NativeProps.VISIBILITY);
            if (vis == EnumQuestVisibility.HIDDEN || vis == EnumQuestVisibility.SECRET) continue;
            total++;
            if (QuestBookProgress.isQuestCompleteOrUnunlockable(viewContext, viewer, qId, q)) {
                done++;
            }
        }
        String pct = total == 0 ? "0.00" : PERCENT_FORMAT.format(done * 100.0 / total);
        completionText.setText(done + "/" + total + " (" + pct + "%)");
    }

    private void updateClaimAllButton() {
        if (claimAll == null) return;
        boolean hasClaimable = !getAllPossibleClaims().questIds.isEmpty();
        claimAll.setActive(hasClaimable);
        claimAll.setIcon(
            PresetIcon.ICON_CHEST_ALL.getTexture(),
            hasClaimable ? new GuiColorPulse(0xFFFFFFFF, 0xFFFFFF00, 1.5F, 0F) : new GuiColorStatic(0xFF777777),
            0);
    }

    public void navigateToQuest(UUID targetId) {
        if (targetId == null) return;
        if (selectedLine == null || !selectedLine.containsKey(targetId)) {
            for (ChapterEntry ch : visChapters) {
                if (ch.entry.getValue().containsKey(targetId)) {
                    openQuestLine(ch.entry);
                    break;
                }
            }
        }
        if (cvQuest != null) {
            for (PanelButtonQuest btn : cvQuest.getQuestButtons()) {
                if (btn.getStoredValue() != null && targetId.equals(btn.getStoredValue().getKey())) {
                    cvQuest.centerOn(btn);
                    return;
                }
            }
        }
    }

    private GuiQuestSearch initSearchPanel() {
        GuiQuestSearch search = new GuiQuestSearch(this, viewContext);
        search.setCallback(entry -> {
            if (entry != null && entry.getQuestLine() != null) {
                openQuestLine(entry.getQuestLine());
                navigateToQuest(entry.getQuest().getKey());
            }
        });
        return search;
    }

    private GuiBookmarks initBookmarksPanel() {
        GuiBookmarks bm = new GuiBookmarks(this, viewContext);
        bm.setCallback(entry -> {
            if (entry != null && entry.getQuestLine() != null) {
                openQuestLine(entry.getQuestLine());
                navigateToQuest(entry.getQuest().getKey());
            }
        });
        return bm;
    }

    private void saveViewport() {
        if (cvQuest != null) {
            savedZoom = cvQuest.getZoom();
            savedScrollX = cvQuest.getScrollX();
            savedScrollY = cvQuest.getScrollY();
            hasSavedViewport = true;
        }
        if (cvLines != null) {
            chapterScrollY = cvLines.getScrollY();
        }
        if (cvDesc != null) {
            descScrollY = cvDesc.getScrollY();
        }
    }

    @Override
    public void onGuiClosed() {
        saveViewport();
        super.onGuiClosed();
    }

    private record ChapterEntry(Map.Entry<UUID, IQuestLine> entry, int flags) {
    }

    private record ClaimSummary(List<UUID> questIds, int choiceCount) {
    }
}
