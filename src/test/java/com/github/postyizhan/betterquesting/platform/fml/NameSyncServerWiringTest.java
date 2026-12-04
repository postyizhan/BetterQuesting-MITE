package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.name.NameSyncEntry;
import com.github.postyizhan.betterquesting.network.name.NameSyncPayload;
import com.github.postyizhan.betterquesting.network.name.NameSyncRequest;
import com.github.postyizhan.betterquesting.network.name.NameSyncResponder;
import com.github.postyizhan.betterquesting.network.name.NameSyncSource;
import com.github.postyizhan.betterquesting.network.name.NameSyncTransportPackets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

/**
 * Unit coverage of the name sync server wiring. The payload source and the send means are injected,
 * so nothing here touches the production static instance or the RIC Network.
 */
class NameSyncServerWiringTest {
    private static final Object RECIPIENT = new Object();

    @Test
    void normalRequestSendsEveryProducedPacketThroughTheSender() {
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(twoEntrySource(), recordingSender(sentPackets)));
        NameSyncRequest request = NameSyncRequest.everything();

        int sent = wiring.receive(RECIPIENT, request);

        assertTrue(sent > 0);
        assertEquals(sent, sentPackets.size());
        for (Packet packet : sentPackets) {
            assertTrue(NameSyncTransportPackets.extractFragment(packet).isPresent());
        }
    }

    @Test
    void nullRecipientOrRequestSendsNothing() {
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)));
        NameSyncRequest request = NameSyncRequest.everything();

        assertEquals(0, wiring.receive(null, request));
        assertEquals(0, wiring.receive(RECIPIENT, null));

        assertEquals(0, sourceCalls[0]);
        assertTrue(sentPackets.isEmpty());
    }

    @Test
    void throwingSourceIsContained() {
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncSource failing = (request, recipient) -> {
            throw new IllegalStateException("capture failed");
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(failing, recordingSender(sentPackets)));

        assertEquals(0, wiring.receive(RECIPIENT, NameSyncRequest.everything()));

        assertTrue(sentPackets.isEmpty());
    }

    @Test
    void senderFailingOnTheFirstPacketIsContained() {
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(twoEntrySource(), (recipient, packet) -> {
                throw new AssertionError("send failed");
            }));
        NameSyncServerWiring reference = new NameSyncServerWiring(
            new NameSyncResponder(twoEntrySource(), recordingSender(sentPackets)));
        NameSyncRequest request = NameSyncRequest.everything();
        int produced = reference.receive(RECIPIENT, request);

        assertTrue(produced > 0);
        int sent = wiring.receive(RECIPIENT, request);

        assertTrue(sent >= 0 && sent < produced, "sent=" + sent + " produced=" + produced);
    }

    private static NameSyncSource twoEntrySource() {
        return (request, recipient) -> twoEntryPayload();
    }

    private static NameSyncPayload twoEntryPayload() {
        List<NameSyncEntry> entries = new ArrayList<>();
        entries.add(entry(new UUID(11L, 1100L), "Alpha"));
        entries.add(entry(new UUID(12L, 1200L), "Beta"));
        return NameSyncPayload.of(entries, false);
    }

    private static NameSyncEntry entry(UUID id, String name) {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setString("uuid", id.toString());
        compound.setString("name", name);
        compound.setBoolean("isOP", false);
        return new NameSyncEntry(compound);
    }

    private static NameSyncResponder.Sender recordingSender(List<Packet> sentPackets) {
        return (recipient, packet) -> sentPackets.add(packet);
    }
}
