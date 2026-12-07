package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.platform.fml.ConcurrentEvidenceRequests.ROUNDS;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_COUNT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_INPUT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_OUTPUT;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore.Outcome;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.StandardTaskFactories;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence.LoadStatus;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.AnvilSaveHandler;
import net.minecraft.Block;
import net.minecraft.DedicatedPlayerList;
import net.minecraft.DedicatedServer;
import net.minecraft.EnumGameType;
import net.minecraft.Item;
import net.minecraft.ItemInWorldManager;
import net.minecraft.ItemStack;
import net.minecraft.MemoryConnection;
import net.minecraft.Minecraft;
import net.minecraft.NetServerHandler;
import net.minecraft.Packet102WindowClick;
import net.minecraft.Packet104WindowItems;
import net.minecraft.Packet106Transaction;
import net.minecraft.Profiler;
import net.minecraft.PropertyManager;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.WorldInfo;
import net.minecraft.WorldServer;
import net.minecraft.WorldSettings;
import net.minecraft.WorldType;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.io.TempDir;

/** Concurrency evidence through MITE's live inventory transactions, tile ticks and Anvil chunk storage. */
class SubmitStationConcurrencyEvidenceTest {
    private static final int CALLERS = 8;
    private static final int SUPPLY = 5;
    private static final int REQUIRED = 8;
    private static final int HOTBAR_SLOT = SLOT_COUNT + 27;
    private static final int WINDOW_ID = 1;
    private static final int X = 8;
    private static final int Y = 80;
    private static final int Z = 8;
    private static final UUID QUEST = new UUID(0, 16);
    private static final String PLAYER = "StationEvidence";
    private static final String COMPLETE = "STATION_EVIDENCE_COMPLETE";

    @TempDir Path directory;

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void simultaneousClicksCannotSpendOneStackMoreThanOnce(RepetitionInfo repetition) throws Exception {
        // Vanilla's dedicated server registers process-wide state and opens files in its working directory.
        var log = directory.resolve("station-evidence.log");
        var java = Path.of(System.getProperty("java.home"), "bin", "java");
        var process = new ProcessBuilder(java.toString(), "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8",
            "-Dsun.stdout.encoding=UTF-8", "-cp",
            System.getProperty("java.class.path"), getClass().getName())
            .directory(directory.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(process.waitFor(30, SECONDS), "MITE station fixture timed out");
            String output = Files.readString(log, StandardCharsets.UTF_8);
            output.lines().filter(line -> line.startsWith("station wave=") || line.startsWith("station reopened"))
                .forEach(line -> System.out.printf("round=%d %s%n", repetition.getCurrentRepetition(), line));
            assertEquals(0, process.exitValue(), output);
            assertTrue(output.contains(COMPLETE), output);
        } finally {
            if (process.isAlive()) process.destroyForcibly().waitFor(5, SECONDS);
        }
    }

