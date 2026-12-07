package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.core.storage.StorageRecoveryAssertions.assertIsolated;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.commands.LivesCommand;
import com.github.postyizhan.betterquesting.questing.lives.ExtraLifeRules.Action;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.LifeDatabase.ZeroLifeAction;
import com.github.postyizhan.betterquesting.storage.LifeDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.EnumSignal;
import net.minecraft.Packet0KeepAlive;
import net.minecraft.Packet10Flying;
import net.minecraft.Packet205ClientCommand;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.Packet3Chat;
import net.minecraft.Packet81RightClick;
import net.minecraft.Packet85SimpleSignal;
import net.minecraft.WrongUsageException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class HardcoreLifeWiringTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID HEART = UUID.fromString("00000000-0000-0000-0000-000000000103");
    private static final LivesAdminCommand.Target ALICE_TARGET = new LivesAdminCommand.Target(ALICE, "Alice");
    private static final LivesAdminCommand.Target BOB_TARGET = new LivesAdminCommand.Target(BOB, "Bob");
    private static final Map<String, LivesAdminCommand.Target> TARGETS = Map.of("Alice", ALICE_TARGET, "Bob", BOB_TARGET);

    @TempDir Path dir;

    @AfterEach
    void restoreSettings() {
        QuestSettings.INSTANCE.reset();
    }

    @Test
    void deathIsStoredBeforeItIsPublishedAndBeforeWorldSave() throws IOException {
        var visible = new LifeDatabase();
        var disk = new DirectoryWorldStorage(dir);
        WorldStorage checking = (WorldStorage) Proxy.newProxyInstance(WorldStorage.class.getClassLoader(),
            new Class<?>[] {WorldStorage.class}, (proxy, method, args) -> {
                if (method.getName().equals("writeAtomically")) assertEquals(3, visible.peekLives(ALICE));
                try {
                    return method.invoke(disk, args);
                } catch (InvocationTargetException exception) {
                    throw exception.getCause();
                }
            });
        var lifecycle = new LifeDatabaseLifecycle(checking, visible, "test");
        lifecycle.onServerStarted();

        assertEquals(2, lifecycle.recordDeath(ALICE));
        assertEquals(2, visible.peekLives(ALICE));
        assertEquals(2, restart().lives().peekLives(ALICE));
    }

    @Test
    void deathWriteFailureKeepsPreviousCountAndAllowsOneRetry() throws IOException {
        var lifecycle = restart();
        lifecycle.commit(next -> {
            next.setLives(ALICE, 2);
            return null;
        });
        Path trap = blockWrite();
        assertThrows(IOException.class, () -> lifecycle.recordDeath(ALICE));
        assertEquals(2, lifecycle.lives().peekLives(ALICE));
        assertEquals(2, restart().lives().peekLives(ALICE));

        unblockWrite(trap);
        assertEquals(1, lifecycle.recordDeath(ALICE));
        assertEquals(1, restart().lives().peekLives(ALICE));
    }

    @Test
    void zeroLifeRestrictionIsSelectedByEachSavedPolicy() throws IOException {
        for (ZeroLifeAction action : ZeroLifeAction.values()) {
            Files.writeString(dir.resolve(LifeDatabasePersistence.PATH), """
                {"format:8":"3.1.0","mitePortFormat:8":"1","lifeDatabase:10":{
                  "zeroLifeAction:8":"%s",
                  "playerLives:9":{"0:10":{"uuid:8":"%s","lives:3":1}}}}
                """.formatted(action.name(), ALICE));
            var lifecycle = restart();
            assertNull(MiteHardcoreLives.restriction(lifecycle.lives(), ALICE));
            assertEquals(0, lifecycle.recordDeath(ALICE));
            assertEquals(action, MiteHardcoreLives.restriction(restart().lives(), ALICE));
            assertNull(MiteHardcoreLives.restriction(lifecycle.lives(), BOB));
        }
    }

    @Test
    void storedMinIntegerLivesCannotBecomePositiveOnDeath() throws IOException {
        Files.writeString(dir.resolve(LifeDatabasePersistence.PATH), """
            {"format:8":"3.1.0","mitePortFormat:8":"1","lifeDatabase:10":{
              "playerLives:9":{"0:10":{"uuid:8":"%s","lives:3":-2147483648}}}}
            """.formatted(ALICE));
        var lifecycle = restart();
        assertEquals(0, lifecycle.recordDeath(ALICE));
        assertEquals(ZeroLifeAction.BLOCK_RESPAWN, MiteHardcoreLives.restriction(restart().lives(), ALICE));
    }

    @Test
    void observerPacketsKeepMovementAndBlockWorldInteractions() {
        assertTrue(MiteHardcoreLives.observerPacketAllowed(new Packet10Flying()));
        assertTrue(MiteHardcoreLives.observerPacketAllowed(new Packet0KeepAlive()));
        assertTrue(MiteHardcoreLives.observerPacketAllowed(new Packet205ClientCommand(1)));
        assertTrue(MiteHardcoreLives.observerPacketAllowed(new Packet85SimpleSignal(EnumSignal.respawn_screen)));
        assertFalse(MiteHardcoreLives.observerPacketAllowed(new Packet85SimpleSignal(EnumSignal.after_respawn)));
        assertFalse(MiteHardcoreLives.observerPacketAllowed(new Packet81RightClick()));
        assertFalse(MiteHardcoreLives.observerPacketAllowed(new Packet250CustomPayload()));
        assertFalse(MiteHardcoreLives.observerPacketAllowed(new Packet3Chat("/give Alice 1")));
    }

    @Test
    void successfulHeartCannotCountAgainAfterRestartOrTransfer() throws IOException {
        var lifecycle = restart();
        var used = lifecycle.redeemHeart(ALICE, HEART, 0, false);
        assertEquals(Action.ADDED, used.action());
        assertTrue(used.consumeItem());
        assertEquals(4, used.livesAfter());

        var restarted = restart();
        assertEquals(4, restarted.lives().peekLives(ALICE));
        assertEquals(Action.ALREADY_USED, restarted.redeemHeart(ALICE, HEART, 0, false).action());
        assertEquals(Action.ALREADY_USED, restarted.redeemHeart(BOB, HEART, 0, false).action());
        assertEquals(4, restarted.lives().peekLives(ALICE));
        assertEquals(3, restarted.lives().peekLives(BOB));
    }

    @Test
    void aFreshHeartAtTheCapIsConsumedWithoutAddingLife() throws IOException {
        QuestSettings.INSTANCE.setProperty(NativeProps.LIVES_MAX, 4);
        var lifecycle = restart();
        assertEquals(Action.ADDED, lifecycle.redeemHeart(ALICE, HEART, 0, false).action());
        UUID freshHeart = UUID.randomUUID();
        var full = lifecycle.redeemHeart(ALICE, freshHeart, 0, false);
        assertEquals(Action.FULL_LIVES, full.action());
        assertEquals(4, full.livesAfter());
        assertTrue(full.consumeItem());
        assertEquals(4, restart().lives().peekLives(ALICE));
        assertEquals(Action.ALREADY_USED, restart().redeemHeart(ALICE, freshHeart, 0, false).action());
    }

    @Test
    void creativeRetainsTheHeartButOneSerialAddsOnlyOneLife() throws IOException {
        var lifecycle = restart();
        var first = lifecycle.redeemHeart(ALICE, HEART, 0, true);
        assertEquals(Action.ADDED, first.action());
        assertFalse(first.consumeItem());
        assertEquals(Action.ALREADY_USED, lifecycle.redeemHeart(ALICE, HEART, 0, true).action());
        assertEquals(4, lifecycle.lives().peekLives(ALICE));
    }

    @Test
    void heartWriteFailureLeavesTheHeartRedeemable() throws IOException {
        var lifecycle = restart();
        Path trap = blockWrite();
        assertThrows(IOException.class, () -> lifecycle.redeemHeart(ALICE, HEART, 0, false));
        assertFalse(lifecycle.lives().hasRedeemedHeart(HEART));
        assertEquals(3, lifecycle.lives().peekLives(ALICE));
        unblockWrite(trap);
        assertEquals(Action.ADDED, lifecycle.redeemHeart(ALICE, HEART, 0, false).action());
    }

    @Test
    void adminQueryIsReadOnlyAndSetAndResetCommitImmediately() throws IOException {
        var lifecycle = restart();
        assertMessage("betterquesting.cmd.lives.get", run(lifecycle, "lives").message(), "Alice", 3);
        assertFalse(Files.exists(dir.resolve(LifeDatabasePersistence.PATH)));
        assertMessage("betterquesting.cmd.lives.set_player", run(lifecycle, "lives", "set", "50", "Bob").message(),
            "Bob", 10);
        assertMessage("betterquesting.cmd.lives.get", run(restart(), "lives", "get", "Bob").message(), "Bob", 10);
        assertMessage("betterquesting.cmd.lives.reset", run(lifecycle, "lives", "reset", "Bob").message(), "Bob", 3);
        assertEquals(3, restart().lives().peekLives(BOB));
    }

    @Test
    void untargetedSetUsesOnlinePlayersAndLargeAddsDoNotWrap() throws IOException {
        var lifecycle = restart();
        run(lifecycle, "lives", "set", "8", "Bob");
        run(lifecycle, "lives", "set", "5");
        assertEquals(5, lifecycle.lives().peekLives(ALICE));
        assertEquals(8, lifecycle.lives().peekLives(BOB));
        run(lifecycle, "lives", "add", "2147483647", "Alice");
        assertEquals(10, restart().lives().peekLives(ALICE));
        run(lifecycle, "lives", "add", "-2147483648", "Alice");
        assertEquals(0, restart().lives().peekLives(ALICE));
    }

    @Test
    void commandLimitsAreSavedInQuestSettingsAndDefaultReportsLocalizedValue() throws IOException {
        var lifecycle = restart();
        var storage = new DirectoryWorldStorage(dir);
        var settings = new QuestSettingsLifecycle(storage, QuestSettings.INSTANCE, "test");
        settings.onServerStarted();
        assertThrows(WrongUsageException.class, () -> LivesAdminCommand.execute(
            new String[] {"lives", "default", "2", "Bob"}, lifecycle, settings, ALICE_TARGET,
            List.of(ALICE_TARGET), TARGETS::get));
        var result = LivesAdminCommand.execute(new String[] {"lives", "default", "5"}, lifecycle,
            settings, ALICE_TARGET, List.of(ALICE_TARGET), TARGETS::get);
        assertMessage("betterquesting.cmd.lives.default", result.message(), 5);
        LivesAdminCommand.execute(new String[] {"lives", "max", "4"}, lifecycle, settings, ALICE_TARGET,
            List.of(ALICE_TARGET), TARGETS::get);
        var reloaded = new QuestSettings();
        new QuestSettingsLifecycle(storage, reloaded, "test").onServerStarted();
        assertEquals(4, reloaded.getProperty(NativeProps.LIVES_MAX));
        assertEquals(5, reloaded.getProperty(NativeProps.LIVES_DEF));
        assertEquals(4, lifecycle.lives().peekLives(ALICE));
    }

    @Test
    void corruptLifePolicyDisablesMutationsAndPreservesEvidence() throws IOException {
        Path file = dir.resolve(LifeDatabasePersistence.PATH);
        String text = """
            {"format:8":"3.1.0","mitePortFormat:8":"1",
             "lifeDatabase:10":{"zeroLifeAction:8":"TYPO","playerLives:9":{}}}
            """;
        Files.writeString(file, text);
        var lifecycle = new LifeDatabaseLifecycle(new DirectoryWorldStorage(dir), new LifeDatabase(), "test");
        assertEquals(JsonDocumentStore.Outcome.QUARANTINED, lifecycle.onServerStarted());
        assertThrows(IOException.class, () -> lifecycle.recordDeath(ALICE));
        assertIsolated(file, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private LivesAdminCommand.Result run(LifeDatabaseLifecycle lifecycle, String... args) throws IOException {
        return LivesAdminCommand.execute(args, lifecycle, null, ALICE_TARGET, List.of(ALICE_TARGET), TARGETS::get);
    }

    private LifeDatabaseLifecycle restart() throws IOException {
        var lifecycle = new LifeDatabaseLifecycle(new DirectoryWorldStorage(dir), new LifeDatabase(), "test");
        lifecycle.onServerStarted();
        return lifecycle;
    }

    private Path blockWrite() throws IOException {
        Path trap = Files.createDirectory(dir.resolve(LifeDatabasePersistence.PATH + ".tmp"));
        Files.writeString(trap.resolve("occupied"), "temporary file cannot replace this directory");
        return trap;
    }

    private static void unblockWrite(Path trap) throws IOException {
        Files.delete(trap.resolve("occupied"));
        Files.delete(trap);
    }

    private static void assertMessage(String key, LivesCommand.Message message, Object... arguments) {
        assertEquals(key, message.key());
        assertArrayEquals(arguments, message.args());
    }
}
