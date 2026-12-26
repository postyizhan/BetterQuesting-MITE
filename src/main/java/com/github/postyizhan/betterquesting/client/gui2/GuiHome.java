package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.Collections;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;

/**
 * Home screen ported from upstream {@code betterquesting.client.gui2.GuiHome} (lines 54-235).
 * M4/M5-only editor buttons (NBT settings editor, defaults updater) are intentionally omitted
 * until their target screens exist.
 */
public class GuiHome extends GuiScreenCanvas implements IPEventListener {
    public static GuiScreen bookmark;
    private static boolean calloutShownThisSession = false;

    private final QuestViewContext viewContext;

    public GuiHome(GuiScreen parent) {
        this(parent, QuestViewContext.live());
    }

    public GuiHome(GuiScreen parent, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();

        GuiHome.bookmark = this;
        if (BQ_Settings.skipHome) {
            BQ_Settings.skipHome = false;
            ClientSettingsStorage.save();
        }

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        QuestViewContext.HomeSplash splash = viewContext.homeSplash();
        String homeImg = splash.image();
        if (homeImg == null || homeImg.isEmpty()) {
            homeImg = "betterquesting:textures/gui/default_title.png";
        }
        ResourceKey homeGui = ResourceKey.parse(homeImg);
        IGuiTexture homeSplashBG = new SimpleTexture(homeGui, new GuiRectangle(0, 0, 256, 128));
        IGuiTexture homeSplashTitle = new SimpleTexture(homeGui, new GuiRectangle(0, 128, 256, 128))
            .maintainAspect(true);
        float ancX = splash.anchorX();
        float ancY = splash.anchorY();
        int offX = splash.offsetX();
        int offY = splash.offsetY();

        CanvasTextured bgCan = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(bgCan);

        CanvasEmpty inCan = new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0));
        bgCan.addPanel(inCan);

        CanvasTextured splashCan = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 32), 0),
            homeSplashBG);
        inCan.addPanel(splashCan);

        CanvasTextured splashTitle = new CanvasTextured(
            new GuiTransform(
                new GuiAnchor(ancX, ancY, ancX, ancY),
                new GuiPadding(offX, offY, -256 - offX, -128 - offY),
                0),
            homeSplashTitle);
        splashCan.addPanel(splashTitle);

        inCan.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(0F, 1F, 0.25F, 1F), new GuiPadding(0, -32, 0, 0), 0),
            0,
            QuestTranslation.translate("betterquesting.home.exit")));

        inCan.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(0.25F, 1F, 0.5F, 1F), new GuiPadding(0, -32, 0, 0), 0),
            1,
            QuestTranslation.translate("betterquesting.home.quests")));

        PanelButton btnParty = new PanelButton(
            new GuiTransform(new GuiAnchor(0.5F, 1F, 0.75F, 1F), new GuiPadding(0, -32, 0, 0), 0),
            2,
            QuestTranslation.translate("betterquesting.home.party"));
        btnParty.setActive(viewContext.isPartyEnabled());
        inCan.addPanel(btnParty);

        inCan.addPanel(new PanelButton(
            new GuiTransform(new GuiAnchor(0.75F, 1F, 1F, 1F), new GuiPadding(0, -32, 0, 0), 0),
            3,
            QuestTranslation.translate("betterquesting.home.theme")));

        boolean nudge = !BQ_Settings.notificationHintSeen;
        String notifLabel = QuestTranslation.translate("betterquesting.notification.settings");
        if (nudge) {
            notifLabel += " [" + QuestTranslation.translate("betterquesting.notification.new") + "]";
        }
        PanelButton btnNotif = new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_RIGHT, -140, -52, 136, 16, 0),
            420,
            notifLabel);
        btnNotif.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.notification.tooltip")));
        inCan.addPanel(btnNotif);

        if (nudge && !calloutShownThisSession) {
            calloutShownThisSession = true;
            inCan.addPanel(new PanelTextBox(
                new GuiTransform(GuiAlign.BOTTOM_RIGHT, -200, -66, 196, 12, 0),
                QuestTranslation.translate("betterquesting.notification.callout")
            ).setAlignment(2).setColor(PresetColor.TEXT_HEADER.getColor()));
        }

        if (viewContext.canUserEdit()) {
            PanelButton btnEdit = new PanelButton(
                new GuiTransform(GuiAlign.TOP_LEFT, new GuiPadding(0, 0, -16, -16), 0),
                4,
                "").setIcon(PresetIcon.ICON_GEAR.getTexture());
            btnEdit.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.edit")));
            inCan.addPanel(btnEdit);
        }

        PanelButton btnHelp = new PanelButton(
            new GuiTransform(GuiAlign.TOP_RIGHT, -16, 0, 16, 16, 0),
            6,
            "?");
        btnHelp.setTooltip(Collections.singletonList(QuestTranslation.translate("item.betterquesting.guide.name")));
        inCan.addPanel(btnHelp);
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    private void onButtonPress(PEventButton event) {
        IPanelButton btn = event.getButton();
        switch (btn.getButtonID()) {
            case 0 -> displayParent();
            case 1 -> openScreen(new GuiQuestLines(this, viewContext));
            case 2 -> viewContext.openParty();
            case 3 -> openScreen(new GuiThemes(this));
            case 4 -> {
                if (viewContext.canUserEdit()) {
                    GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
                        PresetGUIs.EDIT_NBT,
                        new GArgsNBT<>(this, viewContext.questSettingsSnapshot(), value -> {
                            if (value instanceof NBTTagCompound compound) {
                                viewContext.editSettings(compound);
                            }
                        }, null));
                    if (editor != null) {
                        openScreen(editor);
                    } else {
                        openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                    }
                }
            }
            case 6 -> openScreen(new GuiQuestHelp(this));
            case 420 -> openScreen(new GuiNotificationSettings(this));
            default -> {
            }
        }
    }

    public static void resetSessionState() {
        bookmark = null;
    }
}
