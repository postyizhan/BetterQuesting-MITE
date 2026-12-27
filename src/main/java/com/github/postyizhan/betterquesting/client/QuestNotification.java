package com.github.postyizhan.betterquesting.client;

import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.gui.DrawContext;
import fi.dy.masa.malilib.interfaces.IRenderer;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;
import net.minecraft.MathHelper;
import net.minecraft.Minecraft;
import net.minecraft.ScaledResolution;
import org.lwjgl.opengl.GL11;

/**
 * Classic quest completion HUD notification banner ported from upstream
 * {@code betterquesting.client.QuestNotification} (lines 46-331) and wired into ManyLib's
 * {@link RenderEventHandler} game-overlay hook. GTNHLib {@code TitleAPI} effects are omitted;
 * {@code "title"} style renders through the classic overlay, {@code "off"} suppresses display.
 */
public final class QuestNotification implements IRenderer {
    public static final QuestNotification INSTANCE = new QuestNotification();
    public static final int MAX_QUEUE_SIZE = 20;

    private static final List<QuestNotice> NOTICES = new ArrayList<>();
    private static GuiScreen pendingScreen = null;
    private static boolean registered = false;

    private QuestNotification() {
    }

    public static void registerOverlay() {
        if (!registered) {
            registered = true;
            RenderEventHandler.getInstance().registerGameOverlayRenderer(INSTANCE);
        }
    }

    public static void setPendingScreen(@Nullable GuiScreen screen) {
        pendingScreen = screen;
    }

    public static GuiScreen getPendingScreen() {
        return pendingScreen;
    }

    public static int queueSize() {
        return NOTICES.size();
    }

    public static void resetNotices() {
        NOTICES.clear();
        pendingScreen = null;
    }

    public static boolean scheduleNotice(String mainTxt, String subTxt, @Nullable ItemStack icon, String sound) {
        return scheduleNotice(mainTxt, subTxt, icon, sound, new NoticeConfig());
    }

    public static boolean scheduleNotice(
        String mainTxt,
        String subTxt,
        @Nullable ItemStack icon,
        String sound,
        @Nullable NoticeConfig config
    ) {
        NoticeConfig eff = config == null ? new NoticeConfig() : config;
        if ("off".equalsIgnoreCase(effectiveStyle(eff))) {
            restorePendingScreen();
            return false;
        }
        if (NOTICES.size() >= MAX_QUEUE_SIZE) {
            NOTICES.clear();
            restorePendingScreen();
            return false;
        }
        NOTICES.add(new QuestNotice(
            mainTxt == null ? "" : mainTxt,
            subTxt == null ? "" : subTxt,
            icon,
            sound == null ? "" : sound,
            eff));
        return true;
    }

    /** Fire a one-off notice for the editor preview, using the same resolution path. */
    public static void previewNotice(
        String mainTxt,
        String subTxt,
        @Nullable ItemStack icon,
        String sound,
        @Nullable NoticeConfig config
    ) {
        NoticeConfig eff = config == null ? new NoticeConfig() : config;
        if ("off".equalsIgnoreCase(effectiveStyle(eff))) return;
        NOTICES.add(new QuestNotice(
            mainTxt == null ? "" : mainTxt,
            subTxt == null ? "" : subTxt,
            icon,
            sound == null ? "" : sound,
            eff));
    }

    /** False when this config would resolve to no notification (player "off" or quest "off"). */
    public static boolean wouldShow(@Nullable NoticeConfig config) {
        return !"off".equalsIgnoreCase(effectiveStyle(config));
    }

    public static String effectiveStyle(@Nullable NoticeConfig config) {
        // Player "off" / disabled notices always win over per-quest overrides (upstream QuestNotification.java:78-81).
        if (!BQ_Settings.questNotices || "off".equalsIgnoreCase(BQ_Settings.notificationStyle)) {
            return "off";
        }
        if (config != null && config.style != null && !"default".equalsIgnoreCase(config.style)) {
            return config.style;
        }
        return BQ_Settings.notificationStyle == null ? "classic" : BQ_Settings.notificationStyle;
    }

    public static boolean effectiveShowIcon(@Nullable NoticeConfig config) {
        if (config != null && config.showIcon != null && !"default".equalsIgnoreCase(config.showIcon)) {
            if ("yes".equalsIgnoreCase(config.showIcon) || "true".equalsIgnoreCase(config.showIcon)) {
                return true;
            }
            if ("no".equalsIgnoreCase(config.showIcon) || "false".equalsIgnoreCase(config.showIcon)) {
                return false;
            }
        }
        return BQ_Settings.showNotificationIcon;
    }

    public static float effectiveDuration(@Nullable NoticeConfig config) {
        if (config != null && config.duration >= 0F) {
            return clamp(config.duration, 1.0F, 15.0F);
        }
        return clamp(BQ_Settings.notificationDuration, 1.0F, 15.0F);
    }

    public static float effectiveFadeIn(@Nullable NoticeConfig config) {
        if (config != null && config.fadeIn >= 0F) {
            return clamp(config.fadeIn, 0.0F, 5.0F);
        }
        return clamp(BQ_Settings.notificationFadeIn, 0.0F, 5.0F);
    }

    public static float effectiveFadeOut(@Nullable NoticeConfig config) {
        if (config != null && config.fadeOut >= 0F) {
            return clamp(config.fadeOut, 0.0F, 5.0F);
        }
        return clamp(BQ_Settings.notificationFadeOut, 0.0F, 5.0F);
    }

