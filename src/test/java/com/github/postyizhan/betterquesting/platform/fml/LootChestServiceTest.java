package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.Block;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LootChestServiceTest {
    @TempDir Path world;
    private final UUID chest = UUID.randomUUID();
    private final UUID player = UUID.randomUUID();

    @BeforeAll
    static void initializeGameItems() {
        assertNotNull(Block.stone);
    }

    @Test
    void reopensTheOriginalRollWithoutDrawingAgain() {
        LootRegistry groups = groupsWith(reward("mite:260", 2));
        LootChestService service = service(groups);
        assertEquals(2, service.open(chest, player, new Random(), stack -> {}).stacks().get(0).stackSize);

        LootChestService restarted = service(groupsWith(reward("mite:260", 5)));
        List<ItemStack> payout = new ArrayList<>();
        LootChestService.Display display = restarted.open(chest, UUID.randomUUID(), noRoll(), payout::add);
        assertEquals(2, display.stacks().get(0).stackSize);
        assertEquals(2, payout.get(0).stackSize);
    }

    @Test
    void recordsEachClaimBeforePayingAndRejectsDuplicatesAcrossReloads() throws IOException {
        List<ItemStack> payout = new ArrayList<>();
        LootRegistry groups = groupsWith(reward("mite:260", 2));
        service(groups).open(chest, player, new Random(), stack -> {
            assertTrue(Files.isRegularFile(record()));
            assertTrue(assertDoesNotThrow(() -> Files.readString(record())).contains(player.toString()));
            payout.add(stack);
        });
        service(groups).open(chest, player, noRoll(), payout::add);
        assertEquals(1, payout.size());
        service(groups).open(UUID.randomUUID(), player, new Random(), payout::add);
        assertEquals(2, payout.size());
    }

    @Test
    void displayStripsRewardNbtButTheServerPayoutRetainsIt() {
        ItemTypeSpec apple = reward("mite:260", 2);
        apple.tags.setString("QuestToken", "server-configured");
        List<ItemStack> payout = new ArrayList<>();

        LootChestService.Display display = service(groupsWith(apple))
            .open(chest, player, new Random(), payout::add);

        assertEquals(1, payout.size());
        assertEquals("server-configured", payout.get(0).getTagCompound().getString("QuestToken"));
        assertEquals(260, display.stacks().get(0).itemID);
        assertNull(display.stacks().get(0).getTagCompound());
    }

    @Test
    void aMissingGroupPersistsAnEmptyRoll() {
        LootChestService.Display first = service(new LootRegistry())
            .open(chest, player, new Random(), stack -> fail("missing group paid"));
        assertTrue(first.stacks().isEmpty());
        assertTrue(Files.isRegularFile(record()));

        LootChestService.Display again = service(groupsWith(reward("mite:260", 2)))
            .open(chest, player, noRoll(), stack -> fail("empty roll was rerolled"));
        assertTrue(again.stacks().isEmpty());
    }

    @Test
    void anInvalidRewardEmptiesTheWholeChestBeforeAnyPayout() {
        LootChestService.Display display = service(groupsWith(
            reward("mite:260", 2), reward("missing:item", 1)))
            .open(chest, player, new Random(), stack -> fail("partially paid invalid group"));
        assertTrue(display.stacks().isEmpty());
        assertTrue(Files.isRegularFile(record()));
    }

    @Test
    void aFailedCommitLeavesThePlayerUnpaidAndCanBeRetried() throws IOException {
        Path blocker = Files.createDirectories(record().resolveSibling(record().getFileName() + ".tmp"))
            .resolve("keep");
        Files.writeString(blocker, "blocked");
        LootChestService service = service(groupsWith(reward("mite:260", 2)));
        assertTrue(service.open(chest, player, new Random(), stack -> fail("paid without commit"))
            .stacks().isEmpty());
        assertFalse(Files.exists(record()));

        Files.delete(blocker);
        Files.delete(blocker.getParent());
        List<ItemStack> payout = new ArrayList<>();
        assertFalse(service.open(chest, player, new Random(), payout::add).stacks().isEmpty());
        assertEquals(1, payout.size());
    }

    @Test
    void malformedClaimHistoryCannotTriggerAPayoutOrOverwrite() throws IOException {
        Path record = record();
        Files.createDirectories(record.getParent());
        String corrupt = """
            {"title:8":"old","rewards:9":{},"claimed:8":"corrupted"}
            """;
        Files.writeString(record, corrupt);
        assertTrue(service(groupsWith(reward("mite:260", 2)))
            .open(chest, player, noRoll(), stack -> fail("paid despite corrupt history"))
            .stacks().isEmpty());
        assertEquals(corrupt, Files.readString(record));
    }

    @Test
    void aPayoutFailureKeepsTheReservation() {
        LootChestService service = service(groupsWith(reward("mite:260", 2)));
        LootChestService.Display display = service.open(chest, player, new Random(), stack -> {
            throw new IllegalStateException("inventory unavailable");
        });
        assertFalse(display.stacks().isEmpty());
        service.open(chest, player, noRoll(), stack -> fail("retried a reserved payout"));
    }

    private LootChestService service(LootRegistry groups) {
        return new LootChestService(new DirectoryWorldStorage(world), groups);
    }

    private static LootRegistry groupsWith(ItemTypeSpec... rewards) {
        LootRegistry groups = new LootRegistry();
        LootEntry entry = new LootEntry();
        entry.items.addAll(List.of(rewards));
        groups.createNew(0).add(0, entry);
        return groups;
    }

    private static ItemTypeSpec reward(String itemId, int amount) {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("id", itemId);
        nbt.setInteger("Count", amount);
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.readFromNBT(nbt);
        return spec;
    }

    private Path record() {
        return world.resolve("LootChests").resolve(chest + ".json");
    }

    private static Random noRoll() {
        return new Random() {
            @Override
            public float nextFloat() {
                return fail("opened a saved chest and drew again");
            }
        };
    }
}
