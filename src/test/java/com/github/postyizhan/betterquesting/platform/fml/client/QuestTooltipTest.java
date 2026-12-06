package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncClientSession;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncResponder;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemKey;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemType;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.Match;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.StandardTaskFactories;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

class QuestTooltipTest {
    private static final UUID VIEWER = new UUID(0, 100);
    private static final ItemType IRON = new ItemType(265, false);
    private static final ItemKey ITEM = new ItemKey(IRON.id(), 0);
    private static final String IRON_ID = "mite:265";
    private static final Map<String, ItemType> TYPES = Map.of(IRON_ID, IRON, "265", IRON, "example:ingot", IRON,
        "example:wool", new ItemType(35, false), "example:pickaxe", new ItemType(257, true));

    @Test
    void indexesAllThreeTasksAndBothItemRewardsThroughAliases() throws IOException {
        var database = new QuestDatabase();
        var retrieval = quest(database, 2, "Retrieval");
        addRetrieval(retrieval, item(IRON_ID, 0, 64));
        var optional = new TaskOptionalRetrieval();
        optional.requiredItems.add(item("example:ingot", 0, 16));
        quest(database, 3, "Optional").getTasks().add(7, optional);
        var craft = new TaskCrafting();
        craft.requiredItems.add(item("265", 0, 4));
        quest(database, 1, "Crafting").getTasks().add(5, craft);
        var reward = new RewardItem();
        reward.items.add(item(IRON_ID, 0, 1));
        retrieval.getRewards().add(1, reward);
        var choice = new RewardChoice();
        choice.choices.add(item("example:wool", 4, 1));
        quest(database, 4, "Choice").getRewards().add(0, choice);

        var index = QuestTooltipIndex.build(database, TYPES::get);
        var indexed = index.find(ITEM);
        assertEquals(List.of(id(1), id(2), id(3)), indexed.shown().stream().map(Match::quest).toList());
        assertEquals(List.of(5, 0, 7),
            indexed.shown().stream().map(match -> match.exactTargets().get(0).taskSlot()).toList());
        assertEquals(List.of(false, true, false), indexed.shown().stream().map(Match::reward).toList());
        var wool = new ItemKey(35, 4);
        assertEquals(List.of(id(4)), index.find(wool).shown().stream().map(Match::quest).toList());
        assertTrue(index.find(new ItemKey(35, 5)).shown().isEmpty());

        var view = new QuestTooltipView(database, TYPES::get);
        var english = language("en_US");
        view.rebuild();
        assertEquals(List.of("Choice (Reward) · Not synced"), lines(view, wool, english));
        view.sampleHover(() -> VIEWER, (quest, player) -> true);
        assertEquals(List.of("Choice (Reward) 1/1 · Complete"), lines(view, wool, english));
    }

    @Test
    void combinesWildcardAndExactSubtypesWithoutCountingAQuestTwice() throws IOException {
        var database = new QuestDatabase();
        var both = addRetrieval(quest(database, 1, "Wool"),
            item("example:wool", 5, 4), item("example:wool", ItemTypeSpec.WILDCARD_META, 8));
        setProgress(both, VIEWER, 2, 3);
        addRetrieval(quest(database, 2, "Any wool"), item("example:wool", ItemTypeSpec.WILDCARD_META, 1));
        addRetrieval(quest(database, 3, "Green wool"), item("example:wool", 5, 1));
        addRetrieval(quest(database, 4, "More green wool"), item("example:wool", 5, 1));
        addRetrieval(quest(database, 5, "Pickaxe"), item("example:pickaxe", 0, 2));
        var index = QuestTooltipIndex.build(database, TYPES::get);

        var green = new ItemKey(35, 5);
        var blue = new ItemKey(35, 11);
        assertEquals(1, index.find(green).more());
        assertEquals(List.of(id(1), id(2), id(3)), index.find(green).shown().stream().map(Match::quest).toList());
        assertEquals(List.of(id(1), id(2)), index.find(blue).shown().stream().map(Match::quest).toList());
        assertEquals(id(5), index.find(new ItemKey(257, 8)).shown().get(0).quest());

        var view = new QuestTooltipView(database, TYPES::get);
        var language = language("en_US");
        view.rebuild();
        lines(view, green, language);
        view.sampleHover(() -> VIEWER, (quest, player) -> false);
        assertEquals("Wool 5/12", lines(view, green, language).get(0));
        lines(view, blue, language);
        view.sampleHover(() -> VIEWER, (quest, player) -> false);
        assertEquals("Wool 3/8", lines(view, blue, language).get(0));
    }

