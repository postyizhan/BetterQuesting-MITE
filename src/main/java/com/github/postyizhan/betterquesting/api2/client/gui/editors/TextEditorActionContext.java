package com.github.postyizhan.betterquesting.api2.client.gui.editors;

import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopColorInput;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import java.util.Objects;

/**
 * Decoupled context for text editor actions/macros. {@code GuiTextEditor} (M4) implements
 * {@link Host}.
 */
public class TextEditorActionContext {
    public interface Host {
        String getSelectedText();

        void replaceSelectedText(String text);

        void openPopup(IGuiPanel panel);
    }

    private final Host host;

    public TextEditorActionContext(Host host) {
        this.host = Objects.requireNonNull(host, "host");
    }

    public String getSelectedText() {
        return host.getSelectedText();
    }

    public void replaceSelectedText(String text) {
        host.replaceSelectedText(Objects.requireNonNull(text, "text"));
    }

    public void applyFormatting(String formatting) {
        applyFormatting(Objects.requireNonNull(formatting, "formatting"), getSelectedText());
    }

    public void clearFormatting() {
        String selectedText = getSelectedText();
        replaceSelectedText(selectedText.isEmpty() ? "\u00a7r" : TextFormattingUtils.stripFormatting(selectedText));
    }

    public void openPopup(IGuiPanel panel) {
        host.openPopup(Objects.requireNonNull(panel, "panel"));
    }

    public void openColorPicker(String titleKey, boolean gradient) {
        String selectedText = getSelectedText();
        openPopup(new PopColorInput(
            QuestTranslation.translate(titleKey),
            gradient,
            formatting -> applyFormatting(formatting, selectedText)));
    }

    private void applyFormatting(String formatting, String selectedText) {
        replaceSelectedText(selectedText.isEmpty() ? formatting : formatting + selectedText + "\u00a7r");
    }
}
