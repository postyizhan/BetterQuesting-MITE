package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.platform.fml.ObservationStationScan.Status.CONTENTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.Packet3Chat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ObservationStationDisplayTest {
    @BeforeAll
    static void loadVanillaRegistry() throws ClassNotFoundException {
        Class.forName("net.minecraft.Block");
    }

    @Test
    void nativePacketCarriesAggregatedValuesAndSkippedFaceCounts() throws IOException {
        ItemStack first = namedStack("§cObserved\nGem", 2);
        ItemStack second = namedStack("ObservedGem", 5);
        var report = new ObservationStationScan.Result(CONTENTS, List.of(first, second), 1, 2, 1);
        var frame = ObservationStationDisplay.frame(report);
        first.stackSize = 99;

        String payload = roundTrip(frame);

        assertTrue(payload.contains("7 × ObservedGem"));
        assertFalse(payload.contains("99 ×"));
        assertFalse(payload.contains("§c"));
        assertTrue(payload.contains("betterquesting.observation_station.out_of_bounds"));
        assertTrue(payload.contains("betterquesting.observation_station.unloaded"));
        assertTrue(payload.contains("betterquesting.observation_station.slot_limit"));
    }

    @Test
    void oversizedDisplayListsKeepOneValidFrameAndReportOmittedRows() throws IOException {
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            stacks.add(namedStack("Gem-" + i + "/" + "<".repeat(400), Integer.MAX_VALUE));
        }
        stacks.add(namedStack("Gem-0/" + "<".repeat(400), Integer.MAX_VALUE));
        var frame = ObservationStationDisplay.frame(new ObservationStationScan.Result(CONTENTS, stacks, 0, 0, 0));

        String payload = roundTrip(frame);

        assertTrue(payload.contains("4294967294 × Gem-0/"));
        assertTrue(payload.contains("Gem-23/"));
        assertFalse(payload.contains("Gem-24/"));
        assertTrue(payload.contains("betterquesting.observation_station.more"));
        assertTrue(payload.contains("\"76\""));
    }

    private static ItemStack namedStack(String name, int count) {
        var stack = new ItemStack(Item.diamond, 1);
        stack.stackSize = count;
        var root = new NBTTagCompound();
        var display = new NBTTagCompound();
        display.setString("Name", name);
        root.setTag("display", display);
        stack.setTagCompound(root);
        return stack;
    }

    private static String roundTrip(ChatMessageComponent frame) throws IOException {
        var wire = new ByteArrayOutputStream();
        new Packet3Chat(frame).writePacketData(new DataOutputStream(wire));
        var received = new Packet3Chat();
        received.readPacketData(new DataInputStream(new ByteArrayInputStream(wire.toByteArray())));
        assertEquals(frame.toJson(), received.message);
        assertEquals(frame.toJson(), ChatMessageComponent.createFromJson(received.message).toJson());
        return received.message;
    }
}