    @Test
    void appendsThreeRowsAndOverflowAndTruncatesTheLocalizedName() throws IOException {
        var database = new QuestDatabase();
        for (int i = 5; i >= 1; i--) {
            addRetrieval(quest(database, i, "test.quest." + i), item(IRON_ID, 0, 64));
        }
        var view = new QuestTooltipView(database, TYPES::get);
        var chinese = language("zh_CN");
        var tooltip = new ArrayList<>(List.of("铁锭", "原版提示"));
        QuestTooltipView.Text text = (key, arguments) -> key.equals("test.quest.1")
            ? "§a" + "铁".repeat(22) + "📦收集\n任务" : chinese.get(key, arguments);

        view.rebuild();
        view.append(ITEM, tooltip, text);

        assertEquals(List.of("铁锭", "原版提示", "铁".repeat(22) + "📦… · 未同步",
            "test.quest.2 · 未同步", "test.quest.3 · 未同步", "还有 2 条"), tooltip);
    }

    @Test
    void aMissingViewerRecordStaysUnsyncedButExplicitZeroIsShown() throws IOException {
        var database = new QuestDatabase();
        var retrieval = addRetrieval(quest(database, 1, "收集铁锭"), item(IRON_ID, 0, 64));
        setProgress(retrieval, id(101), 33);
        var view = new QuestTooltipView(database, TYPES::get);
        view.rebuild();
        var language = language("zh_CN");

        lines(view, ITEM, language);
        view.sampleHover(() -> VIEWER, (quest, player) -> false);
        assertEquals(List.of("收集铁锭 · 未同步"), lines(view, ITEM, language));

        setProgress(retrieval, VIEWER, 0);
        view.sampleHover(() -> VIEWER, (quest, player) -> false);
        assertEquals(List.of("收集铁锭 0/64"), lines(view, ITEM, language));
    }

    @Test
    void appendUsesPublishedIndexAndSamplesOnlySelectedRows() throws IOException {
        var database = new CountingDatabase();
        for (int i = 1; i < 52; i++) {
            addRetrieval(quest(database, i, "Quest " + i), item(i < 6 ? IRON_ID : "missing:" + i, 0, 64));
        }
        var view = new QuestTooltipView(database, TYPES::get);
        var language = language("en_US");
        assertTrue(lines(view, ITEM, language).isEmpty());
        assertEquals(0, database.scans);
        view.rebuild();
        assertEquals(1, database.scans);
        database.forbidScans = true;

        for (int i = 0; i < 20; i++) assertEquals(4, lines(view, ITEM, language).size());
        assertTrue(lines(view, new ItemKey(127, 0), language).isEmpty());
        assertTrue(database.reads.isEmpty());
        view.sampleHover(() -> VIEWER, (quest, player) -> false);
        assertEquals(List.of(id(1), id(2), id(3)), database.reads);
        assertEquals(1, database.scans);
    }

    @Test
    void integratedViewUpdatesProgressAndReindexesAfterDefinitionReplacement() throws IOException {
        var database = new CountingDatabase();
        var local = quest(database, 1, "收集铁锭");
        var retrieval = addRetrieval(local, item(IRON_ID, 0, 64));
        var host = new MiteQuestTooltips.HostSession(null, null, VIEWER, database, TYPES::get);
        var first = new Object();
        var language = language("zh_CN");
        assertNull(host.currentView(first));
        host.tick(first);
        var view = host.currentView(first);

        setProgress(retrieval, VIEWER, 12);
        lines(view, ITEM, language);
        host.tick(first);
        assertEquals(List.of("收集铁锭 12/64"), lines(view, ITEM, language));
        local.setComplete(VIEWER, 1000L);
        setProgress(retrieval, VIEWER, 64);
        host.tick(first);
        assertEquals(List.of("收集铁锭 64/64 · 已完成"), lines(view, ITEM, language));
        assertEquals(1, database.scans);

        var replacement = new QuestDatabase();
        addRetrieval(quest(replacement, 1, "羊毛"), item("example:wool", 3, 2));
        database.replaceDefinitions(replacement);
        var next = new Object();
        assertNull(host.currentView(next));
        host.tick(next);
        assertTrue(lines(host.currentView(next), ITEM, language).isEmpty());
        assertEquals(List.of("羊毛 · 未同步"), lines(host.currentView(next), new ItemKey(35, 3), language));
        assertEquals(2, database.scans);
    }

