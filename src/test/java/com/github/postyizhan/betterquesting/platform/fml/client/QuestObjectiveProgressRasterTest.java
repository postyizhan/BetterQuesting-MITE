package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncEntry;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncPayload;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.StandardTaskFactories;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QuestObjectiveProgressRasterTest {
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 360, 204);
    private static final int BODY_LEFT = 201;
    private static final int BODY_RIGHT = 359;
    private static final int BODY_TOP = 67;
    private static final int BODY_BOTTOM = 195;
    private static final int FIRST_OBJECTIVE_Y = 137;
    private static final int BACKGROUND = 0xFF1A1A1A;
    private static final UUID QUEST = new UUID(0, 1);
    private static final UUID VIEWER = new UUID(1, 1);
    private static final int BLOCK_SLOT = 7;
    private static final int HUNT_SLOT = 42;
    private static final int[][] CHECK_PIXELS = {{0, 4}, {1, 5}, {2, 6}, {3, 5}, {4, 4}, {5, 3}, {6, 2}};

    @Test
    void hostProgressAndCompletionPaintOnTheNextDraw() throws Exception {
        QuestDatabase quests = new QuestDatabase();
        TaskBlockBreak blocks = blocks(quest(quests), new TaskBlockBreak());
        Screen screen = new Screen(local(quests), "en_US");
        screen.select();
        screen.draw();
        screen.assertRightAligned("0/10", FIRST_OBJECTIVE_Y);

        breakBlocks(blocks, 3);
        screen.draw();
        assertEquals(BODY_LEFT, screen.command("Break blocks").x());
        assertEquals(FIRST_OBJECTIVE_Y, screen.command("Break blocks").y());
        screen.assertRightAligned("3/10", FIRST_OBJECTIVE_Y);
        assertFalse(screen.has("0/10"));
        int checkLeft = BODY_RIGHT - "10/10".length() - 10;
        for (int[] pixel : CHECK_PIXELS) {
            assertEquals(BACKGROUND, screen.raster.pixel(checkLeft + pixel[0], FIRST_OBJECTIVE_Y + pixel[1]));
        }

        breakBlocks(blocks, 7);
        screen.draw();
        screen.assertRightAligned("10/10", FIRST_OBJECTIVE_Y);
        assertFalse(screen.has("3/10"));
        for (int[] pixel : CHECK_PIXELS) {
            assertEquals(screen.theme.accentColor(),
                screen.raster.pixel(checkLeft + pixel[0], FIRST_OBJECTIVE_Y + pixel[1]));
        }
        assertEquals(BACKGROUND, screen.raster.pixel(checkLeft + 3, FIRST_OBJECTIVE_Y + 2));
    }

    @Test
    void remoteDistinguishesMissingSlotsFromSynchronizedZero() throws Exception {
        Remote remote = new Remote();
        Screen screen = new Screen(remote.source(), "zh_CN");
        screen.select();
        screen.draw();
        assertTrue(screen.has("任务详情暂不可用"));

        remote.sendDefinitions();
        screen.draw();
        screen.assertRightAligned("—", FIRST_OBJECTIVE_Y);
        screen.assertRightAligned("—", FIRST_OBJECTIVE_Y + 10);
        assertFalse(screen.has("0/10"));

        remote.sendBlockProgress();
        screen.draw();
        screen.assertRightAligned("0/10", FIRST_OBJECTIVE_Y);
        screen.assertRightAligned("—", FIRST_OBJECTIVE_Y + 10);
        assertFalse(screen.has("0/6"));

        remote.replaceDefinition();
        screen.draw();
        screen.assertRightAligned("—", FIRST_OBJECTIVE_Y);
        assertFalse(screen.has("0/10"));
    }

    @Test
    void progressPacketRepaintsTheOpenPanelAndKeepsTheSearchDefinitions() throws Exception {
        Remote remote = new Remote();
        remote.sendDefinitions();
        remote.sendBlockProgress();
        var definitions = remote.wiring.searchDefinitions(remote.connection).orElseThrow();
        Screen screen = new Screen(remote.source(), "en_US");
        screen.select();
        screen.draw();
        screen.assertRightAligned("0/10", FIRST_OBJECTIVE_Y);

        breakBlocks(remote.blocks, 3);
        remote.sendBlockProgress();
        screen.draw();
        screen.assertRightAligned("3/10", FIRST_OBJECTIVE_Y);
        screen.assertRightAligned("—", FIRST_OBJECTIVE_Y + 10);
        assertFalse(screen.has("0/10"));
        assertSame(definitions, remote.wiring.searchDefinitions(remote.connection).orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({
        "en_US, Collect optional items (Optional), Submitted",
        "zh_CN, 收集可选物品 (可选), 已提交"
    })
    void optionalConsumingObjectiveUsesLocalizedLabelAndSubmission(String locale, String label, String submitted)
        throws Exception {
        QuestDatabase quests = new QuestDatabase();
        var retrieval = new TaskOptionalRetrieval();
        var item = new ItemTypeSpec();
        item.itemId = "minecraft:diamond";
        item.amount = 4;
        retrieval.requiredItems.add(item);
        retrieval.consume = true;
        quest(quests).getTasks().add(11, retrieval);
        Screen screen = new Screen(local(quests), locale);
        assertEquals("—", translations(locale).apply("betterquesting.gui.quest_detail.progress_unknown"));
        screen.select();
        screen.draw();
        assertEquals(FIRST_OBJECTIVE_Y, screen.command(label).y());
        screen.assertRightAligned("0/4", FIRST_OBJECTIVE_Y);

        assertEquals(2, retrieval.submitItem(VIEWER, item.itemId, 0, false, false, null, 2));
        screen.draw();
        screen.assertRightAligned("2/4", FIRST_OBJECTIVE_Y);
        assertFalse(screen.has(submitted));

        assertEquals(2, retrieval.submitItem(VIEWER, item.itemId, 0, false, false, null, 2));
        screen.draw();
        screen.assertRightAligned(submitted, FIRST_OBJECTIVE_Y);
    }

    @Test
    void longLabelsWrapWithoutCoveringTheProgressColumnAndTheLastRowsScrollIntoView() throws Exception {
        QuestDatabase quests = new QuestDatabase();
        IQuest quest = quest(quests);
        String longLabel = "W".repeat(170);
        blocks(quest, new TaskBlockBreak() {
            @Override public String getUnlocalisedName() { return longLabel; }
        });
        for (int i = 1; i <= 25; i++) {
            String name = "Hunt " + i;
            var hunt = new TaskHunt() {
                @Override public String getUnlocalisedName() { return name; }
            };
            quest.getTasks().add(BLOCK_SLOT + i * 2, hunt);
        }
        Screen screen = new Screen(local(quests), "en_US");
        screen.select();
        screen.draw();
        screen.assertRightAligned("0/10", FIRST_OBJECTIVE_Y);
        CanvasTextCommand first = screen.raster.textCommands().stream().filter(c -> c.text().startsWith("WW"))
            .findFirst().orElseThrow();
        assertEquals(FIRST_OBJECTIVE_Y, first.y());
        assertTrue(first.x() + first.text().length() < BODY_RIGHT - 4);
        assertFalse(screen.has("Hunt 25"));

        assertTrue(screen.gui.scrollAt(BODY_LEFT, BODY_TOP, 1000));
        screen.draw();
        CanvasTextCommand last = screen.command("Hunt 25");
        assertTrue(last.y() >= BODY_TOP && last.y() < BODY_BOTTOM);
        screen.assertRightAligned("0/1", last.y());
        assertFalse(screen.has("0/10"));

        var hunt = (TaskHunt) quest.getTasks().getValue(BLOCK_SLOT + 50);
        assertTrue(hunt.applyKill(VIEWER, hunt.idName, true, null, null));
        screen.draw();
        assertEquals(last.y(), screen.command("Hunt 25").y());
        screen.assertRightAligned("1/1", last.y());
    }

    private static QuestLineSource local(QuestDatabase quests) {
        return QuestLineSource.forConnection(true, Optional::empty,
            new DatabaseQuestLineSource(quests, new QuestLineDatabase(), VIEWER));
    }

    private static IQuest quest(QuestDatabase quests) {
        IQuest quest = quests.createNew(QUEST);
        quest.setProperty(NativeProps.NAME, "Test quest");
        quest.setProperty(NativeProps.DESC, "A short description");
        return quest;
    }

    private static TaskBlockBreak blocks(IQuest quest, TaskBlockBreak task) {
        var spec = new BlockTypeSpec();
        spec.blockId = "minecraft:stone";
        spec.amount = 10;
        task.blockTypes.clear();
        task.blockTypes.add(spec);
        quest.getTasks().add(BLOCK_SLOT, task);
        return task;
    }

    private static void breakBlocks(TaskBlockBreak task, int count) {
        for (int i = 0; i < count; i++) {
            assertTrue(task.applyBlockBreak(VIEWER, "minecraft:stone", 0, false, null));
        }
    }

    private static UnaryOperator<String> translations(String locale) throws IOException {
        Properties strings = new Properties();
        try (var input = QuestObjectiveProgressRasterTest.class.getResourceAsStream(
            "/assets/betterquesting/lang/" + locale + ".lang")) {
            strings.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        return key -> strings.getProperty(key, key);
    }

    private static final class Screen {
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(384, 228);
        final BQTheme theme = BQTheme.DEFAULT;
        final MiteCanvasScreen gui;

        Screen(QuestLineSource source, String locale) throws Exception {
            gui = MiteCanvasScreen.forQuestLine(PANEL, source, theme, raster, translations(locale), ignored -> {});
            var buttons = GuiScreen.class.getDeclaredField("buttonList");
            buttons.setAccessible(true);
            buttons.set(gui, new ArrayList<>());
            gui.initGui();
        }

        void select() {
            gui.mouseClicked(26, 64, 0);
            gui.mouseMovedOrUp(26, 64, 0);
        }

        void draw() {
            raster.clear();
            gui.drawScreen(0, 0, 0);
        }

        boolean has(String text) {
            return raster.textCommands().stream().anyMatch(c -> c.text().equals(text));
        }

        CanvasTextCommand command(String text) {
            return raster.textCommands().stream().filter(c -> c.text().equals(text)).findFirst().orElseThrow();
        }

        void assertRightAligned(String text, int y) {
            int x = BODY_RIGHT - text.length();
            assertTrue(raster.textCommands().stream().anyMatch(c -> c.text().equals(text) && c.x() == x && c.y() == y),
                () -> "Expected " + text + " at (" + x + ", " + y + ")");
            assertEquals(theme.titleText(), raster.pixel(BODY_RIGHT - 1, y));
            assertEquals(BACKGROUND, raster.pixel(BODY_RIGHT, y));
        }
    }

    private static final class Remote {
        final Object connection = new Object();
        final QuestDatabase server = new QuestDatabase();
        final IQuest quest = quest(server);
        final TaskBlockBreak blocks = blocks(quest, new TaskBlockBreak());
        final QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            new QuestDatabase(), () -> false, System::nanoTime, ignored -> {});

        Remote() {
            StandardTaskFactories.register();
            var hunt = new TaskHunt();
            hunt.required = 6;
            quest.getTasks().add(HUNT_SLOT, hunt);
            wiring.loginConnection(connection);
        }

        QuestLineSource source() {
            var login = LoginQuestSnapshot.capture(server);
            return QuestLineSource.forConnection(false, new SnapshotQuestLineSource(
                () -> Optional.of(login), Optional::empty, () -> wiring.completedQuestIds(connection, VIEWER),
                id -> wiring.questDetail(connection, id), Optional::empty, Optional::empty,
                () -> wiring.searchDefinitions(connection), id -> wiring.questObjectives(connection, id, VIEWER)),
                Optional::empty);
        }

        void sendDefinitions() {
            send(false, new QuestSyncEntry(QUEST, quest.writeToNBT(new NBTTagCompound()), null));
        }

        void replaceDefinition() {
            send(true, new QuestSyncEntry(QUEST, quest.writeToNBT(new NBTTagCompound()), null));
        }

        void sendBlockProgress() {
            var task = blocks.writeProgressToNBT(new NBTTagCompound(), List.of(VIEWER));
            task.setString("taskID", blocks.getFactoryID().toString());
            task.setInteger("index", BLOCK_SLOT);
            var list = new NBTTagList();
            list.appendTag(task);
            var progress = new NBTTagCompound();
            progress.setTag("tasks", list);
            send(true, new QuestSyncEntry(QUEST, null, progress));
        }

        private void send(boolean merge, QuestSyncEntry entry) {
            var packets = QuestSyncTransportPackets.s2c(QuestSyncPayload.fromWire(List.of(entry), merge, false));
            assertFalse(packets.isEmpty());
            for (var packet : packets) {
                wiring.receive(connection, QuestSyncTransportPackets.extractFragment(packet).orElseThrow());
            }
        }
    }
}
