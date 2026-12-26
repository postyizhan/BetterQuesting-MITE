package com.github.postyizhan.betterquesting.client.gui2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.client.gui2.standard.tasks.PanelTaskCheckbox;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class GuiQuestLayoutTest {
    private static final UUID VIEWER = new UUID(0, 1);
    private static final UUID PREREQ = new UUID(0, 10);
    private static final UUID QUEST = new UUID(0, 11);

    @Test
    void taskCardsAndRewardWrappersContainChildrenAndDoNotDoubleCountScrollBounds() throws Exception {
        QuestDatabase db = new QuestDatabase();
        QuestInstance quest = (QuestInstance) db.createNew(QUEST);
        quest.setProperty(NativeProps.NAME, "Test Quest");
        quest.getTasks().add(0, new TaskCheckbox());
        quest.getTasks().add(1, new TaskCheckbox());

        RewardXP reward1 = new RewardXP();
        reward1.amount = 10;
        RewardXP reward2 = new RewardXP();
        reward2.amount = 20;
        quest.getRewards().add(0, reward1);
        quest.getRewards().add(1, reward2);

        GuiQuest screen = new GuiQuest(null, QUEST, context(db, false));
        screen.width = 427;
        screen.height = 240;
        screen.initPanel();

        CanvasScrolling csTask = (CanvasScrolling) field(screen, "csTask");
        List<CanvasTextured> cards = csTask.getChildren().stream()
            .filter(CanvasTextured.class::isInstance)
            .map(CanvasTextured.class::cast)
            .toList();
        assertEquals(2, cards.size());
        for (CanvasTextured card : cards) {
            assertFalse(card.getChildren().isEmpty(), "task card must contain its task panel");
            assertTrue(card.getTransform().getHeight() >= 36,
                "task card height must include content + 20px padding");
        }

        CanvasScrolling csReward = (CanvasScrolling) field(screen, "csReward");
        List<IGuiPanel> rewardChildren = csReward.getChildren();
        assertEquals(4, rewardChildren.size());
        List<PanelTextBox> headers = rewardChildren.stream()
            .filter(PanelTextBox.class::isInstance)
            .map(PanelTextBox.class::cast)
            .sorted(java.util.Comparator.comparingInt(p -> p.getTransform().getY()))
            .toList();
        List<CanvasEmpty> wrappers = rewardChildren.stream()
            .filter(CanvasEmpty.class::isInstance)
            .map(CanvasEmpty.class::cast)
            .sorted(java.util.Comparator.comparingInt(p -> p.getTransform().getY()))
            .toList();
        assertEquals(2, headers.size());
        assertEquals(2, wrappers.size());
        PanelTextBox header1 = headers.get(0);
        PanelTextBox header2 = headers.get(1);
        CanvasEmpty wrapper1 = wrappers.get(0);
        CanvasEmpty wrapper2 = wrappers.get(1);
        assertFalse(wrapper1.getChildren().isEmpty(), "reward wrapper 1 must contain its reward panel");
        assertFalse(wrapper2.getChildren().isEmpty(), "reward wrapper 2 must contain its reward panel");

        int expectedHeader2Y = header1.getTransform().getY() + 14 + wrapper1.getTransform().getHeight() + 6;
        assertEquals(expectedHeader2Y, header2.getTransform().getY());

        int expectedBottom = wrapper2.getTransform().getY() + wrapper2.getTransform().getHeight();
        int expectedScrollH = Math.max(0, expectedBottom - csReward.getTransform().getHeight());
        assertEquals(expectedScrollH, csReward.getScrollBounds().getHeight());
    }

    @Test
    void detectButtonRespectsEditModeLockedProgressAndClaimedRepeatable() throws Exception {
        QuestDatabase db = new QuestDatabase();
        db.createNew(PREREQ);
        QuestInstance quest = (QuestInstance) db.createNew(QUEST);
        quest.setRequirements(List.of(PREREQ));
        quest.getTasks().add(0, new TaskCheckbox());

        // Locked, normal mode, LOCKED_PROGRESS=false -> disabled.
        assertFalse(detectActive(db, false));

        // Locked, normal mode, LOCKED_PROGRESS=true -> enabled.
        quest.setProperty(NativeProps.LOCKED_PROGRESS, true);
        assertTrue(detectActive(db, false));
        quest.setProperty(NativeProps.LOCKED_PROGRESS, false);

        // Locked, EDIT_MODE -> enabled.
        assertTrue(detectActive(db, true));

        // Completed, repeatable, unclaimed, task incomplete -> enabled in both modes.
        quest.setRequirements(List.of());
        quest.setProperty(NativeProps.REPEAT_TIME, 100);
        quest.setComplete(VIEWER, 1000L);
        assertTrue(detectActive(db, false));
        assertTrue(detectActive(db, true));

        // Completed, repeatable, unclaimed, task ALREADY complete -> disabled (matches QuestInstance.canSubmit).
        quest.getTasks().getValue(0).setComplete(VIEWER);
        assertFalse(detectActive(db, false));
        assertFalse(detectActive(db, true));

        // Completed, repeatable, already claimed -> disabled even with task incomplete.
        quest.getTasks().getValue(0).resetUser(VIEWER);
        NBTTagCompound claimed = new NBTTagCompound();
        claimed.setBoolean("claimed", true);
        claimed.setLong("timestamp", 1000L);
        quest.setCompletionInfo(VIEWER, claimed);
        assertFalse(detectActive(db, false));
        assertFalse(detectActive(db, true));

        // Completed, non-repeatable -> disabled in EDIT_MODE too.
        quest.setProperty(NativeProps.REPEAT_TIME, -1);
        NBTTagCompound unclaimed = new NBTTagCompound();
        unclaimed.setBoolean("claimed", false);
        unclaimed.setLong("timestamp", 1000L);
        quest.setCompletionInfo(VIEWER, unclaimed);
        assertFalse(detectActive(db, true));
    }

    @Test
    void panelTaskCheckboxButtonActiveStateMatchesServerRules() {
        QuestDatabase db = new QuestDatabase();
        db.createNew(PREREQ);
        QuestInstance quest = (QuestInstance) db.createNew(QUEST);
        TaskCheckbox checkbox = new TaskCheckbox();
        quest.getTasks().add(0, checkbox);

        // Unlocked, normal mode, incomplete -> active.
        assertTrue(checkboxButtonActive(db, quest, checkbox, false));

        // Locked, normal mode, LOCKED_PROGRESS=false -> inactive.
        quest.setRequirements(List.of(PREREQ));
        assertFalse(checkboxButtonActive(db, quest, checkbox, false));

        // Locked, normal mode, LOCKED_PROGRESS=true -> active.
        quest.setProperty(NativeProps.LOCKED_PROGRESS, true);
        assertTrue(checkboxButtonActive(db, quest, checkbox, false));
        quest.setProperty(NativeProps.LOCKED_PROGRESS, false);

        // Locked, EDIT_MODE=true -> active.
        assertTrue(checkboxButtonActive(db, quest, checkbox, true));

        // Hidden, normal mode -> inactive; EDIT_MODE=true -> active.
        quest.setRequirements(List.of());
        quest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        assertFalse(checkboxButtonActive(db, quest, checkbox, false));
        assertTrue(checkboxButtonActive(db, quest, checkbox, true));

        // Completed-only visibility, normal mode -> inactive; EDIT_MODE=true -> active.
        quest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.COMPLETED);
        assertFalse(checkboxButtonActive(db, quest, checkbox, false));
        assertTrue(checkboxButtonActive(db, quest, checkbox, true));
        quest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.NORMAL);

        // Completed, repeatable, unclaimed, task incomplete -> active.
        quest.setProperty(NativeProps.REPEAT_TIME, 100);
        quest.setComplete(VIEWER, 1000L);
        assertTrue(checkboxButtonActive(db, quest, checkbox, false));

        // Completed, repeatable, already claimed -> inactive in normal mode, active in EDIT_MODE.
        NBTTagCompound claimed = new NBTTagCompound();
        claimed.setBoolean("claimed", true);
        claimed.setLong("timestamp", 1000L);
        quest.setCompletionInfo(VIEWER, claimed);
        assertFalse(checkboxButtonActive(db, quest, checkbox, false));
        assertTrue(checkboxButtonActive(db, quest, checkbox, true));

        // Completed, non-repeatable -> inactive in normal mode, active in EDIT_MODE.
        quest.setProperty(NativeProps.REPEAT_TIME, -1);
        NBTTagCompound unclaimed = new NBTTagCompound();
        unclaimed.setBoolean("claimed", false);
        unclaimed.setLong("timestamp", 1000L);
        quest.setCompletionInfo(VIEWER, unclaimed);
        assertFalse(checkboxButtonActive(db, quest, checkbox, false));
        assertTrue(checkboxButtonActive(db, quest, checkbox, true));

        // Task already complete -> inactive in both modes.
        checkbox.setComplete(VIEWER);
        assertFalse(checkboxButtonActive(db, quest, checkbox, false));
        assertFalse(checkboxButtonActive(db, quest, checkbox, true));
    }

    private static boolean checkboxButtonActive(QuestDatabase db, QuestInstance quest,
                                                TaskCheckbox checkbox, boolean editMode) {
        PanelTaskCheckbox panel = new PanelTaskCheckbox(
            new GuiRectangle(0, 0, 120, 32),
            new AbstractMap.SimpleImmutableEntry<>(QUEST, quest),
            0,
            checkbox,
            context(db, editMode));
        panel.initPanel();
        PanelButton button = panel.getChildren().stream()
            .filter(PanelButton.class::isInstance)
            .map(PanelButton.class::cast)
            .findFirst()
            .orElseThrow();
        return button.isActive();
    }

    private static boolean detectActive(QuestDatabase db, boolean editMode) throws Exception {
        GuiQuest screen = new GuiQuest(null, QUEST, context(db, editMode));
        screen.width = 427;
        screen.height = 240;
        screen.initPanel();
        return ((PanelButton) field(screen, "btnDetect")).isActive();
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static QuestViewContext context(QuestDatabase db, boolean editMode) {
        return new QuestViewContext() {
            @Override
            public IQuestDatabase questDatabase() {
                return db;
            }

            @Override
            public List<Map.Entry<UUID, IQuestLine>> questLines() {
                return List.of();
            }

            @Override
            public UUID viewerId() {
                return VIEWER;
            }

            @Override
            public boolean isEditMode() {
                return editMode;
            }

            @Override
            public boolean canUserEdit() {
                return editMode;
            }

            @Override
            public List<UUID> bookmarkedQuestIds() {
                return List.of();
            }
        };
    }
}
