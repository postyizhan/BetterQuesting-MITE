package com.github.postyizhan.betterquesting.client.gui2.editors.designer;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.client.toolbox.IToolTab;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxRegistry;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Visual quest-line designer screen ported from upstream
 * {@code betterquesting.client.gui2.editors.designer.GuiDesigner}.
 */
public class GuiDesigner extends GuiScreenCanvas implements IVolatileScreen, INeedsRefresh, IPEventListener {
    private final QuestViewContext viewContext;
    private IQuestLine questLine;
    private final UUID lineID;

    private PanelToolController toolController;
    private IGuiCanvas cvTray;

    private final List<IToolTab> tabList = new ArrayList<>();
    private PanelTextBox tabTitle;
    private IGuiPanel lastTabPanel;
    private int tabIdx = 0;

    private CanvasQuestLine cvQuest;
    private boolean closedToParent;

    /**
     * Convenience constructor matching upstream signature. Prefer
     * {@link #GuiDesigner(GuiScreen, UUID, IQuestLine)} when {@code line} comes from
     * {@link QuestViewContext#questLines()} (remote multiplayer snapshots allocate fresh instances).
     */
    public GuiDesigner(GuiScreen parent, IQuestLine line) {
        this(parent, resolveLineId(QuestViewContext.live(), line), line, QuestViewContext.live());
    }

    public GuiDesigner(GuiScreen parent, UUID lineId, IQuestLine line) {
        this(parent, lineId, line, QuestViewContext.live());
    }

    public GuiDesigner(GuiScreen parent, UUID lineId, IQuestLine line, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.questLine = line;
        this.lineID = lineId != null ? lineId : resolveLineId(this.viewContext, line);
        this.tabList.addAll(ToolboxRegistry.INSTANCE.getAllTabs());
    }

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
        this.questLine = findLineById(lineID);

        if (questLine == null) {
            PanelToolController.clearSelectionState();
            closedToParent = true;
            if (mc != null) {
                openScreen(parent);
            }
            return;
        }

        closedToParent = false;
        if (cvQuest == null) return;

        int sx = cvQuest.getScrollX();
        int sy = cvQuest.getScrollY();
        float z = cvQuest.getZoom();
        cvQuest.setQuestLine(questLine);
        cvQuest.setQuestLineId(lineID);
        cvQuest.setZoom(z); // Always set the scale before attempting to scroll
        cvQuest.setScrollX(sx);
        cvQuest.setScrollY(sy);

        if (toolController != null) {
            toolController.refreshCanvas();
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }

        // Background panel
        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 96, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvTray = new CanvasTextured(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-96, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvTray);

        cvBackground.addPanel(
            new PanelButton(
                new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
                0,
                QuestTranslation.translate("gui.done")));

        PanelGeneric pnFrame = new PanelGeneric(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0),
            PresetTexture.AUX_FRAME_0.getTexture());
        cvBackground.addPanel(pnFrame);

        cvQuest = new CanvasQuestLine(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0),
            1,
            viewContext);
        cvQuest.enableBlocking(false); // Designer tools move panels without rebuilding culling regions.
        cvBackground.addPanel(cvQuest);
        cvQuest.setQuestLine(questLine);
        cvQuest.setQuestLineId(lineID);

        PanelButton btnTabLeft = new PanelButton(
            new GuiTransform(new GuiAnchor(0F, 0F, 0.5F, 0F), new GuiPadding(16, 32, 0, -40), 0),
            2,
            "") {
            @Override
            public void onButtonClick() {
                tabIdx--;
                refreshToolTab();
            }
        };
        btnTabLeft.setIcon(PresetIcon.ICON_LEFT.getTexture());
        cvTray.addPanel(btnTabLeft);

        PanelButton btnTabRight = new PanelButton(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(0, 32, 16, -40), 0),
            3,
            "") {
            @Override
            public void onButtonClick() {
                tabIdx++;
                refreshToolTab();
            }
        };
        btnTabRight.setIcon(PresetIcon.ICON_RIGHT.getTexture());
        cvTray.addPanel(btnTabRight);

        tabTitle = new PanelTextBox(new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(16, 20, 16, -32), 0), "?")
            .setAlignment(1)
            .setColor(PresetColor.TEXT_HEADER.getColor());
        cvTray.addPanel(tabTitle);

        if (toolController != null) {
            cvBackground.addPanel(toolController);
            cvQuest.setScrollDriverX(toolController.getScrollX());
            cvQuest.setScrollDriverY(toolController.getScrollY());
            toolController.changeCanvas(cvQuest);
        } else {
            toolController = new PanelToolController(
                new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), -1),
                cvQuest);
            cvBackground.addPanel(toolController);
            cvQuest.setScrollDriverX(toolController.getScrollX());
            cvQuest.setScrollDriverY(toolController.getScrollY());
            toolController.refreshCanvas();
            cvQuest.fitToWindow();
        }

        refreshToolTab();
    }

    @Override
    protected boolean canNavigateBack() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        PEventBroadcaster.INSTANCE.unregister(this);
        super.onGuiClosed();
    }

    private void refreshToolTab() {
        if (lastTabPanel != null) {
            cvTray.removePanel(lastTabPanel);
        }

        if (tabList.isEmpty()) return;
        while (tabIdx < 0) {
            tabIdx += tabList.size();
        }
        tabIdx %= tabList.size();

        IToolTab tab = tabList.get(tabIdx);
        lastTabPanel = tab.getTabGui(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 48, 16, 16), 0),
            cvQuest,
            toolController);
        tabTitle.setText(QuestTranslation.translate(tab.getUnlocalisedName()));

        if (lastTabPanel != null) {
            cvTray.addPanel(lastTabPanel);
        }
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    private void onButtonPress(PEventButton event) {
        IPanelButton btn = event.getButton();
        if (btn.getButtonID() == 0) { // Exit
            PanelToolController.clearSelectionState();
            closedToParent = true;
            if (mc != null) {
                openScreen(this.parent);
            }
        }
    }

    public CanvasQuestLine getCanvas() {
        return cvQuest;
    }

    public PanelToolController getToolController() {
        return toolController;
    }

    public IQuestLine getQuestLine() {
        return questLine;
    }

    public UUID getLineID() {
        return lineID;
    }

    public QuestViewContext getViewContext() {
        return viewContext;
    }

    public boolean isClosedToParent() {
        return closedToParent;
    }
}
