package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestSearch;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.misc.QuestSearchEntry;
import java.util.function.Consumer;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Quest search screen ported from upstream
 * {@code betterquesting.client.gui2.GuiQuestSearch} (lines 26-125).
 */
public class GuiQuestSearch extends GuiScreenCanvas {
    private final QuestViewContext viewContext;
    private String prevSearch;
    private Consumer<QuestSearchEntry> callback;

    public GuiQuestSearch(GuiScreen parent) {
        this(parent, QuestViewContext.live());
    }

    public GuiQuestSearch(GuiScreen parent, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        try {
            Keyboard.enableRepeatEvents(true);
        } catch (RuntimeException | LinkageError ignored) {
        }

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        CanvasEmpty cvInner = new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(8, 8, 8, 8), 0));
        cvBackground.addPanel(cvInner);

        PanelButton btnExit = new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back"));
        btnExit.setClickAction(b -> displayParent());
        cvInner.addPanel(btnExit);

        cvInner.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.search")
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));

        PanelTextField<String> searchBox = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 8, -32), 0),
            "",
            FieldFilterString.INSTANCE);
        searchBox.setWatermark("Search...");
        searchBox.lockFocus(true);
        searchBox.enableClearingOnRightClick(true);
        cvInner.addPanel(searchBox);

        CanvasQuestSearch canvasQuestSearch = new CanvasQuestSearch(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 32, 8, 24), 0),
            viewContext);
        canvasQuestSearch.setQuestOpenCallback(entry -> {
            acceptCallback(entry);
            GuiHome.bookmark = new GuiQuest(parent, entry.getQuest().getKey(), viewContext);
            openScreen(GuiHome.bookmark);
        });
        canvasQuestSearch.setQuestHighlightCallback(entry -> {
            displayParent();
            acceptCallback(entry);
        });
        cvInner.addPanel(canvasQuestSearch);

        searchBox.setCallback(text -> {
            this.prevSearch = text;
            canvasQuestSearch.setSearchFilter(text);
        });

        PanelVScrollBar scDb = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 32, 0, 24), 0));
        cvInner.addPanel(scDb);
        canvasQuestSearch.setScrollDriverY(scDb);

        if (this.prevSearch != null) {
            searchBox.setText(this.prevSearch);
            searchBox.setCursorPosition(Integer.MAX_VALUE);
            canvasQuestSearch.setSearchFilter(this.prevSearch);
        }
    }

    public void setCallback(Consumer<QuestSearchEntry> callback) {
        this.callback = callback;
    }

    private void acceptCallback(QuestSearchEntry entry) {
        if (callback != null) {
            callback.accept(entry);
        }
    }
}
