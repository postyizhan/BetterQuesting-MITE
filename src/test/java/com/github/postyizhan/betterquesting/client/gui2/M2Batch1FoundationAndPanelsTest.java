package com.github.postyizhan.betterquesting.client.gui2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.client.gui2.standard.BQSTextures;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestPanelRegistry;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.notices.NoticeCodec;
import com.github.postyizhan.betterquesting.network.notices.NoticeMessage;
import com.github.postyizhan.betterquesting.network.questaction.QuestActionCodec;
import com.github.postyizhan.betterquesting.network.questaction.QuestActionRequest;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class M2Batch1FoundationAndPanelsTest {
    @AfterEach
    void tearDown() {
        QuestNotification.resetNotices();
        BQ_Settings.questNotices = true;
        BQ_Settings.notificationStyle = "title";
        BQ_Settings.curTheme = "betterquesting:light";
        BQ_Settings.lockTray = true;
        BQ_Settings.skipHome = false;
        BQ_Settings.notificationDuration = 4.5F;
    }

    @Test
    void clientSettingsStorageRoundTripsAndFallsBackOnCorruptJson(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("betterquesting-client.json");
        BQ_Settings.curTheme = "betterquesting:dark";
        BQ_Settings.lockTray = false;
        BQ_Settings.skipHome = true;
        BQ_Settings.notificationDuration = 7.5F;
        ClientSettingsStorage.saveTo(file);

        BQ_Settings.curTheme = "betterquesting:light";
        BQ_Settings.lockTray = true;
        BQ_Settings.skipHome = false;
        BQ_Settings.notificationDuration = 4.5F;

        ClientSettingsStorage.loadFrom(file);
        assertEquals("betterquesting:dark", BQ_Settings.curTheme);
        assertFalse(BQ_Settings.lockTray);
        assertTrue(BQ_Settings.skipHome);
        assertEquals(7.5F, BQ_Settings.notificationDuration);

        // Corrupt JSON must not throw or overwrite current values
        Files.writeString(file, "{not valid json");
        ClientSettingsStorage.loadFrom(file);
        assertEquals("betterquesting:dark", BQ_Settings.curTheme);

        // Non-integral JSON number for int field must fall back cleanly in Gson 2.2.2
        Files.writeString(file, "{\"notificationIconOffsetY\": 1.5, \"notificationEffectTier\": 99}");
        BQ_Settings.notificationIconOffsetY = -25;
        ClientSettingsStorage.loadFrom(file);
        assertEquals(-25, BQ_Settings.notificationIconOffsetY);
        assertEquals(6, BQ_Settings.notificationEffectTier);
    }

    @Test
    void noticeConfigAndCodecRoundTripAndRejectMalformed() {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NOTIFICATION_STYLE, "classic");
        quest.setProperty(NativeProps.NOTIFICATION_DURATION, 6.0F);
        NoticeConfig cfg = NoticeConfig.fromQuest(quest);
        assertEquals("classic", cfg.style);
        assertEquals(6.0F, cfg.duration);

        UUID qId = UUID.randomUUID();
        NoticeMessage msg = new NoticeMessage("Title", "Sub", qId, null, "random.levelup", cfg);
        byte[] encoded = NoticeCodec.encode(msg);
        NoticeMessage decoded = NoticeCodec.decode(encoded).orElseThrow();
        assertEquals("Title", decoded.mainText());
        assertEquals("Sub", decoded.subText());
        assertEquals("random.levelup", decoded.sound());
        assertEquals(qId, decoded.questId());
        assertEquals("classic", decoded.config().style);
        assertEquals(6.0F, decoded.config().duration);

        assertTrue(NoticeCodec.decode(null).isEmpty());
        assertTrue(NoticeCodec.decode(new byte[0]).isEmpty());
        assertTrue(NoticeCodec.decode(new byte[NoticeCodec.MAX_PAYLOAD_BYTES + 1]).isEmpty());
        byte[] trailing = Arrays.copyOf(encoded, encoded.length + 1);
        assertTrue(NoticeCodec.decode(trailing).isEmpty());
    }

    @Test
    void questActionCodecRoundTripsAndRejectsInvalid() {
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        byte[] detectBytes = QuestActionCodec.encode(QuestActionRequest.detect(List.of(q1)));
        QuestActionRequest detect = QuestActionCodec.decode(detectBytes).orElseThrow();
        assertEquals(QuestActionRequest.Type.DETECT, detect.type());
        assertEquals(List.of(q1), detect.questIds());
        assertFalse(detect.forceChoice());

        byte[] claimBytes = QuestActionCodec.encode(QuestActionRequest.claimAll(List.of(q1, q2), true));
        QuestActionRequest claim = QuestActionCodec.decode(claimBytes).orElseThrow();
        assertEquals(QuestActionRequest.Type.CLAIM_ALL, claim.type());
        assertEquals(List.of(q1, q2), claim.questIds());
        assertTrue(claim.forceChoice());

        assertTrue(QuestActionCodec.decode(null).isEmpty());
        assertTrue(QuestActionCodec.decode(new byte[] {99, 0, 0, 1}).isEmpty());
        assertTrue(QuestActionCodec.decode(Arrays.copyOf(detectBytes, detectBytes.length + 1)).isEmpty());

        // DETECT with forceChoice=true must be rejected
        byte[] badDetect = detectBytes.clone();
        badDetect[1] = 1;
        assertTrue(QuestActionCodec.decode(badDetect).isEmpty());

        // Duplicate questIds must be rejected
        byte[] dupClaim = QuestActionCodec.encode(QuestActionRequest.claimAll(List.of(q1, q1), false));
        assertTrue(QuestActionCodec.decode(dupClaim).isEmpty());

        List<UUID> tooMany = new ArrayList<>();
        for (int i = 0; i < QuestActionRequest.MAX_DETECT_IDS + 1; i++) {
            tooMany.add(UUID.randomUUID());
        }
        try {
            QuestActionCodec.encode(QuestActionRequest.detect(tooMany));
            throw new AssertionError("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    void questNotificationEnforcesOffSuppressionQueueCapAndFadeCurve() {
        assertEquals(0.02F, QuestNotification.computeAlpha(0.0F, 4.5F, 0.5F, 1.0F), 0.0001F);
        assertEquals(0.5F, QuestNotification.computeAlpha(0.25F, 4.5F, 0.5F, 1.0F), 0.0001F);
        assertEquals(1.0F, QuestNotification.computeAlpha(2.0F, 4.5F, 0.5F, 1.0F), 0.0001F);
        assertEquals(0.5F, QuestNotification.computeAlpha(4.0F, 4.5F, 0.5F, 1.0F), 0.0001F);
        assertEquals(0.02F, QuestNotification.computeAlpha(4.5F, 4.5F, 0.5F, 1.0F), 0.0001F);

        BQ_Settings.notificationStyle = "off";
        QuestNotification.scheduleNotice("Main", "Sub", null, "random.levelup");
        assertEquals(0, QuestNotification.queueSize());

        // Global "off" must always beat per-quest override
        NoticeConfig forceClassic = new NoticeConfig();
        forceClassic.style = "classic";
        assertEquals("off", QuestNotification.effectiveStyle(forceClassic));
        BQ_Settings.notificationStyle = "classic";
        BQ_Settings.questNotices = false;
        assertEquals("off", QuestNotification.effectiveStyle(forceClassic));
        BQ_Settings.questNotices = true;

        // Upstream "yes"/"no" showIcon overrides
        NoticeConfig yesIcon = new NoticeConfig();
        yesIcon.showIcon = "yes";
        NoticeConfig noIcon = new NoticeConfig();
        noIcon.showIcon = "no";
        BQ_Settings.showNotificationIcon = false;
        assertTrue(QuestNotification.effectiveShowIcon(yesIcon));
        BQ_Settings.showNotificationIcon = true;
        assertFalse(QuestNotification.effectiveShowIcon(noIcon));

        BQ_Settings.notificationStyle = "classic";
        for (int i = 0; i < QuestNotification.MAX_QUEUE_SIZE; i++) {
            QuestNotification.scheduleNotice("Main " + i, "Sub", null, "random.levelup");
        }
        assertEquals(QuestNotification.MAX_QUEUE_SIZE, QuestNotification.queueSize());
        QuestNotification.scheduleNotice("Overflow", "Sub", null, "random.levelup");
        assertEquals(0, QuestNotification.queueSize());
    }

    @Test
    void allTaskAndRewardPanelsInitializeHeadlesslyWithoutStatListInit() {
        BQSTextures.registerTextures(ThemeRegistry.INSTANCE);
        UUID qId = UUID.randomUUID();
        QuestInstance quest = new QuestInstance();
        Map.Entry<UUID, IQuest> entry = new AbstractMap.SimpleImmutableEntry<>(qId, quest);
        GuiRectangle rect = new GuiRectangle(0, 0, 180, 100);

        ItemTypeSpec itemSpec = new ItemTypeSpec();
        itemSpec.itemId = "minecraft:apple";
        itemSpec.amount = 3;

        BlockTypeSpec blockSpec = new BlockTypeSpec();
        blockSpec.blockId = "minecraft:stone";
        blockSpec.amount = 5;

        TaskRetrieval retrieval = new TaskRetrieval();
        retrieval.requiredItems.add(itemSpec);
        retrieval.requireOnlyOneItem = true;

        TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
        optional.requiredItems.add(itemSpec);

        TaskCrafting crafting = new TaskCrafting();
        crafting.requiredItems.add(itemSpec);

        TaskBlockBreak blockBreak = new TaskBlockBreak();
        blockBreak.blockTypes.add(blockSpec);

        TaskCheckbox checkbox = new TaskCheckbox();

        TaskHunt hunt = new TaskHunt();
        hunt.idName = "Zombie";
        hunt.required = 4;

        TaskMeeting meeting = new TaskMeeting();
        meeting.idName = "Villager";
        meeting.amount = 2;

        TaskInteractEntity interactEntity = new TaskInteractEntity();
        interactEntity.entityID = "Cow";
        interactEntity.targetItem = itemSpec;

        TaskInteractItem interactItem = new TaskInteractItem();
        interactItem.targetItem = itemSpec;
        interactItem.targetBlock.blockId = "minecraft:chest";

        TaskLocation location = new TaskLocation();
        location.name = "Spawn";
        location.range = 10;

        TaskScoreboard scoreboard = new TaskScoreboard();
        scoreboard.scoreName = "pts";
        scoreboard.scoreDisp = "Points";
        scoreboard.target = 10;

        TaskXP xp = new TaskXP();
        xp.levels = true;
        xp.amount = 5;

        TaskPlaceholder taskPlaceholder = new TaskPlaceholder();
        assertNull(ClientQuestPanelRegistry.createTaskPanel(rect, entry, 99, taskPlaceholder, QuestViewContext.DEFAULT));
        NBTTagCompound origTask = new NBTTagCompound("");
        origTask.setString("orig_id", "bq_standard:fluid");
        taskPlaceholder.setTaskConfigData(origTask);
        assertNotNull(ClientQuestPanelRegistry.createTaskPanel(rect, entry, 99, taskPlaceholder, QuestViewContext.DEFAULT));

        List<?> tasks = List.of(
            retrieval, optional, crafting, blockBreak, checkbox, hunt,
            meeting, interactEntity, interactItem, location, scoreboard, xp);
        for (int i = 0; i < tasks.size(); i++) {
            IGuiPanel panel = ClientQuestPanelRegistry.createTaskPanel(
                rect, entry, i, (com.github.postyizhan.betterquesting.api.questing.tasks.ITask) tasks.get(i),
                QuestViewContext.DEFAULT);
            assertNotNull(panel, "Missing task panel for " + tasks.get(i).getClass().getSimpleName());
            panel.initPanel();
        }

        RewardItem rItem = new RewardItem();
        rItem.items.add(itemSpec);
        RewardChoice rChoice = new RewardChoice();
        rChoice.choices.add(itemSpec);
        RewardCommand rCmd = new RewardCommand();
        rCmd.command = "/say hi";
        RewardQuestCompletion rComplete = new RewardQuestCompletion();
        rComplete.questNum = qId;
        RewardScoreboard rScore = new RewardScoreboard();
        rScore.score = "pts";
        rScore.value = 5;
        RewardXP rXp = new RewardXP();
        rXp.amount = 3;
        rXp.levels = true;
        RewardLootGroup rLoot = new RewardLootGroup(1, 2);

        RewardPlaceholder rPlaceholder = new RewardPlaceholder();
        assertNull(ClientQuestPanelRegistry.createRewardPanel(rect, entry, 99, rPlaceholder, QuestViewContext.DEFAULT, null));

        AtomicInteger selected = new AtomicInteger(-1);
        List<?> rewards = List.of(rItem, rChoice, rCmd, rComplete, rScore, rXp, rLoot);
        for (int i = 0; i < rewards.size(); i++) {
            IGuiPanel panel = ClientQuestPanelRegistry.createRewardPanel(
                rect, entry, i, (com.github.postyizhan.betterquesting.api.questing.rewards.IReward) rewards.get(i),
                QuestViewContext.DEFAULT, (rid, idx) -> selected.set(idx));
            assertNotNull(panel, "Missing reward panel for " + rewards.get(i).getClass().getSimpleName());
            panel.initPanel();
        }
    }
}
