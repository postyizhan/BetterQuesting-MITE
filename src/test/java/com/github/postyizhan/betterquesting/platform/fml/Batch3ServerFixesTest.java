package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.EditQuests;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncResponder;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Changes;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Batch3ServerFixesTest {
    @TempDir
    Path tempDir;

    private boolean savedPartyEnable = Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE));

    @AfterEach
    void tearDown() {
        QuestSettings.INSTANCE.setProperty(NativeProps.PARTY_ENABLE, savedPartyEnable);
        QuestSyncServerWiring.resetLimits();
    }

    @Test
    void checkboxClickSharesWithEligibleTeammateAndRespectsPrerequisites() {
        QuestSettings.INSTANCE.setProperty(NativeProps.PARTY_ENABLE, true);
        UUID alice = new UUID(1, 1);
        UUID bob = new UUID(1, 2);
        UUID carol = new UUID(1, 3);
        UUID prereqId = new UUID(2, 1);
        UUID questId = new UUID(2, 2);

        PartyManager parties = new PartyManager();
        var party = parties.createNew(0);
        party.setStatus(alice, EnumPartyStatus.OWNER);
        party.setStatus(bob, EnumPartyStatus.MEMBER);
        party.setStatus(carol, EnumPartyStatus.MEMBER);

        QuestDatabase quests = new QuestDatabase();
        QuestInstance prereq = (QuestInstance) quests.createNew(prereqId);
        prereq.setComplete(alice, 1L);
        prereq.setComplete(bob, 1L);

        QuestInstance quest = (QuestInstance) quests.createNew(questId);
        quest.setRequirements(List.of(prereqId));
        TaskCheckbox task = new TaskCheckbox();
        quest.getTasks().add(0, task);

        Set<UUID> dirty = new HashSet<>();
        List<Changes> synced = new ArrayList<>();
        QuestEventBridge bridge = new QuestEventBridge(
            quests,
            parties,
            new DirtyPlayerSink() {
                @Override
                public void markDirty(UUID player) {
                    if (player != null) dirty.add(player);
                }

                @Override
                public void markDirty(Collection<UUID> players) {
                    dirty.addAll(players);
                }
            },
            synced::add,
            () -> 100L
        );

        // Alice clicks the checkbox (already marked complete on Alice before onCheckboxClicked).
        task.setComplete(alice);
        bridge.onCheckboxClicked(alice, questId, 0, false);

        assertTrue(task.isComplete(alice));
        assertTrue(quest.isComplete(alice));
        assertTrue(task.isComplete(bob));
        assertTrue(quest.isComplete(bob));
        assertFalse(task.isComplete(carol));
        assertFalse(quest.isComplete(carol));
        assertTrue(dirty.contains(alice));
        assertTrue(dirty.contains(bob));
        assertFalse(dirty.contains(carol));
        assertEquals(1, synced.size());
        assertTrue(synced.get(0).players().containsKey(alice));
        assertTrue(synced.get(0).players().containsKey(bob));
        assertFalse(synced.get(0).players().containsKey(carol));

        // Reset Carol and enable LOCKED_PROGRESS: task completes and syncs, quest stays incomplete.
        task.resetUser(bob);
        quest.resetUser(bob, true);
        quest.setProperty(NativeProps.LOCKED_PROGRESS, true);
        synced.clear();
        bridge.onCheckboxClicked(alice, questId, 0, false);
        assertTrue(task.isComplete(carol));
        assertFalse(quest.isComplete(carol));
        assertTrue(synced.get(0).players().containsKey(carol));

        // With ignoreLock=true (edit mode), a locked teammate completes both task and quest.
        task.resetUser(carol);
        quest.resetUser(carol, true);
        quest.setProperty(NativeProps.LOCKED_PROGRESS, false);
        bridge.onCheckboxClicked(alice, questId, 0, true);
        assertTrue(task.isComplete(carol));
        assertTrue(quest.isComplete(carol));
    }

    @Test
    void syncTargetsForClaimIncludesRewardQuestCompletionTargets() {
        UUID claimed = new UUID(10, 1);
        UUID target1 = new UUID(10, 2);
        UUID target2 = new UUID(10, 3);
        QuestDatabase quests = new QuestDatabase();
        QuestInstance quest = (QuestInstance) quests.createNew(claimed);
        RewardQuestCompletion r1 = new RewardQuestCompletion();
        r1.questNum = target1;
        RewardQuestCompletion r2 = new RewardQuestCompletion();
        r2.questNum = null;
        RewardQuestCompletion r3 = new RewardQuestCompletion();
        r3.questNum = target2;
        quest.getRewards().add(0, r1);
        quest.getRewards().add(1, r2);
        quest.getRewards().add(2, new RewardXP());
        quest.getRewards().add(3, r3);

        assertEquals(Set.of(claimed, target1, target2),
            RewardClaimServerWiring.syncTargetsForClaim(quests, claimed));
        assertEquals(Set.of(claimed), RewardClaimServerWiring.syncTargetsForClaim(null, claimed));
        assertEquals(Set.of(), RewardClaimServerWiring.syncTargetsForClaim(quests, null));
    }

    @Test
    void questSyncClientRequestChecksTokenAndThrottlesPerPlayer() {
        QuestSyncServerWiring.resetLimits();
        QuestDatabase serverDb = new QuestDatabase();
        UUID qId = new UUID(20, 1);
        UUID viewer = new UUID(20, 2);
        serverDb.createNew(qId);
        List<Packet> sent = new ArrayList<>();
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(
            new QuestSyncResponder(
                new QuestDatabaseQuestSyncSource(serverDb, r -> viewer),
                (r, p) -> sent.add(p)),
            owner -> true
        );
        Object server = new Object();
        Object player = new Object();
        QuestSyncRequest req = new QuestSyncRequest(true, false, List.of());

        // Missing connection token is rejected without consuming throttle budget.
        assertEquals(0, QuestSyncServerWiring.receiveClientRequest(wiring, server, player, req, "alice", false, 1L));
        assertTrue(sent.isEmpty());

        // First 4 requests within 1 second succeed; 5th is throttled.
        for (int i = 0; i < 4; i++) {
            assertEquals(1, QuestSyncServerWiring.receiveClientRequest(wiring, server, player, req, "alice", true, 100L + i));
        }
        assertEquals(0, QuestSyncServerWiring.receiveClientRequest(wiring, server, player, req, "alice", true, 200L));
        assertEquals(4, sent.size());

        // Another player still has independent quota.
        assertEquals(1, QuestSyncServerWiring.receiveClientRequest(wiring, server, player, req, "bob", true, 200L));

        // resetLimits restores quota.
        QuestSyncServerWiring.resetLimits();
        assertEquals(1, QuestSyncServerWiring.receiveClientRequest(wiring, server, player, req, "alice", true, 200L));
    }

    @Test
    void editorQuestStagingRejectsOversizedEditAndCreateBeforeMutatingLiveDatabase() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        UUID q1 = new UUID(30, 1);
        UUID q2 = new UUID(30, 2);
        UUID player = new UUID(30, 3);
        QuestInstance live = (QuestInstance) quests.createNew(q1);
        live.setProperty(NativeProps.NAME, "SafeName");
        live.setComplete(player, 42L);

        String oversized = "x".repeat(40_000);
        QuestInstance bad = new QuestInstance();
        bad.readFromNBT(live.writeToNBT(new NBTTagCompound()));
        bad.setProperty(NativeProps.DESC, oversized);
        NBTTagCompound badCfg = bad.writeToNBT(new NBTTagCompound());

        var editOut = EditorQuestServerWiring.applyRequest(
            null, null, player, new EditQuests(Map.of(q1, badCfg)), quests, lines, 100L);
        assertTrue(editOut.touchedIds().isEmpty());
        assertEquals("SafeName", quests.get(q1).getProperty(NativeProps.NAME));
        assertTrue(quests.get(q1).isComplete(player));

        var createOut = EditorQuestServerWiring.applyRequest(
            null, null, player, new CreateQuests(List.of(new CreateEntry(q2, badCfg))), quests, lines, 100L);
        assertTrue(createOut.touchedIds().isEmpty());
        assertEquals(1, quests.size());
        assertFalse(quests.containsKey(q2));
    }

    @Test
    void lootAndDefaultsLoadRejectCorruptOversizedAndSymlinkFilesSafely() throws IOException {
        LootRegistry liveLoot = new LootRegistry();
        LootGroup existing = liveLoot.createNew(7);
        existing.name = "Existing";
        existing.weight = 5;

        Path corrupt = tempDir.resolve("corrupt.json");
        Files.writeString(corrupt, "{ \"groups:8\": \"not-a-list\" }");
        assertThrows(IOException.class, () -> BqsLootCommand.loadDefaultLoot(corrupt, liveLoot));
        assertEquals(1, liveLoot.size());
        assertEquals("Existing", liveLoot.getValue(7).name);

        Path malformedJson = tempDir.resolve("bad.json");
        Files.writeString(malformedJson, "{ broken json");
        assertThrows(RuntimeException.class, () -> BqsLootCommand.loadDefaultLoot(malformedJson, liveLoot));
        assertEquals(1, liveLoot.size());
        assertEquals("Existing", liveLoot.getValue(7).name);

        Path hugeLoot = tempDir.resolve("huge_loot.json");
        try (RandomAccessFile raf = new RandomAccessFile(hugeLoot.toFile(), "rw")) {
            raf.setLength(BqsLootCommand.MAX_FILE_BYTES + 1L);
        }
        assertThrows(IOException.class, () -> BqsLootCommand.loadDefaultLoot(hugeLoot, liveLoot));
        assertEquals(1, liveLoot.size());

        Path hugeDefaults = tempDir.resolve(QuestDefaultsIo.DEFAULT_FILE);
        try (RandomAccessFile raf = new RandomAccessFile(hugeDefaults.toFile(), "rw")) {
            raf.setLength(QuestDefaultsIo.MAX_FILE_BYTES + 1L);
        }
        assertThrows(IOException.class, () -> QuestDefaultsIo.load(
            tempDir, null, new QuestDatabase(), new QuestLineDatabase(), new QuestSettings()));

        Path real = tempDir.resolve("real.json");
        Files.writeString(real, "{}");
        Path linkLoot = tempDir.resolve("link_loot.json");
        try {
            Files.createSymbolicLink(linkLoot, real);
            assertThrows(IOException.class, () -> BqsLootCommand.loadDefaultLoot(linkLoot, liveLoot));
            Path linkDefaults = tempDir.resolve("saved_quests").resolve("link_defaults.json");
            Files.createDirectories(linkDefaults.getParent());
            Files.createSymbolicLink(linkDefaults, real);
            assertThrows(IOException.class, () -> QuestDefaultsIo.load(
                tempDir, "link_defaults", new QuestDatabase(), new QuestLineDatabase(), new QuestSettings()));
        } catch (UnsupportedOperationException | FileSystemException ignored) {
            // Unprivileged Windows environments may forbid symlink creation; Files.isSymbolicLink check is still exercised when allowed.
        }
    }

    @Test
    void extraLifeSerialGuardHandlesWrongTagTypeAndMalformedUuid() {
        NBTTagCompound wrongType = new NBTTagCompound();
        wrongType.setInteger("betterquesting:heartSerial", 12345);
        UUID replaced1 = MiteExtraLifeItem.readOrAssignSerial(wrongType);
        assertNotNull(replaced1);
        assertEquals(replaced1, UUID.fromString(wrongType.getString("betterquesting:heartSerial")));

        NBTTagCompound badUuid = new NBTTagCompound();
        badUuid.setString("betterquesting:heartSerial", "not-a-valid-uuid");
        UUID replaced2 = MiteExtraLifeItem.readOrAssignSerial(badUuid);
        assertNotNull(replaced2);
        assertEquals(replaced2, UUID.fromString(badUuid.getString("betterquesting:heartSerial")));
        assertNotEquals(replaced1, replaced2);

        UUID existing = new UUID(99L, 123L);
        NBTTagCompound valid = new NBTTagCompound();
        valid.setString("betterquesting:heartSerial", existing.toString());
        assertEquals(existing, MiteExtraLifeItem.readOrAssignSerial(valid));
    }
}
