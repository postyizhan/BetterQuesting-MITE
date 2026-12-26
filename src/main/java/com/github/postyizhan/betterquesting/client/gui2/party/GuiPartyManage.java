package com.github.postyizhan.betterquesting.client.gui2.party;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelPlayerPortrait;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.questing.party.PartyAccess;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Party management screen ported from upstream
 * {@code betterquesting.client.gui2.party.GuiPartyManage} (lines 45-290), extended with a
 * reward-sharing toggle backed by {@code PartyInstance.SHARE_REWARDS}.
 */
public class GuiPartyManage extends GuiScreenCanvas implements INeedsRefresh {
    private final PartyViewContext context;
    private PanelTextBox txTitle;
    private PanelTextField<String> flName;
    private PanelButton btnSetName;
    private PanelButton btnInvite;
    private PanelButton btnShareRewards;
    private CanvasScrolling cvUserList;
    private PanelVScrollBar scUserList;

    public GuiPartyManage(GuiScreen parent) {
        this(parent, PartyViewContext.live());
    }

    public GuiPartyManage(GuiScreen parent, PartyViewContext context) {
        super(parent);
        this.context = context != null ? context : PartyViewContext.live();
    }

    @Override
    public void refreshGui() {
        PartyViewContext.PartyData party = context.currentParty();
        if (party == null) {
            openScreen(new GuiPartyCreate(this.parent, context));
            return;
        }
        if (this.flName != null) {
            applyPartyState(party);
            rebuildMemberList(party);
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        PartyViewContext.PartyData party = context.currentParty();
        if (party == null) {
            openScreen(new GuiPartyCreate(this.parent, context));
            return;
        }

        PartyViewContext.MemberData selfMember = party.findMember(context.viewerId());
        EnumPartyStatus rawStatus = selfMember != null ? selfMember.status() : EnumPartyStatus.MEMBER;
        EnumPartyStatus viewerStatus = context.isOperator() ? EnumPartyStatus.OWNER : rawStatus;
        int viewerLevel = PartyAccess.levelOf(rawStatus, context.isOperator());
        boolean isOwner = viewerStatus == EnumPartyStatus.OWNER;
        boolean isAdmin = viewerStatus.ordinal() >= EnumPartyStatus.ADMIN.ordinal();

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
            QuestTranslation.translate("betterquesting.title.party", party.name())
        ).setAlignment(1);
        txTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(txTitle);

        // Left half: rename, leave, invite, reward sharing toggle
        CanvasEmpty cvLeftHalf = new CanvasEmpty(
            new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 64, 8, 64), 0));
        cvBackground.addPanel(cvLeftHalf);

        PanelButton btnLeave = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -75, 32, 70, 16, 0),
            3,
            QuestTranslation.translate("betterquesting.btn.party_leave"));
        btnLeave.setClickAction(b -> context.requestKick(party.partyId(), context.viewerName()));
        cvLeftHalf.addPanel(btnLeave);

        btnInvite = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, 5, 32, 70, 16, 0),
            2,
            QuestTranslation.translate("betterquesting.btn.party_invite"));
        btnInvite.setActive(isAdmin);
        btnInvite.setClickAction(b -> openScreen(new GuiPartyInvite(this, context)));
        cvLeftHalf.addPanel(btnInvite);

        flName = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -75, -32, 134, 16, 0),
            party.name(),
            FieldFilterString.INSTANCE);
        flName.setMaxLength(64);
        flName.setActive(isOwner);
        cvLeftHalf.addPanel(flName);

        btnSetName = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, 59, -32, 16, 16, 0),
            4,
            "");
        btnSetName.setIcon(PresetIcon.ICON_REFRESH.getTexture());
        btnSetName.setActive(isOwner);
        btnSetName.setClickAction(b -> context.requestEdit(party.partyId(), flName.getRawText(), party.shareRewards()));
        cvLeftHalf.addPanel(btnSetName);

        PanelTextBox txName = new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -75, -48, 134, 16, 0),
            QuestTranslation.translate("betterquesting.gui.name"));
        txName.setColor(PresetColor.TEXT_MAIN.getColor());
        cvLeftHalf.addPanel(txName);

        btnShareRewards = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -75, 56, 150, 16, 0),
            5,
            QuestTranslation.translate(party.shareRewards()
                ? "betterquesting.gui.party.rewards_on"
                : "betterquesting.gui.party.rewards_off"));
        btnShareRewards.setActive(isAdmin);
        btnShareRewards.setClickAction(
            b -> context.requestEdit(party.partyId(), party.name(), !party.shareRewards()));
        cvLeftHalf.addPanel(btnShareRewards);

        // Right half: scrollable member list
        CanvasEmpty cvRightHalf = new CanvasEmpty(
            new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 32, 16, 32), 0));
        cvBackground.addPanel(cvRightHalf);

        PanelTextBox txMembers = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.party_members")
        ).setAlignment(1);
        txMembers.setColor(PresetColor.TEXT_HEADER.getColor());
        cvRightHalf.addPanel(txMembers);

        cvUserList = new CanvasScrolling(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 16, 8, 0), 0));
        cvRightHalf.addPanel(cvUserList);

        scUserList = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 16, 0, 0), 0));
        cvRightHalf.addPanel(scUserList);
        cvUserList.setScrollDriverY(scUserList);

        applyPartyState(party);
        rebuildMemberList(party);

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
    }

    private void applyPartyState(PartyViewContext.PartyData party) {
        PartyViewContext.MemberData selfMember = party.findMember(context.viewerId());
        EnumPartyStatus rawStatus = selfMember != null ? selfMember.status() : EnumPartyStatus.MEMBER;
        EnumPartyStatus viewerStatus = context.isOperator() ? EnumPartyStatus.OWNER : rawStatus;
        boolean isOwner = viewerStatus == EnumPartyStatus.OWNER;
        boolean isAdmin = viewerStatus.ordinal() >= EnumPartyStatus.ADMIN.ordinal();

        if (txTitle != null) {
            txTitle.setText(QuestTranslation.translate("betterquesting.title.party", party.name()));
        }
        if (flName != null) {
            if (!flName.isFocused()) {
                flName.setText(party.name());
            }
            flName.setActive(isOwner);
        }
        if (btnSetName != null) {
            btnSetName.setActive(isOwner);
            btnSetName.setClickAction(
                b -> context.requestEdit(party.partyId(), flName.getRawText(), party.shareRewards()));
        }
        if (btnInvite != null) {
            btnInvite.setActive(isAdmin);
        }
        if (btnShareRewards != null) {
            btnShareRewards.setText(QuestTranslation.translate(party.shareRewards()
                ? "betterquesting.gui.party.rewards_on"
                : "betterquesting.gui.party.rewards_off"));
            btnShareRewards.setActive(isAdmin);
            btnShareRewards.setClickAction(
                b -> context.requestEdit(party.partyId(), party.name(), !party.shareRewards()));
        }
    }

    private void rebuildMemberList(PartyViewContext.PartyData party) {
        if (cvUserList == null) return;
        float prevScroll = scUserList == null ? 0F : scUserList.readValue();
        cvUserList.resetCanvas();

        PartyViewContext.MemberData selfMember = party.findMember(context.viewerId());
        EnumPartyStatus rawStatus = selfMember != null ? selfMember.status() : EnumPartyStatus.MEMBER;
        int viewerLevel = PartyAccess.levelOf(rawStatus, context.isOperator());
        boolean renderWorldEntities = hasLiveWorld();
        boolean hardcore = context.isHardcore();

        int rowIndex = 0;
        for (PartyViewContext.MemberData member : party.members()) {
            int y = rowIndex * 32;
            if (renderWorldEntities) {
                cvUserList.addPanel(new PanelPlayerPortrait(
                    new GuiTransform(GuiAlign.TOP_LEFT, 0, y, 32, 32, 0),
                    member.uuid(),
                    member.name()));
            }

            PanelTextBox txMemName = new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_LEFT, 36, y + 4, 96, 12, 0),
                member.name());
            txMemName.setColor(PresetColor.TEXT_MAIN.getColor());
            cvUserList.addPanel(txMemName);

            BigItemStack heart = context.heartIcon(1);
            if (heart != null) {
                cvUserList.addPanel(new PanelGeneric(
                    new GuiTransform(GuiAlign.TOP_LEFT, 36, y + 16, 16, 16, 0),
                    new ItemTexture(heart)));
            }

            String livesTxt = hardcore ? " x " + member.lives() : " x \u221E";
            PanelTextBox txLives = new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_LEFT, 54, y + 20, 64, 12, 0),
                livesTxt);
            txLives.setColor(PresetColor.TEXT_MAIN.getColor());
            cvUserList.addPanel(txLives);

            boolean isSelf = context.viewerId() != null && context.viewerId().equals(member.uuid());
            int targetLevel = PartyAccess.levelOf(member.status(), false);
            boolean canKick = isSelf || PartyAccess.canKick(viewerLevel, targetLevel, false);

            PanelButton btnKick = new PanelButton(
                new GuiTransform(GuiAlign.TOP_RIGHT, -32, y, 32, 32, 0),
                3,
                QuestTranslation.translate("betterquesting.btn.party_kick"));
            btnKick.setActive(canKick);
            btnKick.setClickAction(b -> context.requestKick(party.partyId(), member.name()));
            cvUserList.addPanel(btnKick);

            rowIndex++;
        }

        if (scUserList != null) {
            scUserList.setEnabled(cvUserList.getScrollBounds().getHeight() > 0);
            scUserList.writeValue(prevScroll);
        }
    }

    public PanelTextField<String> getNameField() {
        return flName;
    }

    public PanelButton getSetNameButton() {
        return btnSetName;
    }

    public PanelButton getInviteButton() {
        return btnInvite;
    }

    public PanelButton getShareRewardsButton() {
        return btnShareRewards;
    }

    public CanvasScrolling getMemberListCanvas() {
        return cvUserList;
    }

    private static boolean hasLiveWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.theWorld != null;
    }
}
