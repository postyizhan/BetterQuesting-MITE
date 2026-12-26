package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.util.Collections;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.GuiScreen;

/**
 * Per-quest notification override editor ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiQuestNotificationSettings} (lines 1-717).
 * Every control supports a sentinel "Default" value meaning "fall back to the player setting"
 * and writes immediately through {@link QuestViewContext#editQuests}.
 */
public class GuiQuestNotificationSettings extends GuiScreenCanvas implements IPEventListener {
    private static final int BTN_STYLE = 1;
    private static final int BTN_ICON = 2;
    private static final int BTN_ANIMATE = 3;
    private static final int BTN_PARTICLE = 4;
    private static final int BTN_TITLE_TEXT = 5;
    private static final int BTN_SUB_TEXT = 6;
    private static final int BTN_CONFETTI = 7;
    private static final int BTN_TITLE_SCALE_DOWN = 10;
    private static final int BTN_TITLE_SCALE_UP = 11;
    private static final int BTN_SUB_SCALE_DOWN = 12;
    private static final int BTN_SUB_SCALE_UP = 13;
    private static final int BTN_DUR_DOWN = 14;
    private static final int BTN_DUR_UP = 15;
    private static final int BTN_FADE_IN_DOWN = 16;
    private static final int BTN_FADE_IN_UP = 17;
    private static final int BTN_FADE_OUT_DOWN = 18;
    private static final int BTN_FADE_OUT_UP = 19;
    private static final int BTN_ICON_SCALE_DOWN = 20;
    private static final int BTN_ICON_SCALE_UP = 21;
    private static final int BTN_ICON_OFFSET_DOWN = 22;
    private static final int BTN_ICON_OFFSET_UP = 23;
    private static final int BTN_POS_X_DOWN = 24;
    private static final int BTN_POS_X_UP = 25;
    private static final int BTN_POS_Y_DOWN = 26;
    private static final int BTN_POS_Y_UP = 27;
    private static final int BTN_COUNT_DOWN = 28;
    private static final int BTN_COUNT_UP = 29;
    private static final int BTN_RESET = 30;
    private static final int BTN_PREVIEW = 31;
    private static final int BTN_DONE = 32;
    private static final int BTN_EFFECT = 33;

    private final UUID questID;
    private final IQuest quest;
    private final QuestViewContext viewContext;

    private String style;
    private String showIcon;
    private String animation;
    private String particle;
    private String titleText;
    private String subtitleText;
    private BigItemStack confetti;
    private float titleScale;
    private float subtitleScale;
    private float iconScale;
    private float duration;
    private float fadeIn;
    private float fadeOut;
    private int iconOffsetY;
    private int posX;
    private int posY;
    private int particleCount;
    private int effectTier;

    private PanelButton btnStyle;
    private PanelButton btnIcon;
    private PanelButton btnAnimate;
    private PanelButton btnParticle;
    private PanelButton btnEffect;
    private PanelButton btnTitleText;
    private PanelButton btnSubText;
    private PanelButton btnConfetti;
    private PanelTextBox txtTitleScale;
    private PanelTextBox txtSubScale;
    private PanelTextBox txtIconScale;
    private PanelTextBox txtDuration;
    private PanelTextBox txtFadeIn;
    private PanelTextBox txtFadeOut;
    private PanelTextBox txtIconOffset;
    private PanelTextBox txtPosX;
    private PanelTextBox txtPosY;
    private PanelTextBox txtCount;

    public GuiQuestNotificationSettings(GuiScreen parent, UUID questID, IQuest quest) {
        this(parent, questID, quest, QuestViewContext.live());
    }

    public GuiQuestNotificationSettings(
        GuiScreen parent,
        UUID questID,
        IQuest quest,
        QuestViewContext viewContext
    ) {
        super(parent);
        this.questID = questID;
        this.quest = quest;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        if (quest != null) {
            load();
        } else {
            resetAll();
        }
    }

