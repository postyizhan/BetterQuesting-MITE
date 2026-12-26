package com.github.postyizhan.betterquesting.client.gui2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestBookmarks;
import com.github.postyizhan.betterquesting.client.QuestBookProgress;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class M2Batch2ScreensTest {
    @AfterEach
    void tearDown() {
        GuiHome.resetSessionState();
        GuiQuestLines.resetSessionState();
        BQ_Settings.viewModeAllQuestLine = false;
    }

    @Test
    void questBookProgressCountsUniqueVisibleQuestsAndFiltersChapters() {
        UUID viewer = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        UUID qHidden = UUID.randomUUID();
        UUID qNotCounted = UUID.randomUUID();

        QuestDatabase db = new QuestDatabase();
        IQuest quest1 = db.createNew(q1);
        quest1.setComplete(viewer, 1L);
        IQuest quest2 = db.createNew(q2);
        IQuest questHidden = db.createNew(qHidden);
        questHidden.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        IQuest questIgnored = db.createNew(qNotCounted);
        questIgnored.setProperty(NativeProps.COUNT_AS_QUEST, false);

        QuestLineDatabase lines = new QuestLineDatabase();
        QuestLine line1 = new QuestLine();
        line1.put(q1, new QuestLineEntry(0, 0, 24, 24));
        line1.put(q2, new QuestLineEntry(32, 0, 24, 24));
        line1.put(qHidden, new QuestLineEntry(64, 0, 24, 24));
        line1.put(qNotCounted, new QuestLineEntry(96, 0, 24, 24));
        lines.put(UUID.randomUUID(), line1);

        QuestLine line2 = new QuestLine();
        line2.put(q1, new QuestLineEntry(0, 0, 24, 24)); // duplicate across chapters
        line2.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.COMPLETED);
        lines.put(UUID.randomUUID(), line2);

        QuestLine hiddenLine = new QuestLine();
        hiddenLine.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        lines.put(UUID.randomUUID(), hiddenLine);

        QuestViewContext ctx = new QuestViewContext() {
            @Override public IQuestDatabase questDatabase() { return db; }
            @Override public List<Map.Entry<UUID, IQuestLine>> questLines() { return lines.getOrderedEntries(); }
            @Override public UUID viewerId() { return viewer; }
            @Override public boolean isEditMode() { return false; }
            @Override public boolean canUserEdit() { return false; }
            @Override public List<UUID> bookmarkedQuestIds() { return List.of(); }
        };

        assertTrue(QuestBookProgress.includesChapter(line1, ctx, viewer, false));
        assertTrue(QuestBookProgress.includesChapter(line2, ctx, viewer, false));
        assertFalse(QuestBookProgress.includesChapter(hiddenLine, ctx, viewer, false));
        assertTrue(QuestBookProgress.includesChapter(hiddenLine, ctx, viewer, true));

        QuestBookProgress progress = QuestBookProgress.forContext(ctx);
        assertEquals(1, progress.completed());
        assertEquals(2, progress.total());

        // Locked quest stays incomplete
        assertFalse(QuestBookProgress.isQuestCompletedForQuestline(ctx, viewer, q2, quest2));
        assertTrue(QuestBookProgress.isQuestCompletedForQuestline(ctx, viewer, q1, quest1));
        assertTrue(QuestBookProgress.isQuestCompletedForQuestline(ctx, viewer, qHidden, questHidden));
    }

    @Test
    void guiQuestParsesImgTagsAndPlainTextSegments() {
        List<GuiQuest.DescSegment> segments = GuiQuest.parseDescriptionSegments(
            "Intro\n[img height=48] betterquesting:textures/gui/editor_icons.png [/img]\nOutro");
        assertEquals(3, segments.size());
        assertTrue(segments.get(0) instanceof GuiQuest.DescSegment.Text t0 && t0.value().startsWith("Intro"));
        assertTrue(segments.get(1) instanceof GuiQuest.DescSegment.Image img
            && img.height() == 48
            && "betterquesting".equals(img.texture().getDomain())
            && "textures/gui/editor_icons.png".equals(img.texture().getPath()));
        assertTrue(segments.get(2) instanceof GuiQuest.DescSegment.Text t2 && t2.value().contains("Outro"));

        // height=0 must not be parsed as an image (matches PanelTextBox.IMAGE_TAG_PATTERN)
        List<GuiQuest.DescSegment> zeroHeight = GuiQuest.parseDescriptionSegments(
            "[img height=0] betterquesting:textures/gui/editor_icons.png [/img]");
        assertEquals(1, zeroHeight.size());
        assertTrue(zeroHeight.get(0) instanceof GuiQuest.DescSegment.Text);

        // scheduleNotice returns false when style is off
        BQ_Settings.notificationStyle = "off";
        assertFalse(QuestNotification.scheduleNotice("A", "B", null, "random.levelup"));
        BQ_Settings.notificationStyle = "classic";
        QuestNotification.resetNotices();

        // Out-of-bounds hit test on CanvasQuestBookmarks must return null
        CanvasQuestBookmarks bookmarks = new CanvasQuestBookmarks(new GuiRectangle(10, 10, 100, 60), QuestViewContext.DEFAULT);
        bookmarks.initPanel();
        assertTrue(bookmarks.getButtonAt(0, 0) == null);
    }

    @Test
    void allEightTier1ScreensConstructHeadlessly() {
        assertNotNull(new GuiHome(null, QuestViewContext.DEFAULT));
        assertNotNull(new GuiQuestLines(null, QuestViewContext.DEFAULT));
        assertNotNull(new GuiQuest(null, UUID.randomUUID(), QuestViewContext.DEFAULT));
        assertNotNull(new GuiQuestSearch(null, QuestViewContext.DEFAULT));
        assertNotNull(new GuiBookmarks(null, QuestViewContext.DEFAULT));
        assertNotNull(new GuiThemes(null));
        assertNotNull(new GuiQuestHelp(null));
        assertNotNull(new GuiNotificationSettings(null));
    }
}
