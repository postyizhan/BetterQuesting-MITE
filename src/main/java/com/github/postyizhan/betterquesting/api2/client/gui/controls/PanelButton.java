package com.github.postyizhan.betterquesting.api2.client.gui.controls;

import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.FontRenderer;
import net.minecraft.MathHelper;
import net.minecraft.Minecraft;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/**
 * Clickable button panel ported for MITE 1.6.4 (uses {@code sndManager.playSoundFX("random.click", ...)}
 * instead of 1.7.10 {@code SoundHandler}/{@code PositionedSoundRecord}).
 */
public class PanelButton implements IPanelButton {
    private final IGuiRect transform;
    private boolean enabled = true;

    private final IGuiTexture[] texStates = new IGuiTexture[3];
    private final IGuiColor[] colStates = new IGuiColor[] {
        new GuiColorStatic(128, 128, 128, 255),
        new GuiColorStatic(255, 255, 255, 255),
        new GuiColorStatic(16777120)
    };
    private IGuiTexture texIcon = null;
    private IGuiColor colIcon = null;
    private int icoPadding = 0;
    private List<String> tooltip = null;
    private boolean txtShadow = true;
    private String btnText;
    private int textAlign = 1;
    private boolean isActive = true;
    private final int btnID;
    private boolean pendingRelease = false;
    private Consumer<PanelButton> clickAction = null;

    public PanelButton(IGuiRect rect, int id, String txt) {
        this.transform = rect;
        this.btnText = txt;
        this.btnID = id;
        this.setTextures(
            PresetTexture.BTN_NORMAL_0.getTexture(),
            PresetTexture.BTN_NORMAL_1.getTexture(),
            PresetTexture.BTN_NORMAL_2.getTexture());
        this.setTextHighlight(
            PresetColor.BTN_DISABLED.getColor(),
            PresetColor.BTN_IDLE.getColor(),
            PresetColor.BTN_HOVER.getColor());
    }

    public PanelButton setClickAction(Consumer<PanelButton> action) {
        this.clickAction = action;
        return this;
    }

    public PanelButton setTextHighlight(IGuiColor disabled, IGuiColor idle, IGuiColor hover) {
        this.colStates[0] = disabled;
        this.colStates[1] = idle;
        this.colStates[2] = hover;
        return this;
    }

    public PanelButton setTextShadow(boolean enabled) {
        this.txtShadow = enabled;
        return this;
    }

    public PanelButton setTextAlignment(int align) {
        this.textAlign = MathHelper.clamp_int(align, 0, 2);
        return this;
    }

    public PanelButton setTextures(IGuiTexture disabled, IGuiTexture idle, IGuiTexture hover) {
        this.texStates[0] = disabled;
        this.texStates[1] = idle;
        this.texStates[2] = hover;
        return this;
    }

    public PanelButton setIcon(IGuiTexture icon) {
        return this.setIcon(icon, 0);
    }

    public PanelButton setIcon(IGuiTexture icon, int padding) {
        return setIcon(icon, null, padding);
    }

    public PanelButton setIcon(IGuiTexture icon, IGuiColor color, int padding) {
        this.texIcon = icon;
        this.colIcon = color;
        this.icoPadding = padding * 2;
        return this;
    }

    public PanelButton setTooltip(List<String> tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    public void setText(String text) {
        this.btnText = text;
    }

    public String getText() {
        return this.btnText;
    }

    @Override
    public int getButtonID() {
        return this.btnID;
    }

    @Override
    public boolean isActive() {
        return this.isActive;
    }

    @Override
    public void setActive(boolean state) {
        this.isActive = state;
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Override
    public void initPanel() {
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        IGuiRect bounds = this.getTransform();
        GL11.glPushMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);
        int curState = !isActive() ? 0 : (bounds.contains(mx, my) ? 2 : 1);

        if (curState == 2 && pendingRelease && Mouse.isButtonDown(0)) {
            curState = 0;
        }

        IGuiTexture t = texStates[curState];
        if (t != null) {
            t.drawTexture(bounds.getX(), bounds.getY(), bounds.getWidth(), bounds.getHeight(), 0F, partialTick);
        }

        if (texIcon != null) {
            int isz = Math.min(bounds.getHeight() - icoPadding, bounds.getWidth() - icoPadding);
            if (isz > 0) {
                int ix = bounds.getX() + (bounds.getWidth() / 2) - (isz / 2);
                int iy = bounds.getY() + (bounds.getHeight() / 2) - (isz / 2);
                if (colIcon != null) {
                    texIcon.drawTexture(ix, iy, isz, isz, 0F, partialTick, colIcon);
                } else {
                    texIcon.drawTexture(ix, iy, isz, isz, 0F, partialTick);
                }
            }
        }

        if (btnText != null && !btnText.isEmpty()) {
            drawCenteredString(
                Minecraft.getMinecraft().fontRenderer,
                btnText,
                bounds.getX(),
                bounds.getY() + bounds.getHeight() / 2 - 4,
                bounds.getWidth(),
                colStates[curState].getRGB(),
                txtShadow,
                textAlign);
        }

        GL11.glPopMatrix();
    }

    private static void drawCenteredString(FontRenderer font, String text, int x, int y, int width, int color,
        boolean shadow, int align) {
        switch (align) {
            case 0 -> font.drawString(text, x + 4, y, color, shadow);
            case 2 -> font.drawString(
                text,
                MathHelper.floor_float(x + width - RenderUtils.getStringWidth(text, font) - 4),
                y,
                color,
                shadow);
            default -> font.drawString(
                text,
                MathHelper.floor_float(x + Math.floorDiv(width, 2) - RenderUtils.getStringWidth(text, font) / 2F),
                y,
                color,
                shadow);
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        boolean contains = this.getTransform().contains(mx, my);
        pendingRelease = isActive() && click == 0 && contains;
        return (click == 0 || click == 1) && contains;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        if (!pendingRelease) {
            return false;
        }
        pendingRelease = false;

        IGuiRect bounds = this.getTransform();
        boolean clicked = isActive() && click == 0
            && bounds.contains(mx, my)
            && !PEventBroadcaster.INSTANCE.postEvent(new PEventButton(this));

        if (clicked) {
            playClickSound();
            onButtonClick();
        }
        return clicked;
    }

    static void playClickSound() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.sndManager != null) {
                mc.sndManager.playSoundFX("random.click", 1.0F, 1.0F);
            }
        } catch (RuntimeException ignored) {
            // Headless unit tests.
        }
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        return false;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        return false;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return this.getTransform().contains(mx, my) ? tooltip : null;
    }

    @Override
    public void onButtonClick() {
        if (clickAction != null) clickAction.accept(this);
    }
}
