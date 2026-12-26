package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasFileDirectory;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import java.io.File;
import java.io.FileFilter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * File browser screen ported from upstream {@code betterquesting.client.gui2.editors.GuiFileBrowser}.
 */
public class GuiFileBrowser extends GuiScreenCanvas implements IPEventListener {
    private final ICallback<File[]> callback;
    private final FileFilter filter;
    private final List<File> selList = new ArrayList<>();
    private PanelTextBox txtTitle;
    private File curDirectory;

    private CanvasScrolling cvSelected;
    private CanvasFileDirectory cvDirectory;
    private PanelTextField<String> searchBox;
    private boolean multiSelect = true;

    public GuiFileBrowser(GuiScreen parent, ICallback<File[]> callback, @Nullable File directory,
        @Nullable FileFilter filter) {
        super(parent);
        this.callback = callback;
        this.curDirectory = normalizeDirectory(directory);
        this.filter = filter;
    }

    public GuiFileBrowser allowMultiSelect(boolean enable) {
        this.multiSelect = enable;
        if (!enable && selList.size() > 1) {
            File last = selList.get(selList.size() - 1);
            selList.clear();
            selList.add(last);
            refreshSelected();
            if (cvDirectory != null) {
                cvDirectory.refreshSearch();
            }
        }
        return this;
    }

    public boolean isMultiSelect() {
        return multiSelect;
    }

    public File getCurrentDirectory() {
        return curDirectory;
    }

