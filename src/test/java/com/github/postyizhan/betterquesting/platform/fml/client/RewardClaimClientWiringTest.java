package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.junit.jupiter.api.Test;

class RewardClaimClientWiringTest {
    @Test
    void senderAndRegisteredReaderUseTheClaimChannelAndValidateDirection() {
        String channel = "betterquesting:claim";
        UUID questId = new UUID(0, 13);
        var request = new RewardClaimRequest(questId, RewardClaimRequest.NO_CHOICE);
        var packets = new ArrayList<Packet>();
        assertFalse(RewardClaimClientWiring.sendRequest(null, packets::add));
        assertTrue(RewardClaimClientWiring.sendRequest(request, packets::add));
        assertEquals(1, packets.size());
        var outbound = packets.get(0).toVanilla();
        assertEquals(channel, outbound.channel);
        assertEquals(request, RewardClaimCodec.decodeRequest(outbound.data).orElseThrow());

        var expected = new RewardClaimResult(questId, RewardClaimStatus.ALREADY_CLAIMED);
        var received = new ArrayList<RewardClaimResult>();
        PacketSupplier previous = PacketReader.clientReaders.remove(channel);
        try {
            RewardClaimClientWiring.registerReader(received::add);
            PacketSupplier reader = PacketReader.clientReaders.get(channel);
            assertNotNull(reader);
            byte[] valid = RewardClaimTransportPackets.result(RewardClaimCodec.encodeResult(expected)).toVanilla().data;
            byte[] wrongDirection = valid.clone();
            wrongDirection[6] = 0;
            deliver(reader, outbound.data);
            deliver(reader, wrongDirection);
            deliver(reader, Arrays.copyOf(valid, valid.length + 1));
            deliver(reader, valid);
            assertEquals(List.of(expected), received);
        } finally {
            if (previous == null) PacketReader.clientReaders.remove(channel);
            else PacketReader.clientReaders.put(channel, previous);
        }
    }

    private static void deliver(PacketSupplier reader, byte[] frame) {
        reader.readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(frame)))).apply(null);
    }
}
