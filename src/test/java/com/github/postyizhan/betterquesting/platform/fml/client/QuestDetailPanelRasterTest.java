package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.client.gui.QuestDetail;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction;
import com.github.postyizhan.betterquesting.questing.tasks.TaskStorage;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.StandardRewardFactories;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.StandardTaskFactories;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.lwjgl.input.Keyboard;

class QuestDetailPanelRasterTest {
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 360, 204);
    private static final int NODE_X = 26;
    private static final int NODE_Y = 64;
    private static final int DETAIL_X = 201;
    private static final int BODY_Y = 67;
    private static final int SLOT_Y = 167;
    private static final int BUTTON_Y = 195;
    private static final int EDIT_X = 308;
    private static final int PANEL_BODY = 0xFF1A1A1A;
    private static final int INPUT_BODY = 0xFF282828;
    private static final int HOVER = 0xFF536982;
    private static final int DISABLED = 0xFF686868;
    private static final int INACTIVE = 0xFF3C3C3C;
    private static final int ACTIVE = 0xFF404040;
    private static final int CLAIMED = 0xFF779AC5;
    private static final int SELECTION = 0xFFE6B865;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int ICON = 0xFF229E96;
    private static final int STICK_ICON = 0xFFBA743E;
    private static final int GOLD_ICON = 0xFFF5C544;
    private static final UUID QUEST = new UUID(0, 1);
    private static final UUID OTHER_QUEST = new UUID(0, 2);
    private static final UUID VIEWER = new UUID(1, 1);
    private static final UUID TOKEN = new UUID(2, 2);
    private static final String CHANNEL = "betterquesting:claim";
    private static final ResourceKey ITEM_TEXTURE = new ResourceKey("minecraft", "textures/items/diamond.png");
    private static final ResourceKey STICK_TEXTURE = new ResourceKey("minecraft", "textures/items/stick.png");
    private static final ResourceKey GOLD_TEXTURE = new ResourceKey("minecraft", "textures/items/gold_ingot.png");
    private static final String CONFIRM_CHOICES = "Confirm choices";

    @Test
    void clickingNodeShowsDetailsAndTogglesTheSelectionOutline() throws Exception {
        var f = new Fixture();
        f.draw();
        int unselected = f.raster.textCommands().size();
        assertEquals(INACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        assertTrue(f.claims.isEmpty());
        assertEquals(CLAIMED, f.raster.pixel(NODE_X, NODE_Y - 1));

        f.detailAvailable = false;
        f.clickNode();
        f.draw();
        assertTrue(f.text().contains("Quest details unavailable"));
        assertTrue(f.checks.isEmpty());
        f.detailAvailable = true;
        f.screen.updateScreen();
        f.replyCheck(RewardClaimCheck.State.UNCLAIMED);
        f.draw();
        assertTrue(f.raster.textCommands().size() > unselected);
        assertEquals(List.of("First quest", "Title", "First quest", "Description", "Find a diamond.", "Prerequisites",
            "None", "Objectives", "Manual confirmation", "—", "Rewards", "Items", "3"), f.detailText());
        assertEquals(SELECTION, f.raster.pixel(NODE_X, NODE_Y - 1));
        assertEquals(CLAIMED, f.raster.pixel(NODE_X, NODE_Y));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(ICON, f.raster.pixel(DETAIL_X + 2, SLOT_Y + 2));
        assertEquals(TEXT, f.raster.pixel(DETAIL_X + 17, SLOT_Y + 17));

        f.clickNode();
        f.draw();
        assertEquals(unselected, f.raster.textCommands().size());
        assertEquals(CLAIMED, f.raster.pixel(NODE_X, NODE_Y - 1));
        assertEquals(INACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
    }

    @Test
    void claimedReplyRepaintsTheButtonAndRewardSlot() throws Exception {
        var f = new Fixture();
        f.ready();
        f.clickClaim();
        assertEquals(new RewardClaimRequest(QUEST, RewardClaimRequest.NO_CHOICE),
            RewardClaimCodec.decodeRequest(f.claims.get(0).toVanilla().data).orElseThrow());
        assertEquals(CHANNEL, f.claims.get(0).toVanilla().channel);
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, SLOT_Y));
        assertTrue(f.text().contains("Claiming rewards…"));
        f.clickClaim();
        assertEquals(1, f.claims.size());

        f.replyClaim(QUEST, RewardClaimStatus.CLAIMED);
        f.draw();
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        assertEquals(ICON, f.raster.pixel(DETAIL_X + 2, SLOT_Y + 2));
        assertTrue(f.text().contains("Rewards claimed"));

        f.clickNode();
        f.clickNode();
        f.draw();
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        assertEquals(1, f.checks.size(), "a settled quest stays settled when reselected on the same connection");
    }

    @Test
    void completedClaimButtonDoesNotSendAgain() throws Exception {
        var f = new Fixture();
        f.ready();
        f.clickClaim();
        f.replyClaim(QUEST, RewardClaimStatus.CLAIMED);
        f.clickClaim();
        assertEquals(1, f.claims.size(), "clicking a claimed quest must not queue another request");
    }

    @Test
    void alreadyClaimedReplyAlsoSettlesSlots() throws Exception {
        var f = new Fixture();
        f.ready();
        f.clickClaim();
        f.replyClaim(QUEST, RewardClaimStatus.ALREADY_CLAIMED);
        f.draw();
        assertTrue(f.text().contains("Already claimed"));
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        f.clickClaim();
        assertEquals(1, f.claims.size());
    }

    @Test
    void otherResultCodesDisplayLocalizedFeedback() throws Exception {
        Map<RewardClaimStatus, String> messages = Map.of(
            RewardClaimStatus.NOT_CLAIMABLE, "奖励暂不可领取",
            RewardClaimStatus.PARTIAL_FAILURE, "部分奖励发放失败",
            RewardClaimStatus.REJECTED, "领取请求被拒绝");
        for (var message : messages.entrySet()) {
            var f = new Fixture(PANEL, "First quest", "Find a diamond.", "zh_CN");
            f.ready();
            f.clickClaim();
            f.replyClaim(QUEST, message.getKey());
            f.draw();
            assertTrue(f.text().contains(message.getValue()));
            assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, SLOT_Y));
        }
    }

    @Test
    void choiceDialogShowsEachConfiguredItemWithItsIconNameAndQuantity() throws Exception {
        var f = Fixture.withChoices();
        f.ready();
        f.click(DETAIL_X + 1, SLOT_Y + 1);
        assertTrue(f.claims.isEmpty());
        f.clickClaim();
        f.draw();
        assertFalse(f.text().contains(CONFIRM_CHOICES));

        f.replyClaim(QUEST, RewardClaimStatus.CHOICE_REQUIRED);
        f.draw();
        assertEquals(List.of("Diamond", "Stick"),
            f.text().stream().filter(name -> name.equals("Diamond") || name.equals("Stick")).toList());
        assertEquals(ICON, f.optionIconPixel("Diamond"));
        assertEquals(STICK_ICON, f.optionIconPixel("Stick"));
        for (String count : List.of("×3", "×1")) {
            var label = f.label(count);
            assertEquals(TEXT, f.raster.pixel(label.x(), label.y()));
        }
        assertEquals(DISABLED, f.buttonPixel(CONFIRM_CHOICES));
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(1, f.claims.size());
    }

    @Test
    void eachChoiceGroupKeepsOnePickAndSendsTheOriginalRewardSlotsAndIndices() throws Exception {
        var f = Fixture.withChoices("en_US", Map.of(
            7, List.of(item("diamond", 0), item("diamond", 3), item("stick", 1)),
            13, List.of(item("gold_ingot", 4))));
        f.openChoices();
        assertTrue(f.text().containsAll(List.of("Choice group 1", "Choice group 2")));
        assertEquals(GOLD_ICON, f.optionIconPixel("Gold ingot"));
        f.clickLabel("Diamond");
        f.draw();
        assertEquals(CLAIMED, f.optionBackground("Diamond"));
        assertEquals(DISABLED, f.buttonPixel(CONFIRM_CHOICES));
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(1, f.claims.size());

        f.clickLabel("Stick");
        f.clickLabel("Gold ingot");
        f.draw();
        assertEquals(ACTIVE, f.optionBackground("Diamond"));
        assertEquals(CLAIMED, f.optionBackground("Stick"));
        assertEquals(CLAIMED, f.optionBackground("Gold ingot"));
        assertEquals(ACTIVE, f.buttonPixel(CONFIRM_CHOICES));
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(2, f.claims.size());
        assertEquals(new RewardClaimRequest(QUEST, Map.of(7, 2, 13, 0)), f.lastClaim());
        assertEquals(CHANNEL, f.claims.get(1).toVanilla().channel);
    }

    @Test
    void pendingChoiceConfirmDrawsTheDisabledColor() throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.submitDiamondChoice();
        f.draw();
        assertTrue(f.text().contains("Claiming rewards…"));
        assertEquals(DISABLED, f.buttonPixel(CONFIRM_CHOICES));
    }

    @Test
    void pendingChoiceStatusOpensTheDialogWithoutRestartingTheClaim() throws Exception {
        var f = Fixture.withChoices();
        f.clickNode();
        f.replyCheck(RewardClaimCheck.State.CHOICE_REQUIRED);
        f.draw();
        assertTrue(f.text().contains(CONFIRM_CHOICES));
        assertTrue(f.claims.isEmpty());
        f.submitDiamondChoice();
        assertEquals(1, f.claims.size());
        assertEquals(new RewardClaimRequest(QUEST, Map.of(7, 1)), f.lastClaim());
    }

    @Test
    void repeatedConfirmClicksQueueOnlyOneChoiceRequest() throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.submitDiamondChoice();
        f.clickLabel(CONFIRM_CHOICES);
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(2, f.claims.size(), "one initial claim and one selection");
        assertEquals(new RewardClaimRequest(QUEST, Map.of(7, 1)), f.lastClaim());
    }

    @ParameterizedTest
    @EnumSource(value = RewardClaimStatus.class, names = {"CLAIMED", "ALREADY_CLAIMED"})
    void successfulChoiceResultClosesTheDialogAndRefreshesTheRewardSlot(RewardClaimStatus status) throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.submitDiamondChoice();
        f.replyClaim(QUEST, status);
        f.draw();
        assertFalse(f.text().contains(CONFIRM_CHOICES));
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(ICON, f.raster.pixel(DETAIL_X + 2, SLOT_Y + 2));
        assertTrue(f.text().contains(status == RewardClaimStatus.CLAIMED ? "Rewards claimed" : "Already claimed"));
        assertEquals(2, f.claims.size());
    }

    @ParameterizedTest
    @EnumSource(value = RewardClaimStatus.class, names = {"REJECTED", "PARTIAL_FAILURE"})
    void choiceFailureShowsItsReasonAndRetriesTheSameSelection(RewardClaimStatus status) throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.submitDiamondChoice();
        var selection = f.lastClaim();
        f.replyClaim(QUEST, status);
        f.draw();
        String reason = status == RewardClaimStatus.REJECTED ? "Claim rejected" : "Some rewards failed";
        assertTrue(f.raster.textCommands().stream().anyMatch(c -> c.text().equals(reason) && c.y() < BUTTON_Y));
        assertEquals(ACTIVE, f.buttonPixel(CONFIRM_CHOICES));
        f.clickLabel("Stick");
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(3, f.claims.size());
        assertEquals(selection, f.lastClaim());
    }

    @Test
    void choiceSendFailureCanRetryTheSelectedReward() throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.canSend = false;
        f.submitDiamondChoice();
        f.draw();
        assertTrue(f.raster.textCommands().stream().anyMatch(c -> c.text().equals("Could not send claim") && c.y() < BUTTON_Y));
        assertEquals(1, f.claims.size());
        f.canSend = true;
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(2, f.claims.size());
        assertEquals(new RewardClaimRequest(QUEST, Map.of(7, 1)), f.lastClaim());
    }

    @Test
    void choiceTimeoutChecksTheServerStateBeforeResumingAClaim() throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.submitDiamondChoice();
        f.expire();
        f.draw();
        assertTrue(f.text().contains("No claim reply"));
        f.clickLabel("Check claim status");
        assertEquals(2, f.checks.size());
        assertEquals(2, f.claims.size());
        f.replyCheck(RewardClaimCheck.State.UNCLAIMED);
        f.draw();
        assertTrue(f.text().contains("Resume claiming rewards"));
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(3, f.claims.size());
        assertEquals(new RewardClaimRequest(QUEST, RewardClaimRequest.NO_CHOICE), f.lastClaim());
    }

    @Test
    void escapeDismissesWithoutSendingAndChoiceCanBeReopened() throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.clickLabel("Diamond");
        f.clickNode();
        f.draw();
        assertEquals(ACTIVE, f.buttonPixel(CONFIRM_CHOICES));
        f.key(Keyboard.KEY_ESCAPE);
        assertEquals(1, f.claims.size(), "Escape must never submit the selected rewards");
        assertEquals(QuestClaimSession.State.CHOICE_REQUIRED, f.session.state(QUEST));
        f.draw();
        assertFalse(f.text().contains(CONFIRM_CHOICES));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, SLOT_Y));
        f.clickClaim();
        f.draw();
        assertEquals(DISABLED, f.buttonPixel(CONFIRM_CHOICES));
        assertEquals(1, f.claims.size());
        assertEquals(1, f.checks.size());
    }

    @Test
    void aDisconnectedChoiceDialogCannotQueueASelection() throws Exception {
        var f = Fixture.withChoices();
        f.openChoices();
        f.clickLabel("Diamond");
        f.session.close();
        f.clickLabel(CONFIRM_CHOICES);
        f.draw();
        assertTrue(f.text().contains("Disconnected"));
        assertEquals(DISABLED, f.buttonPixel(CONFIRM_CHOICES));
        assertEquals(1, f.claims.size());
    }

    @ParameterizedTest
    @EnumSource(value = RewardClaimStatus.class, names = {"CHOICE_REQUIRED", "NOT_CLAIMABLE"})
    void emptyChoiceConfigurationShowsALocalizedErrorAndDisablesConfirm(RewardClaimStatus status) throws Exception {
        var f = Fixture.withChoices("zh_CN", Map.of(7, List.of()));
        f.ready();
        f.clickClaim();
        f.replyClaim(QUEST, status);
        f.draw();
        var error = f.label("有一组自选奖励没有可选物品。");
        assertEquals(TEXT, f.raster.pixel(error.x(), error.y()));
        assertEquals(DISABLED, f.buttonPixel("确认选择"));
        assertTrue(f.raster.attemptedItemIcons().isEmpty());
        f.clickLabel("确认选择");
        assertEquals(1, f.claims.size());
    }

    @Test
    void scrollingTheDialogCanReachAndSubmitTheLastChoice() throws Exception {
        List<ItemTypeSpec> choices = new ArrayList<>();
        for (int count = 1; count <= 8; count++) choices.add(item("diamond", count));
        var f = Fixture.withChoices("en_US", Map.of(7, choices));
        f.openChoices();
        assertFalse(f.text().contains("×8"));
        var first = f.label("×1");
        assertTrue(f.screen.scrollAt(first.x(), first.y(), 200));
        f.draw();
        assertTrue(f.text().contains("×8"));
        f.clickLabel("×8");
        f.clickLabel(CONFIRM_CHOICES);
        assertEquals(new RewardClaimRequest(QUEST, Map.of(7, 7)), f.lastClaim());
    }

    @Test
    void incompleteAndRewardlessQuestsKeepTheButtonDisabled() throws Exception {
        var f = new Fixture();
        f.clickNode();
        f.replyCheck(RewardClaimCheck.State.INCOMPLETE);
        f.clickClaim();
        f.draw();
        assertTrue(f.text().contains("Quest incomplete"));
        assertEquals(0xFF686868, f.raster.pixel(DETAIL_X, BUTTON_Y));

        f.click(NODE_X + 40, NODE_Y);
        f.draw();
        assertEquals("Second quest", f.detailText().get(0));
        assertTrue(f.text().contains("No rewards"));
        assertEquals(1, f.checks.size());
        f.clickClaim();
        assertTrue(f.claims.isEmpty());
    }

    @Test
    void failedSendAndMissingRepliesHaveVisibleRetryStates() throws Exception {
        var f = new Fixture();
        f.canSend = false;
        f.clickNode();
        f.draw();
        assertTrue(f.text().contains("Reward check failed"));
        f.canSend = true;
        f.clickClaim();
        f.expire();
        f.draw();
        assertTrue(f.text().contains("No reward status reply"));

        f.clickClaim();
        f.replyCheck(RewardClaimCheck.State.UNCLAIMED);
        f.canSend = false;
        f.clickClaim();
        f.draw();
        assertTrue(f.text().contains("Could not send claim"));
        f.canSend = true;
        f.clickClaim();
        f.expire();
        f.draw();
        assertTrue(f.text().contains("No claim reply"));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, SLOT_Y));
        f.clickClaim();
        f.replyCheck(RewardClaimCheck.State.CLAIMED);
        f.draw();
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        assertEquals(1, f.claims.size());
    }

    @Test
    void newConnectionDisplaysTheServerStateAndIgnoresUnmatchedReplies() throws Exception {
        var before = new Fixture();
        before.ready();
        before.clickClaim();
        before.replyClaim(QUEST, RewardClaimStatus.CLAIMED);
        before.session.close();
        before.draw();
        assertTrue(before.text().contains("Disconnected"));

        var after = new Fixture();
        after.clickNode();
        after.replyClaim(QUEST, RewardClaimStatus.CLAIMED);
        after.replyCheck(RewardClaimCheck.State.UNCLAIMED);
        after.draw();
        assertEquals(ACTIVE, after.raster.pixel(DETAIL_X, SLOT_Y));
        assertEquals(ACTIVE, after.raster.pixel(DETAIL_X, BUTTON_Y));
        after.clickNode();
        after.clickNode();
        after.replyCheck(RewardClaimCheck.State.CLAIMED);
        after.draw();
        assertEquals(CLAIMED, after.raster.pixel(DETAIL_X, SLOT_Y));
    }

    @Test
    void matchesClaimAndStatusRepliesToTheRequestedQuestAndRefresh() throws Exception {
        var f = new Fixture();
        f.clickNode();
        var oldCheck = f.lastCheck();
        f.expire();
        f.clickClaim();
        f.deliver(RewardClaimTransportPackets.checkResult(
            new RewardClaimCheck.Result(oldCheck, RewardClaimCheck.State.CLAIMED)));
        f.draw();
        assertTrue(f.text().contains("Checking rewards…"));
        f.replyCheck(RewardClaimCheck.State.UNCLAIMED);
        f.clickClaim();
        f.replyClaim(OTHER_QUEST, RewardClaimStatus.CLAIMED);
        f.draw();
        assertTrue(f.text().contains("Claiming rewards…"));
        f.replyClaim(QUEST, RewardClaimStatus.CLAIMED);
        f.draw();
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
    }

    @Test
    void newerStatusStillOverridesALateClaimReply() throws Exception {
        var f = new Fixture();
        f.ready();
        f.clickClaim();
        f.expire();
        f.clickClaim();
        f.replyClaim(QUEST, RewardClaimStatus.ALREADY_CLAIMED);
        f.draw();
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        f.replyCheck(RewardClaimCheck.State.UNCLAIMED);
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, SLOT_Y));
    }

    @Test
    void legacyDescriptionPaintsDifferentColorsAndResetOnEveryDraw() throws Exception {
        var f = new Fixture(PANEL, "First quest", "§c红§a绿§r白", "zh_CN");
        f.ready();
        int y = BODY_Y + 30;
        for (int frame = 0; frame < 2; frame++) {
            f.draw();
            assertEquals(0xFFFF5555, f.raster.pixel(DETAIL_X, y));
            assertEquals(0xFF55FF55, f.raster.pixel(DETAIL_X + 1, y));
            assertEquals(TEXT, f.raster.pixel(DETAIL_X + 2, y));
            assertEquals(PANEL_BODY, f.raster.pixel(DETAIL_X + 3, y));
        }
    }

    @Test
    void boldDescriptionWrapsUsingItsGlyphWidthAndKeepsItsStyle() throws Exception {
        String description = "§c§l" + "X".repeat(80) + "§a绿\n§r尾";
        var f = new Fixture(PANEL, "First quest", description, "en_US");
        f.ready();
        f.draw();
        int y = BODY_Y + 30;
        assertEquals(0xFFFF5555, f.raster.pixel(DETAIL_X + 157, y));
        assertEquals(PANEL_BODY, f.raster.pixel(DETAIL_X + 158, y));
        assertEquals(0xFFFF5555, f.raster.pixel(DETAIL_X, y + 10));
        assertEquals(0xFFFF5555, f.raster.pixel(DETAIL_X + 1, y + 10));
        assertEquals(0xFF55FF55, f.raster.pixel(DETAIL_X + 2, y + 10));
        assertEquals(PANEL_BODY, f.raster.pixel(DETAIL_X + 3, y + 10));
        assertEquals(TEXT, f.raster.pixel(DETAIL_X, y + 20));
        assertEquals(PANEL_BODY, f.raster.pixel(DETAIL_X + 1, y + 20));
    }

    @Test
    void longDescriptionWrapsAndScrollsInsideItsClip() throws Exception {
        String longTitle = "T".repeat(180);
        String description = "Start " + "word ".repeat(300) + "\n中文段落 " + "字".repeat(700) + " Last";
        var f = new Fixture(PANEL, longTitle, description, "en_US");
        f.ready();
        f.draw();
        List<String> initial = f.detailText();
        assertEquals(longTitle, initial.get(0));
        assertTrue(initial.stream().anyMatch(line -> line.startsWith("Start ")));
        assertTrue(initial.size() > 4);
        assertTrue(initial.stream().skip(1).allMatch(line -> f.raster.textWidth(line) <= 158));
        assertEquals(TEXT, f.raster.pixel(DETAIL_X + 157, 57));
        assertEquals(0xFF1A1A1A, f.raster.pixel(DETAIL_X + 158, 57));
        assertFalse(f.screen.scrollAt(NODE_X, NODE_Y, 30));

        assertTrue(f.screen.scrollAt(DETAIL_X, BODY_Y, 1));
        f.draw();
        assertEquals(0xFF282828, f.raster.pixel(DETAIL_X, BODY_Y - 1));
        assertEquals(TEXT, f.raster.pixel(DETAIL_X, BODY_Y));
        for (int i = 0; i < 20; i++) {
            assertTrue(f.screen.scrollAt(DETAIL_X, BODY_Y, 30));
        }
        f.draw();
        assertEquals(longTitle, f.detailText().get(0));
        assertTrue(f.detailText().stream().filter(line -> line.contains("字")).count() > 1);
        assertTrue(f.detailText().stream().anyMatch(line -> line.endsWith("…")));
        assertFalse(f.detailText().stream().anyMatch(line -> line.contains("Last")));
        assertTrue(f.detailText().contains("Objectives"));
        assertTrue(f.raster.attemptedItemIcons().contains(ITEM_TEXTURE));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
    }

    @Test
    void narrowBookPlacesDetailsBelowTheGraph() throws Exception {
        var f = new Fixture(new CanvasRect(12, 12, 242, 204), "First quest", "Find a diamond.", "en_US");
        f.ready();
        f.draw();
        var title = f.raster.textCommands().stream().filter(c -> c.text().equals("First quest")).findFirst().orElseThrow();
        assertEquals(25, title.x());
        assertEquals(136, title.y());
        assertEquals(SELECTION, f.raster.pixel(NODE_X, NODE_Y - 1));
    }

    @Test
    void deniedPermissionLeavesTheEditAreaAsPanelBackgroundAndInert() throws Exception {
        var f = new Fixture("en_US", true);
        f.edits.requestAccess();
        f.replyEdit(new Result(Status.DENIED));
        f.ready();
        f.draw(EDIT_X, BUTTON_Y + 1);
        for (int x = EDIT_X - 1; x < 359; x++) {
            for (int y = BUTTON_Y; y < BUTTON_Y + 14; y++) {
                assertEquals(PANEL_BODY, f.raster.pixel(x, y), "hidden edit area at " + x + ", " + y);
            }
        }
        assertFalse(f.text().contains("Edit"));
        f.clickEdit();
        assertEquals(1, f.editPackets.size(), "the only packet is the initial permission query");
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
    }

    @Test
    void authorizedEditPaintsAndHoversOnlyWithASelectedQuest() throws Exception {
        var f = new Fixture("zh_CN", true);
        f.allowEditing();
        f.draw(EDIT_X, BUTTON_Y + 1);
        assertEquals(PANEL_BODY, f.raster.pixel(EDIT_X, BUTTON_Y));
        f.ready();
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(EDIT_X, BUTTON_Y));
        assertTrue(f.text().contains("编辑"));
        f.draw(EDIT_X, BUTTON_Y + 1);
        assertEquals(HOVER, f.raster.pixel(EDIT_X, BUTTON_Y));
        assertTrue(f.text().contains("前置任务"));
    }

    @Test
    void textInputDrawsACaretOnlyWhenFocusedAndRendersTheTypedValue() throws Exception {
        var f = Fixture.editing("en_US");
        int caretX = DETAIL_X + 2 + "First quest".length();
        int belowGlyphs = BODY_Y + 18;
        f.draw();
        assertEquals(SELECTION, f.raster.pixel(caretX, belowGlyphs));
        assertEquals(INPUT_BODY, f.raster.pixel(caretX + 1, belowGlyphs));
        assertTrue(f.text().containsAll(List.of("Save", "Cancel")));
        f.key(Keyboard.KEY_TAB);
        f.draw();
        assertEquals(INPUT_BODY, f.raster.pixel(caretX, belowGlyphs));
        assertEquals(SELECTION, f.raster.pixel(DETAIL_X + 2 + "Find a diamond.".length(), BODY_Y + 38));

        f.click(caretX + 1, BODY_Y + 11);
        f.shift(Keyboard.KEY_LEFT);
        f.shift(Keyboard.KEY_LEFT);
        f.draw();
        assertEquals(SELECTION, f.raster.pixel(caretX - 2, belowGlyphs));
        assertEquals(HOVER, f.raster.pixel(caretX - 1, belowGlyphs));
        f.type("!");
        f.draw();
        assertTrue(f.text().contains("First que!"));
        assertEquals(SELECTION, f.raster.pixel(caretX - 1, belowGlyphs));
    }

    @Test
    void typingTenCharactersAndLeavingTheFieldCommitsExactlyOneUndoStep() throws Exception {
        var f = Fixture.editing("en_US");
        f.draw();
        assertEquals(DISABLED, f.historyButtonPixel("Undo"));
        assertEquals(DISABLED, f.historyButtonPixel("Redo"));
        assertTrue(f.text().contains("Saving clears undo/redo."));
        f.type("0123456789");
        f.draw();
        assertEquals(ACTIVE, f.historyButtonPixel("Undo"));
        assertEquals(DISABLED, f.historyButtonPixel("Redo"));
        assertTrue(f.text().contains("First quest0123456789"));

        f.key(Keyboard.KEY_TAB);
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertEquals(List.of("First quest"), f.raster.textCommands().stream()
            .filter(command -> command.x() == DETAIL_X + 2 && command.y() == BODY_Y + 10)
            .map(CanvasTextCommand::text).toList());
        assertEquals(DISABLED, f.historyButtonPixel("Undo"));
        assertEquals(ACTIVE, f.historyButtonPixel("Redo"));
        f.clickLabel("Redo");
        f.draw();
        assertTrue(f.text().contains("First quest0123456789"));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void changingFieldsByClickEndsTheSessionAndNewInputReplacesTheRedoBranch() throws Exception {
        var f = Fixture.editing("en_US");
        f.type("A");
        f.click(DETAIL_X + 28, BODY_Y + 31);
        f.type("B");
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertTrue(f.text().containsAll(List.of("First questA", "Find a diamond.")));
        assertEquals(ACTIVE, f.historyButtonPixel("Undo"));
        assertEquals(ACTIVE, f.historyButtonPixel("Redo"));
        f.type("C");
        f.shortcut(Keyboard.KEY_Y, null);
        f.draw();
        assertTrue(f.text().containsAll(List.of("First questA", "Find a diamond.C")));
        assertEquals(DISABLED, f.historyButtonPixel("Redo"));
        f.shortcut(Keyboard.KEY_Z, null);
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertTrue(f.text().containsAll(List.of("First quest", "Find a diamond.")));
        assertFalse(f.text().contains("First questA"));
        assertEquals(DISABLED, f.historyButtonPixel("Undo"));
    }

    @Test
    void caretMovementDeleteBackspaceAndEnterReachTheSavePacket() throws Exception {
        var f = Fixture.editing("en_US");
        f.key(Keyboard.KEY_HOME);
        f.key(Keyboard.KEY_DELETE);
        f.type("B");
        f.key(Keyboard.KEY_END);
        f.key(Keyboard.KEY_BACK);
        f.type("!");
        f.key(Keyboard.KEY_LEFT);
        f.type("t😀");
        f.key(Keyboard.KEY_RETURN);
        assertEquals(3, f.editPackets.size());
        assertEquals("Birst quest😀!", f.sentProperties().getString("name"));
        assertFalse(f.sentProperties().hasKey("desc"));
    }

    @Test
    void multilineEnterAddsALineAndEscapeCancelsTheDraft() throws Exception {
        var f = Fixture.editing("en_US");
        f.key(Keyboard.KEY_TAB);
        f.key(Keyboard.KEY_RETURN);
        f.type("New line");
        f.draw();
        assertTrue(f.raster.textCommands().stream().anyMatch(c -> c.text().equals("New line") && c.x() == DETAIL_X + 2));
        assertEquals(2, f.editPackets.size());
        f.key(Keyboard.KEY_ESCAPE);
        f.draw();
        assertTrue(f.text().contains("Edit"));
        assertFalse(f.text().contains("New line"));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void pastedTitleAndDescriptionAreClippedToTheirValidationLimits() throws Exception {
        var f = Fixture.editing("en_US");
        var clipboard = new MemoryClipboard();
        int titleLimit = EditFieldLimits.QUEST_TITLE.maxChars();
        int descriptionLimit = EditFieldLimits.QUEST_DESCRIPTION.maxChars();
        clipboard.contents = "x".repeat(titleLimit) + "Y";
        f.shortcut(Keyboard.KEY_A, clipboard);
        f.shortcut(Keyboard.KEY_V, clipboard);
        f.type("W");
        f.draw();
        assertEquals("x".repeat(titleLimit), f.raster.textCommands().stream()
            .filter(c -> c.x() == DETAIL_X + 2 && c.y() == BODY_Y + 10).findFirst().orElseThrow().text());
        f.key(Keyboard.KEY_TAB);
        clipboard.contents = "文".repeat(descriptionLimit) + "Z";
        f.shortcut(Keyboard.KEY_A, clipboard);
        f.shortcut(Keyboard.KEY_V, clipboard);
        f.clickClaim();
        assertEquals(3, f.editPackets.size());
        assertEquals("x".repeat(titleLimit), f.sentProperties().getString("name"));
        assertEquals("文".repeat(descriptionLimit), f.sentProperties().getString("desc"));
    }

    @Test
    void clipboardShortcutsReportMissingCapabilityAndCopyOrReplaceWhenAvailable() throws Exception {
        var f = Fixture.editing("en_US");
        for (int key : List.of(Keyboard.KEY_A, Keyboard.KEY_C, Keyboard.KEY_V)) {
            f.shortcut(key, null);
            f.draw();
            assertTrue(f.text().contains("Clipboard disabled"));
        }
        f.type("!");
        f.draw();
        assertTrue(f.text().contains("First quest!"), "disabled Select All must leave the caret and selection alone");
        assertFalse(f.text().contains("Clipboard disabled"));

        var clipboard = new MemoryClipboard();
        f.shortcut(Keyboard.KEY_A, clipboard);
        f.shortcut(Keyboard.KEY_C, clipboard);
        assertEquals("First quest!", clipboard.contents);
        clipboard.contents = "A😀B\u0000";
        f.shortcut(Keyboard.KEY_V, clipboard);
        f.key(Keyboard.KEY_LEFT);
        f.key(Keyboard.KEY_BACK);
        f.draw();
        assertTrue(f.text().contains("AB"), "Backspace removes the complete pasted code point");
        assertFalse(f.text().contains("Clipboard disabled"));
    }

    @Test
    void blankTitleCannotSendAndEmptyDescriptionCanClearTheField() throws Exception {
        var f = Fixture.editing("en_US");
        f.replaceField("   ");
        f.draw();
        assertTrue(f.text().contains("Enter text"));
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.key(Keyboard.KEY_RETURN);
        f.clickClaim();
        assertEquals(2, f.editPackets.size());

        f.replaceField("Revised");
        f.key(Keyboard.KEY_TAB);
        f.replaceField("");
        f.clickClaim();
        assertEquals(3, f.editPackets.size());
        assertTrue(f.sentProperties().hasKey("desc"));
        assertEquals("", f.sentProperties().getString("desc"));
    }

    @Test
    void invalidXpDisablesSaveDraftAndShowsTheFieldError() throws Exception {
        var f = Fixture.editing("en_US");
        f.openType("Items", "Experience");
        f.clickText("XP amount");
        for (String invalid : List.of("-1", "abc")) {
            f.replaceField(invalid);
            f.draw();
            assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y), invalid);
            assertTrue(f.raster.textCommands().stream().anyMatch(c -> c.text().equals("Use whole XP ≥ 0")
                && c.color() == 0xFFFF9090));
            f.key(Keyboard.KEY_RETURN);
            f.clickClaim();
            f.draw();
            assertTrue(f.text().containsAll(List.of(invalid, "XP amount", "Save draft")));
            assertEquals(2, f.editPackets.size());
        }

        f.replaceField("0");
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertFalse(f.text().contains("Use whole XP ≥ 0"));
        f.key(Keyboard.KEY_RETURN);
        f.draw();
        assertTrue(f.text().containsAll(List.of("Experience *", "Discard entry drafts")));
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        assertEquals(2, f.editPackets.size());
        assertInstanceOf(RewardItem.class, f.quests.get(QUEST).getRewards().getValue(0));
        f.clickText("Discard entry drafts");
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
    }

    @Test
    void choosingAnotherTaskTypeChangesTheSubEditorAndEscapeRestoresTheQuestForm() throws Exception {
        var f = Fixture.editing("en_US");
        f.draw();
        f.clickText("Manual confirmation");
        f.draw();
        assertTrue(f.text().containsAll(List.of("Type", "Required")));
        assertFalse(f.text().contains("Quantity"));
        f.clickText("Manual confirmation [+]");
        f.draw();
        f.clickText("Hunt creatures");
        f.draw();
        assertTrue(f.text().containsAll(List.of("Target ID", "Zombie", "NBT tag count", "0", "Quantity", "1")));
        f.clickText("Required");
        f.draw();
        assertTrue(f.text().contains("Optional"));
        f.clickText("Zombie");
        f.type("x");
        f.draw();
        assertTrue(f.text().contains("Zombie"));
        assertFalse(f.text().contains("Zombiex"));
        f.key(Keyboard.KEY_ESCAPE);
        f.draw();
        assertTrue(f.text().containsAll(List.of("Title", "Manual confirmation", "Items")));
        assertFalse(f.text().contains("Hunt creatures *"));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void nestedEntryUndoRestoresFieldAndTypeAndApplyingTheEntryIsOneLocalStep() throws Exception {
        var f = Fixture.editing("en_US");
        f.openType("Manual confirmation", "Hunt creatures");
        f.clickText("Quantity");
        f.replaceField("7");
        f.draw();
        assertTrue(f.text().contains("7"));
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertTrue(f.text().containsAll(List.of("Hunt creatures [+]", "1")));
        assertFalse(f.text().contains("7"));
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertTrue(f.text().contains("Manual confirmation [+]"));
        assertFalse(f.text().contains("Target ID"));

        f.shortcut(Keyboard.KEY_Y, null);
        f.draw();
        assertTrue(f.text().containsAll(List.of("Hunt creatures [+]", "Zombie")));
        f.clickClaim();
        f.draw();
        assertTrue(f.text().contains("Hunt creatures *"));
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertTrue(f.text().contains("Manual confirmation"));
        assertFalse(f.text().contains("Hunt creatures *"));
        f.shortcut(Keyboard.KEY_Y, null);
        f.draw();
        assertTrue(f.text().contains("Hunt creatures *"));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void entryRowsUseStoredFieldsWithoutDisplayingTargetNbtContents() throws Exception {
        var f = new Fixture("zh_CN", true);
        var hunt = new TaskHunt();
        hunt.idName = "Skeleton";
        hunt.required = 17;
        hunt.targetTags.setString("Fixture", "hidden fixture text");
        f.quests.get(QUEST).getTasks().add(7, hunt);
        f.allowEditing();
        f.ready();
        f.enterEdit();
        f.draw();
        f.clickText("狩猎生物");
        f.draw();
        assertTrue(f.text().containsAll(List.of("目标 ID", "Skeleton", "NBT 顶层标签数", "1", "数量", "17")));
        assertFalse(f.text().stream().anyMatch(label -> label.contains("Fixture") || label.contains("hidden fixture text")));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void addsTheFirstObjectiveWithItsRegisteredTypeAndFactoryDefaults() throws Exception {
        var f = new Fixture("en_US", true);
        f.quests.get(QUEST).getTasks().reset();
        f.startEditing();
        assertFalse(f.text().contains("Hunt creatures"));
        f.clickEditorAction("Add objective");
        var choices = new ArrayList<>(f.editorText());
        f.scrollEditor(100);
        choices.addAll(f.editorText());
        assertTrue(choices.containsAll(List.of("Manual confirmation", "Visit a location", "Meet a creature",
            "Hunt creatures", "Break blocks", "Use an item", "Interact with an entity", "Collect items",
            "Collect optional items", "Craft items", "Gain experience", "Reach a scoreboard value")), choices.toString());
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.key(Keyboard.KEY_ESCAPE);
        f.scrollEditor(-1000);
        assertFalse(f.text().contains("Hunt creatures *"));

        f.clickEditorAction("Add objective");
        f.clickEditorAction("Hunt creatures");
        assertTrue(f.text().containsAll(List.of("Target ID", "Zombie", "Quantity", "1")));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        f.scrollEditor(-1000);
        assertEquals(1, f.editorText().stream().filter("Hunt creatures *"::equals).count());
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();

        var config = f.sentConfig();
        var tasks = config.getTagList("tasks");
        assertEquals(1, tasks.tagCount());
        var expected = new TaskHunt().writeToNBT(new NBTTagCompound());
        expected.setString("taskID", "bq_standard:hunt");
        expected.setInteger("index", 0);
        expected.setInteger("sourceIndex", -1);
        assertEquals(expected, NbtCompat.getCompoundAt(tasks, 0));
        assertFalse(config.hasKey("rewards"));
        assertEquals(0, f.quests.get(QUEST).getTasks().size());
    }

    @Test
    void confirmedDeletionCompactsIndicesAndPreservesSurvivingDefinitions() throws Exception {
        var f = Fixture.editingWithThreeObjectives();
        var original = f.quests.get(QUEST).getTasks();
        f.openDeleteConfirmation("Gain experience");
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(2, f.editPackets.size());
        f.key(Keyboard.KEY_ESCAPE);
        f.draw();
        assertTrue(f.text().contains("Gain experience [+]"));
        f.key(Keyboard.KEY_ESCAPE);
        f.scrollEditor(-1000);
        assertEquals(List.of("Manual confirmation", "Gain experience", "Hunt creatures"), f.objectiveRows());

        f.openDeleteConfirmation("Gain experience");
        f.clickEditorAction("Delete entry");
        f.scrollEditor(-1000);
        assertEquals(List.of("Manual confirmation", "Hunt creatures"), f.objectiveRows());
        f.clickClaim();

        var config = f.sentConfig();
        var tasks = config.getTagList("tasks");
        assertEquals(2, tasks.tagCount());
        assertEquals(List.of(0, 1), List.of(NbtCompat.getCompoundAt(tasks, 0).getInteger("index"),
            NbtCompat.getCompoundAt(tasks, 1).getInteger("index")));
        assertEquals(List.of(2, 11), List.of(NbtCompat.getCompoundAt(tasks, 0).getInteger("sourceIndex"),
            NbtCompat.getCompoundAt(tasks, 1).getInteger("sourceIndex")));
        var decoded = new TaskStorage();
        decoded.readFromNBT(tasks, false);
        assertInstanceOf(TaskCheckbox.class, decoded.getValue(0));
        var hunt = assertInstanceOf(TaskHunt.class, decoded.getValue(1));
        assertEquals("Skeleton", hunt.idName);
        assertEquals("kept", hunt.targetTags.getString("fixture"));
        assertEquals(List.of(2, 7, 11), original.getEntries().stream().map(DBEntry::getID).toList());
        assertFalse(config.hasKey("rewards"));
    }

    @Test
    void oneUndoRestoresTheDeletedObjectiveAndItsOriginalOrder() throws Exception {
        var f = Fixture.editingWithThreeObjectives();
        f.click(DETAIL_X + 1, BUTTON_Y - 10);
        f.draw();
        var before = f.objectiveRows();
        int top = f.label("Manual confirmation").y();
        int bottom = f.label("Hunt creatures").y() + 10;
        int[] pixels = f.sampleEntryPixels(top, bottom);

        f.openDeleteConfirmation("Gain experience");
        f.clickEditorAction("Delete entry");
        f.scrollEditor(-1000);
        assertEquals(List.of("Manual confirmation", "Hunt creatures"), f.objectiveRows());
        f.shortcut(Keyboard.KEY_Z, null);
        f.scrollEditor(-1000);
        f.click(DETAIL_X + 1, BUTTON_Y - 10);
        f.draw();
        assertEquals(before, f.objectiveRows());
        assertArrayEquals(pixels, f.sampleEntryPixels(top, bottom));
        assertEquals(DISABLED, f.historyButtonPixel("Undo"));
        assertEquals(ACTIVE, f.historyButtonPixel("Redo"));

        f.shortcut(Keyboard.KEY_Y, null);
        f.draw();
        assertEquals(List.of("Manual confirmation", "Hunt creatures"), f.objectiveRows());
        f.shortcut(Keyboard.KEY_Z, null);
        f.clickClaim();
        assertFalse(f.sentConfig().hasKey("tasks"));
    }

    @Test
    void deletingTheOnlyRewardSendsAnExplicitEmptyRewardTable() throws Exception {
        var f = Fixture.editing("en_US");
        f.openDeleteConfirmation("Items");
        f.clickEditorAction("Delete entry");
        f.scrollEditor(-1000);
        assertFalse(f.editorText().contains("Items"));
        f.clickClaim();
        var config = f.sentConfig();
        assertTrue(config.hasKey("rewards"));
        assertEquals(0, config.getTagList("rewards").tagCount());
        assertFalse(config.hasKey("tasks"));
        assertEquals(1, f.quests.get(QUEST).getRewards().size());

        var server = new QuestDatabase();
        server.createNew(QUEST).readFromNBT(f.quests.get(QUEST).writeToNBT(new NBTTagCompound()));
        var request = QuestEditRequest.decode(f.lastEditRequest()).orElseThrow();
        QuestEditTransaction.apply(server, new QuestLineDatabase(), request.edit(), () -> {});
        var saved = server.get(QUEST);
        assertEquals(0, saved.getRewards().size());
        f.replyEdit(new Result(Status.SAVED, Snapshot.capture(8, "First quest", "Find a diamond.", saved)));
        f.draw();
        assertFalse(f.text().contains("Items"));
        assertFalse(f.text().contains("Claim rewards"));
    }

    @Test
    void newLootRewardRequiresAGroupAndSendsTheChosenIdAndFactoryRolls() throws Exception {
        var f = Fixture.editing("en_US");
        f.lootGroups = List.of(new Group(0, "Orchard", 1), new Group(42, "Valley", 2));
        f.clickEditorAction("Add reward");
        assertTrue(f.editorText().containsAll(List.of("Item choice", "Command", "Items", "Loot group", "Scoreboard", "Experience")));
        assertFalse(f.editorText().contains("Quest completion"));
        f.clickEditorAction("Loot group");
        assertEquals(0xFFFF9090, f.label("Select an existing loot group").color());
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickEditorAction("Loot rolls");
        f.key(Keyboard.KEY_RETURN);
        f.clickClaim();
        f.draw();
        assertTrue(f.text().contains("Choose a loot group"));
        assertEquals(2, f.editPackets.size());

        f.clickEditorAction("Choose a loot group");
        assertTrue(f.editorText().containsAll(List.of("#0 Orchard", "#42 Valley")));
        f.clickEditorAction("#42 Valley");
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        f.scrollEditor(-1000);
        assertEquals(1, f.editorText().stream().filter("Loot group *"::equals).count());
        f.clickClaim();

        var config = f.sentConfig();
        var rewards = config.getTagList("rewards");
        assertEquals(2, rewards.tagCount());
        var loot = NbtCompat.getCompoundAt(rewards, 1);
        assertEquals("bq_standard:loot_group", loot.getString("rewardID"));
        assertEquals(1, loot.getInteger("index"));
        assertEquals(42, loot.getInteger("groupID"));
        assertEquals(1, loot.getInteger("rolls"));
        assertFalse(config.hasKey("tasks"));
        assertEquals(1, f.quests.get(QUEST).getRewards().size());
    }

    @Test
    void lootPickerRefreshesAndAnAppliedGroupMustStillExistAtQuestSave() throws Exception {
        var f = Fixture.editing("en_US");
        f.clickEditorAction("Add reward");
        f.clickEditorAction("Loot group");
        f.clickEditorAction("Choose a loot group");
        assertTrue(f.text().contains("No loot groups available"));
        f.lootGroups = List.of(new Group(0, "Orchard", 1));
        f.clickEditorAction("#0 Orchard");
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        f.lootGroups = List.of();
        f.scrollEditor(-1000);
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        assertEquals(2, f.editPackets.size());
        f.clickEditorAction("Loot group *");
        assertEquals(0xFFFF9090, f.label("Select an existing loot group").color());
    }

    @ParameterizedTest
    @CsvSource({"Items, item, rewards", "Item choice, choice, choices"})
    void newItemRewardsRequireAnItemAndUseTheirOwnConfigList(String label, String type, String itemList) throws Exception {
        var f = Fixture.editing("en_US");
        f.clickEditorAction("Add reward");
        f.clickEditorAction(label);
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(0xFFFF9090, f.label("Unknown item ID").color());
        f.clickEditorAction("Item ID");
        f.replaceField("minecraft:diamond");
        f.clickEditorAction("Quantity");
        f.replaceField("2");
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        f.clickClaim();

        var reward = NbtCompat.getCompoundAt(f.sentConfig().getTagList("rewards"), 1);
        assertEquals("bq_standard:" + type, reward.getString("rewardID"));
        assertFalse(reward.hasKey("groupID"));
        var items = reward.getTagList(itemList);
        assertEquals(1, items.tagCount());
        var item = new ItemTypeSpec();
        item.readFromNBT(NbtCompat.getCompoundAt(items, 0));
        assertEquals("minecraft:diamond", item.itemId);
        assertEquals(2, item.amount);
        assertEquals(new ItemTypeSpec().meta, item.meta);
    }

    @Test
    void newRetrievalObjectiveRequiresAnItemIdAndPositiveAmount() throws Exception {
        var f = Fixture.editing("en_US");
        f.clickEditorAction("Add objective");
        f.clickEditorAction("Collect items");
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(0xFFFF9090, f.label("Unknown item ID").color());
        assertEquals(0xFFFF9090, f.label("Use a positive integer").color());
        f.clickEditorAction("Item ID");
        f.replaceField("minecraft:diamond");
        f.draw();
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickEditorAction("Quantity");
        f.replaceField("3");
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();
        f.clickClaim();
        var tasks = new TaskStorage();
        tasks.readFromNBT(f.sentConfig().getTagList("tasks"), false);
        var retrieval = assertInstanceOf(TaskRetrieval.class, tasks.getValue(1));
        assertEquals(1, retrieval.requiredItems.size());
        assertEquals("minecraft:diamond", retrieval.requiredItems.get(0).itemId);
        assertEquals(3, retrieval.requiredItems.get(0).amount);
        assertEquals(new ItemTypeSpec().meta, retrieval.requiredItems.get(0).meta);
    }

    @Test
    void existingObjectiveEditsUseTheInspectedIndicesAndRefreshFromTheSavedSnapshot() throws Exception {
        var f = new Fixture("en_US", true);
        f.allowEditing();
        f.ready();
        var server = new QuestDatabase();
        var quest = server.createNew(QUEST);
        var task = new TaskHunt();
        task.idName = "Skeleton";
        task.required = 7;
        task.targetTags.setString("fixture", "kept");
        quest.getTasks().add(11, task);
        f.enterEdit(Snapshot.capture(7, "First quest", "Find a diamond.", quest));
        f.draw();

        assertEquals(List.of("Hunt creatures"), f.objectiveRows());
        f.clickEditorAction("Hunt creatures");
        f.clickEditorAction("Target ID");
        f.replaceField("Spider");
        f.clickEditorAction("Quantity");
        f.replaceField("23");
        f.clickClaim();
        f.scrollEditor(-1000);
        assertEquals(List.of("Hunt creatures *"), f.objectiveRows());
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.clickClaim();

        var request = QuestEditRequest.decode(f.lastEditRequest()).orElseThrow();
        var row = NbtCompat.getCompoundAt(request.edit().entries().get(0).config().getTagList("tasks"), 0);
        assertEquals(11, row.getInteger("sourceIndex"));
        QuestEditTransaction.apply(server, new QuestLineDatabase(), request.edit(), () -> {});
        var saved = server.get(QUEST);
        assertSame(task, saved.getTasks().getValue(0));
        assertEquals("Spider", task.idName);
        assertEquals(23, task.required);
        assertEquals("kept", task.targetTags.getString("fixture"));

        f.replyEdit(new Result(Status.SAVED, Snapshot.capture(8, "First quest", "Find a diamond.", saved)));
        f.draw();
        assertTrue(f.text().contains("Saved. Undo/redo cleared."));
        assertTrue(f.text().contains("Hunt creatures"));
        assertFalse(f.text().contains("Manual confirmation"));
        assertEquals(List.of(QUEST), f.refreshed);
    }

    @Test
    void serverRejectionRestoresTheEntryDraftAndLeavesTextAvailableForRetry() throws Exception {
        var f = Fixture.editingWithThreeObjectives();
        var before = f.objectiveRows();
        f.clickEditorAction("Title");
        f.replaceField("Edited title");
        f.openDeleteConfirmation("Gain experience");
        f.clickEditorAction("Delete entry");
        f.clickClaim();

        var request = QuestEditRequest.decode(f.lastEditRequest()).orElseThrow();
        var rejectedConfig = request.edit().entries().get(0).config();
        NbtCompat.getCompoundAt(rejectedConfig.getTagList("tasks"), 1).setInteger("sourceIndex", 99);
        var failure = assertThrows(QuestEditTransaction.Rejected.class, () -> QuestEditTransaction.apply(
            f.quests, new QuestLineDatabase(),
            new QuestEditPayload(Action.EDIT, List.of(new Entry(QUEST, rejectedConfig)), null, false), () -> {
                throw new AssertionError("Rejected definition must never reach the writer");
            }));
        assertEquals(QuestEditTransaction.Reason.INVALID_FIELD, failure.reason());
        f.replyEdit(new Result(Status.FAILED));
        f.scrollEditor(-1000);
        assertTrue(f.text().contains("Entry save failed. Entries restored."));
        assertEquals(before, f.objectiveRows());
        assertTrue(f.text().contains("Edited title"));
        f.shortcut(Keyboard.KEY_Y, null);
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertEquals(before, f.objectiveRows());
        assertEquals(DISABLED, f.historyButtonPixel("Undo"));
        assertEquals(DISABLED, f.historyButtonPixel("Redo"));
        assertEquals("First quest", f.quests.get(QUEST).getProperty(NativeProps.NAME));

        f.clickClaim();
        assertFalse(f.sentConfig().hasKey("tasks"));
        assertEquals("Edited title", f.sentProperties().getString("name"));
    }

    @Test
    void rewardFormsUseTheLocalCommandPrefixPolicyAndValidateItemIdsAndScores() throws Exception {
        String property = "bq.reward.commandAllowlist";
        String previous = System.setProperty(property, "say");
        Fixture f;
        try {
            f = Fixture.editing("en_US");
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
        f.openType("Items", "Command");
        f.clickText("Command text");
        f.replaceField("sayx hi");
        f.draw();
        assertTrue(f.text().contains("Prefix is outside the local allowlist"));
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.replaceField("/say hi");
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.key(Keyboard.KEY_ESCAPE);

        f.openType("Items", "Item choice");
        f.clickText("Item ID");
        f.replaceField("minecraft:nonexistent_fixture_item");
        f.draw();
        assertTrue(f.text().contains("Unknown item ID"));
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.replaceField("minecraft:diamond");
        f.draw();
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.key(Keyboard.KEY_ESCAPE);

        f.openType("Items", "Scoreboard");
        f.clickText("Score value");
        f.replaceField("-12");
        f.draw();
        assertTrue(f.text().containsAll(List.of("Score objective", "Score mode", "-12")));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.replaceField("1.5");
        f.draw();
        assertTrue(f.text().contains("Enter a whole score"));
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void commandDraftShowsWhenNoLocalPrefixPolicyIsConfigured() throws Exception {
        String property = "bq.reward.commandAllowlist";
        String previous = System.clearProperty(property);
        Fixture f;
        try {
            f = Fixture.editing("zh_CN");
        } finally {
            if (previous != null) System.setProperty(property, previous);
        }
        f.openType("物品", "命令");
        f.clickText("命令文本");
        f.replaceField("say hi");
        f.draw();
        assertTrue(f.text().contains("本地命令白名单不可用"));
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertEquals(2, f.editPackets.size());
    }

    @Test
    void failedSaveKeepsTypedValuesAndUnlocksTheSamePatchForRetry() throws Exception {
        var f = new Fixture("zh_CN", true);
        f.allowEditing();
        f.ready();
        f.enterEdit();
        f.typeDraft("Draft title", "Draft description");

        f.clickClaim(); // Save takes the primary footer button's place.
        f.draw(DETAIL_X + 1, BUTTON_Y + 1);
        assertEquals(DISABLED, f.raster.pixel(DETAIL_X, BUTTON_Y));
        assertTrue(f.text().contains("正在保存…"));
        f.clickClaim();
        assertEquals(3, f.editPackets.size(), "permission, inspection, then a single save");
        QuestEditRequest sent = QuestEditRequest.decode(f.lastEditRequest()).orElseThrow();
        assertEquals(7, sent.revision());
        assertEquals(QuestEditPayload.Action.EDIT, sent.edit().action());
        var entry = sent.edit().entries().get(0);
        assertEquals(QUEST, entry.questId());
        var config = entry.config();
        var properties = config.getCompoundTag("properties").getCompoundTag("betterquesting");
        assertEquals("Draft title", properties.getString("name"));
        assertEquals("Draft description", properties.getString("desc"));
        assertFalse(config.hasKey("preRequisites") || config.hasKey("tasks") || config.hasKey("rewards"));
        assertEquals("First quest", f.quests.get(QUEST).getProperty(NativeProps.NAME));
        assertTrue(f.claims.isEmpty());

        f.replyEdit(new Result(Status.FAILED));
        f.draw();
        assertTrue(f.text().contains("保存失败"));
        assertTrue(f.text().containsAll(List.of("Draft title", "Draft description")));
        assertEquals(ACTIVE, f.raster.pixel(DETAIL_X, BUTTON_Y));
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertTrue(f.text().containsAll(List.of("Draft title", "Find a diamond.")));
        f.shortcut(Keyboard.KEY_Y, null);
        f.clickClaim();
        assertEquals(4, f.editPackets.size());
        assertEquals(config, QuestEditRequest.decode(f.lastEditRequest()).orElseThrow().edit().entries().get(0).config());
        assertTrue(f.refreshed.isEmpty());
    }

    @Test
    void successfulReplyUsesServerTextAndCancelDropsOnlyTheDraft() throws Exception {
        var f = new Fixture("en_US", true);
        f.allowEditing();
        f.ready();
        f.enterEdit();
        f.typeDraft("Discard this", "Discard that");
        f.clickEdit(); // Cancel takes the secondary footer button's place.
        f.draw();
        assertFalse(f.text().contains("Discard this"));
        assertEquals(2, f.editPackets.size());
        assertTrue(f.text().contains("First quest"));

        f.enterEdit();
        f.typeDraft("Client draft", "Local description");
        f.clickClaim();
        f.draw();
        assertEquals("First quest", f.detailText().get(0));
        f.replyEdit(new Result(Status.SAVED, Snapshot.capture(8, "Saved on server", "Server description",
            f.quests.get(QUEST))));
        f.shortcut(Keyboard.KEY_Z, null);
        f.draw();
        assertEquals("Saved on server", f.detailText().get(0));
        assertTrue(f.text().contains("Server description"));
        assertFalse(f.text().contains("Client draft"));
        assertTrue(f.text().contains("Edit"));
        assertTrue(f.text().contains("Saved. Undo/redo cleared."));
        assertFalse(f.text().contains("Undo"));
        assertEquals(List.of(QUEST), f.refreshed);
        assertEquals("First quest", f.quests.get(QUEST).getProperty(NativeProps.NAME));
    }

    @Test
    void selectedQuestShowsItsPrerequisiteIdentifier() throws Exception {
        var f = new Fixture();
        f.click(NODE_X + 40, NODE_Y);
        f.draw();
        assertTrue(f.detailText().containsAll(List.of("Title", "Second quest", "Description", "Prerequisites",
            QUEST.toString(), "Objectives", "Rewards")));
    }

    private static final class MemoryClipboard implements Clipboard {
        String contents = "";

        @Override
        public Optional<String> read() { return Optional.of(contents); }

        @Override
        public boolean write(String text) {
            contents = text;
            return true;
        }
    }

    private static ItemTypeSpec item(String name, int count) {
        var spec = new ItemTypeSpec();
        spec.itemId = "minecraft:" + name;
        spec.amount = count;
        return spec;
    }

    private static ItemSlotRenderer.Appearance appearance(ItemTypeSpec spec) {
        return switch (spec.itemId) {
            case "minecraft:stick" -> new ItemSlotRenderer.Appearance("Stick", STICK_TEXTURE);
            case "minecraft:gold_ingot" -> new ItemSlotRenderer.Appearance("Gold ingot", GOLD_TEXTURE);
            default -> new ItemSlotRenderer.Appearance("Diamond", ITEM_TEXTURE);
        };
    }

    private static final class Fixture {
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(384, 228,
            Map.of(ITEM_TEXTURE, ICON, STICK_TEXTURE, STICK_ICON, GOLD_TEXTURE, GOLD_ICON), 8);
        final List<Packet> checks = new ArrayList<>();
        final List<Packet> claims = new ArrayList<>();
        final List<Packet> editPackets = new ArrayList<>();
        final List<UUID> refreshed = new ArrayList<>();
        final QuestDatabase quests = new QuestDatabase();
        final QuestEditClientWiring edits;
        List<Group> lootGroups = List.of();
        boolean canSend = true;
        boolean detailAvailable = true;
        long nanoTime;
        final QuestClaimSession session = new QuestClaimSession(() -> nanoTime,
            check -> canSend && checks.add(RewardClaimTransportPackets.check(check)),
            claim -> canSend && RewardClaimClientWiring.sendRequest(claim, claims::add));
        final MiteCanvasScreen screen;

        Fixture() throws Exception {
            this(PANEL, "First quest", "Find a diamond.", "en_US");
        }

        Fixture(CanvasRect panel, String title, String description, String locale) throws Exception {
            this(panel, title, description, locale, Map.of(), false);
        }

        Fixture(String locale, boolean editable) throws Exception {
            this(PANEL, "First quest", "Find a diamond.", locale, Map.of(), editable);
        }

        Fixture(CanvasRect panel, String title, String description, String locale,
                Map<Integer, List<ItemTypeSpec>> choices, boolean editable) throws Exception {
            edits = editable ? new QuestEditClientWiring(() -> TOKEN, () -> nanoTime, editPackets::add, refreshed::addAll,
                () -> false, () -> false, () -> false, () -> false, () -> lootGroups) : null;
            if (editable) {
                StandardTaskFactories.register();
                StandardRewardFactories.register();
            }
            var quest = quests.createNew(QUEST);
            quest.setProperty(NativeProps.NAME, title);
            quest.setProperty(NativeProps.DESC, description);
            quest.getTasks().add(0, new TaskCheckbox());
            if (choices.isEmpty()) {
                var reward = new RewardItem();
                reward.items.add(item("diamond", 3));
                quest.getRewards().add(0, reward);
            } else {
                choices.forEach((slot, options) -> {
                    var reward = new RewardChoice();
                    reward.choices.addAll(options);
                    quest.getRewards().add(slot, reward);
                });
            }
            quest.setComplete(VIEWER, 1);
            var second = quests.createNew(OTHER_QUEST);
            second.setProperty(NativeProps.NAME, "Second quest");
            second.setRequirements(List.of(QUEST));

            var themes = new ThemeRegistry(key -> QuestDetailPanelRasterTest.class.getResourceAsStream(
                "/assets/" + key.getDomain() + "/" + key.getPath()));
            var opened = new AtomicReference<GuiScreen>();
            var database = new DatabaseQuestLineSource(quests, new QuestLineDatabase(), VIEWER);
            QuestLineSource source = new QuestLineSource() {
                @Override
                public Optional<Line> load() {
                    return database.load();
                }

                @Override
                public Optional<QuestDetail> detail(UUID id) {
                    return detailAvailable ? database.detail(id) : Optional.empty();
                }
            };
            if (editable) {
                screen = MiteCanvasScreen.forQuestLine(panel, source, themes.resolve(ThemeRegistry.DEFAULT_ID), raster,
                    translations(locale), id -> {}, session, QuestDetailPanelRasterTest::appearance,
                    edits, "minecraft:diamond"::equals);
            } else {
                var book = new QuestListScreenOpener.QuestBook(() -> panel, themes, ThemeRegistry.DEFAULT_ID, raster,
                    translations(locale), source, session,
                    QuestDetailPanelRasterTest::appearance, opened::set);
                assertTrue(book.open(QuestListPanelLayout.QUEST_LINES_TAB));
                screen = assertInstanceOf(MiteCanvasScreen.class, opened.get());
            }
            var buttonList = GuiScreen.class.getDeclaredField("buttonList");
            buttonList.setAccessible(true);
            buttonList.set(screen, new ArrayList<>());
            screen.initGui();
        }

        void click(int x, int y) {
            screen.mouseClicked(x, y, 0);
            screen.mouseMovedOrUp(x, y, 0);
        }

        static Fixture withChoices() throws Exception {
            return withChoices("en_US", Map.of(7, List.of(item("diamond", 0), item("diamond", 3), item("stick", 1))));
        }

        static Fixture withChoices(String locale, Map<Integer, List<ItemTypeSpec>> choices) throws Exception {
            return new Fixture(PANEL, "First quest", "Find a diamond.", locale, choices, false);
        }

        void openChoices() {
            ready();
            clickClaim();
            replyClaim(QUEST, RewardClaimStatus.CHOICE_REQUIRED);
            draw();
        }

        void submitDiamondChoice() {
            clickLabel("Diamond");
            clickLabel(CONFIRM_CHOICES);
        }

        CanvasTextCommand label(String text) {
            return raster.textCommands().stream().filter(command -> command.text().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing label: " + text));
        }

        void clickLabel(String text) {
            var label = label(text);
            click(label.x(), label.y());
        }

        int buttonPixel(String text) {
            var label = label(text);
            return raster.pixel(label.x() - 1, label.y() - 1);
        }

        int historyButtonPixel(String text) {
            var label = label(text);
            return raster.pixel(label.x() - 1, label.y());
        }

        int optionIconPixel(String text) {
            var label = label(text);
            return raster.pixel(label.x() - 22, label.y() - 4);
        }

        int optionBackground(String text) {
            var label = label(text);
            return raster.pixel(label.x() - 24, label.y());
        }

        static Fixture editing(String locale) throws Exception {
            var fixture = new Fixture(locale, true);
            fixture.startEditing();
            return fixture;
        }

        static Fixture editingWithThreeObjectives() throws Exception {
            var fixture = new Fixture("en_US", true);
            var tasks = fixture.quests.get(QUEST).getTasks();
            tasks.reset();
            tasks.add(2, new TaskCheckbox());
            tasks.add(7, new TaskXP());
            var hunt = new TaskHunt();
            hunt.idName = "Skeleton";
            hunt.targetTags.setString("fixture", "kept");
            tasks.add(11, hunt);
            fixture.startEditing();
            return fixture;
        }

        void startEditing() {
            allowEditing();
            ready();
            enterEdit();
            draw();
        }

        void scrollEditor(int delta) {
            assertTrue(screen.scrollAt(DETAIL_X + 1, BODY_Y + 10, delta));
            draw();
        }

        List<String> editorText() {
            return raster.textCommands().stream().filter(c -> c.x() >= DETAIL_X && c.y() >= BODY_Y
                && c.y() < BUTTON_Y - 20).map(CanvasTextCommand::text).toList();
        }

        List<String> objectiveRows() {
            var labels = editorText();
            return labels.subList(labels.indexOf("Objectives") + 1, labels.indexOf("Rewards"));
        }

        int[] sampleEntryPixels(int top, int bottom) {
            int width = 80;
            int[] pixels = new int[width * (bottom - top)];
            int index = 0;
            for (int y = top; y < bottom; y++) {
                for (int x = DETAIL_X; x < DETAIL_X + width; x++) pixels[index++] = raster.pixel(x, y);
            }
            return pixels;
        }

        void clickEditorAction(String label) {
            draw();
            for (int n = 0; n < 12 && !editorText().contains(label); n++) scrollEditor(20);
            assertTrue(editorText().contains(label), () -> "Missing row " + label + " in " + editorText());
            clickText(label);
            draw();
        }

        void openDeleteConfirmation(String label) {
            clickEditorAction(label);
            clickEditorAction("Delete entry");
            assertTrue(editorText().contains("Delete this entry?"));
        }

        void clickText(String label) {
            var row = raster.textCommands().stream().filter(c -> c.x() >= DETAIL_X && c.y() >= BODY_Y
                && c.y() < BUTTON_Y && c.text().equals(label)).findFirst().orElseThrow(() -> new AssertionError(label));
            click(row.x() + 1, row.y() + 1);
        }

        void openType(String row, String option) {
            draw();
            clickText(row);
            draw();
            clickText(row + " [+]");
            draw();
            clickText(option);
            draw();
        }

        void clickNode() {
            click(NODE_X, NODE_Y);
        }

        void clickClaim() {
            click(DETAIL_X + 1, BUTTON_Y + 1);
        }

        void ready() {
            clickNode();
            replyCheck(RewardClaimCheck.State.UNCLAIMED);
        }

        void draw() {
            draw(0, 0);
        }

        void draw(int mouseX, int mouseY) {
            raster.clear();
            screen.drawScreen(mouseX, mouseY, 0);
        }

        void clickEdit() {
            click(EDIT_X, BUTTON_Y + 1);
        }

        void allowEditing() {
            edits.requestAccess();
            replyEdit(new Result(Status.ALLOWED));
        }

        void enterEdit() {
            enterEdit(Snapshot.capture(7, "First quest", "Find a diamond.", quests.get(QUEST)));
        }

        void enterEdit(Snapshot snapshot) {
            clickEdit();
            var request = lastEditRequest();
            assertEquals(QuestEditRequest.INSPECT_OPERATION_TYPE, request.operationType());
            replyEdit(new Result(Status.READY, snapshot));
        }

        void key(int code) {
            screen.keyTyped('\0', code);
        }

        void shift(int code) {
            screen.editKeyTyped('\0', code, false, true, input -> Optional.empty());
        }

        void shortcut(int code, Clipboard clipboard) {
            screen.editKeyTyped('\0', code, true, false, input -> Optional.ofNullable(clipboard));
        }

        void type(String text) {
            for (int i = 0; i < text.length(); i++) screen.keyTyped(text.charAt(i), Keyboard.KEY_NONE);
        }

        void replaceField(String text) {
            key(Keyboard.KEY_HOME);
            shift(Keyboard.KEY_END);
            key(Keyboard.KEY_BACK);
            type(text);
        }

        void typeDraft(String title, String description) {
            replaceField(title);
            key(Keyboard.KEY_TAB);
            replaceField(description);
        }

        NBTTagCompound sentProperties() {
            return sentConfig().getCompoundTag("properties").getCompoundTag("betterquesting");
        }

        NBTTagCompound sentConfig() {
            var request = QuestEditRequest.decode(lastEditRequest()).orElseThrow();
            return request.edit().entries().get(0).config();
        }

        MutationRequest lastEditRequest() {
            Packet packet = editPackets.get(editPackets.size() - 1);
            assertEquals(QuestEditRequest.CHANNEL, packet.getChannel());
            return MutationCodec.decodeRequest(packet.toVanilla().data).orElseThrow();
        }

        void replyEdit(Result result) {
            String channel = QuestEditRequest.CHANNEL.toString();
            var previous = PacketReader.clientReaders.remove(channel);
            try {
                QuestEditReply.registerClient((ignored, reply) -> edits.receive(reply));
                for (Packet packet : new QuestEditReply(TOKEN, lastEditRequest().operationId(), result).packets()) {
                    PacketReader.clientReaders.get(channel).readPacket(PacketByteBuf.in(
                        new DataInputStream(new ByteArrayInputStream(packet.toVanilla().data)))).apply(null);
                }
            } finally {
                if (previous == null) PacketReader.clientReaders.remove(channel);
                else PacketReader.clientReaders.put(channel, previous);
            }
        }

        List<String> text() {
            return raster.textCommands().stream().map(CanvasTextCommand::text).toList();
        }

        List<String> detailText() {
            return raster.textCommands().stream()
                .filter(c -> c.x() >= DETAIL_X && c.y() >= 57 && c.y() < BUTTON_Y)
                .map(CanvasTextCommand::text).toList();
        }

        void expire() {
            nanoTime += Duration.ofSeconds(11).toNanos();
        }

        RewardClaimCheck lastCheck() {
            return RewardClaimCodec.decodeCheck(checks.get(checks.size() - 1).toVanilla().data).orElseThrow();
        }

        RewardClaimRequest lastClaim() {
            return RewardClaimCodec.decodeRequest(claims.get(claims.size() - 1).toVanilla().data).orElseThrow();
        }

        void replyCheck(RewardClaimCheck.State state) {
            deliver(RewardClaimTransportPackets.checkResult(new RewardClaimCheck.Result(lastCheck(), state)));
        }

        void replyClaim(UUID questId, RewardClaimStatus status) {
            deliver(RewardClaimTransportPackets.result(RewardClaimCodec.encodeResult(new RewardClaimResult(questId, status))));
        }

        void deliver(Packet packet) {
            var previous = PacketReader.clientReaders.remove(CHANNEL);
            try {
                RewardClaimTransportPackets.registerClient((ignored, result) -> session.receiveClaim(result),
                    (ignored, result) -> session.receiveCheck(result));
                byte[] frame = packet.toVanilla().data;
                PacketReader.clientReaders.get(CHANNEL).readPacket(
                    PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(frame)))).apply(null);
            } finally {
                if (previous == null) PacketReader.clientReaders.remove(CHANNEL);
                else PacketReader.clientReaders.put(CHANNEL, previous);
            }
        }

        private static UnaryOperator<String> translations(String locale) throws Exception {
            Properties strings = new Properties();
            try (var input = QuestDetailPanelRasterTest.class.getResourceAsStream(
                "/assets/betterquesting/lang/" + locale + ".lang")) {
                strings.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            }
            return key -> strings.getProperty(key, key);
        }
    }
}
