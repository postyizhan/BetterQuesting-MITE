package com.github.postyizhan.betterquesting.network.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.standard.loot.MiteVanillaLootTables;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LootClaimTransportPacketsTest {
    @Test
    void s2cFrameRoundTripsWithinEnvelopeLimit() {
        ItemTypeSpec iron = new ItemTypeSpec();
        iron.itemId = "minecraft:iron_ingot";
        iron.meta = 0;
        iron.amount = 3;
        LootClaimFrame frame = LootClaimFrame.of("Common Loot", List.of(iron));

        var vanilla = LootClaimTransportPackets.s2c(frame).toVanilla();
        assertEquals(LootClaimTransportPackets.CHANNEL.toString(), vanilla.channel);
        assertTrue(vanilla.data.length <= PacketLimits.MAX_ENVELOPE_BYTES);

        LootClaimFrame decoded = LootClaimTransportPackets.decode(vanilla.data).orElseThrow();
        assertEquals("Common Loot", decoded.title());
        assertEquals(1, decoded.rewards().size());
        assertEquals("minecraft:iron_ingot", decoded.rewards().get(0).itemId);
        assertEquals(3, decoded.rewards().get(0).amount);
    }

    @Test
    void rejectsNullMalformedAndOversizedPayloads() {
        assertFalse(LootClaimTransportPackets.decode(null).isPresent());
        assertFalse(LootClaimTransportPackets.decode(new byte[0]).isPresent());
        assertFalse(LootClaimTransportPackets.decode(new byte[] { 1, 2, 3 }).isPresent());
        assertFalse(LootClaimTransportPackets.decode(new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1]).isPresent());
        // 32767 bytes specifically must be rejected (max usable envelope is 32766).
        assertFalse(LootClaimTransportPackets.decode(new byte[32767]).isPresent());
    }

    @Test
    void vanillaLootTablesRollDeterministicallyWithinBounds() {
        List<ItemTypeSpec> first = MiteVanillaLootTables.roll("dungeonChest", 5, new Random(42L));
        List<ItemTypeSpec> second = MiteVanillaLootTables.roll("dungeonChest", 5, new Random(42L));
        assertEquals(5, first.size());
        for (int i = 0; i < 5; i++) {
            assertEquals(first.get(i).itemId, second.get(i).itemId);
            assertEquals(first.get(i).amount, second.get(i).amount);
            assertTrue(first.get(i).amount >= 1);
        }
        assertTrue(MiteVanillaLootTables.roll("unknown_table", 3, new Random(7L)).size() == 3);
        assertTrue(MiteVanillaLootTables.roll("bonusChest", 0, new Random(7L)).isEmpty());
    }
}
