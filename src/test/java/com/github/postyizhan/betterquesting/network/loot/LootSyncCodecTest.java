package com.github.postyizhan.betterquesting.network.loot;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class LootSyncCodecTest {
    @Test
    void projectsOnlyGroupIdNameAndNumberOfEntries() {
        LootRegistry registry = new LootRegistry();
        LootGroup group = group("果园 🍎");
        LootEntry rewards = new LootEntry();
        rewards.items.add(new ItemTypeSpec());
        rewards.items.add(new ItemTypeSpec());
        group.add(9, rewards);
        group.add(23, new LootEntry());
        registry.add(81, group(""));
        registry.add(7, group);

        byte[] summary = LootSyncCodec.encode(registry);
        assertEquals(4 + 2 * 12 + 2 * group.name.length(), summary.length);
        var groups = LootSyncCodec.decode(summary).orElseThrow();
        assertEquals(List.of(new Group(7, "果园 🍎", 2), new Group(81, "", 0)), groups);
        assertThrows(UnsupportedOperationException.class, groups::clear);

        group.weight = 50;
        rewards.weight = 300;
        rewards.items.clear();
        assertArrayEquals(summary, LootSyncCodec.encode(registry));
    }

    @Test
    void emptyLoadedRegistryHasAValidEmptySnapshot() {
        assertEquals(List.of(), LootSyncCodec.decode(LootSyncCodec.encode(new LootRegistry())).orElseThrow());
    }

    @Test
    void preservesLongNamesAndAllCodeUnitsAcrossTheTransfer() {
        LootRegistry registry = new LootRegistry();
        String name = "组\0🍎".repeat(17_000) + (char) 0xd800;
        registry.add(4160, group(name));
        assertEquals(List.of(new Group(4160, name, 0)),
            LootSyncCodec.decode(LootSyncCodec.encode(registry)).orElseThrow());
    }

    @Test
    void rejectsMalformedCountsTruncationAndTrailingBytes() {
        LootRegistry registry = new LootRegistry();
        registry.add(1, group("test"));
        byte[] valid = LootSyncCodec.encode(registry);

        assertTrue(LootSyncCodec.decode(null).isEmpty());
        assertTrue(LootSyncCodec.decode(Arrays.copyOf(valid, valid.length - 1)).isEmpty());
        assertTrue(LootSyncCodec.decode(Arrays.copyOf(valid, valid.length + 1)).isEmpty());
        assertTrue(LootSyncCodec.decode(Arrays.copyOf(valid, LootSyncCodec.MAX_SNAPSHOT_BYTES + 1)).isEmpty());
        assertTrue(LootSyncCodec.decode(ByteBuffer.allocate(4).putInt(Integer.MAX_VALUE).array()).isEmpty());
        for (int offset : new int[] {0, 4, 8, 12}) {
            byte[] invalid = valid.clone();
            ByteBuffer.wrap(invalid).putInt(offset, -1);
            assertTrue(LootSyncCodec.decode(invalid).isEmpty(), "negative integer at " + offset);
        }
    }

    @Test
    void rejectsDuplicateAndOutOfOrderIdsWithoutPublishingAPrefix() {
        byte[] duplicate = ByteBuffer.allocate(28)
            .putInt(2).putInt(5).putInt(0).putInt(0).putInt(5).putInt(0).putInt(0).array();
        assertTrue(LootSyncCodec.decode(duplicate).isEmpty());
        ByteBuffer.wrap(duplicate).putInt(16, 4);
        assertTrue(LootSyncCodec.decode(duplicate).isEmpty());
    }

    private static LootGroup group(String name) {
        LootGroup group = new LootGroup();
        group.name = name;
        return group;
    }
}
