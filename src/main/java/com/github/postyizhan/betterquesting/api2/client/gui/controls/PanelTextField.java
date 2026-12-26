package com.github.postyizhan.betterquesting.api2.client.gui.controls;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.FloatSimpleIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.ChatAllowedCharacters;
import net.minecraft.FontRenderer;
import net.minecraft.GuiScreen;
import net.minecraft.MathHelper;
import net.minecraft.Minecraft;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public class PanelTextField<T> implements IGuiPanel {
    private final IGuiRect transform;
    private boolean enabled = true;

    private final IGuiTexture[] texState = new IGuiTexture[3];
    private final IGuiColor[] colStates = new IGuiColor[3];
    private IGuiColor colHighlight;
    private IGuiColor colWatermark;

    private boolean lockFocus = false;
    private boolean isFocused = false;
    private boolean isActive = true;
    private boolean canWrap = false;
    private boolean clearOnRightClick = false;
    private int maxLength = 32;

    private String text;
    private TextDisplayText displayText = TextDisplayText.identity("");
    private Function<String, TextDisplayText> displayFormatter = TextDisplayText::identity;
    private String watermark = "";

    private int selectStart = 0;
    private int selectEnd = 0;
    private boolean dragging = false;
    private final GuiRectangle cursorLine = new GuiRectangle(4, 4, 1, 8);

    private IValueIO<Float> scrollX;
    private IValueIO<Float> scrollY;
    private int scrollWidth = 0;
    private int scrollHeight = 0;
    private List<String> visualLines = Collections.emptyList();
    private int visualLinesWidth = -1;
    private int preferredCursorX = -1;

    private final IFieldFilter<T> filter;
    private ICallback<T> callback;

    public PanelTextField(IGuiRect rect, String text, IFieldFilter<T> filter) {
        this.transform = rect;
        this.cursorLine.setParent(this.transform);
        this.filter = filter;

        this.setTextures(
            PresetTexture.TEXT_BOX_0.getTexture(),
            PresetTexture.TEXT_BOX_1.getTexture(),
            PresetTexture.TEXT_BOX_2.getTexture());
        this.setMainColors(
            PresetColor.TEXT_AUX_0.getColor(),
            PresetColor.TEXT_AUX_0.getColor(),
            PresetColor.TEXT_AUX_0.getColor());
        this.setAuxColors(PresetColor.TEXT_WATERMARK.getColor(), PresetColor.TEXT_HIGHLIGHT.getColor());

        this.scrollX = new FloatSimpleIO();
        this.scrollY = new FloatSimpleIO();
        this.setText(text);
    }

    public PanelTextField<T> setCallback(ICallback<T> callback) {
        this.callback = callback;
        return this;
    }

    public PanelTextField<T> setTextures(IGuiTexture disabled, IGuiTexture idle, IGuiTexture focused) {
        this.texState[0] = disabled;
        this.texState[1] = idle;
        this.texState[2] = focused;
        return this;
    }

    public PanelTextField<T> setMainColors(IGuiColor disabled, IGuiColor idle, IGuiColor focused) {
        this.colStates[0] = disabled;
        this.colStates[1] = idle;
        this.colStates[2] = focused;
        return this;
    }

    public PanelTextField<T> setAuxColors(IGuiColor watermark, IGuiColor highlight) {
        this.colWatermark = watermark;
        this.colHighlight = highlight;
        return this;
    }

    public PanelTextField<T> setMaxLength(int size) {
        this.maxLength = size;
        return this;
    }

    public PanelTextField<T> enableWrapping(boolean state) {
        this.canWrap = state;
        updateScrollBounds();
        return this;
    }

    public PanelTextField<T> enableClearingOnRightClick(boolean state) {
        this.clearOnRightClick = state;
        return this;
    }

    public void lockFocus(boolean state) {
        this.lockFocus = state;
        if (state) {
            this.isFocused = true;
        }
    }

    public PanelTextField<T> setScrollDriverX(IValueIO<Float> driver) {
        this.scrollX = driver;
        return this;
    }

    public PanelTextField<T> setScrollDriverY(IValueIO<Float> driver) {
        this.scrollY = driver;
        return this;
    }

    public int getScrollX() {
        return scrollWidth <= 0 ? 0 : (int) (scrollWidth * scrollX.readValue());
    }

    public int getScrollY() {
        return scrollHeight <= 0 ? 0 : (int) (scrollHeight * scrollY.readValue());
    }

    public boolean hasVerticalScroll() {
        return scrollHeight > 0;
    }

    public void setScrollX(int value) {
        if (scrollWidth <= 0) {
            scrollX.writeValue(0F);
            return;
        }
        scrollX.writeValue(MathHelper.clamp_int(value, 0, scrollWidth) / (float) scrollWidth);
    }

    public void setScrollY(int value) {
        if (scrollHeight <= 0) {
            scrollY.writeValue(0F);
            return;
        }
        scrollY.writeValue(MathHelper.clamp_int(value, 0, scrollHeight) / (float) scrollHeight);
    }

    public void setActive(boolean state) {
        this.isActive = state;
    }

    public boolean isActive() {
        return this.isActive;
    }

    public boolean isFocused() {
        return this.isFocused;
    }

    public PanelTextField<T> setWatermark(String text) {
        this.watermark = text;
        return this;
    }

    public PanelTextField<T> setDisplayFormatter(Function<String, TextDisplayText> formatter) {
        this.displayFormatter = Objects.requireNonNull(formatter, "formatter");
        updateDisplayText();
        updateScrollBounds();
        return this;
    }

    public void setText(String text) {
        this.text = filter.filterText(text == null ? "" : text);
        invalidateVisualLines();
        updateDisplayText();
        updateScrollBounds();
        setCursorPosition(0);
    }

    public String getRawText() {
        return this.text;
    }

    public int getSelectionStart() {
        return selectStart;
    }

    public int getSelectionEnd() {
        return selectEnd;
    }

    public T getValue() {
        return this.filter.parseValue(getRawText());
    }

    public String getSelectedText() {
        int l = Math.min(selectStart, selectEnd);
        int r = Math.max(selectStart, selectEnd);
        return text.substring(l, r);
    }

    public void writeText(String in) {
        StringBuilder out = new StringBuilder();
        int l = Math.min(selectStart, selectEnd);
        int r = Math.max(selectStart, selectEnd);
        int space = this.maxLength - text.length() - (l - r);

        if (!text.isEmpty()) {
            out.append(text, 0, l);
        }

        int used;
        if (space < 0) {
            used = 0;
        } else if (space < in.length()) {
            out.append(in, 0, space);
            used = space;
        } else {
            out.append(in);
            used = in.length();
        }

        if (!text.isEmpty() && r < text.length()) {
            out.append(text, r, text.length());
        }

        String acceptedPrefix = filter.filterText(out.substring(0, l + used));
        this.text = filter.filterText(out.toString());
        invalidateVisualLines();
        updateDisplayText();
        updateScrollBounds();
        setCursorPosition(acceptedPrefix.length());

        if (callback != null) {
            callback.setValue(filter.parseValue(this.text));
        }
    }

    public void deleteWords(int num) {
        if (!this.text.isEmpty()) {
            if (this.selectEnd != this.selectStart) {
                this.writeText("");
            } else {
                this.deleteFromCursor(this.getNthWordFromCursor(num) - this.selectStart);
            }
        }
    }

    public void deleteFromCursor(int num) {
        if (!this.text.isEmpty()) {
            if (this.selectEnd != this.selectStart) {
                this.writeText("");
            } else {
                boolean flag = num < 0;
                int i = flag ? this.selectStart + num : this.selectStart;
                int j = flag ? this.selectStart : this.selectStart + num;
                String s = "";
                if (i >= 0) s = this.text.substring(0, i);
                if (j < this.text.length()) s = s + this.text.substring(j);

                this.text = filter.filterText(s);
                invalidateVisualLines();
                updateDisplayText();
                updateScrollBounds();
                if (flag) this.moveCursorBy(num);

                if (callback != null) {
                    callback.setValue(filter.parseValue(this.text));
                }
            }
        }
    }

    public int getNthWordFromCursor(int numWords) {
        return this.getNthWordFromPos(numWords, this.selectStart);
    }

    public int getNthWordFromPos(int n, int pos) {
        return this.getNthWordFromPosWS(n, pos, true);
    }

    public int getNthWordFromPosWS(int n, int pos, boolean skipWs) {
        int i = pos;
        boolean flag = n < 0;
        int j = Math.abs(n);

        for (int k = 0; k < j; ++k) {
            if (!flag) {
                int l = this.text.length();
                i = this.text.indexOf(32, i);
                if (i == -1) {
                    i = l;
                } else {
                    while (skipWs && i < l && this.text.charAt(i) == ' ') ++i;
                }
            } else {
                while (skipWs && i > 0 && this.text.charAt(i - 1) == ' ') --i;
                while (i > 0 && this.text.charAt(i - 1) != ' ') --i;
            }
        }
        return i;
    }

    public void moveCursorBy(int num) {
        this.setCursorPosition(this.selectEnd + num);
    }

    public void setCursorPosition(int pos) {
        preferredCursorX = -1;
        this.selectStart = MathHelper.clamp_int(pos, 0, this.text.length());
        this.setSelectionPos(this.selectStart);
    }

    @Override
    public boolean onKeyTyped(char typedChar, int keyCode) {
        if (!this.isFocused) return false;
        if (keyCode != 200 && keyCode != 208) preferredCursorX = -1;

        if (keyCode == 30 && isKeyComboCtrl()) {
            this.setCursorPosition(text.length());
            this.setSelectionPos(0);
            return true;
        } else if (keyCode == 46 && isKeyComboCtrl()) {
            GuiScreen.setClipboardString(this.getSelectedText());
            return true;
        } else if (keyCode == 47 && isKeyComboCtrl()) {
            if (this.isActive) this.writeText(GuiScreen.getClipboardString());
            return true;
        } else if (keyCode == 45 && isKeyComboCtrl()) {
            GuiScreen.setClipboardString(this.getSelectedText());
            if (this.isActive) this.writeText("");
            return true;
        }

        switch (keyCode) {
            case 14 -> {
                if (this.isActive) {
                    if (GuiScreen.isCtrlKeyDown()) this.deleteWords(-1);
                    else this.deleteFromCursor(-1);
                }
                return true;
            }
            case 28 -> {
                if (canWrap && this.isActive) this.writeText("\n");
                return true;
            }
            case 199 -> {
                if (GuiScreen.isShiftKeyDown()) this.setSelectionPos(0);
                else this.setCursorPosition(0);
                return true;
            }
            case 203 -> {
                if (GuiScreen.isShiftKeyDown()) {
                    this.setSelectionPos(GuiScreen.isCtrlKeyDown() ? this.getNthWordFromPos(-1, selectEnd) : selectEnd - 1);
                } else if (GuiScreen.isCtrlKeyDown()) {
                    this.setCursorPosition(this.getNthWordFromCursor(-1));
                } else {
                    this.moveCursorBy(-1);
                }
                return true;
            }
            case 205 -> {
                if (GuiScreen.isShiftKeyDown()) {
                    this.setSelectionPos(GuiScreen.isCtrlKeyDown() ? this.getNthWordFromPos(1, selectEnd) : selectEnd + 1);
                } else if (GuiScreen.isCtrlKeyDown()) {
                    this.setCursorPosition(this.getNthWordFromCursor(1));
                } else {
                    this.moveCursorBy(1);
                }
                return true;
            }
            case 207 -> {
                if (GuiScreen.isShiftKeyDown()) this.setSelectionPos(this.text.length());
                else this.setCursorPosition(text.length());
                return true;
            }
            case 200 -> {
                moveCursorVertically(-1, GuiScreen.isShiftKeyDown());
                return true;
            }
            case 208 -> {
                moveCursorVertically(1, GuiScreen.isShiftKeyDown());
                return true;
            }
            case 211 -> {
                if (this.isActive) {
                    if (GuiScreen.isCtrlKeyDown()) this.deleteWords(1);
                    else this.deleteFromCursor(1);
                }
                return true;
            }
            default -> {
                if (ChatAllowedCharacters.isAllowedCharacter(typedChar)) {
                    if (this.isActive) this.writeText(Character.toString(typedChar));
                    return true;
                }
                return false;
            }
        }
    }

    private static boolean isKeyComboCtrl() {
        return GuiScreen.isCtrlKeyDown() && !GuiScreen.isShiftKeyDown()
            && !(Keyboard.isKeyDown(56) || Keyboard.isKeyDown(184));
    }

    private static FontRenderer currentFontRenderer() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            return mc == null ? null : mc.fontRenderer;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private List<String> getVisualLines(FontRenderer font) {
        int width = Math.max(1, getTransform().getWidth() - 8);
        if (visualLinesWidth != width) {
            visualLines = RenderUtils.splitStringWithoutFormat(displayText.getText(), width, font);
            visualLinesWidth = width;
        }
        return visualLines;
    }

    private void invalidateVisualLines() {
        visualLines = Collections.emptyList();
        visualLinesWidth = -1;
    }

    private void moveCursorVertically(int direction, boolean extendSelection) {
        if (!canWrap || text.isEmpty()) return;
        FontRenderer font = currentFontRenderer();
        if (font == null) return;

        List<String> lines = getVisualLines(font);
        int currentPosition = displayText.getDisplayIndex(selectEnd);
        int currentLine = 0;
        int currentLineStart = 0;
        String activeFormatting = "";

        for (; currentLine < lines.size(); currentLine++) {
            String line = lines.get(currentLine);
            int currentLineEnd = currentLineStart + line.length();
            if (currentPosition < currentLineEnd || currentLine == lines.size() - 1) {
                break;
            }
            currentLineStart = currentLineEnd;
            activeFormatting = TextFormattingUtils.getFormatFromString(activeFormatting + line);
        }

        int targetLine = MathHelper.clamp_int(currentLine + direction, 0, lines.size() - 1);
        if (targetLine == currentLine) return;

        String currentLineText = lines.get(currentLine);
        int currentLineOffset = MathHelper.clamp_int(currentPosition - currentLineStart, 0, currentLineText.length());
        int targetColumn = preferredCursorX;
        if (targetColumn < 0) {
            targetColumn = RenderUtils
                .getStringWidth(activeFormatting + currentLineText.substring(0, currentLineOffset), font);
            preferredCursorX = targetColumn;
        }

        int targetLineStart = 0;
        String targetFormatting = "";
        for (int index = 0; index < targetLine; index++) {
            String line = lines.get(index);
            targetLineStart += line.length();
            targetFormatting = TextFormattingUtils.getFormatFromString(targetFormatting + line);
        }

        String targetLineText = lines.get(targetLine);
        int targetLineOffset = RenderUtils.getCursorPos(targetFormatting + targetLineText, targetColumn, font)
            - targetFormatting.length();
        int targetPosition = displayText
            .getSourceIndex(targetLineStart + MathHelper.clamp_int(targetLineOffset, 0, targetLineText.length()));

        if (extendSelection) setSelectionPos(targetPosition);
        else setCursorPosition(targetPosition);
        preferredCursorX = targetColumn;
    }

    public void setSelectionPos(int position) {
        int clamped = MathHelper.clamp_int(position, 0, this.text.length());
        if (selectEnd == clamped) return;

        this.selectEnd = clamped;
        FontRenderer font = currentFontRenderer();
        if (font == null) return;

        if (canWrap) {
            List<String> lines = getVisualLines(font);
            int displaySelectionEnd = displayText.getDisplayIndex(selectEnd);
            String lastFormat = "";
            int idx = 0;
            int y = 0;
            int x = 0;
            for (; y < lines.size(); y++) {
                String s = lines.get(y);
                if (displaySelectionEnd >= idx
                    && displaySelectionEnd < idx + s.length() + (y == lines.size() - 1 ? 1 : 0)) {
                    x = RenderUtils.getStringWidth(lastFormat + s.substring(0, displaySelectionEnd - idx), font);
                    break;
                }
                idx += s.length();
                lastFormat = TextFormattingUtils.getFormatFromString(lastFormat + s);
            }

            y *= font.FONT_HEIGHT;
            int sy = getScrollY();
            if (y < sy) setScrollY(y);
            else if (y > sy + (transform.getHeight() - 8) - font.FONT_HEIGHT) {
                setScrollY(y - (transform.getHeight() - 8) + font.FONT_HEIGHT);
            }

            cursorLine.x = x + 4;
            cursorLine.y = y + 4;
            cursorLine.w = 1;
            cursorLine.h = font.FONT_HEIGHT;
        } else {
            int displaySelectionEnd = displayText.getDisplayIndex(selectEnd);
            int x = RenderUtils.getStringWidth(displayText.getText().substring(0, displaySelectionEnd), font);
            int sx = getScrollX();
            if (x < sx) setScrollX(x);
            else if (x > sx + (transform.getWidth() - 8)) setScrollX(x - (transform.getWidth() - 8));

            cursorLine.x = x + 4;
            cursorLine.y = 4;
            cursorLine.w = 1;
            cursorLine.h = font.FONT_HEIGHT;
        }
    }

    public void updateScrollBounds() {
        FontRenderer font = currentFontRenderer();
        if (font == null) return;

        int prevX = getScrollX();
        int prevY = getScrollY();
        if (!canWrap) {
            scrollHeight = 0;
            scrollWidth = Math
                .max(0, RenderUtils.getStringWidth(displayText.getText(), font) - (transform.getWidth() - 8));
        } else {
            scrollWidth = 0;
            scrollHeight = Math.max(
                0,
                (RenderUtils.splitString(displayText.getText(), transform.getWidth() - 8, font)
                    .size() * font.FONT_HEIGHT) - (transform.getHeight() - 8));
        }
        setScrollX(prevX);
        setScrollY(prevY);
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Override
    public void initPanel() {
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRenderer;

        if (isActive && dragging && Mouse.isButtonDown(0)) {
            if (canWrap) {
                setSelectionPos(displayText.getSourceIndex(RenderUtils.getCursorPos(
                    displayText.getText(),
                    mx - (transform.getX() + 4) + getScrollX(),
                    my - (transform.getY() + 4) + getScrollY(),
                    transform.getWidth() - 8,
                    font)));
            } else {
                setSelectionPos(displayText.getSourceIndex(RenderUtils.getCursorPos(
                    displayText.getText(),
                    mx - (transform.getX() + 4) + getScrollX(),
                    font)));
            }
        } else if (dragging) {
            dragging = false;
        }

        IGuiRect bounds = this.getTransform();
        int state = !this.isActive() ? 0 : (isFocused ? 2 : 1);
        IGuiTexture t = texState[state];
        GL11.glPushMatrix();

        if (t != null) {
            t.drawTexture(bounds.getX(), bounds.getY(), bounds.getWidth(), bounds.getHeight(), 0F, partialTick);
        }

        RenderUtils.startScissor(bounds);
        try {
            GL11.glTranslatef(-getScrollX(), -getScrollY(), 0);
            if (text.isEmpty()) {
                if (!isFocused) {
                    font.drawString(watermark, bounds.getX() + 4, bounds.getY() + 4, colWatermark.getRGB(), false);
                }
            } else {
                IGuiColor c = colStates[state];
                String renderedText = displayText.getText();
                int displaySelectionStart = displayText.getDisplayIndex(selectStart);
                int displaySelectionEnd = displayText.getDisplayIndex(selectEnd);

                if (!canWrap) {
                    RenderUtils.drawHighlightedString(
                        font, renderedText, bounds.getX() + 4, bounds.getY() + 4,
                        c.getRGB(), false, colHighlight.getRGB(), displaySelectionStart, displaySelectionEnd);
                } else {
                    RenderUtils.drawHighlightedSplitString(
                        font, renderedText, bounds.getX() + 4, bounds.getY() + 4, bounds.getWidth() - 8,
                        c.getRGB(), false, colHighlight.getRGB(), displaySelectionStart, displaySelectionEnd);
                }
            }

            if (isFocused && selectStart == selectEnd && (System.currentTimeMillis() / 500L) % 2 == 0) {
                RenderUtils.drawHighlightBox(cursorLine, colHighlight);
            }
        } finally {
            RenderUtils.endScissor();
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int button) {
        if (transform.contains(mx, my)) {
            if (!this.isFocused) {
                this.isFocused = true;
                updateScrollBounds();
            }

            if (this.isActive && button == 1 && clearOnRightClick) {
                setText("");
                if (callback != null) {
                    callback.setValue(filter.parseValue(this.text));
                }
            }

            FontRenderer font = currentFontRenderer();
            if (font != null) {
                if (canWrap) {
                    setCursorPosition(displayText.getSourceIndex(RenderUtils.getCursorPos(
                        displayText.getText(),
                        mx - (transform.getX() + 4) + getScrollX(),
                        my - (transform.getY() + 4) + getScrollY(),
                        transform.getWidth() - 8,
                        font)));
                } else {
                    setCursorPosition(displayText.getSourceIndex(RenderUtils.getCursorPos(
                        displayText.getText(),
                        mx - (transform.getX() + 4) + getScrollX(),
                        font)));
                }
            }
            dragging = true;
            return true;
        } else if (this.isFocused && !lockFocus) {
            this.isFocused = false;
            if (this.text != null && !this.text.isEmpty()) {
                this.text = filter.parseValue(this.text).toString();
            }
            invalidateVisualLines();
            updateDisplayText();
        }
        return false;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int button) {
        return isFocused && dragging;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        if (!isFocused || !transform.contains(mx, my)) return false;
        if (canWrap) {
            setScrollY(getScrollY() + (scroll * 4));
            return true;
        }
        return false;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return null;
    }

    private void updateDisplayText() {
        displayText = Objects.requireNonNull(displayFormatter.apply(text), "displayFormatter result");
        invalidateVisualLines();
    }

    public static class TextDisplayText {
        private final String text;
        private final int[] sourceToDisplay;

        public TextDisplayText(String text, int[] sourceToDisplay) {
            this.text = Objects.requireNonNull(text, "text");
            this.sourceToDisplay = Objects.requireNonNull(sourceToDisplay, "sourceToDisplay");
            if (sourceToDisplay.length == 0) {
                throw new IllegalArgumentException("sourceToDisplay must contain the end position");
            }
        }

        public static TextDisplayText identity(String source) {
            int[] sourceToDisplay = new int[source.length() + 1];
            for (int index = 0; index < sourceToDisplay.length; index++) {
                sourceToDisplay[index] = index;
            }
            return new TextDisplayText(source, sourceToDisplay);
        }

        public String getText() {
            return text;
        }

        public int getDisplayIndex(int sourceIndex) {
            return sourceToDisplay[MathHelper.clamp_int(sourceIndex, 0, sourceToDisplay.length - 1)];
        }

        public int getSourceIndex(int displayIndex) {
            int low = 0;
            int high = sourceToDisplay.length - 1;
            int clampedIndex = MathHelper.clamp_int(displayIndex, sourceToDisplay[0], sourceToDisplay[high]);
            while (low <= high) {
                int middle = (low + high) >>> 1;
                int mappedIndex = sourceToDisplay[middle];
                if (mappedIndex < clampedIndex) low = middle + 1;
                else if (mappedIndex > clampedIndex) high = middle - 1;
                else return middle;
            }
            return Math.max(0, high);
        }
    }
}
