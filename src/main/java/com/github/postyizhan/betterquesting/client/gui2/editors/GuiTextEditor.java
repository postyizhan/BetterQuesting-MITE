package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorAction;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorActionContext;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorActionRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorMacro;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Rich-text editor ported from upstream {@code betterquesting.client.gui2.editors.GuiTextEditor}
 * (lines 1-353). Swing {@code JFileChooser} image picking is omitted in favor of a graceful
 * {@link PopMessage} notice until custom resource folder loading is ported.
 */
public class GuiTextEditor extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, TextEditorActionContext.Host {
    private static final TextEditorMacro IMAGE_MACRO = new TextEditorMacro(
        "betterquesting.editor.macro.image",
        "[img height=100]",
        "[/img]");

    private final ICallback<String> callback;
    private final boolean imageSupport;
    private final String textIn;

    private PanelTextField<String> flText;
    private boolean discardOnClose;

    public GuiTextEditor(GuiScreen parent, String text, ICallback<String> callback) {
        this(parent, text, false, callback);
    }

    public GuiTextEditor(GuiScreen parent, String text, boolean imageSupport, ICallback<String> callback) {
        super(parent);
        this.textIn = text == null ? "" : text;
        this.callback = callback;
        this.imageSupport = imageSupport;
    }

    @Override
    public void initPanel() {
        super.initPanel();

        PanelTextField<String> previousTextField = flText;
        String currentText = previousTextField == null ? textIn : previousTextField.getRawText();
        int selectionStart = previousTextField == null ? 0 : previousTextField.getSelectionStart();
        int selectionEnd = previousTextField == null ? 0 : previousTextField.getSelectionEnd();
        int scrollX = previousTextField == null ? 0 : previousTextField.getScrollX();
        int scrollY = previousTextField == null ? 0 : previousTextField.getScrollY();

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        PanelTextBox txTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.edit_text")
        ).setAlignment(1);
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        flText = new PanelTextField<>(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(124, 32, 24, 32), 0),
            currentText,
            FieldFilterString.INSTANCE);
        flText.setDisplayFormatter(new TextEditorSyntaxHighlighter());
        cvBackground.addPanel(flText);
        flText.setMaxLength(Integer.MAX_VALUE);
        flText.enableWrapping(true);
        flText.lockFocus(true);

        PanelVScrollBar scTextScroll = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(0, 0, -8, 0), 0));
        cvBackground.addPanel(scTextScroll);
        scTextScroll.getTransform().setParent(flText.getTransform());
        flText.setScrollDriverY(scTextScroll);
        scTextScroll.setActive(flText.hasVerticalScroll());
        flText.setCallback(value -> scTextScroll.setActive(flText.hasVerticalScroll()));
        flText.setCursorPosition(selectionStart);
        flText.setSelectionPos(selectionEnd);
        flText.setScrollX(scrollX);
        flText.setScrollY(scrollY);

        CanvasScrolling cvFormatList = new CanvasScrolling(
            new GuiTransform(GuiAlign.LEFT_EDGE, new GuiPadding(16, 32, -116, 32), 0));
        cvBackground.addPanel(cvFormatList);

        EnumChatFormatting[] tfValues = EnumChatFormatting.values();
        int macroCount = 0;

        if (imageSupport) {
            cvFormatList.addPanel(new PanelButton(
                new GuiRectangle(0, 16 * macroCount++, 100, 16),
                3,
                QuestTranslation.translate("betterquesting.editor.macro.select_image")));
            cvFormatList.addPanel(createActionButton(macroCount++, IMAGE_MACRO));
        }
        for (TextEditorAction action : TextEditorActionRegistry.getAll()) {
            cvFormatList.addPanel(createActionButton(macroCount++, action));
        }
        for (int i = 0; i < tfValues.length; i++) {
            EnumChatFormatting fmt = tfValues[i];
            cvFormatList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, (i + macroCount) * 16, 100, 16),
                1,
                fmt.toString() + fmt.func_96297_d() + "\u00a7r",
                fmt.toString()));
        }

        PanelVScrollBar scFormatScroll = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(0, 0, -8, 0), 0));
        cvBackground.addPanel(scFormatScroll);
        scFormatScroll.getTransform().setParent(cvFormatList.getTransform());
        cvFormatList.setScrollDriverY(scFormatScroll);
        scFormatScroll.setActive(cvFormatList.getScrollBounds().getHeight() > 0);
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
        } else if (btn.getButtonID() == 1 && btn instanceof PanelButtonStorage<?> storage) {
            String format = ((PanelButtonStorage<String>) storage).getStoredValue();
            String selected = flText.getSelectedText();
            if (selected.isEmpty()) {
                flText.writeText(format);
            } else {
                flText.writeText(format + selected + "\u00a7r");
            }
        } else if (btn.getButtonID() == 2 && btn instanceof PanelButtonStorage<?> storage) {
            TextEditorAction action = ((PanelButtonStorage<TextEditorAction>) storage).getStoredValue();
            action.execute(new TextEditorActionContext(this));
        } else if (btn.getButtonID() == 3) {
            openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
        }
    }

    private static PanelButtonStorage<TextEditorAction> createActionButton(int index, TextEditorAction action) {
        return new PanelButtonStorage<>(
            new GuiRectangle(0, 16 * index, 100, 16),
            2,
            QuestTranslation.translate(action.getTranslationKey()),
            action);
    }

    @Override
    public String getSelectedText() {
        return flText == null ? "" : flText.getSelectedText();
    }

    @Override
    public void replaceSelectedText(String text) {
        if (flText != null) {
            flText.writeText(text);
        }
    }

    public String getRawText() {
        return flText == null ? textIn : flText.getRawText();
    }

    public static String stripFormatting(String text) {
        return TextFormattingUtils.stripFormatting(text);
    }

    @Override
    protected void onConfirmedDiscard() {
        discardOnClose = true;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();

        if (!discardOnClose && callback != null && flText != null) {
            callback.setValue(flText.getRawText());
        }
    }
}
