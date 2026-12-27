package com.github.postyizhan.betterquesting.client.gui2.party;

import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.FontRenderer;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Party invite screen ported from upstream
 * {@code betterquesting.client.gui2.party.GuiPartyInvite} (lines 42-169).
 */
public class GuiPartyInvite extends GuiScreenCanvas implements INeedsRefresh {
    private static final long INVITE_DURATION_MS = InviteSyncTransportPackets.MAX_DURATION_MILLIS;

    private final PartyViewContext context;
    private PanelTextBox txTitle;
    private PanelTextField<String> flName;
    private CanvasScrolling cvUserList;
    private PanelVScrollBar scUserList;

    public GuiPartyInvite(GuiScreen parent) {
        this(parent, PartyViewContext.live());
    }

    public GuiPartyInvite(GuiScreen parent, PartyViewContext context) {
        super(parent);
        this.context = context != null ? context : PartyViewContext.live();
    }

    GuiScreen partyCreateParent() {
        return this.parent instanceof GuiPartyManage manage ? manage.parent : this.parent;
    }

    @Override
    public void refreshGui() {
        PartyViewContext.PartyData party = context.currentParty();
        if (party == null) {
            openScreen(new GuiPartyCreate(partyCreateParent(), context));
            return;
        }
        if (this.flName != null) {
            if (txTitle != null) {
                txTitle.setText(QuestTranslation.translate("betterquesting.title.party_invite", party.name()));
            }
            rebuildPlayerList(party);
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        PartyViewContext.PartyData party = context.currentParty();
        if (party == null) {
            openScreen(new GuiPartyCreate(partyCreateParent(), context));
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

        txTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.party_invite", party.name())
        ).setAlignment(1);
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        CanvasEmpty cvBody = new CanvasEmpty(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 32, 16, 32), 0));
        cvBackground.addPanel(cvBody);

        flName = new PanelTextField<>(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 72, -16), 0),
            "",
            FieldFilterString.INSTANCE);
        flName.setMaxLength(16);
        flName.setWatermark("Username");
        cvBody.addPanel(flName);

        PanelButton btnInvite = new PanelButton(
            new GuiTransform(GuiAlign.TOP_RIGHT, -68, 0, 68, 16, 0),
            1,
            QuestTranslation.translate("betterquesting.btn.party_invite"));
        btnInvite.setClickAction(b -> {
            String raw = flName.getRawText();
            if (raw != null && !raw.trim().isEmpty()) {
                context.requestInvite(party.partyId(), raw.trim(), INVITE_DURATION_MS);
            }
        });
        cvBody.addPanel(btnInvite);

        cvUserList = new CanvasScrolling(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 24, 8, 0), 0));
        cvBody.addPanel(cvUserList);

        scUserList = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 24, 0, 0), 0));
        cvBody.addPanel(scUserList);
        cvUserList.setScrollDriverY(scUserList);

        rebuildPlayerList(party);
    }

    private void rebuildPlayerList(PartyViewContext.PartyData party) {
        if (cvUserList == null) return;
        float prevScroll = scUserList == null ? 0F : scUserList.readValue();
        cvUserList.resetCanvas();

        Set<String> memberNames = new HashSet<>();
        for (PartyViewContext.MemberData member : party.members()) {
            if (member.name() != null) {
                memberNames.add(member.name().toLowerCase());
            }
        }

        int btnWidth = computeNameButtonWidth();
        int listWidth = Math.max(btnWidth, cvUserList.getTransform().getWidth());
        int cols = Math.max(1, listWidth / btnWidth);
        int idx = 0;
        for (String name : context.onlinePlayerNames()) {
            if (name == null || name.isBlank() || memberNames.contains(name.toLowerCase())) {
                continue;
            }
            int x = (idx % cols) * btnWidth;
            int y = (idx / cols) * 16;
            PanelButton btnPlayer = new PanelButton(
                new GuiTransform(GuiAlign.TOP_LEFT, x, y, btnWidth, 16, 0),
                2,
                name);
            btnPlayer.setClickAction(b -> context.requestInvite(party.partyId(), name, INVITE_DURATION_MS));
            cvUserList.addPanel(btnPlayer);
            idx++;
        }

        if (scUserList != null) {
            scUserList.setEnabled(cvUserList.getScrollBounds().getHeight() > 0);
            scUserList.writeValue(prevScroll);
        }
    }

    public PanelTextField<String> getUsernameField() {
        return flName;
    }

    public CanvasScrolling getPlayerListCanvas() {
        return cvUserList;
    }

    private static int computeNameButtonWidth() {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer fr = mc == null ? null : mc.fontRenderer;
        return fr != null ? Math.max(96, fr.getStringWidth("________________")) : 96;
    }
}
