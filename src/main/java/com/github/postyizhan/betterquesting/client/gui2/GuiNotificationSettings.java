package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import java.util.Collections;
import java.util.Locale;
import net.minecraft.GuiScreen;
import net.minecraft.Item;
import net.minecraft.ItemStack;

/**
 * Notification settings screen ported from upstream
 * {@code betterquesting.client.gui2.GuiNotificationSettings} (lines 89-728).
 * Exposes only controls backed by MITE's classic overlay renderer (omits GTNHLib TitleAPI-only
 * particle/animation/effect-tier controls while preserving persisted values intact).
 */
public class GuiNotificationSettings extends GuiScreenCanvas implements IPEventListener {
    private static final int BTN_STYLE = 1;
    private static final int BTN_ICON = 2;
    private static final int BTN_DUR_DOWN = 3;
    private static final int BTN_DUR_UP = 4;
    private static final int BTN_FADE_IN_DOWN = 5;
    private static final int BTN_FADE_IN_UP = 6;
    private static final int BTN_FADE_OUT_DOWN = 7;
    private static final int BTN_FADE_OUT_UP = 8;
    private static final int BTN_PREVIEW = 9;
    private static final int BTN_DONE = 10;
    private static final int BTN_RESET = 20;

    private PanelButton btnStyle;
    private PanelButton btnIcon;
    private PanelTextBox txtDuration;
    private PanelTextBox txtStatus;
    private PanelTextBox txtFadeIn;
    private PanelTextBox txtFadeOut;

