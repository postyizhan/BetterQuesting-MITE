package com.github.postyizhan.betterquesting.client.gui2.party;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelHBarFill;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelPlayerPortrait;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorTransition;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Party creation and pending-invite inbox screen ported from upstream
 * {@code betterquesting.client.gui2.party.GuiPartyCreate} (lines 46-257).
 */
public class GuiPartyCreate extends GuiScreenCanvas implements INeedsRefresh {
    private static final double EXPIRY_WINDOW_MS = InviteSyncTransportPackets.MAX_DURATION_MILLIS;

    private final PartyViewContext context;
    private PanelTextField<String> flName;
    private CanvasScrolling invitePanel;
    private PanelVScrollBar inviteScroll;
    private final List<PanelHBarFill> expiryBars = new ArrayList<>();

    public GuiPartyCreate(GuiScreen parent) {
        this(parent, PartyViewContext.live());
    }

    public GuiPartyCreate(GuiScreen parent, PartyViewContext context) {
        super(parent);
        this.context = context != null ? context : PartyViewContext.live();
    }

    @Override
    public void refreshGui() {
        if (context.currentParty() != null) {
            openScreen(new GuiPartyManage(this.parent, context));
            return;
        }
        if (this.invitePanel != null) {
            refreshInvites();
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        if (context.currentParty() != null) {
            openScreen(new GuiPartyManage(this.parent, context));
            return;
        }

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")
        ).setClickAction(b -> displayParent()));