    private void load() {
        style = nullToDefault(quest.getProperty(NativeProps.NOTIFICATION_STYLE), "default");
        showIcon = nullToDefault(quest.getProperty(NativeProps.NOTIFICATION_SHOW_ICON), "default");
        animation = nullToDefault(quest.getProperty(NativeProps.COMPLETION_ANIMATION), "default");
        particle = nullToDefault(quest.getProperty(NativeProps.COMPLETION_PARTICLE), "default");
        titleText = nullToDefault(quest.getProperty(NativeProps.NOTIFICATION_TITLE), "");
        subtitleText = nullToDefault(quest.getProperty(NativeProps.NOTIFICATION_SUBTITLE), "");
        confetti = quest.getProperty(NativeProps.CONFETTI_ICON);
        titleScale = unbox(quest.getProperty(NativeProps.NOTIFICATION_TITLE_SCALE), -1F);
        subtitleScale = unbox(quest.getProperty(NativeProps.NOTIFICATION_SUBTITLE_SCALE), -1F);
        iconScale = unbox(quest.getProperty(NativeProps.NOTIFICATION_ICON_SCALE), -1F);
        duration = unbox(quest.getProperty(NativeProps.NOTIFICATION_DURATION), -1F);
        fadeIn = unbox(quest.getProperty(NativeProps.NOTIFICATION_FADE_IN), -1F);
        fadeOut = unbox(quest.getProperty(NativeProps.NOTIFICATION_FADE_OUT), -1F);
        iconOffsetY = unbox(quest.getProperty(NativeProps.NOTIFICATION_ICON_OFFSET_Y), Integer.MIN_VALUE);
        posX = unbox(quest.getProperty(NativeProps.NOTIFICATION_POS_X), Integer.MIN_VALUE);
        posY = unbox(quest.getProperty(NativeProps.NOTIFICATION_POS_Y), Integer.MIN_VALUE);
        particleCount = unbox(quest.getProperty(NativeProps.PARTICLE_COUNT), -1);
        effectTier = unbox(quest.getProperty(NativeProps.NOTIFICATION_EFFECT), -1);
    }

