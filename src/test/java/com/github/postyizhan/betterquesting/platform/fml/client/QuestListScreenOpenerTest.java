package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.client.gui2.GuiHome;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuestLines;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QuestListScreenOpenerTest {
    @BeforeEach
    void setUp() {
        GuiHome.resetSessionState();
        BQ_Settings.useBookmark = true;
        BQ_Settings.skipHome = false;
    }

    @AfterEach
    void tearDown() {
        GuiHome.resetSessionState();
        BQ_Settings.useBookmark = true;
        BQ_Settings.skipHome = false;
    }

    @Test
    void selectTargetScreenMatchesUpstreamBookmarkAndSkipHomeRules() {
        GuiHome bookmarked = new GuiHome(null);
        GuiScreen stalePrev = new GuiHome(null);
        bookmarked.setPreviousScreen(stalePrev);
        GuiHome.bookmark = bookmarked;

        BQ_Settings.useBookmark = true;
        BQ_Settings.skipHome = true;
        assertSame(bookmarked, QuestListScreenOpener.selectTargetScreen());
        assertNull(bookmarked.getPreviousScreen(), "Bookmark reopen must clear stale previousScreen");

        // No bookmark + useBookmark && skipHome -> GuiQuestLines wrapping HOME
        GuiHome.bookmark = null;
        GuiScreen skipped = QuestListScreenOpener.selectTargetScreen();
        assertTrue(skipped instanceof GuiQuestLines);
        assertTrue(((GuiQuestLines) skipped).parent instanceof GuiHome);

        // useBookmark == false ignores skipHome and opens HOME
        BQ_Settings.useBookmark = false;
        BQ_Settings.skipHome = true;
        assertTrue(QuestListScreenOpener.selectTargetScreen() instanceof GuiHome);

        // Default -> HOME
        BQ_Settings.useBookmark = true;
        BQ_Settings.skipHome = false;
        assertTrue(QuestListScreenOpener.selectTargetScreen() instanceof GuiHome);
    }
}