        PanelTextBox txTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.party_none")
        ).setAlignment(1);
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        // Left half: player portrait, lives icon, create party form
        CanvasEmpty cvLeftHalf = new CanvasEmpty(
            new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 8, 32), 0));
        cvBackground.addPanel(cvLeftHalf);

        if (hasLiveWorld() && context.viewerId() != null) {
            cvLeftHalf.addPanel(new PanelPlayerPortrait(
                new GuiTransform(GuiAlign.TOP_CENTER, -32, 0, 64, 64, 0),
                context.viewerId(),
                context.viewerName()
            ).setDepth(-16F));
        }

        BigItemStack heart = context.heartIcon(context.viewerLives());
        if (heart != null) {
            cvLeftHalf.addPanel(new PanelGeneric(
                new GuiTransform(GuiAlign.TOP_CENTER, 16, 48, 24, 24, 0),
                new ItemTexture(heart, true, true)));
        }

        PanelTextBox txName = new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -75, -16, 150, 16, 0),
            QuestTranslation.translate("betterquesting.gui.name"));
        txName.setColor(PresetColor.TEXT_MAIN.getColor());
        cvLeftHalf.addPanel(txName);

        flName = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -75, 0, 150, 16, 0),
            "New Party",
            FieldFilterString.INSTANCE);
        flName.setMaxLength(64);
        cvLeftHalf.addPanel(flName);

        PanelButton btnCreate = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -75, 24, 150, 16, 0),
            1,
            QuestTranslation.translate("betterquesting.btn.party_new"));
        btnCreate.setClickAction(b -> context.requestCreate(flName.getRawText()));
        cvLeftHalf.addPanel(btnCreate);

        // Right half: scrollable pending invitations
        CanvasEmpty cvRightHalf = new CanvasEmpty(
            new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 32), 0));
        cvBackground.addPanel(cvRightHalf);

        PanelTextBox txInvites = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.party_invites")
        ).setAlignment(1);
        txInvites.setColor(PresetColor.TEXT_HEADER.getColor());
        cvRightHalf.addPanel(txInvites);

        invitePanel = new CanvasScrolling(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 0), 0));
        cvRightHalf.addPanel(invitePanel);

        inviteScroll = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 16, 0, 0), 0));
        cvRightHalf.addPanel(inviteScroll);
        invitePanel.setScrollDriverY(inviteScroll);

        // Center divider
        PanelGeneric pnStart = new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0), null);
        PanelGeneric pnEnd = new PanelGeneric(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -32, 0, 0, 0), null);
        cvBackground.addPanel(pnStart);
        cvBackground.addPanel(pnEnd);
        cvBackground.addPanel(new PanelLine(
            pnStart.getTransform(),
            pnEnd.getTransform(),
            PresetLine.GUI_DIVIDER.getLine(),
            1,
            PresetColor.GUI_DIVIDER.getColor(),
            -1));

        refreshInvites();
    }

    public void refreshInvites() {
        if (invitePanel == null) {
            return;
        }
        invitePanel.resetCanvas();
        expiryBars.clear();

        List<PartyViewContext.InviteData> invites = new ArrayList<>(context.pendingInvites());
        invites.sort(Comparator.comparingLong(PartyViewContext.InviteData::expiryMillis));

        int i = 0;
        for (PartyViewContext.InviteData invite : invites) {
            int y = i * 24;
            int partyId = invite.partyId();

            PanelButton btnJoin = new PanelButton(
                new GuiTransform(GuiAlign.TOP_LEFT, 0, y, 50, 16, 0),
                2,
                QuestTranslation.translate("betterquesting.btn.party_join"));
            btnJoin.setClickAction(b -> context.requestAcceptInvite(partyId));
            invitePanel.addPanel(btnJoin);

            PanelButton btnDecline = new PanelButton(
                new GuiTransform(GuiAlign.TOP_LEFT, 52, y, 16, 16, 0),
                3,
                "");
            btnDecline.setIcon(PresetIcon.ICON_CROSS.getTexture());
            btnDecline.setClickAction(b -> context.requestDeclineInvite(partyId));
            invitePanel.addPanel(btnDecline);

            String label = (invite.partyName() == null || invite.partyName().isBlank())
                ? "Unknown (" + partyId + ")"
                : invite.partyName();
            PanelTextBox txParty = new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(72, y + 4, 0, -(y + 16)), 0),
                label);
            txParty.setColor(PresetColor.TEXT_MAIN.getColor());
            invitePanel.addPanel(txParty);

            IValueIO<Float> expiryDriver = new ExpiryDriver(context, invite.expiryMillis());
            GuiColorTransition color = new GuiColorTransition(
                new GuiColorStatic(0xFF00FF00),
                new GuiColorPulse(0xFFFF0000, 0xFF880000, 1.0, 0F))
                .setupBlending(true, 0.5F)
                .setBlendDriver(expiryDriver);
            PanelHBarFill bar = new PanelHBarFill(
                new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, y + 18, 0, -(y + 22)), 0))
                .setFillDriver(expiryDriver)
                .setFillColor(color);
            invitePanel.addPanel(bar);
            expiryBars.add(bar);

            i++;
        }

        if (inviteScroll != null) {
            inviteScroll.setEnabled(invitePanel.getScrollBounds().getHeight() > 0);
        }
    }

    public PanelTextField<String> getNameField() {
        return flName;
    }

    public CanvasScrolling getInvitePanel() {
        return invitePanel;
    }

    public List<PanelHBarFill> getExpiryBars() {
        return List.copyOf(expiryBars);
    }

    static float computeExpiryFraction(long expiryMillis, long nowMillis) {
        double raw = (expiryMillis - nowMillis) / EXPIRY_WINDOW_MS;
        if (raw <= 0.0) return 0F;
        if (raw >= 1.0) return 1F;
        return (float) raw;
    }

    private static boolean hasLiveWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.theWorld != null;
    }

    private static final class ExpiryDriver implements IValueIO<Float> {
        private final PartyViewContext context;
        private final long expiryMillis;

        private ExpiryDriver(PartyViewContext context, long expiryMillis) {
            this.context = context;
            this.expiryMillis = expiryMillis;
        }

        @Override
        public Float readValue() {
            return computeExpiryFraction(expiryMillis, context.currentTimeMillis());
        }

        @Override
        public void writeValue(Float value) {
        }

        @Override
        public Float readValueRaw() {
            return readValue();
        }

        @Override
        public void writeValueRaw(Float value) {
        }
    }
}