    private static String nullToDefault(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static float unbox(Float value, float fallback) {
        return value == null ? fallback : value;
    }

    private static int unbox(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private NoticeConfig buildConfig() {
        NoticeConfig c = new NoticeConfig();
        c.style = style;
        c.showIcon = showIcon;
        c.animation = animation;
        c.particle = particle;
        c.subtitleText = subtitleText;
        c.duration = duration;
        c.fadeIn = fadeIn;
        c.fadeOut = fadeOut;
        c.titleScale = titleScale;
        c.subtitleScale = subtitleScale;
        c.iconScale = iconScale;
        c.iconOffsetY = iconOffsetY;
        c.posX = posX;
        c.posY = posY;
        c.particleCount = particleCount;
        c.effectTier = effectTier;
        return c;
    }

    private void apply() {
        if (quest == null || questID == null) return;
        quest.setProperty(NativeProps.NOTIFICATION_STYLE, style);
        quest.setProperty(NativeProps.NOTIFICATION_SHOW_ICON, showIcon);
        quest.setProperty(NativeProps.COMPLETION_ANIMATION, animation);
        quest.setProperty(NativeProps.COMPLETION_PARTICLE, particle);
        quest.setProperty(NativeProps.NOTIFICATION_TITLE, titleText);
        quest.setProperty(NativeProps.NOTIFICATION_SUBTITLE, subtitleText);
        if (confetti == null) {
            quest.removeProperty(NativeProps.CONFETTI_ICON);
        } else {
            quest.setProperty(NativeProps.CONFETTI_ICON, confetti);
        }
        quest.setProperty(NativeProps.NOTIFICATION_TITLE_SCALE, titleScale);
        quest.setProperty(NativeProps.NOTIFICATION_SUBTITLE_SCALE, subtitleScale);
        quest.setProperty(NativeProps.NOTIFICATION_ICON_SCALE, iconScale);
        quest.setProperty(NativeProps.NOTIFICATION_DURATION, duration);
        quest.setProperty(NativeProps.NOTIFICATION_FADE_IN, fadeIn);
        quest.setProperty(NativeProps.NOTIFICATION_FADE_OUT, fadeOut);
        quest.setProperty(NativeProps.NOTIFICATION_ICON_OFFSET_Y, iconOffsetY);
        quest.setProperty(NativeProps.NOTIFICATION_POS_X, posX);
        quest.setProperty(NativeProps.NOTIFICATION_POS_Y, posY);
        quest.setProperty(NativeProps.PARTICLE_COUNT, particleCount);
        quest.setProperty(NativeProps.NOTIFICATION_EFFECT, effectTier);
        viewContext.editQuests(Collections.singletonMap(questID, quest));
    }

    private void preview() {
        apply();
        NoticeConfig cfg = buildConfig();
        if (!QuestNotification.wouldShow(cfg) || quest == null) return;
        BigItemStack ico = quest.getProperty(NativeProps.ICON);
        String main = (titleText == null || titleText.isEmpty()) ? "betterquesting.notice.complete" : titleText;
        QuestNotification.setPendingScreen(new GuiQuestNotificationSettings(parent, questID, quest, viewContext));
        QuestNotification.previewNotice(
            main,
            quest.getProperty(NativeProps.NAME),
            ico != null ? ico.getBaseStack() : null,
            quest.getProperty(NativeProps.SOUND_COMPLETE),
            cfg);
        openScreen(null);
    }

    @Override
    public void initPanel() {
        super.initPanel();

        if (quest == null) {
            openScreen(parent);
            return;
        }

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured bgCan = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(bgCan);

        CanvasEmpty inCan = new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0));
        bgCan.addPanel(inCan);

        int centerW = 200;
        float left = 0.5F;
        float right = 0.5F;

        inCan.addPanel(new PanelTextBox(
            new GuiTransform(new GuiAnchor(0F, 0F, 1F, 0F), new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.notification.quest.title")
        ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor()));

        CanvasScrolling scrollCan = new CanvasScrolling(
            new GuiTransform(new GuiAnchor(left, 0F, right, 1F), new GuiPadding(-centerW / 2, 20, -centerW / 2, 24), 0)
        ).enableBlocking(false);
        inCan.addPanel(scrollCan);

        PanelVScrollBar scrollBar = new PanelVScrollBar(
            new GuiTransform(
                new GuiAnchor(right, 0F, right, 1F),
                new GuiPadding(centerW / 2 + 16, 20, -centerW / 2 - 24, 24),
                0));
        inCan.addPanel(scrollBar);
        scrollCan.setScrollDriverY(scrollBar);

        int y = 0;
        int rowH = 20;

        btnStyle = addCycle(scrollCan, y, centerW, "betterquesting.notification.style", BTN_STYLE, styleLabel());
        y += rowH;
        btnIcon = addCycle(scrollCan, y, centerW, "betterquesting.notification.showicon", BTN_ICON, iconLabel());
        y += rowH;
        btnAnimate = addCycle(scrollCan, y, centerW, "betterquesting.notification.animate", BTN_ANIMATE, animLabel());
        y += rowH;
        btnParticle = addCycle(
            scrollCan, y, centerW, "betterquesting.notification.particle", BTN_PARTICLE, particleLabel());
        y += rowH;
        btnEffect = addCycle(scrollCan, y, centerW, "betterquesting.notification.effect", BTN_EFFECT, effLabel());
        y += rowH;
        btnTitleText = addCycle(
            scrollCan, y, centerW, "betterquesting.notification.titletext", BTN_TITLE_TEXT, textLabel(titleText));
        y += rowH;
        btnSubText = addCycle(
            scrollCan, y, centerW, "betterquesting.notification.subtitletext", BTN_SUB_TEXT, textLabel(subtitleText));
        y += rowH;
        btnConfetti = addCycle(
            scrollCan,
            y,
            centerW,
            "betterquesting.notification.particle.item",
            BTN_CONFETTI,
            QuestTranslation.translate("betterquesting.btn.edit"));
        y += rowH;

        txtTitleScale = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.titlescale", scaleLabel(titleScale),
            BTN_TITLE_SCALE_DOWN, BTN_TITLE_SCALE_UP);
        y += rowH;
        txtSubScale = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.subtitlescale", scaleLabel(subtitleScale),
            BTN_SUB_SCALE_DOWN, BTN_SUB_SCALE_UP);
        y += rowH;
        txtDuration = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.duration", secLabel(duration),
            BTN_DUR_DOWN, BTN_DUR_UP);
        y += rowH;
        txtFadeIn = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.fadein", secLabel(fadeIn),
            BTN_FADE_IN_DOWN, BTN_FADE_IN_UP);
        y += rowH;
        txtFadeOut = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.fadeout", secLabel(fadeOut),
            BTN_FADE_OUT_DOWN, BTN_FADE_OUT_UP);
        y += rowH;
        txtIconScale = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.iconscale", scaleLabel(iconScale),
            BTN_ICON_SCALE_DOWN, BTN_ICON_SCALE_UP);
        y += rowH;
        txtIconOffset = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.iconoffset", intLabel(iconOffsetY, Integer.MIN_VALUE),
            BTN_ICON_OFFSET_DOWN, BTN_ICON_OFFSET_UP);
        y += rowH;
        txtPosX = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.posx", intLabel(posX, Integer.MIN_VALUE),
            BTN_POS_X_DOWN, BTN_POS_X_UP);
        y += rowH;
        txtPosY = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.posy", intLabel(posY, Integer.MIN_VALUE),
            BTN_POS_Y_DOWN, BTN_POS_Y_UP);
        y += rowH;
        txtCount = addNumber(
            scrollCan, y, centerW, "betterquesting.notification.particlecount", intLabel(particleCount, -1),
            BTN_COUNT_DOWN, BTN_COUNT_UP);

        scrollCan.refreshScrollBounds();
        scrollBar.setEnabled(scrollCan.getScrollBounds().getHeight() > 0);

        int btnW = (centerW - 8) / 3;
        inCan.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(left, 1F, right, 1F), -centerW / 2, -16, btnW, 16, 0),
            BTN_RESET,
            QuestTranslation.translate("betterquesting.notification.reset")));
        inCan.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(left, 1F, right, 1F), -centerW / 2 + btnW + 4, -16, btnW, 16, 0),
            BTN_PREVIEW,
            QuestTranslation.translate("betterquesting.notification.preview")));
        inCan.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(left, 1F, right, 1F), -centerW / 2 + (btnW + 4) * 2, -16, btnW, 16, 0),
            BTN_DONE,
            QuestTranslation.translate("betterquesting.notification.done")));
    }

    private PanelButton addCycle(IGuiCanvas canvas, int y, int w, String labelKey, int btnId, String btnLabel) {
        canvas.addPanel(new PanelTextBox(
            new GuiRectangle(0, y + 4, w / 2 - 4, 12, 0),
            QuestTranslation.translate(labelKey)
        ).setAlignment(2).setColor(PresetColor.TEXT_MAIN.getColor()));
        PanelButton btn = new PanelButton(new GuiRectangle(w / 2 + 4, y, w / 2 - 4, 16, 0), btnId, btnLabel);
        canvas.addPanel(btn);
        return btn;
    }

    private PanelTextBox addNumber(IGuiCanvas canvas, int y, int w, String labelKey, String value, int down, int up) {
        canvas.addPanel(new PanelTextBox(
            new GuiRectangle(0, y + 4, w / 2 - 4, 12, 0),
            QuestTranslation.translate(labelKey)
        ).setAlignment(2).setColor(PresetColor.TEXT_MAIN.getColor()));
        PanelTextBox val = new PanelTextBox(new GuiRectangle(w / 2 + 4, y + 4, w / 2 - 44, 12, 0), value)
            .setAlignment(1)
            .setColor(PresetColor.TEXT_MAIN.getColor());
        canvas.addPanel(val);
        canvas.addPanel(new PanelButton(new GuiRectangle(w - 36, y, 16, 16, 0), down, "-"));
        canvas.addPanel(new PanelButton(new GuiRectangle(w - 16, y, 16, 16, 0), up, "+"));
        return val;
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    private void onButtonPress(PEventButton event) {
        int id = event.getButton().getButtonID();
        switch (id) {
            case BTN_STYLE -> {
                style = cycle(style, "default", "title", "classic", "off");
                if (btnStyle != null) btnStyle.setText(styleLabel());
                apply();
            }
            case BTN_ICON -> {
                showIcon = cycle(showIcon, "default", "yes", "no");
                if (btnIcon != null) btnIcon.setText(iconLabel());
                apply();
            }
            case BTN_ANIMATE -> {
                animation = cycle(
                    animation,
                    "default",
                    "none",
                    "fly_in",
                    "rise",
                    "slide",
                    "zoom",
                    "pop",
                    "spin",
                    "spin_reverse",
                    "bounce",
                    "wobble",
                    "swing",
                    "slam",
                    "tada");
                if (btnAnimate != null) btnAnimate.setText(animLabel());
                apply();
            }
            case BTN_PARTICLE -> {
                particle = cycle(particle, "default", "none", "confetti", "sparkle", "firework", "item_confetti");
                if (btnParticle != null) btnParticle.setText(particleLabel());
                apply();
            }
            case BTN_EFFECT -> {
                effectTier = effectTier >= 6 ? -1 : effectTier + 1;
                if (effectTier == 1 || effectTier == 2) effectTier = 3;
                if (btnEffect != null) btnEffect.setText(effLabel());
                apply();
            }
            case BTN_TITLE_TEXT -> openScreen(new GuiTextEditor(this, titleText, false, value -> {
                titleText = value == null ? "" : value;
                if (btnTitleText != null) btnTitleText.setText(textLabel(titleText));
                apply();
            }));
            case BTN_SUB_TEXT -> openScreen(new GuiTextEditor(this, subtitleText, false, value -> {
                subtitleText = value == null ? "" : value;
                if (btnSubText != null) btnSubText.setText(textLabel(subtitleText));
                apply();
            }));
            case BTN_CONFETTI -> {
                GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
                    PresetGUIs.EDIT_ITEM,
                    new GArgsCallback<>(this, confetti, value -> {
                        confetti = value;
                        apply();
                    }));
                if (editor != null) {
                    openScreen(editor);
                } else {
                    openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                }
            }
            case BTN_TITLE_SCALE_DOWN -> {
                titleScale = stepF(titleScale, false, 0.5F, 8.0F, 0.5F, 0.5F);
                if (txtTitleScale != null) txtTitleScale.setText(scaleLabel(titleScale));
                apply();
            }
            case BTN_TITLE_SCALE_UP -> {
                titleScale = stepF(titleScale, true, 0.5F, 8.0F, 0.5F, 0.5F);
                if (txtTitleScale != null) txtTitleScale.setText(scaleLabel(titleScale));
                apply();
            }
            case BTN_SUB_SCALE_DOWN -> {
                subtitleScale = stepF(subtitleScale, false, 0.5F, 8.0F, 0.5F, 0.5F);
                if (txtSubScale != null) txtSubScale.setText(scaleLabel(subtitleScale));
                apply();
            }
            case BTN_SUB_SCALE_UP -> {
                subtitleScale = stepF(subtitleScale, true, 0.5F, 8.0F, 0.5F, 0.5F);
                if (txtSubScale != null) txtSubScale.setText(scaleLabel(subtitleScale));
                apply();
            }
            case BTN_DUR_DOWN -> {
                duration = stepF(duration, false, 1.0F, 15.0F, 0.5F, 1.0F);
                if (txtDuration != null) txtDuration.setText(secLabel(duration));
                apply();
            }
            case BTN_DUR_UP -> {
                duration = stepF(duration, true, 1.0F, 15.0F, 0.5F, 1.0F);
                if (txtDuration != null) txtDuration.setText(secLabel(duration));
                apply();
            }
            case BTN_FADE_IN_DOWN -> {
                fadeIn = stepF(fadeIn, false, 0.0F, 5.0F, 0.5F, 0.0F);
                if (txtFadeIn != null) txtFadeIn.setText(secLabel(fadeIn));
                apply();
            }
            case BTN_FADE_IN_UP -> {
                fadeIn = stepF(fadeIn, true, 0.0F, 5.0F, 0.5F, 0.0F);
                if (txtFadeIn != null) txtFadeIn.setText(secLabel(fadeIn));
                apply();
            }
            case BTN_FADE_OUT_DOWN -> {
                fadeOut = stepF(fadeOut, false, 0.0F, 5.0F, 0.5F, 0.0F);
                if (txtFadeOut != null) txtFadeOut.setText(secLabel(fadeOut));
                apply();
            }
            case BTN_FADE_OUT_UP -> {
                fadeOut = stepF(fadeOut, true, 0.0F, 5.0F, 0.5F, 0.0F);
                if (txtFadeOut != null) txtFadeOut.setText(secLabel(fadeOut));
                apply();
            }
            case BTN_ICON_SCALE_DOWN -> {
                iconScale = stepF(iconScale, false, 0.5F, 8.0F, 0.5F, 0.5F);
                if (txtIconScale != null) txtIconScale.setText(scaleLabel(iconScale));
                apply();
            }
            case BTN_ICON_SCALE_UP -> {
                iconScale = stepF(iconScale, true, 0.5F, 8.0F, 0.5F, 0.5F);
                if (txtIconScale != null) txtIconScale.setText(scaleLabel(iconScale));
                apply();
            }
            case BTN_ICON_OFFSET_DOWN -> {
                iconOffsetY = stepI(iconOffsetY, false, -100, 100, 5, 0, Integer.MIN_VALUE);
                if (txtIconOffset != null) txtIconOffset.setText(intLabel(iconOffsetY, Integer.MIN_VALUE));
                apply();
            }
            case BTN_ICON_OFFSET_UP -> {
                iconOffsetY = stepI(iconOffsetY, true, -100, 100, 5, 0, Integer.MIN_VALUE);
                if (txtIconOffset != null) txtIconOffset.setText(intLabel(iconOffsetY, Integer.MIN_VALUE));
                apply();
            }
            case BTN_POS_X_DOWN -> {
                posX = stepI(posX, false, -1000, 1000, 5, 0, Integer.MIN_VALUE);
                if (txtPosX != null) txtPosX.setText(intLabel(posX, Integer.MIN_VALUE));
                apply();
            }
            case BTN_POS_X_UP -> {
                posX = stepI(posX, true, -1000, 1000, 5, 0, Integer.MIN_VALUE);
                if (txtPosX != null) txtPosX.setText(intLabel(posX, Integer.MIN_VALUE));
                apply();
            }
            case BTN_POS_Y_DOWN -> {
                posY = stepI(posY, false, -1000, 1000, 5, 0, Integer.MIN_VALUE);
                if (txtPosY != null) txtPosY.setText(intLabel(posY, Integer.MIN_VALUE));
                apply();
            }
            case BTN_POS_Y_UP -> {
                posY = stepI(posY, true, -1000, 1000, 5, 0, Integer.MIN_VALUE);
                if (txtPosY != null) txtPosY.setText(intLabel(posY, Integer.MIN_VALUE));
                apply();
            }
            case BTN_COUNT_DOWN -> {
                particleCount = stepI(particleCount, false, 0, 500, 5, 0, -1);
                if (txtCount != null) txtCount.setText(intLabel(particleCount, -1));
                apply();
            }
            case BTN_COUNT_UP -> {
                particleCount = stepI(particleCount, true, 0, 500, 5, 0, -1);
                if (txtCount != null) txtCount.setText(intLabel(particleCount, -1));
                apply();
            }
            case BTN_RESET -> {
                resetAll();
                apply();
                openScreen(new GuiQuestNotificationSettings(parent, questID, quest, viewContext));
            }
            case BTN_PREVIEW -> preview();
            case BTN_DONE -> {
                apply();
                displayParent();
            }
            default -> {
            }
        }
    }

    private void resetAll() {
        style = "default";
        showIcon = "default";
        animation = "default";
        particle = "default";
        titleText = "";
        subtitleText = "";
        confetti = NativeProps.CONFETTI_ICON.getDefault();
        titleScale = -1F;
        subtitleScale = -1F;
        iconScale = -1F;
        duration = -1F;
        fadeIn = -1F;
        fadeOut = -1F;
        iconOffsetY = Integer.MIN_VALUE;
        posX = Integer.MIN_VALUE;
        posY = Integer.MIN_VALUE;
        particleCount = -1;
        effectTier = -1;
    }

    private static float stepF(float cur, boolean up, float min, float max, float step, float base) {
        if (cur < 0F) return base;
        if (up) {
            float v = cur + step;
            return v > max ? -1F : v;
        }
        float v = cur - step;
        return v < min ? -1F : v;
    }

    private static int stepI(int cur, boolean up, int min, int max, int step, int base, int sentinel) {
        if (cur == sentinel) return base;
        if (up) {
            int v = cur + step;
            return v > max ? sentinel : v;
        }
        int v = cur - step;
        return v < min ? sentinel : v;
    }

    private static String cycle(String cur, String... order) {
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(cur)) return order[(i + 1) % order.length];
        }
        return order[0];
    }

    private static String def() {
        return QuestTranslation.translate("betterquesting.notification.default");
    }

    private String styleLabel() {
        return switch (style) {
            case "title" -> QuestTranslation.translate("betterquesting.notification.style.title");
            case "classic" -> QuestTranslation.translate("betterquesting.notification.style.classic");
            case "off" -> QuestTranslation.translate("betterquesting.notification.style.off");
            default -> def();
        };
    }

    private String iconLabel() {
        return switch (showIcon) {
            case "yes" -> QuestTranslation.translate("betterquesting.notification.icon.show");
            case "no" -> QuestTranslation.translate("betterquesting.notification.icon.hide");
            default -> def();
        };
    }

    private String animLabel() {
        return "default".equals(animation) ? def() : formatAnimLabel(animation);
    }

    private String effLabel() {
        return effectTier < 0 ? def() : formatEffectLabel(effectTier);
    }

    private static String formatAnimLabel(String key) {
        return switch (key) {
            case "fly_in" -> QuestTranslation.translate("betterquesting.notification.animate.flyin");
            case "rise" -> QuestTranslation.translate("betterquesting.notification.animate.rise");
            case "slide" -> QuestTranslation.translate("betterquesting.notification.animate.slide");
            case "zoom" -> QuestTranslation.translate("betterquesting.notification.animate.zoom");
            case "pop" -> QuestTranslation.translate("betterquesting.notification.animate.pop");
            case "spin" -> QuestTranslation.translate("betterquesting.notification.animate.spin");
            case "spin_reverse" -> QuestTranslation.translate("betterquesting.notification.animate.spinrev");
            case "bounce" -> QuestTranslation.translate("betterquesting.notification.animate.bounce");
            case "wobble" -> QuestTranslation.translate("betterquesting.notification.animate.wobble");
            case "swing" -> QuestTranslation.translate("betterquesting.notification.animate.swing");
            case "slam" -> QuestTranslation.translate("betterquesting.notification.animate.slam");
            case "tada" -> QuestTranslation.translate("betterquesting.notification.animate.tada");
            default -> QuestTranslation.translate("betterquesting.notification.animate.none");
        };
    }

    private static String formatEffectLabel(int tier) {
        return switch (tier) {
            case 3 -> QuestTranslation.translate("betterquesting.notification.effect.hyperspace");
            case 4 -> QuestTranslation.translate("betterquesting.notification.effect.singularity");
            case 5 -> QuestTranslation.translate("betterquesting.notification.effect.warp");
            case 6 -> QuestTranslation.translate("betterquesting.notification.effect.lightspeed");
            default -> QuestTranslation.translate("betterquesting.notification.effect.none");
        };
    }

    private String particleLabel() {
        return switch (particle) {
            case "none" -> QuestTranslation.translate("betterquesting.notification.particle.none");
            case "confetti" -> QuestTranslation.translate("betterquesting.notification.particle.confetti");
            case "sparkle" -> QuestTranslation.translate("betterquesting.notification.particle.sparkle");
            case "firework" -> QuestTranslation.translate("betterquesting.notification.particle.firework");
            case "item_confetti" -> QuestTranslation.translate("betterquesting.notification.particle.item");
            default -> def();
        };
    }

    private static String textLabel(String value) {
        return value == null || value.isEmpty() ? def() : value;
    }

    private static String scaleLabel(float v) {
        return v < 0F ? def() : String.format(Locale.ROOT, "%.1fx", v);
    }

    private static String secLabel(float v) {
        return v < 0F ? def() : String.format(Locale.ROOT, "%.1fs", v);
    }

    private static String intLabel(int v, int sentinel) {
        return v == sentinel ? def() : String.valueOf(v);
    }
}
