package com.github.postyizhan.betterquesting.network.party;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartyActionCodecTest {

    private static NBTTagCompound base(int action, int partyId) {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("action", action);
        payload.setInteger("partyID", partyId);
        return payload;
    }

    @Test
    void roundTripsAllSixActions() {
        PartyActionMessage create = PartyActionMessage.create("The Party");
        PartyActionMessage decodedCreate = PartyActionCodec.decode(PartyActionCodec.encode(create)).orElseThrow();
        assertEquals(PartyAction.CREATE, decodedCreate.action());
        assertEquals("The Party", decodedCreate.name());
        assertEquals(-1, decodedCreate.partyId());

        PartyActionMessage deleted = PartyActionCodec.decode(
                PartyActionCodec.encode(PartyActionMessage.delete(7))).orElseThrow();
        assertEquals(PartyAction.DELETE, deleted.action());
        assertEquals(7, deleted.partyId());

        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("rank", 3);
        PartyActionMessage edited = PartyActionCodec.decode(
                PartyActionCodec.encode(PartyActionMessage.edit(5, data))).orElseThrow();
        assertEquals(PartyAction.EDIT, edited.action());
        assertEquals(5, edited.partyId());
        assertEquals(3, edited.data().getInteger("rank"));

        PartyActionMessage invited = PartyActionCodec.decode(
                PartyActionCodec.encode(PartyActionMessage.invite(9, "Steve", 4_000_000_000L))).orElseThrow();
        assertEquals(PartyAction.INVITE, invited.action());
        assertEquals(9, invited.partyId());
        assertEquals("Steve", invited.username());
        assertEquals(4_000_000_000L, invited.expiry());

        PartyActionMessage accepted = PartyActionCodec.decode(
                PartyActionCodec.encode(PartyActionMessage.acceptInvite(4))).orElseThrow();
        assertEquals(PartyAction.ACCEPT_INVITE, accepted.action());
        assertEquals(4, accepted.partyId());

        PartyActionMessage kicked = PartyActionCodec.decode(
                PartyActionCodec.encode(PartyActionMessage.kick(2, "Alex"))).orElseThrow();
        assertEquals(PartyAction.KICK, kicked.action());
        assertEquals(2, kicked.partyId());
        assertEquals("Alex", kicked.username());
    }

    @Test
    void decodeRejectsMissingOrInvalidAction() {
        assertTrue(PartyActionCodec.decode(null).isEmpty());
        assertTrue(PartyActionCodec.decode(new NBTTagCompound()).isEmpty());

        NBTTagCompound stringAction = new NBTTagCompound();
        stringAction.setTag("action", new NBTTagString("", "CREATE"));
        assertTrue(PartyActionCodec.decode(stringAction).isEmpty());

        assertTrue(PartyActionCodec.decode(base(6, 1)).isEmpty());
        assertTrue(PartyActionCodec.decode(base(-1, 1)).isEmpty());
    }

    @Test
    void decodePartyIdDefaultsAndNumericWidths() {
        NBTTagCompound noPartyId = new NBTTagCompound();
        noPartyId.setInteger("action", PartyAction.DELETE.wireCode());
        assertEquals(-1, PartyActionCodec.decode(noPartyId).orElseThrow().partyId());

        NBTTagCompound bytePartyId = new NBTTagCompound();
        bytePartyId.setInteger("action", PartyAction.DELETE.wireCode());
        bytePartyId.setTag("partyID", new NBTTagByte("", (byte) 7));
        assertEquals(7, PartyActionCodec.decode(bytePartyId).orElseThrow().partyId());

        NBTTagCompound shortPartyId = new NBTTagCompound();
        shortPartyId.setInteger("action", PartyAction.DELETE.wireCode());
        shortPartyId.setTag("partyID", new NBTTagShort("", (short) 300));
        assertEquals(300, PartyActionCodec.decode(shortPartyId).orElseThrow().partyId());

        NBTTagCompound stringPartyId = base(PartyAction.DELETE.wireCode(), 0);
        stringPartyId.setTag("partyID", new NBTTagString("", "7"));
        assertTrue(PartyActionCodec.decode(stringPartyId).isEmpty());
    }

    @Test
    void createNameHandling() {
        NBTTagCompound nonStringName = base(PartyAction.CREATE.wireCode(), 0);
        nonStringName.setTag("name", new NBTTagInt("", 5));
        assertTrue(PartyActionCodec.decode(nonStringName).isEmpty());

        NBTTagCompound tooLongName = base(PartyAction.CREATE.wireCode(), 0);
        tooLongName.setString("name", "x".repeat(PartyActionCodec.MAX_NAME_CHARS + 1));
        assertTrue(PartyActionCodec.decode(tooLongName).isEmpty());

        assertThrows(IllegalArgumentException.class,
                () -> PartyActionCodec.encode(PartyActionMessage.create("x".repeat(PartyActionCodec.MAX_NAME_CHARS + 1))));

        NBTTagCompound absentName = base(PartyAction.CREATE.wireCode(), 0);
        assertEquals("", PartyActionCodec.decode(absentName).orElseThrow().name());
    }

    @Test
    void usernameRequiredForInviteAndKick() {
        NBTTagCompound inviteNoUsername = base(PartyAction.INVITE.wireCode(), 1);
        assertTrue(PartyActionCodec.decode(inviteNoUsername).isEmpty());

        NBTTagCompound inviteBlankUsername = base(PartyAction.INVITE.wireCode(), 1);
        inviteBlankUsername.setString("username", "   ");
        assertTrue(PartyActionCodec.decode(inviteBlankUsername).isEmpty());

        NBTTagCompound inviteNonStringUsername = base(PartyAction.INVITE.wireCode(), 1);
        inviteNonStringUsername.setTag("username", new NBTTagInt("", 1));
        assertTrue(PartyActionCodec.decode(inviteNonStringUsername).isEmpty());

        NBTTagCompound inviteTooLongUsername = base(PartyAction.INVITE.wireCode(), 1);
        inviteTooLongUsername.setString("username", "x".repeat(PartyActionCodec.MAX_USERNAME_CHARS + 1));
        assertTrue(PartyActionCodec.decode(inviteTooLongUsername).isEmpty());

        NBTTagCompound kickNoUsername = base(PartyAction.KICK.wireCode(), 1);
        assertTrue(PartyActionCodec.decode(kickNoUsername).isEmpty());

        NBTTagCompound kickBlankUsername = base(PartyAction.KICK.wireCode(), 1);
        kickBlankUsername.setString("username", "");
        assertTrue(PartyActionCodec.decode(kickBlankUsername).isEmpty());

        assertThrows(IllegalArgumentException.class,
                () -> PartyActionCodec.encode(PartyActionMessage.invite(1, "   ", 5L)));
        assertThrows(IllegalArgumentException.class,
                () -> PartyActionCodec.encode(PartyActionMessage.kick(1, "")));
    }

    @Test
    void inviteExpiryHandling() {
        NBTTagCompound noExpiry = base(PartyAction.INVITE.wireCode(), 1);
        noExpiry.setString("username", "Steve");
        assertEquals(0L, PartyActionCodec.decode(noExpiry).orElseThrow().expiry());

        NBTTagCompound stringExpiry = base(PartyAction.INVITE.wireCode(), 1);
        stringExpiry.setString("username", "Steve");
        stringExpiry.setTag("expiry", new NBTTagString("", "soon"));
        assertTrue(PartyActionCodec.decode(stringExpiry).isEmpty());

        NBTTagCompound longExpiry = base(PartyAction.INVITE.wireCode(), 1);
        longExpiry.setString("username", "Steve");
        longExpiry.setTag("expiry", new NBTTagLong("", 9_000_000_000L));
        assertEquals(9_000_000_000L, PartyActionCodec.decode(longExpiry).orElseThrow().expiry());
    }

    @Test
    void editDataHandling() {
        NBTTagCompound absentData = base(PartyAction.EDIT.wireCode(), 1);
        assertTrue(PartyActionCodec.decode(absentData).orElseThrow().data().getTags().isEmpty());

        NBTTagCompound nonCompoundData = base(PartyAction.EDIT.wireCode(), 1);
        nonCompoundData.setTag("data", new NBTTagString("", "oops"));
        assertTrue(PartyActionCodec.decode(nonCompoundData).isEmpty());
    }

    @Test
    void decodedDataIsDetachedFromPayload() {
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("counter", 1);
        NBTTagCompound payload = base(PartyAction.EDIT.wireCode(), 1);
        payload.setTag("data", data);

        PartyActionMessage decoded = PartyActionCodec.decode(payload).orElseThrow();
        data.setInteger("counter", 2);
        assertEquals(1, decoded.data().getInteger("counter"));
    }

    @Test
    void dataAccessorReturnsDefensiveCopies() {
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("counter", 1);
        PartyActionMessage message = PartyActionMessage.edit(1, data);

        NBTTagCompound leaked = message.data();
        leaked.setInteger("counter", 99);
        data.setInteger("counter", 7);

        PartyActionMessage redecoded = PartyActionCodec.decode(PartyActionCodec.encode(message)).orElseThrow();
        assertEquals(1, redecoded.data().getInteger("counter"));
    }

    @Test
    void nullHandling() {
        assertThrows(NullPointerException.class, () -> PartyActionCodec.encode(null));
        assertThrows(NullPointerException.class, () -> PartyActionMessage.create(null));
        assertThrows(NullPointerException.class, () -> PartyActionMessage.edit(1, null));
        assertThrows(NullPointerException.class, () -> PartyActionMessage.invite(1, null, 0L));
        assertThrows(NullPointerException.class, () -> PartyActionMessage.kick(1, null));
    }

    @Test
    void encodeWritesOnlyActionSpecificKeys() {
        NBTTagCompound createPayload = PartyActionCodec.encode(PartyActionMessage.create("abc"));
        assertTrue(createPayload.hasKey("action"));
        assertTrue(createPayload.hasKey("partyID"));
        assertTrue(createPayload.hasKey("name"));
        assertFalse(createPayload.hasKey("username"));
        assertFalse(createPayload.hasKey("data"));
        assertFalse(createPayload.hasKey("expiry"));

        NBTTagCompound editPayload = PartyActionCodec.encode(PartyActionMessage.edit(1, new NBTTagCompound()));
        assertTrue(editPayload.hasKey("data"));
        assertFalse(editPayload.hasKey("name"));
        assertFalse(editPayload.hasKey("username"));
        assertFalse(editPayload.hasKey("expiry"));

        NBTTagCompound invitePayload = PartyActionCodec.encode(PartyActionMessage.invite(1, "Steve", 123L));
        assertTrue(invitePayload.hasKey("username"));
        assertTrue(invitePayload.hasKey("expiry"));
        assertFalse(invitePayload.hasKey("name"));
        assertFalse(invitePayload.hasKey("data"));

        NBTTagCompound kickPayload = PartyActionCodec.encode(PartyActionMessage.kick(1, "Steve"));
        assertTrue(kickPayload.hasKey("username"));
        assertFalse(kickPayload.hasKey("name"));
        assertFalse(kickPayload.hasKey("data"));
        assertFalse(kickPayload.hasKey("expiry"));

        for (PartyActionMessage minimal : new PartyActionMessage[] {
                PartyActionMessage.delete(1), PartyActionMessage.acceptInvite(1)}) {
            NBTTagCompound minimalPayload = PartyActionCodec.encode(minimal);
            assertFalse(minimalPayload.hasKey("name"));
            assertFalse(minimalPayload.hasKey("username"));
            assertFalse(minimalPayload.hasKey("data"));
            assertFalse(minimalPayload.hasKey("expiry"));
        }
    }

    @Test
    void decodeIgnoresUnexpectedExtraKeys() {
        NBTTagCompound payload = base(PartyAction.CREATE.wireCode(), 0);
        payload.setString("name", "hello");
        payload.setInteger("surprise", 42);
        Optional<PartyActionMessage> decoded = PartyActionCodec.decode(payload);
        assertTrue(decoded.isPresent());
        assertEquals("hello", decoded.orElseThrow().name());
    }
}