    public List<File> getSelectedFiles() {
        return Collections.unmodifiableList(selList);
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

        txtTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            curDirectory == null ? "*" : curDirectory.getAbsolutePath()
        ).setAlignment(1);
        txtTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txtTitle);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.done")));

        // === LEFT SIDE ===

        CanvasEmpty cvLeft = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 8, 24), 0));
        cvBackground.addPanel(cvLeft);

        PanelTextBox txtSelection = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.selection")
        ).setAlignment(1);
        txtSelection.setColor(PresetColor.TEXT_MAIN.getColor());
        cvLeft.addPanel(txtSelection);

        cvSelected = new CanvasScrolling(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 0), 0));
        cvLeft.addPanel(cvSelected);

        PanelVScrollBar scReq = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 16, 0, 0), 0));
        cvLeft.addPanel(scReq);
        cvSelected.setScrollDriverY(scReq);

        // === RIGHT SIDE ===

        CanvasEmpty cvRight = new CanvasEmpty(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 24), 0));
        cvBackground.addPanel(cvRight);

        PanelTextBox txtFolder = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.folder")
        ).setAlignment(1);
        txtFolder.setColor(PresetColor.TEXT_MAIN.getColor());
        cvRight.addPanel(txtFolder);

        searchBox = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(16, 16, 8, -32), 0),
            "",
            FieldFilterString.INSTANCE);
        searchBox.setWatermark("Search...");
        cvRight.addPanel(searchBox);

        cvDirectory = new CanvasFileDirectory(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 32, 8, 0), 0),
            curDirectory,
            filter) {
            @Override
            protected boolean addResult(File entry, int index, int width) {
                if (entry == null) {
                    return false;
                }
                if (!entry.isDirectory()) {
                    PanelButtonStorage<File> btnAdd = new PanelButtonStorage<>(
                        new GuiRectangle(0, index * 16, 16, 16, 0),
                        -1,
                        "",
                        entry);
                    btnAdd.setIcon(PresetIcon.ICON_POSITIVE.getTexture());
                    btnAdd.setActive(!selList.contains(entry));
                    btnAdd.setCallback(value -> selectFile(value));
                    this.addPanel(btnAdd);
                } else {
                    // Keeps the scrolling region's left side from auto-cropping when no files are present to select.
                    this.addPanel(new PanelGeneric(new GuiRectangle(0, index * 16, 16, 16, 0), null));
                }

                String label = curDirectory == null ? entry.getAbsolutePath() : entry.getName();
                PanelButtonStorage<File> btnEntry = new PanelButtonStorage<>(
                    new GuiRectangle(16, index * 16, Math.max(0, width - 32), 16, 0),
                    -1,
                    label,
                    entry);
                btnEntry.setActive(entry.isDirectory());
                btnEntry.setCallback(value -> navigateTo(value));
                this.addPanel(btnEntry);

                this.addPanel(new PanelGeneric(
                    new GuiRectangle(Math.max(0, width - 16), index * 16, 16, 16, 0),
                    entry.isDirectory()
                        ? PresetIcon.ICON_FOLDER_OPEN.getTexture()
                        : PresetIcon.ICON_FILE.getTexture()));

                return true;
            }
        };
        cvRight.addPanel(cvDirectory);

        searchBox.setCallback(cvDirectory::setSearchFilter);

        PanelVScrollBar scDb = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 32, 0, 0), 0));
        cvRight.addPanel(scDb);
        cvDirectory.setScrollDriverY(scDb);

        PanelButton btnUp = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 0, 16, 16, 16, 0), -1, "") {
            @Override
            public void onButtonClick() {
                navigateUp();
            }
        };
        btnUp.setIcon(PresetIcon.ICON_DIR_UP.getTexture());
        cvRight.addPanel(btnUp);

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

        refreshSelected();
    }

    public void selectFile(@Nullable File file) {
        if (file == null || file.isDirectory()) {
            return;
        }
        if (!multiSelect) {
            selList.clear();
        }
        if (!selList.contains(file)) {
            selList.add(file);
        }
        refreshSelected();
        if (cvDirectory != null) {
            cvDirectory.refreshSearch();
        }
    }

    public void removeSelectedFile(@Nullable File file) {
        if (file == null) {
            return;
        }
        if (selList.remove(file)) {
            refreshSelected();
            if (cvDirectory != null) {
                cvDirectory.refreshSearch();
            }
        }
    }

    public void navigateTo(@Nullable File directory) {
        curDirectory = normalizeDirectory(directory);
        if (cvDirectory != null) {
            cvDirectory.setCurDirectory(curDirectory);
        }
        if (txtTitle != null) {
            txtTitle.setText(curDirectory == null ? "*" : curDirectory.getAbsolutePath());
        }
    }

    public void navigateUp() {
        if (curDirectory == null) {
            return;
        }
        curDirectory = curDirectory.getParentFile();
        if (cvDirectory != null) {
            cvDirectory.setCurDirectory(curDirectory);
        }
        if (txtTitle != null) {
            txtTitle.setText(curDirectory == null ? "*" : curDirectory.getAbsolutePath());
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
        if (btn.getButtonID() == 0) {
            File[] chosen = selList.toArray(new File[0]);
            openScreen(this.parent);
            if (callback != null) {
                callback.setValue(chosen);
            }
        }
    }

    private void refreshSelected() {
        if (cvSelected == null) {
            return;
        }
        cvSelected.resetCanvas();

        int width = cvSelected.getTransform().getWidth();
        for (int i = 0; i < selList.size(); i++) {
            File f = selList.get(i);
            PanelButton btnSel = new PanelButton(
                new GuiRectangle(0, i * 16, Math.max(0, width - 16), 16, 0),
                -1,
                f.getName());
            btnSel.setActive(false);
            cvSelected.addPanel(btnSel);

            PanelButtonStorage<File> btnRemove = new PanelButtonStorage<>(
                new GuiRectangle(Math.max(0, width - 16), i * 16, 16, 16, 0),
                -1,
                "",
                f);
            btnRemove.setIcon(PresetIcon.ICON_NEGATIVE.getTexture());
            btnRemove.setCallback(this::removeSelectedFile);
            cvSelected.addPanel(btnRemove);
        }
        cvSelected.refreshScrollBounds();
    }

    @Nullable
    private static File normalizeDirectory(@Nullable File directory) {
        if (directory == null) {
            return null;
        }
        File abs = directory.getAbsoluteFile();
        if (abs.exists() && !abs.isDirectory()) {
            return abs.getParentFile();
        }
        return abs;
    }
}
