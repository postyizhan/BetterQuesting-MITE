package com.github.postyizhan.betterquesting.network.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets.ActionNotice;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets.ServerUpdate;
import com.github.postyizhan.betterquesting.network.party.PartyActionTransportPackets.SyncPush;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.PropertyContainer;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class PartyActionTransportPacketsTest {
    @Test
    void c2sRoundTripsAllSixActions() {
        PropertyContainer props = new PropertyContainer();
        props.setProperty(NativeProps.NAME, "Renamed");
        props.setProperty(PartyInstance.SHARE_REWARDS, true);
        List<PartyActionMessage> messages = List.of(
            PartyActionMessage.create("Alpha"),
            PartyActionMessage.delete(7),
            PartyActionMessage.edit(7, props.writeToNBT(new NBTTagCompound())),
            PartyActionMessage.invite(7, "Steve", 300_000L),
            PartyActionMessage.acceptInvite(7),
            PartyActionMessage.kick(7, "Alex"));

        for (PartyActionMessage msg : messages) {
            byte[] wire = toBytes(PartyActionTransportPackets.c2s(msg));
            assertTrue(wire.length <= PacketLimits.MAX_ENVELOPE_BYTES);
            Optional<PartyActionMessage> decoded = PartyActionTransportPackets.decodeC2S(wire);
            assertTrue(decoded.isPresent(), "failed to decode " + msg.action());
            assertEquals(msg.action(), decoded.get().action());
            assertEquals(msg.partyId(), decoded.get().partyId());
            assertEquals(msg.name(), decoded.get().name());
            assertEquals(msg.username(), decoded.get().username());
            assertEquals(msg.expiry(), decoded.get().expiry());
            if (msg.action() == PartyAction.EDIT) {
                assertEquals(
                    msg.data().getCompoundTag("betterquesting"),
                    decoded.get().data().getCompoundTag("betterquesting"));
            } else {
                assertTrue(decoded.get().data().getTags().isEmpty());
            }
        }
    }

    @Test
    void s2cAcceptsOnlyDeleteAndKickActionNotices() {
        for (PartyActionMessage allowed : List.of(
            PartyActionMessage.delete(3),
            PartyActionMessage.kick(3, "Steve"))) {
            byte[] wire = toBytes(PartyActionTransportPackets.s2cAction(allowed));
            ServerUpdate update = PartyActionTransportPackets.decodeS2C(wire).orElseThrow();
            assertTrue(update instanceof ActionNotice);
            assertEquals(allowed.action(), ((ActionNotice) update).action().action());
            assertEquals(allowed.partyId(), ((ActionNotice) update).action().partyId());
        }

        assertThrows(IllegalArgumentException.class,
            () -> PartyActionTransportPackets.s2cAction(PartyActionMessage.create("X")));
        assertThrows(IllegalArgumentException.class,
            () -> PartyActionTransportPackets.s2cAction(PartyActionMessage.acceptInvite(1)));
        assertThrows(IllegalArgumentException.class,
            () -> PartyActionTransportPackets.s2cAction(PartyActionMessage.invite(1, "Steve", 1000L)));
        assertThrows(IllegalArgumentException.class,
            () -> PartyActionTransportPackets.s2cAction(PartyActionMessage.edit(1, new NBTTagCompound())));
    }

    @Test
    void s2cSyncPushAndMemberLivesRoundTrip() {
        UUID owner = new UUID(10, 1);
        UUID mate = new UUID(10, 2);
        PartyManager parties = new PartyManager();
        var party = parties.createNew(4);
        party.getProperties().setProperty(NativeProps.NAME, "Team");
        party.setStatus(owner, EnumPartyStatus.OWNER);
        party.setStatus(mate, EnumPartyStatus.MEMBER);
        QuestDatabase quests = new QuestDatabase();
        ILifeDatabase lives = new LifeDatabase();
        lives.setLives(owner, 5);
        lives.setLives(mate, 2);

        PartySyncReply reply = PartySyncSnapshot.capture(parties, quests, lives, owner, PartySyncRequest.everything());
        assertEquals(Status.SNAPSHOT, reply.status());
        NBTTagCompound config = reply.payload().entries().get(0).config();
        assertTrue(config.hasKey(PartySyncSnapshot.MEMBER_LIVES));
        NBTTagCompound livesTag = config.getCompoundTag(PartySyncSnapshot.MEMBER_LIVES);
        assertEquals(5, livesTag.getInteger(owner.toString()));
        assertEquals(2, livesTag.getInteger(mate.toString()));

        byte[] wire = toBytes(PartyActionTransportPackets.s2cSync(reply));
        assertTrue(wire.length <= PacketLimits.MAX_ENVELOPE_BYTES);
        ServerUpdate update = PartyActionTransportPackets.decodeS2C(wire).orElseThrow();
        assertTrue(update instanceof SyncPush);
        PartySyncReply decoded = ((SyncPush) update).reply();
        assertEquals(Status.SNAPSHOT, decoded.status());
        assertEquals(1, decoded.payload().entries().size());
        NBTTagCompound decodedLives = decoded.payload().entries().get(0).config()
            .getCompoundTag(PartySyncSnapshot.MEMBER_LIVES);
        assertEquals(5, decodedLives.getInteger(owner.toString()));
        assertEquals(2, decodedLives.getInteger(mate.toString()));
    }

    @Test
    void rejectsNullMalformedAndOversizedPayloads() {
        assertFalse(PartyActionTransportPackets.decodeC2S(null).isPresent());
        assertFalse(PartyActionTransportPackets.decodeS2C(null).isPresent());
        assertFalse(PartyActionTransportPackets.decodeC2S(new byte[0]).isPresent());
        assertFalse(PartyActionTransportPackets.decodeS2C(new byte[] { 1, 2, 3 }).isPresent());
        assertFalse(PartyActionTransportPackets.decodeC2S(new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1]).isPresent());
        assertFalse(PartyActionTransportPackets.decodeS2C(new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1]).isPresent());

        // Cross-direction envelope rejection
        byte[] c2sCreate = toBytes(PartyActionTransportPackets.c2s(PartyActionMessage.create("X")));
        assertFalse(PartyActionTransportPackets.decodeS2C(c2sCreate).isPresent());
        byte[] s2cDelete = toBytes(PartyActionTransportPackets.s2cAction(PartyActionMessage.delete(1)));
        assertFalse(PartyActionTransportPackets.decodeC2S(s2cDelete).isPresent());
        byte[] s2cSync = toBytes(PartyActionTransportPackets.s2cSync(
            PartySyncReply.empty(Status.NO_PARTY, PartySyncRequest.everything())));
        assertFalse(PartyActionTransportPackets.decodeC2S(s2cSync).isPresent());
    }

    @Test
    void peekLivesInSnapshotDoesNotMutateLifeDatabase() {
        UUID owner = new UUID(30, 1);
        PartyManager parties = new PartyManager();
        parties.createNew(5).setStatus(owner, EnumPartyStatus.OWNER);
        QuestDatabase quests = new QuestDatabase();
        LifeDatabase lives = new LifeDatabase();
        NBTTagCompound before = lives.writeToNBT(new NBTTagCompound(), null);
        PartySyncReply reply = PartySyncSnapshot.capture(parties, quests, lives, owner, PartySyncRequest.everything());
        assertEquals(Status.SNAPSHOT, reply.status());
        assertTrue(reply.payload().entries().get(0).config().hasKey(PartySyncSnapshot.MEMBER_LIVES));
        assertEquals(before, lives.writeToNBT(new NBTTagCompound(), null));
    }

    @Test
    void legacyCaptureOverloadOmitsMemberLives() {
        UUID owner = new UUID(20, 1);
        PartyManager parties = new PartyManager();
        parties.createNew(2).setStatus(owner, EnumPartyStatus.OWNER);
        QuestDatabase quests = new QuestDatabase();
        PartySyncReply reply = PartySyncSnapshot.capture(parties, quests, owner, PartySyncRequest.everything());
        assertFalse(reply.payload().entries().get(0).config().hasKey(PartySyncSnapshot.MEMBER_LIVES));
    }

    private static byte[] toBytes(Packet packet) {
        var vanilla = packet.toVanilla();
        assertEquals(PartyActionTransportPackets.CHANNEL.toString(), vanilla.channel);
        return vanilla.data;
    }
}