    /**
     * Exact upstream classic overlay alpha curve ({@code QuestNotification.java:261-271}),
     * clamped to {@code [0.02F, 1.0F]}.
     */
    public static float computeAlpha(float elapsedSeconds, float duration, float fadeIn, float fadeOut) {
        float alpha = 1.0F;
        if (fadeIn > 0F && elapsedSeconds < fadeIn) {
            alpha = elapsedSeconds / fadeIn;
        } else {
            float fadeOutStart = duration - fadeOut;
            if (fadeOut > 0F && elapsedSeconds > fadeOutStart) {
                alpha = (duration - elapsedSeconds) / fadeOut;
            }
        }
        return clamp(alpha, 0.02F, 1.0F);
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Testable core helper: consumes {@code pendingScreen} and opens it only when Minecraft is
     * active and no screen is currently open (so a preview never hijacks another screen).
     */
    public static void restorePendingScreen(boolean hasMinecraft, @Nullable GuiScreen currentScreen,
        Consumer<GuiScreen> opener) {
        GuiScreen screen = pendingScreen;
        pendingScreen = null;
        if (screen != null && hasMinecraft && currentScreen == null && opener != null) {
            opener.accept(screen);
        }
    }

    private static void restorePendingScreen() {
        Minecraft mc = Minecraft.getMinecraft();
        restorePendingScreen(mc != null, mc == null ? null : mc.currentScreen, GuiScreenCanvas::openScreen);
    }

    @Override
    public void onRenderGameOverlayPost(DrawContext drawContext) {
        if (NOTICES.isEmpty()) return;

        if (NOTICES.size() > MAX_QUEUE_SIZE || "off".equalsIgnoreCase(effectiveStyle(null))) {
            NOTICES.clear();
            restorePendingScreen();
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null || mc.fontRenderer == null) return;

        QuestNotice notice = NOTICES.get(0);
        if (!notice.init) {
            if (mc.isGamePaused || mc.currentScreen != null) {
                return;
            }
            notice.init = true;
            notice.startTime = Minecraft.getSystemTime();
            if (notice.sound != null && !notice.sound.isEmpty() && mc.sndManager != null) {
                String defaultSound = NativeProps.SOUND_COMPLETE.getDefault();
                float volume = notice.sound.equals(defaultSound) ? 0.25F : 1.0F;
                mc.sndManager.playSoundFX(notice.sound, volume, 1.0F);
            }
        }

        float duration = effectiveDuration(notice.config);
        float elapsed = notice.getTimeSeconds();
        if (elapsed >= duration) {
            NOTICES.remove(0);
            if (NOTICES.isEmpty() && pendingScreen != null) {
                restorePendingScreen();
            }
            return;
        }

        float fadeIn = effectiveFadeIn(notice.config);
        float fadeOut = effectiveFadeOut(notice.config);
        float alpha = computeAlpha(elapsed, duration, fadeIn, fadeOut);
        if (alpha < 0.2F) {
            return;
        }

        ScaledResolution res = new ScaledResolution(mc.gameSettings, mc.displayWidth, mc.displayHeight);
        int width = res.getScaledWidth();
        int height = res.getScaledHeight();
        float scale = width > 600 ? 1.5F : 1.0F;

        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);

        GL11.glPushMatrix();
        GL11.glScalef(scale, scale, scale);
        width = MathHelper.ceiling_float_int(width / scale);
        height = MathHelper.ceiling_float_int(height / scale);

        int color = new Color(1F, 1F, 1F, alpha).getRGB();
        GL11.glColor4f(1F, 1F, 1F, alpha);

        try {
            if (effectiveShowIcon(notice.config) && notice.icon != null) {
                RenderUtils.renderItemStack(mc, notice.icon, width / 2 - 8, height / 4 - 20, "", color);
            }

            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            String titleText = EnumChatFormatting.UNDERLINE + "" + EnumChatFormatting.BOLD
                + QuestTranslation.translate(notice.mainTxt);
            int titleW = mc.fontRenderer.getStringWidth(titleText);
            mc.fontRenderer.drawString(titleText, width / 2 - titleW / 2, height / 4, color, true);

            String sub = resolveSubtitle(notice);
            if (!sub.isEmpty()) {
                int subW = mc.fontRenderer.getStringWidth(sub);
                mc.fontRenderer.drawString(sub, width / 2 - subW / 2, height / 4 + 12, color, true);
            }
        } finally {
            if (prevDepthTest) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            if (prevBlend) {
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
            }
            GL11.glColor4f(1F, 1F, 1F, 1F);
            GL11.glPopMatrix();
        }
    }

    private static String resolveSubtitle(QuestNotice notice) {
        if (notice.config != null && notice.config.subtitleText != null && !notice.config.subtitleText.isEmpty()) {
            return QuestTranslation.translate(notice.config.subtitleText);
        }
        return QuestTranslation.translate(notice.subTxt);
    }

    private static final class QuestNotice {
        private long startTime;
        private boolean init;
        private final String mainTxt;
        private final String subTxt;
        @Nullable
        private final ItemStack icon;
        private final String sound;
        private final NoticeConfig config;

        private QuestNotice(String mainTxt, String subTxt, @Nullable ItemStack icon, String sound, NoticeConfig config) {
            this.mainTxt = mainTxt;
            this.subTxt = subTxt;
            this.icon = icon;
            this.sound = sound;
            this.config = config;
        }

        private float getTimeSeconds() {
            return (Minecraft.getSystemTime() - startTime) / 1000F;
        }
    }
}
