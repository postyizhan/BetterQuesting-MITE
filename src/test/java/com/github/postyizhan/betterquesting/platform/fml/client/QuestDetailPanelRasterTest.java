package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.client.gui.QuestDetail;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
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
import org.junit.jupiter.api.Test;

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
    private static final int HOVER = 0xFF536982;
    private static final int DISABLED = 0xFF686868;
    private static final int INACTIVE = 0xFF3C3C3C;
    private static final int ACTIVE = 0xFF404040;
    private static final int CLAIMED = 0xFF779AC5;
    private static final int SELECTION = 0xFFE6B865;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int ICON = 0xFF229E96;
    private static final UUID QUEST = new UUID(0, 1);
    private static final UUID OTHER_QUEST = new UUID(0, 2);
    private static final UUID VIEWER = new UUID(1, 1);
    private static final UUID TOKEN = new UUID(2, 2);
    private static final String CHANNEL = "betterquesting:claim";
    private static final ResourceKey ITEM_TEXTURE = new ResourceKey("minecraft", "textures/items/diamond.png");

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
            "None", "Objectives", "Manual confirmation", "Rewards", "Items", "3"), f.detailText());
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
    void choiceSlotClickSubmitsTheOriginalServerIndexOnlyAfterPendingReply() throws Exception {
        var f = new Fixture(PANEL, "First quest", "Find a diamond.", "en_US", true);
        f.ready();
        f.click(DETAIL_X + 1, SLOT_Y + 1);
        assertTrue(f.claims.isEmpty());
        f.clickClaim();
        f.replyClaim(QUEST, RewardClaimStatus.CHOICE_REQUIRED);
        f.clickClaim();
        assertEquals(1, f.claims.size());
        f.click(DETAIL_X + 1, SLOT_Y + 1);
        f.draw();
        assertEquals(CLAIMED, f.raster.pixel(DETAIL_X, SLOT_Y));
        assertTrue(f.text().contains("Confirm selected rewards"));
        f.clickClaim();
        assertEquals(2, f.claims.size());
        assertEquals(new RewardClaimRequest(QUEST, Map.of(7, 1)),
            RewardClaimCodec.decodeRequest(f.claims.get(1).toVanilla().data).orElseThrow());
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
    void longDescriptionWrapsAndScrollsInsideItsClip() throws Exception {
        String longTitle = "T".repeat(180);
        String description = "Start " + "word ".repeat(500) + "\n中文段落 " + "字".repeat(320) + " Last";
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
    void focusedFieldChangesColorAndTabMovesThroughAllFields() throws Exception {
        var f = new Fixture("en_US", true);
        f.allowEditing();
        f.ready();
        int x = DETAIL_X + 140;
        f.draw();
        assertEquals(PANEL_BODY, f.raster.pixel(x, BODY_Y));
        assertEquals(PANEL_BODY, f.raster.pixel(x, BODY_Y + 20));

        f.enterEdit();
        f.draw();
        assertEquals(SELECTION, f.raster.pixel(x, BODY_Y));
        assertEquals(PANEL_BODY, f.raster.pixel(x, BODY_Y + 20));
        assertTrue(f.text().containsAll(List.of("Save", "Cancel")));
        for (String label : List.of("Description", "Prerequisites", "Objectives", "Rewards")) {
            f.screen.keyTyped('\t', PanelInteractionController.KEY_TAB);
            f.draw();
            assertEquals(PANEL_BODY, f.raster.pixel(x, BODY_Y));
            int focusedRow = f.raster.textCommands().stream().filter(command -> label.equals(command.text()))
                .findFirst().orElseThrow().y();
            assertEquals(SELECTION, f.raster.pixel(x, focusedRow));
        }
        f.screen.keyTyped('\t', PanelInteractionController.KEY_TAB);
        f.draw();
        assertEquals(SELECTION, f.raster.pixel(x, BODY_Y));
    }

    @Test
    void failedSaveKeepsInjectedValuesAndUnlocksTheSamePatchForRetry() throws Exception {
        var f = new Fixture("zh_CN", true);
        f.allowEditing();
        f.ready();
        f.enterEdit();
        f.injectDraft("Draft title", "Draft description");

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
        f.injectDraft("Discard this", "Discard that");
        f.clickEdit(); // Cancel takes the secondary footer button's place.
        f.draw();
        assertFalse(f.text().contains("Discard this"));
        assertEquals(2, f.editPackets.size());
        assertTrue(f.text().contains("First quest"));

        f.enterEdit();
        f.injectDraft("Client draft", "Local description");
        f.clickClaim();
        f.draw();
        assertEquals("First quest", f.detailText().get(0));
        f.replyEdit(new Result(Status.SAVED, new Snapshot(8, "Saved on server", "Server description")));
        f.draw();
        assertEquals("Saved on server", f.detailText().get(0));
        assertTrue(f.text().contains("Server description"));
        assertFalse(f.text().contains("Client draft"));
        assertTrue(f.text().contains("Edit"));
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

    private static final class Fixture {
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(384, 228, Map.of(ITEM_TEXTURE, ICON), 8);
        final List<Packet> checks = new ArrayList<>();
        final List<Packet> claims = new ArrayList<>();
        final List<Packet> editPackets = new ArrayList<>();
        final List<UUID> refreshed = new ArrayList<>();
        final QuestDatabase quests = new QuestDatabase();
        final QuestEditClientWiring edits;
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
            this(panel, title, description, locale, false);
        }

        Fixture(CanvasRect panel, String title, String description, String locale, boolean choice) throws Exception {
            this(panel, title, description, locale, choice, false);
        }

        Fixture(String locale, boolean editable) throws Exception {
            this(PANEL, "First quest", "Find a diamond.", locale, false, editable);
        }

        Fixture(CanvasRect panel, String title, String description, String locale, boolean choice, boolean editable) throws Exception {
            edits = editable ? new QuestEditClientWiring(() -> TOKEN, () -> nanoTime, editPackets::add, refreshed::add) : null;
            var quest = quests.createNew(QUEST);
            quest.setProperty(NativeProps.NAME, title);
            quest.setProperty(NativeProps.DESC, description);
            quest.getTasks().add(0, new TaskCheckbox());
            var item = new ItemTypeSpec();
            item.itemId = "minecraft:diamond";
            item.amount = 3;
            if (choice) {
                var reward = new RewardChoice();
                var empty = item.copy();
                empty.amount = 0;
                reward.choices.add(empty);
                reward.choices.add(item);
                quest.getRewards().add(7, reward);
            } else {
                var reward = new RewardItem();
                reward.items.add(item);
                quest.getRewards().add(0, reward);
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
            var book = new QuestListScreenOpener.QuestBook(() -> panel, themes, ThemeRegistry.DEFAULT_ID, raster,
                translations(locale), source, Optional::empty, session,
                spec -> new ItemSlotRenderer.Appearance("Diamond", ITEM_TEXTURE), edits, opened::set);
            assertTrue(book.open(QuestListPanelLayout.QUEST_LINES_TAB));
            screen = assertInstanceOf(MiteCanvasScreen.class, opened.get());
            var buttonList = GuiScreen.class.getDeclaredField("buttonList");
            buttonList.setAccessible(true);
            buttonList.set(screen, new ArrayList<>());
            screen.initGui();
        }

        void click(int x, int y) {
            screen.mouseClicked(x, y, 0);
            screen.mouseMovedOrUp(x, y, 0);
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
            clickEdit();
            var request = lastEditRequest();
            assertEquals(QuestEditRequest.INSPECT_OPERATION_TYPE, request.operationType());
            replyEdit(new Result(Status.READY, new Snapshot(7, "First quest", "Find a diamond.")));
        }

        void injectDraft(String title, String description) throws ReflectiveOperationException {
            // Test-only input seam. No production key handler invokes this method.
            var pageField = MiteCanvasScreen.class.getDeclaredField("questLine");
            pageField.setAccessible(true);
            Object page = pageField.get(screen);
            var panelField = page.getClass().getDeclaredField("detail");
            panelField.setAccessible(true);
            Object panel = panelField.get(page);
            var input = panel.getClass().getDeclaredMethod("replaceDraftText", String.class, String.class);
            input.setAccessible(true);
            input.invoke(panel, title, description);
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