    public GuiNotificationSettings(GuiScreen parent) {
        super(parent);
        BQ_Settings.notificationHintSeen = true;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured bgCan = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(bgCan);

        CanvasEmpty inCan = new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0));
        bgCan.addPanel(inCan);

        int centerW = 200;
        inCan.addPanel(new PanelTextBox(
            new GuiTransform(new GuiAnchor(0F, 0F, 1F, 0F), new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.notification.settings")
        ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor()));

        CanvasScrolling scrollCan = new CanvasScrolling(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(-centerW / 2, 20, -centerW / 2, 24), 0)
        ).enableBlocking(false);
        inCan.addPanel(scrollCan);

        PanelVScrollBar scrollBar = new PanelVScrollBar(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(centerW / 2 + 16, 20, -centerW / 2 - 24, 24), 0));
        inCan.addPanel(scrollBar);
        scrollCan.setScrollDriverY(scrollBar);

        int y = 0;
        int rowH = 20;

        btnStyle = addCycleRow(scrollCan, y, centerW,
            QuestTranslation.translate("betterquesting.notification.style"), BTN_STYLE, getStyleLabel());
        y += rowH;

        btnIcon = addCycleRow(scrollCan, y, centerW,
            QuestTranslation.translate("betterquesting.notification.showicon"), BTN_ICON, getIconLabel());
        y += rowH;

        txtDuration = addNumericRow(scrollCan, y, centerW,
            QuestTranslation.translate("betterquesting.notification.duration"),
            BTN_DUR_DOWN, BTN_DUR_UP, formatSeconds(BQ_Settings.notificationDuration));
        y += rowH;

        txtFadeIn = addNumericRow(scrollCan, y, centerW,
            QuestTranslation.translate("betterquesting.notification.fadein"),
            BTN_FADE_IN_DOWN, BTN_FADE_IN_UP, formatSeconds(BQ_Settings.notificationFadeIn));
        y += rowH;

        txtFadeOut = addNumericRow(scrollCan, y, centerW,
            QuestTranslation.translate("betterquesting.notification.fadeout"),
            BTN_FADE_OUT_DOWN, BTN_FADE_OUT_UP, formatSeconds(BQ_Settings.notificationFadeOut));
        y += rowH;

        txtStatus = new PanelTextBox(new GuiRectangle(0, y + 2, centerW, 14, 0), getStatusText()).setAlignment(1);
        updateStatusColor();
        scrollCan.addPanel(txtStatus);
        scrollCan.refreshScrollBounds();
        scrollBar.setEnabled(scrollCan.getScrollBounds().getHeight() > 0);

        // Bottom buttons
        inCan.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -104, -16, 66, 16, 0),
            BTN_RESET,
            QuestTranslation.translate("betterquesting.notification.reset")));

        PanelButton btnPreview = new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -33, -16, 66, 16, 0),
            BTN_PREVIEW,
            QuestTranslation.translate("betterquesting.notification.preview"));
        btnPreview.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.notification.preview.tooltip")));
        inCan.addPanel(btnPreview);

        inCan.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, 38, -16, 66, 16, 0),
            BTN_DONE,
            QuestTranslation.translate("betterquesting.notification.done")));
    }

    private PanelButton addCycleRow(CanvasScrolling parent, int y, int width, String label, int btnId, String value) {
        int half = width / 2;
        parent.addPanel(new PanelTextBox(new GuiRectangle(0, y + 3, half - 4, 14, 0), label)
            .setColor(PresetColor.TEXT_MAIN.getColor()));
        PanelButton btn = new PanelButton(new GuiRectangle(half, y, width - half, 16, 0), btnId, value);
        parent.addPanel(btn);
        return btn;
    }

    private PanelTextBox addNumericRow(CanvasScrolling parent, int y, int width, String label, int downId, int upId, String value) {
        int half = width / 2;
        parent.addPanel(new PanelTextBox(new GuiRectangle(0, y + 3, half - 4, 14, 0), label)
            .setColor(PresetColor.TEXT_MAIN.getColor()));
        parent.addPanel(new PanelButton(new GuiRectangle(half, y, 16, 16, 0), downId, "-"));
        PanelTextBox txt = new PanelTextBox(new GuiRectangle(half + 16, y + 3, width - half - 32, 14, 0), value)
            .setAlignment(1)
            .setColor(PresetColor.TEXT_MAIN.getColor());
        parent.addPanel(txt);
        parent.addPanel(new PanelButton(new GuiRectangle(width - 16, y, 16, 16, 0), upId, "+"));
        return txt;
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (!(event instanceof PEventButton buttonEvent)) return;
        IPanelButton btn = buttonEvent.getButton();
        switch (btn.getButtonID()) {
            case BTN_STYLE -> {
                if ("off".equalsIgnoreCase(BQ_Settings.notificationStyle) || !BQ_Settings.questNotices) {
                    BQ_Settings.questNotices = true;
                    BQ_Settings.notificationStyle = "classic";
                } else {
                    BQ_Settings.notificationStyle = "off";
                }
                if (btnStyle != null) btnStyle.setText(getStyleLabel());
                ClientSettingsStorage.save();
            }
            case BTN_ICON -> {
                BQ_Settings.showNotificationIcon = !BQ_Settings.showNotificationIcon;
                if (btnIcon != null) btnIcon.setText(getIconLabel());
                ClientSettingsStorage.save();
            }
            case BTN_DUR_DOWN -> adjustDuration(-0.5F);
            case BTN_DUR_UP -> adjustDuration(0.5F);
            case BTN_FADE_IN_DOWN -> adjustFadeIn(-0.5F);
            case BTN_FADE_IN_UP -> adjustFadeIn(0.5F);
            case BTN_FADE_OUT_DOWN -> adjustFadeOut(-0.5F);
            case BTN_FADE_OUT_UP -> adjustFadeOut(0.5F);
            case BTN_RESET -> {
                resetDefaults();
                refreshControls();
            }
            case BTN_PREVIEW -> {
                ClientSettingsStorage.save();
                if (!"off".equalsIgnoreCase(QuestNotification.effectiveStyle(null))) {
                    QuestNotification.setPendingScreen(this);
                    if (QuestNotification.scheduleNotice(
                        "betterquesting.notice.complete",
                        "betterquesting.notification.preview",
                        safePreviewIcon(),
                        NativeProps.SOUND_COMPLETE.getDefault())) {
                        openScreen(null);
                    }
                }
            }
            case BTN_DONE -> {
                ClientSettingsStorage.save();
                displayParent();
            }
            default -> {
            }
        }
    }

    private void adjustDuration(float delta) {
        BQ_Settings.notificationDuration = clamp(BQ_Settings.notificationDuration + delta, 1.0F, 15.0F);
        if (txtDuration != null) txtDuration.setText(formatSeconds(BQ_Settings.notificationDuration));
        updateStatus();
        ClientSettingsStorage.save();
    }

    private void adjustFadeIn(float delta) {
        BQ_Settings.notificationFadeIn = clamp(BQ_Settings.notificationFadeIn + delta, 0.0F, 5.0F);
        if (txtFadeIn != null) txtFadeIn.setText(formatSeconds(BQ_Settings.notificationFadeIn));
        updateStatus();
        ClientSettingsStorage.save();
    }

    private void adjustFadeOut(float delta) {
        BQ_Settings.notificationFadeOut = clamp(BQ_Settings.notificationFadeOut + delta, 0.0F, 5.0F);
        if (txtFadeOut != null) txtFadeOut.setText(formatSeconds(BQ_Settings.notificationFadeOut));
        updateStatus();
        ClientSettingsStorage.save();
    }

    private void refreshControls() {
        if (btnStyle != null) btnStyle.setText(getStyleLabel());
        if (btnIcon != null) btnIcon.setText(getIconLabel());
        if (txtDuration != null) txtDuration.setText(formatSeconds(BQ_Settings.notificationDuration));
        if (txtFadeIn != null) txtFadeIn.setText(formatSeconds(BQ_Settings.notificationFadeIn));
        if (txtFadeOut != null) txtFadeOut.setText(formatSeconds(BQ_Settings.notificationFadeOut));
        updateStatus();
    }

    private String getStyleLabel() {
        if (!BQ_Settings.questNotices || "off".equalsIgnoreCase(BQ_Settings.notificationStyle)) {
            return QuestTranslation.translate("betterquesting.notification.style.off");
        }
        return QuestTranslation.translate("betterquesting.notification.style.classic");
    }

    private String getIconLabel() {
        return QuestTranslation.translate(BQ_Settings.showNotificationIcon
            ? "betterquesting.notification.icon.show"
            : "betterquesting.notification.icon.hide");
    }

    private float getStayTime() {
        return BQ_Settings.notificationDuration - BQ_Settings.notificationFadeIn - BQ_Settings.notificationFadeOut;
    }

    private String getStatusText() {
        float stay = getStayTime();
        if (stay < 0F) {
            return QuestTranslation.translate("betterquesting.notification.status.overlap");
        } else if (stay < 0.05F) {
            return QuestTranslation.translate("betterquesting.notification.status.nostay");
        }
        return QuestTranslation.translate("betterquesting.notification.status.ok", formatSeconds(stay));
    }

    private void updateStatusColor() {
        if (txtStatus == null) return;
        float stay = getStayTime();
        if (stay < 0.05F) {
            txtStatus.setColor(new GuiColorStatic(0xFFFF5555));
        } else if (stay < 1.0F) {
            txtStatus.setColor(new GuiColorStatic(0xFFFFAA00));
        } else {
            txtStatus.setColor(PresetColor.TEXT_MAIN.getColor());
        }
    }

    private void updateStatus() {
        if (txtStatus == null) return;
        txtStatus.setText(getStatusText());
        updateStatusColor();
    }

    private void resetDefaults() {
        BQ_Settings.notificationStyle = "classic";
        BQ_Settings.questNotices = true;
        BQ_Settings.showNotificationIcon = true;
        BQ_Settings.notificationDuration = 4.5F;
        BQ_Settings.notificationFadeIn = 0.5F;
        BQ_Settings.notificationFadeOut = 1.0F;
        ClientSettingsStorage.save();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String formatSeconds(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static ItemStack safePreviewIcon() {
        if (!ItemSpecResolver.isBootstrapped()) return null;
        try {
            return Item.netherStar == null ? null : new ItemStack(Item.netherStar);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @Override
    public void onGuiClosed() {
        ClientSettingsStorage.save();
        super.onGuiClosed();
    }
}
