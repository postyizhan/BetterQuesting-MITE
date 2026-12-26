package com.github.postyizhan.betterquesting.client.gui2.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.client.gui2.party.PartyViewContext.InviteData;
import com.github.postyizhan.betterquesting.client.gui2.party.PartyViewContext.MemberData;
import com.github.postyizhan.betterquesting.client.gui2.party.PartyViewContext.PartyData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class M3Batch1PartyScreensTest {
    private static final UUID OWNER = new UUID(1, 1);
    private static final UUID ADMIN = new UUID(1, 2);
    private static final UUID MEMBER = new UUID(1, 3);

    @Test
    void guiPartyCreateListsInvitesAndComputesExpiryFraction() {
        StubContext ctx = new StubContext(OWNER, "Steve", null);
        ctx.now = 1_000_000L;
        ctx.invites = List.of(
            new InviteData(2, "Later Party", 1_300_000L),
            new InviteData(1, "Soon Party", 1_150_000L));

        GuiPartyCreate screen = new GuiPartyCreate(null, ctx);
        screen.initPanel();

        assertNotNull(screen.getNameField());
        assertEquals(2, screen.getExpiryBars().size());
        assertEquals(0.5F, GuiPartyCreate.computeExpiryFraction(1_150_000L, 1_000_000L), 0.001F);
        assertEquals(0F, GuiPartyCreate.computeExpiryFraction(999_000L, 1_000_000L), 0.001F);
        assertEquals(1F, GuiPartyCreate.computeExpiryFraction(2_000_000L, 1_000_000L), 0.001F);

        List<PanelButton> inviteButtons = collectButtons(screen.getInvitePanel().getChildren());
        assertEquals(4, inviteButtons.size());
        // First row is party 1 ("Soon Party") because invites are sorted ascending by expiry.
        inviteButtons.get(0).onButtonClick();
        inviteButtons.get(1).onButtonClick();
        assertEquals(List.of(1), ctx.acceptedInvites);
        assertEquals(List.of(1), ctx.declinedInvites);
    }

    @Test
    void guiPartyManageRespectsRoleGatingAndLivesFormatting() {
        PartyData party = new PartyData(7, "Alpha", false, List.of(
            new MemberData(OWNER, "Owner", EnumPartyStatus.OWNER, 4),
            new MemberData(ADMIN, "Admin", EnumPartyStatus.ADMIN, 3),
            new MemberData(MEMBER, "Member", EnumPartyStatus.MEMBER, 2)));

        // Owner in hardcore mode
        StubContext ownerCtx = new StubContext(OWNER, "Owner", party);
        ownerCtx.hardcore = true;
        GuiPartyManage ownerScreen = new GuiPartyManage(null, ownerCtx);
        ownerScreen.initPanel();
        assertTrue(ownerScreen.getNameField().isActive());
        assertTrue(ownerScreen.getSetNameButton().isActive());
        assertTrue(ownerScreen.getInviteButton().isActive());
        assertTrue(ownerScreen.getShareRewardsButton().isActive());
        ownerScreen.getShareRewardsButton().onButtonClick();
        assertEquals(List.of("edit:7:Alpha:true"), ownerCtx.actions);
        assertTrue(collectTexts(ownerScreen.getMemberListCanvas().getChildren()).contains(" x 4"));

        // Admin in non-hardcore mode
        StubContext adminCtx = new StubContext(ADMIN, "Admin", party);
        adminCtx.hardcore = false;
        GuiPartyManage adminScreen = new GuiPartyManage(null, adminCtx);
        adminScreen.initPanel();
        assertFalse(adminScreen.getNameField().isActive());
        assertFalse(adminScreen.getSetNameButton().isActive());
        assertTrue(adminScreen.getInviteButton().isActive());
        assertTrue(adminScreen.getShareRewardsButton().isActive());
        assertTrue(collectTexts(adminScreen.getMemberListCanvas().getChildren()).contains(" x \u221E"));

        // Regular member
        StubContext memberCtx = new StubContext(MEMBER, "Member", party);
        GuiPartyManage memberScreen = new GuiPartyManage(null, memberCtx);
        memberScreen.initPanel();
        assertFalse(memberScreen.getNameField().isActive());
        assertFalse(memberScreen.getSetNameButton().isActive());
        assertFalse(memberScreen.getInviteButton().isActive());
        assertFalse(memberScreen.getShareRewardsButton().isActive());
    }

    @Test
    void guiPartyInviteFiltersOutExistingMembers() {
        PartyData party = new PartyData(7, "Alpha", false, List.of(
            new MemberData(OWNER, "Owner", EnumPartyStatus.OWNER, 3),
            new MemberData(MEMBER, "Member", EnumPartyStatus.MEMBER, 3)));
        StubContext ctx = new StubContext(OWNER, "Owner", party);
        ctx.online = List.of("Owner", "member", "StrangerOne", "StrangerTwo");

        GuiPartyInvite screen = new GuiPartyInvite(null, ctx);
        screen.initPanel();
        List<PanelButton> buttons = collectButtons(screen.getPlayerListCanvas().getChildren());
        assertEquals(2, buttons.size());
        assertEquals("StrangerOne", buttons.get(0).getText());
        assertEquals("StrangerTwo", buttons.get(1).getText());
        buttons.get(0).onButtonClick();
        assertEquals(List.of("invite:7:StrangerOne:300000"), ctx.actions);

        // refreshGui() must preserve in-progress text field input and focus
        screen.getUsernameField().setText("DraftUser");
        screen.getUsernameField().lockFocus(true);
        screen.refreshGui();
        assertEquals("DraftUser", screen.getUsernameField().getRawText());
        assertTrue(screen.getUsernameField().isFocused());
    }

    @Test
    void guiPartyManageRefreshPreservesFocusedNameAndGatesKickButtons() {
        PartyData initial = new PartyData(7, "Alpha", false, List.of(
            new MemberData(OWNER, "Owner", EnumPartyStatus.OWNER, 3),
            new MemberData(MEMBER, "Member", EnumPartyStatus.MEMBER, 3)));
        StubContext ctx = new StubContext(OWNER, "Owner", initial);
        GuiPartyManage screen = new GuiPartyManage(null, ctx);
        screen.initPanel();

        List<PanelButton> ownerKickBtns = collectButtons(screen.getMemberListCanvas().getChildren());
        assertEquals(2, ownerKickBtns.size());
        assertTrue(ownerKickBtns.get(0).isActive());
        assertTrue(ownerKickBtns.get(1).isActive());

        screen.getNameField().setText("Typing...");
        screen.getNameField().lockFocus(true);
        ctx.party = new PartyData(7, "ServerName", true, initial.members());
        screen.refreshGui();
        assertEquals("Typing...", screen.getNameField().getRawText());
        assertTrue(screen.getNameField().isFocused());

        screen.getNameField().lockFocus(false);
        screen.getNameField().onMouseClick(-10, -10, 0);
        screen.refreshGui();
        assertEquals("ServerName", screen.getNameField().getRawText());

        StubContext memberCtx = new StubContext(MEMBER, "Member", initial);
        GuiPartyManage memberScreen = new GuiPartyManage(null, memberCtx);
        memberScreen.initPanel();
        List<PanelButton> memberKickBtns = collectButtons(memberScreen.getMemberListCanvas().getChildren());
        assertFalse(memberKickBtns.get(0).isActive());
        assertTrue(memberKickBtns.get(1).isActive());
    }

    private static List<PanelButton> collectButtons(List<IGuiPanel> panels) {
        List<PanelButton> result = new ArrayList<>();
        for (IGuiPanel panel : panels) {
            if (panel instanceof PanelButton btn) result.add(btn);
        }
        return result;
    }

    private static List<String> collectTexts(List<IGuiPanel> panels) {
        List<String> result = new ArrayList<>();
        for (IGuiPanel panel : panels) {
            if (panel instanceof PanelTextBox box) result.add(box.getText());
        }
        return result;
    }

    private static final class StubContext implements PartyViewContext {
        final UUID viewerId;
        final String viewerName;
        PartyData party;
        boolean hardcore;
        long now;
        List<InviteData> invites = List.of();
        List<String> online = List.of();
        final List<Integer> acceptedInvites = new ArrayList<>();
        final List<Integer> declinedInvites = new ArrayList<>();
        final List<String> actions = new ArrayList<>();

        StubContext(UUID viewerId, String viewerName, PartyData party) {
            this.viewerId = viewerId;
            this.viewerName = viewerName;
            this.party = party;
        }

        @Override
        public UUID viewerId() {
            return viewerId;
        }

        @Override
        public String viewerName() {
            return viewerName;
        }

        @Override
        public int viewerLives() {
            return 3;
        }

        @Override
        public boolean isHardcore() {
            return hardcore;
        }

        @Override
        public boolean isPartyEnabled() {
            return true;
        }

        @Override
        public boolean isOperator() {
            return false;
        }

        @Override
        public PartyData currentParty() {
            return party;
        }

        @Override
        public List<InviteData> pendingInvites() {
            return invites;
        }

        @Override
        public List<String> onlinePlayerNames() {
            return online;
        }

        @Override
        public BigItemStack heartIcon(int count) {
            return null;
        }

        @Override
        public long currentTimeMillis() {
            return now;
        }

        @Override
        public void requestCreate(String name) {
            actions.add("create:" + name);
        }

        @Override
        public void requestEdit(int partyId, String name, boolean shareRewards) {
            actions.add("edit:" + partyId + ":" + name + ":" + shareRewards);
        }

        @Override
        public void requestInvite(int partyId, String username, long durationMillis) {
            actions.add("invite:" + partyId + ":" + username + ":" + durationMillis);
        }

        @Override
        public void requestAcceptInvite(int partyId) {
            acceptedInvites.add(partyId);
        }

        @Override
        public void requestDeclineInvite(int partyId) {
            declinedInvites.add(partyId);
        }

        @Override
        public void requestKick(int partyId, String username) {
            actions.add("kick:" + partyId + ":" + username);
        }
    }
}
