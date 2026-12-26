package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.importers.IImporter;
import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsFileBrowser;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.importers.ImportedQuestLines;
import com.github.postyizhan.betterquesting.client.importers.ImportedQuests;
import com.github.postyizhan.betterquesting.client.importers.ImporterRegistry;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.io.File;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Importer selection screen ported from upstream {@code betterquesting.client.gui2.editors.GuiImporters}.
 */
public class GuiImporters extends GuiScreenCanvas implements IPEventListener, ICallback<File[]> {
    private final QuestViewContext viewContext;

    private PanelTextBox impName;
    private CanvasScrolling impDescCV;
    private PanelTextBox impDescTX;
    private PanelButtonStorage<IImporter> impBtn;
    private IImporter lastImport;

    public GuiImporters(GuiScreen parent) {
        this(parent, QuestViewContext.live());
    }

    public GuiImporters(GuiScreen parent, @Nullable QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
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
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.importers")
        ).setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        // === LEFT SIDE ===

        CanvasScrolling cvImports = new CanvasScrolling(
            new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 16, 24), 0));
        cvBackground.addPanel(cvImports);

        int width = cvImports.getTransform().getWidth();
        List<IImporter> impList = ImporterRegistry.INSTANCE.getImporters();

        for (int i = 0; i < impList.size(); i++) {
            IImporter imp = impList.get(i);
            cvImports.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, width, 16, 0),
                1,
                QuestTranslation.translate(imp.getUnlocalisedName()),
                imp));
        }

        PanelVScrollBar scReq = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(0, 0, -8, 0), 0));
        cvBackground.addPanel(scReq);
        scReq.getTransform().setParent(cvImports.getTransform());
        cvImports.setScrollDriverY(scReq);

        // === RIGHT SIDE ===

        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 24), 0));
        cvBackground.addPanel(cvRight);

        impName = new PanelTextBox(new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0), "")
            .setAlignment(1)
            .setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(impName);

        impDescCV = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 24), 0));
        cvRight.addPanel(impDescCV);

        PanelVScrollBar scDesc = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(0, 0, -8, 0), 0));
        cvRight.addPanel(scDesc);
        scDesc.getTransform().setParent(impDescCV.getTransform());
        impDescCV.setScrollDriverY(scDesc);

        width = impDescCV.getTransform().getWidth();
        impDescTX = new PanelTextBox(new GuiRectangle(0, 0, width, 16, 0), "", true)
            .setColor(PresetColor.TEXT_MAIN.getColor());
        impDescCV.addPanel(impDescTX);

        impBtn = new PanelButtonStorage<>(
            new GuiTransform(GuiAlign.BOTTOM_EDGE, new GuiPadding(0, -16, 0, 0), 0),
            2,
            QuestTranslation.translate("betterquesting.btn.import"),
            null);
        impBtn.setActive(false);
        cvRight.addPanel(impBtn);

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

        if (btn.getButtonID() == 0) {
            openScreen(this.parent);
        } else if (btn.getButtonID() == 1) {
            IImporter imp = ((PanelButtonStorage<IImporter>) btn).getStoredValue();
            if (imp == null) {
                return;
            }
            impName.setText(QuestTranslation.translate(imp.getUnlocalisedName()));
            impDescTX.setText(QuestTranslation.translate(imp.getUnlocalisedDescription()));
            impDescCV.refreshScrollBounds();
            impBtn.setStoredValue(imp);
            impBtn.setActive(true);
        } else if (btn.getButtonID() == 2) {
            lastImport = ((PanelButtonStorage<IImporter>) btn).getStoredValue();
            if (lastImport == null) {
                return;
            }
            File startDir = defaultDirectory();
            GuiScreen browser = ThemeRegistry.INSTANCE.getGui(
                PresetGUIs.FILE_EXPLORE,
                new GArgsFileBrowser(this, startDir, this, lastImport.getFileFilter(), true));
            if (browser == null) {
                browser = new GuiFileBrowser(this, this, startDir, lastImport.getFileFilter()).allowMultiSelect(true);
            }
            openScreen(browser);
        }
    }

    public void setLastImporter(@Nullable IImporter importer) {
        this.lastImport = importer;
    }

    @Override
    public void setValue(File[] files) {
        if (files == null || files.length <= 0 || lastImport == null) {
            return;
        }

        ImportedQuests questDB = new ImportedQuests();
        IQuestLineDatabase lineDB = new ImportedQuestLines();

        lastImport.loadFiles(questDB, lineDB, files);

        if (questDB.size() > 0 || lineDB.size() > 0) {
            viewContext.importQuests(questDB, lineDB);
            openScreen(this.parent);
        }
    }

    private static File defaultDirectory() {
        File cwd = new File(".").getAbsoluteFile();
        File parent = cwd.getParentFile();
        return parent != null ? parent : cwd;
    }
}