    @Test
    void remoteDefinitionsAndProgressFollowQuestSyncAndConnectionLifecycle() throws IOException {
        StandardTaskFactories.register();
        var database = new CountingDatabase();
        var wiring = new QuestSyncClientWiring(database, () -> false, System::nanoTime, packet -> {},
            QuestSyncClientSession::new, message -> {}, TYPES::get);
        var server = new QuestDatabase();
        var quest = quest(server, 1, "Remote ore");
        quest.setProperty(NativeProps.GLOBAL, true);
        quest.setComplete(id(200), 1000L);
        var retrieval = addRetrieval(quest, item(IRON_ID, 0, 64));
        var connection = new Object();
        var language = language("en_US");

        wiring.loginConnection(connection);
        var view = wiring.tooltipView(connection);
        assertTrue(lines(view, ITEM, language).isEmpty());
        send(server, wiring, connection, new QuestSyncRequest(true, false, List.of()));
        assertEquals(List.of("Remote ore · Not synced"), lines(view, ITEM, language));
        assertEquals(1, database.scans);

        setProgress(retrieval, VIEWER, 12);
        send(server, wiring, connection, new QuestSyncRequest(false, true, List.of(id(1))));
        wiring.sampleTooltips(() -> VIEWER);
        assertEquals(List.of("Remote ore 12/64 · Complete"), lines(view, ITEM, language));
        assertEquals(1, database.scans);

        quest.setProperty(NativeProps.NAME, "Revised ore");
        send(server, wiring, connection, new QuestSyncRequest(true, true, List.of(id(1))));
        wiring.sampleTooltips(() -> VIEWER);
        assertEquals(List.of("Revised ore 12/64 · Complete"), lines(view, ITEM, language));
        assertEquals(2, database.scans);

        server.clear();
        send(server, wiring, connection, new QuestSyncRequest(true, false, List.of()));
        assertTrue(lines(view, ITEM, language).isEmpty());
        wiring.loginConnection(new Object());
        assertNull(wiring.tooltipView(connection));
        assertTrue(lines(view, ITEM, language).isEmpty());
    }

    private static void send(QuestDatabase server, QuestSyncClientWiring wiring, Object connection, QuestSyncRequest request) {
        var responder = new QuestSyncResponder(new QuestDatabaseQuestSyncSource(server, recipient -> VIEWER),
            (recipient, packet) -> wiring.receive(recipient, QuestSyncTransportPackets.extractFragment(packet).orElseThrow()));
        assertTrue(responder.receive(connection, request) > 0);
    }

    private static QuestTooltipView.Text language(String locale) throws IOException {
        var properties = new Properties();
        String path = "/assets/betterquesting/lang/" + locale + ".lang";
        try (var reader = new InputStreamReader(QuestTooltipTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return (key, args) -> args.length == 0 ? properties.getProperty(key, key)
            : String.format(Locale.ROOT, properties.getProperty(key), args);
    }

    private static List<String> lines(QuestTooltipView view, ItemKey item, QuestTooltipView.Text text) {
        List<String> lines = new ArrayList<>();
        view.append(item, lines, text);
        return lines;
    }

    private static UUID id(int index) {
        return new UUID(0, index);
    }

    private static IQuest quest(QuestDatabase database, int index, String title) {
        IQuest quest = database.createNew(id(index));
        quest.setProperty(NativeProps.NAME, title);
        return quest;
    }

    private static ItemTypeSpec item(String id, int subtype, int amount) {
        var item = new ItemTypeSpec();
        item.itemId = id;
        item.meta = subtype;
        item.amount = amount;
        return item;
    }

    private static TaskRetrieval addRetrieval(IQuest quest, ItemTypeSpec... items) {
        var task = new TaskRetrieval();
        task.requiredItems.addAll(List.of(items));
        quest.getTasks().add(0, task);
        return task;
    }

    private static void setProgress(TaskProgressableBase<int[]> task, UUID viewer, int... values) {
        var entry = new NBTTagCompound();
        entry.setString("uuid", viewer.toString());
        task.writeUserProgressToNBT(entry, values);
        var records = new NBTTagList();
        records.appendTag(entry);
        var progress = new NBTTagCompound();
        progress.setTag("userProgress", records);
        task.readProgressFromNBT(progress, true);
    }

    private static final class CountingDatabase extends QuestDatabase {
        private final List<Object> reads = new ArrayList<>();
        private int scans;
        private boolean forbidScans;

        @Override
        public Set<Map.Entry<UUID, IQuest>> entrySet() {
            assertFalse(forbidScans, "Tooltip code enumerated the database after the index was built");
            scans++;
            return super.entrySet();
        }

        @Override
        public IQuest get(Object id) {
            reads.add(id);
            return super.get(id);
        }
    }
}