    public static void main(String[] args) {
        try {
            verifyStation(Path.of(".").toAbsolutePath().normalize());
            System.out.println(COMPLETE);
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static void verifyStation(Path root) throws Exception {
        var world = openWorld(root);
        var server = world.getMinecraftServer();
        var storage = MiteWorldStorage.resolve(server);
        assertTrue(storage.isAvailable(), () -> storage.getDisabledReason().orElse("unavailable world save"));
        var identities = ServerIdentityContext.bind(server);
        UUID owner = identities.resolveUsername(PLAYER).identity().orElseThrow().id();
        var definitions = new QuestDatabaseLifecycle(storage, QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE,
            "concurrency-evidence");
        assertEquals(Outcome.ABSENT, definitions.onServerStarted());
        var spec = new ItemTypeSpec();
        spec.itemId = Integer.toString(Item.diamond.itemID);
        spec.amount = REQUIRED;
        var task = new TaskRetrieval();
        task.consume = true;
        task.requiredItems.add(spec);
        QuestDatabase.INSTANCE.createNew(QUEST).getTasks().add(0, task);
        definitions.onWorldSave();
        var progress = new QuestProgressLifecycle(storage, QuestDatabase.INSTANCE);
        assertEquals(LoadStatus.ABSENT, progress.onServerStarted().status());
        CommonBootstrap.bindQuestLifecycles(server, definitions, progress);
        QuestSettings.INSTANCE.setProperty(NativeProps.EDIT_MODE, false);
        MiteQuestEvents.onServerStarted(server);
        var station = placeStation(world);
        station.setupTask(owner, QUEST, 0);

        var player = new ServerPlayer(server, world, PLAYER, new ItemInWorldManager(world));
        player.setPosition(X + 0.5, Y, Z - 1.5);
        var client = new MemoryConnection(server.getLogAgent(), null);
        var serverConnection = new MemoryConnection(server.getLogAgent(), null);
        serverConnection.pairWith(client);
        new NetServerHandler(server, serverConnection, player);
        var container = new ContainerSubmitStation(player, station);
        container.windowId = WINDOW_ID;
        player.openContainer = container;
        assertTrue(container.canInteractWith(player), "the player owns and can use the live station");
        container.addCraftingToCrafters(player);
        client.clearReceivedPackets();

        for (int wave = 1; wave <= 2; wave++) {
            player.inventory.setInventorySlotContents(0, new ItemStack(Item.diamond, SUPPLY));
            var replies = submitClicks(client, serverConnection, (wave - 1) * CALLERS);
            int source = diamonds(player.inventory.getItemStack());
            for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
                source += diamonds(player.inventory.getStackInSlot(slot));
            }
            int beforeTick = diamonds(station.getStackInSlot(SLOT_INPUT));
            world.setTotalWorldTime(wave * 10L, false);
            station.updateEntity();
            int input = diamonds(station.getStackInSlot(SLOT_INPUT));
            int output = diamonds(station.getStackInSlot(SLOT_OUTPUT));
            int counted = task.getUsersProgress(owner)[0];
            long accepted = replies.stream().filter(reply -> reply.accepted).count();
            long rejected = replies.stream().filter(reply -> !reply.accepted).count();
            System.out.printf("station wave=%d accepted=%d rejected=%d source=%d inserted=%d input=%d output=%d progress=%d%n",
                wave, accepted, rejected, source, beforeTick, input, output, counted);

            assertEquals(1, accepted, "only one click can transfer the available stack");
            assertEquals(CALLERS - 1, rejected, "every other click receives an explicit negative transaction reply");
            assertEquals(0, source);
            assertEquals(SUPPLY, beforeTick);
            assertEquals(0, output);
            assertEquals(Math.min(REQUIRED, wave * SUPPLY), counted);
            assertEquals(wave * SUPPLY - source - input - output, counted, "all debited diamonds are credited exactly once");
        }

        world.setTotalWorldTime(30, false);
        station.updateEntity();
        progress.onWorldSave();
        verifyReload(world, storage, owner);
    }

    private static WorldServer openWorld(Path root) throws Exception {
        Class.forName("net.minecraft.Block");
        StandardTaskFactories.register();
        var server = new DedicatedServer(root.toFile());
        var log = server.getLogAgent();
        Minecraft.MITE_log = log;
        var propertyField = DedicatedServer.class.getDeclaredField("settings");
        propertyField.setAccessible(true);
        propertyField.set(server, new PropertyManager(root.resolve("server.properties").toFile(), log, null));
        server.setConfigurationManager(new DedicatedPlayerList(server));

        var save = new AnvilSaveHandler(root.toFile(), "world", true);
        var settings = new WorldSettings(10, EnumGameType.SURVIVAL, false, false, WorldType.FLAT, false);
        var info = new WorldInfo(settings, "world");
        info.setServerInitialized(true);
        info.setWorldCreationTime(System.currentTimeMillis());
        info.setSpawnPosition(X, Y, Z);
        info.setNanotime(info.calcChecksum());
        save.saveWorldInfoWithPlayer(info, null);
        var world = new WorldServer(server, save, "world", 0, settings, new Profiler(), log);
        server.worldServers = new WorldServer[] {world};
        return world;
    }

    private static TileSubmitStation placeStation(WorldServer world) throws ReflectiveOperationException {
        // Install the same mapping FML normally registers at startup before writing the real Anvil chunk.
        var addMapping = TileEntity.class.getDeclaredMethod("addMapping", Class.class, String.class);
        addMapping.setAccessible(true);
        addMapping.invoke(null, TileSubmitStation.class, TileSubmitStation.ID);
        // The untransformed test JAR uses the original 256-entry block tables.
        int blockId = IntStream.range(1, 256).filter(id -> Block.blocksList[id] == null).findFirst().orElseThrow();
        var block = new BlockSubmitStation(blockId);
        assertTrue(world.setBlock(X, Y, Z, block.blockID, 0, 3), "place the submit station");
        var station = (TileSubmitStation) world.getBlockTileEntity(X, Y, Z);
        assertNotNull(station);
        return station;
    }

    private static List<Packet106Transaction> submitClicks(MemoryConnection client, MemoryConnection server, int firstAction)
        throws Exception {
        var pending = ConcurrentEvidenceRequests.arriveTogether(CALLERS, caller -> {
            short action = (short) (firstAction + caller + 1);
            var predicted = new ItemStack(Item.diamond, SUPPLY);
            return new Packet102WindowClick(WINDOW_ID, HOTBAR_SLOT, 0, 1, predicted, action);
        });
        var replies = new ArrayList<Packet106Transaction>(CALLERS);
        for (var click : pending) {
            client.addToSendQueue(click);
            server.processReadPackets();
            var reply = transactionReply(client, click.action);
            replies.add(reply);
            if (!reply.accepted) {
                // Vanilla keeps the window locked until it receives the client's confirmation of a rejection.
                client.addToSendQueue(new Packet106Transaction(WINDOW_ID, reply.shortWindowId, true));
                server.processReadPackets();
            }
        }
        return replies;
    }

    private static void verifyReload(WorldServer world, WorldStorage storage, UUID owner) throws Exception {
        var save = (AnvilSaveHandler) world.getSaveHandler();
        var chunkLoader = save.getChunkLoader(world.provider);
        chunkLoader.saveChunk(world, world.getChunkFromBlockCoords(X, Z));
        save.flush();
        var chunk = save.getChunkLoader(world.provider).loadChunk(world, 0, 0);
        assertNotNull(chunk, "the station chunk reopened from disk");
        var restored = (TileSubmitStation) chunk.getChunkBlockTileEntity(X, Y, Z);
        assertNotNull(restored, "the saved tile was restored");
        var savedQuests = new QuestDatabase();
        var savedDefinitions = new QuestDatabaseLifecycle(storage, savedQuests, new QuestLineDatabase(), "concurrency-evidence");
        assertEquals(Outcome.LOADED, savedDefinitions.onServerStarted());
        var loaded = new QuestProgressLifecycle(storage, savedQuests).onServerStarted();
        assertEquals(LoadStatus.LOADED, loaded.status(), loaded.issues()::toString);
        assertEquals(List.of(owner), loaded.loadedPlayers());
        var savedTask = (TaskRetrieval) savedQuests.get(QUEST).getTasks().getValue(0);
        int savedInput = diamonds(restored.getStackInSlot(SLOT_INPUT));
        int savedOutput = diamonds(restored.getStackInSlot(SLOT_OUTPUT));
        int savedProgress = savedTask.getUsersProgress(owner)[0];
        System.out.printf("station reopened input=%d output=%d progress=%d%n", savedInput, savedOutput, savedProgress);
        assertEquals(2 * SUPPLY - REQUIRED, savedInput);
        assertEquals(0, savedOutput);
        assertEquals(2 * SUPPLY - savedInput - savedOutput, savedProgress);
        assertTrue(savedTask.isComplete(owner));
        assertFalse(restored.isSetup());
    }

    private static Packet106Transaction transactionReply(MemoryConnection client, short action) throws Exception {
        // Inspect the actual vanilla replies queued for a client without launching a GUI.
        var queue = MemoryConnection.class.getDeclaredField("readPacketCache");
        queue.setAccessible(true);
        var packets = (List<?>) queue.get(client);
        Packet106Transaction reply = null;
        int snapshots = 0;
        for (var packet : packets) {
            if (packet instanceof Packet106Transaction response) {
                assertEquals(WINDOW_ID, response.windowId);
                assertEquals(action, response.shortWindowId);
                assertNull(reply, "duplicate reply for action " + action);
                reply = response;
            } else if (packet instanceof Packet104WindowItems snapshot && snapshot.windowId == WINDOW_ID) {
                assertEquals(SUPPLY, diamonds(snapshot.itemStack[SLOT_INPUT]));
                assertEquals(0, diamonds(snapshot.itemStack[SLOT_OUTPUT]));
                for (int slot = SLOT_COUNT; slot < snapshot.itemStack.length; slot++) {
                    assertEquals(0, diamonds(snapshot.itemStack[slot]), "a transfer must not duplicate diamonds in player slots");
                }
                snapshots++;
            }
        }
        assertNotNull(reply, "missing transaction reply for action " + action);
        assertEquals(1, snapshots, "authoritative inventory after action " + action);
        client.clearReceivedPackets();
        return reply;
    }

    private static int diamonds(ItemStack stack) {
        if (stack == null) return 0;
        assertSame(Item.diamond, stack.getItem());
        assertTrue(stack.stackSize > 0, "a nonempty slot must have a positive count: " + stack.stackSize);
        return stack.stackSize;
    }
}
