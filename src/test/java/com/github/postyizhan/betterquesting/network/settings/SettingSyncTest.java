package com.github.postyizhan.betterquesting.network.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;

import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SettingSyncTest {

    @Nested
    class EncodeDecode {

        @Test
        void encodeWrapsSettingsUnderDataKey() {
            NBTTagCompound settings = settingsSample();

            NBTTagCompound envelope = SettingSync.encode(settings);
            NBTTagCompound data = envelope.getCompoundTag(SettingSync.DATA_KEY);

            assertEquals(10, NbtCompat.getTagId(envelope, SettingSync.DATA_KEY));
            assertEquals("Pack", data.getString("title"));
            assertEquals(3, data.getInteger("lives"));
            assertTrue(data.getBoolean("hardcore"));
        }

        @Test
        void encodeIsASnapshotNotAView() {
            NBTTagCompound settings = settingsSample();

            NBTTagCompound envelope = SettingSync.encode(settings);
            settings.setInteger("lives", 99);
            settings.setString("title", "Changed");
            settings.setBoolean("hardcore", false);

            NBTTagCompound data = envelope.getCompoundTag(SettingSync.DATA_KEY);
            assertEquals(3, data.getInteger("lives"));
            assertEquals("Pack", data.getString("title"));
            assertTrue(data.getBoolean("hardcore"));
        }

        @Test
        void encodeSnapshotIsolatesNestedCompounds() {
            NBTTagCompound nested = new NBTTagCompound();
            nested.setString("inner", "before");
            NBTTagCompound settings = new NBTTagCompound();
            settings.setTag("nested", nested);

            NBTTagCompound envelope = SettingSync.encode(settings);
            nested.setString("inner", "after");
            settings.getCompoundTag("nested").setString("inner", "after2");

            assertEquals("before",
                    envelope.getCompoundTag(SettingSync.DATA_KEY)
                            .getCompoundTag("nested").getString("inner"));
        }

        @Test
        void decodeCopyIsolatesNestedCompounds() {
            NBTTagCompound nested = new NBTTagCompound();
            nested.setString("inner", "before");
            NBTTagCompound settings = new NBTTagCompound();
            settings.setTag("nested", nested);

            NBTTagCompound decoded = SettingSync.decode(SettingSync.encode(settings)).orElseThrow();
            nested.setString("inner", "after");
            decoded.getCompoundTag("nested").setString("inner", "after2");

            assertEquals("after2", decoded.getCompoundTag("nested").getString("inner"));
            assertEquals("after", settings.getCompoundTag("nested").getString("inner"));
        }

        @Test
        void encodeNullSettingsThrows() {
            NullPointerException thrown =
                    assertThrows(NullPointerException.class, () -> SettingSync.encode(null));

            assertEquals("settings", thrown.getMessage());
        }

        @Test
        void decodeReturnsDetachedCopy() {
            NBTTagCompound settings = new NBTTagCompound();
            settings.setInteger("value", 1);
            NBTTagCompound payload = SettingSync.encode(settings);

            NBTTagCompound decoded = SettingSync.decode(payload).orElseThrow();
            payload.getCompoundTag(SettingSync.DATA_KEY).setInteger("value", 2);
            assertEquals(1, decoded.getInteger("value"));

            decoded.setInteger("value", 3);
            assertEquals(2, payload.getCompoundTag(SettingSync.DATA_KEY).getInteger("value"));
        }

        @Test
        void decodeRejectsNullPayload() {
            assertTrue(SettingSync.decode(null).isEmpty());
        }

        @Test
        void decodeRejectsMissingData() {
            assertTrue(SettingSync.decode(new NBTTagCompound()).isEmpty());
        }

        @Test
        void decodeRejectsNonCompoundData() {
            assertTrue(SettingSync.decode(payloadWithData(new NBTTagString("", "text"))).isEmpty());
            assertTrue(SettingSync.decode(payloadWithData(new NBTTagInt("", 7))).isEmpty());

            NBTTagList list = new NBTTagList("");
            list.appendTag(new NBTTagString("", "element"));
            assertTrue(SettingSync.decode(payloadWithData(list)).isEmpty());
        }

        @Test
        void decodeAcceptsEmptyCompound() {
            NBTTagCompound payload = payloadWithData(new NBTTagCompound());

            NBTTagCompound decoded = SettingSync.decode(payload).orElseThrow();

            assertTrue(decoded.hasNoTags());
            assertEquals(0, NbtCompat.sortedKeys(decoded).size());
        }

        @Test
        void roundTripPreservesKeys() {
            NBTTagCompound nested = new NBTTagCompound();
            nested.setString("name", "inner");
            nested.setInteger("count", 12);
            nested.setBoolean("flag", true);

            NBTTagCompound settings = new NBTTagCompound();
            settings.setString("title", "Pack");
            settings.setInteger("lives", 5);
            settings.setBoolean("hardcore", false);
            settings.setTag("nested", nested);

            NBTTagCompound decoded =
                    SettingSync.decode(SettingSync.encode(settings)).orElseThrow();

            assertEquals(4, NbtCompat.sortedKeys(decoded).size());
            assertEquals("Pack", decoded.getString("title"));
            assertEquals(5, decoded.getInteger("lives"));
            assertFalse(decoded.getBoolean("hardcore"));
            NBTTagCompound decodedNested = decoded.getCompoundTag("nested");
            assertEquals("inner", decodedNested.getString("name"));
            assertEquals(12, decodedNested.getInteger("count"));
            assertTrue(decodedNested.getBoolean("flag"));
        }
    }

    @Nested
    class Decide {

        @Test
        void nullSenderIsIgnored() {
            SettingSync.Outcome outcome =
                    SettingSync.decide(null, SettingSync.encode(settingsSample()));

            assertEquals(SettingSync.Action.IGNORE, outcome.action());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertFalse(outcome.resyncSender());
        }

        @Test
        void nonOperatorIsRejectedWithUpstreamWarnText() {
            SettingSync.Outcome outcome =
                    SettingSync.decide(nonOperator(), SettingSync.encode(settingsSample()));

            assertEquals(SettingSync.Action.REJECT_NOT_OPERATOR, outcome.action());
            assertEquals(
                    "Player Alex (UUID: uuid-1) tried to edit settings without OP permissions!",
                    outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertTrue(outcome.resyncSender());
        }

        @Test
        void nonOperatorIsRejectedEvenForMalformedPayload() {
            NBTTagCompound malformed = new NBTTagCompound();
            malformed.setString("other", "value");

            SettingSync.Outcome outcome = SettingSync.decide(nonOperator(), malformed);

            assertEquals(SettingSync.Action.REJECT_NOT_OPERATOR, outcome.action());
            assertTrue(outcome.warnLogMessage().contains("without OP permissions!"));
            assertTrue(outcome.resyncSender());
        }

        @Test
        void nonOperatorIsRejectedEvenForNullPayload() {
            SettingSync.Outcome outcome = SettingSync.decide(nonOperator(), null);

            assertEquals(SettingSync.Action.REJECT_NOT_OPERATOR, outcome.action());
            assertTrue(outcome.warnLogMessage().contains("without OP permissions!"));
            assertTrue(outcome.resyncSender());
        }

        @Test
        void operatorWithMissingDataIsRejectedSilently() {
            SettingSync.Outcome outcome =
                    SettingSync.decide(operator(), new NBTTagCompound());

            assertEquals(SettingSync.Action.REJECT_BAD_PAYLOAD, outcome.action());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertFalse(outcome.resyncSender());
        }

        @Test
        void operatorWithNullPayloadIsRejectedSilently() {
            SettingSync.Outcome outcome = SettingSync.decide(operator(), null);

            assertEquals(SettingSync.Action.REJECT_BAD_PAYLOAD, outcome.action());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertFalse(outcome.resyncSender());
        }

        @Test
        void operatorWithNonCompoundDataIsRejectedSilently() {
            assertRejectedSilently(payloadWithData(new NBTTagString("", "text")));
            assertRejectedSilently(payloadWithData(new NBTTagInt("", 1)));

            NBTTagList list = new NBTTagList("");
            list.appendTag(new NBTTagInt("", 1));
            assertRejectedSilently(payloadWithData(list));
        }

        @Test
        void operatorWithValidEnvelopeAppliesAndBroadcasts() {
            SettingSync.Outcome outcome =
                    SettingSync.decide(operator(), SettingSync.encode(settingsSample()));

            assertEquals(SettingSync.Action.APPLY_AND_BROADCAST, outcome.action());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertFalse(outcome.resyncSender());
        }

        @Test
        void operatorAcceptsEmptySettingsCompound() {
            SettingSync.Outcome outcome =
                    SettingSync.decide(operator(), payloadWithData(new NBTTagCompound()));

            assertEquals(SettingSync.Action.APPLY_AND_BROADCAST, outcome.action());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertFalse(outcome.resyncSender());
        }

        @Test
        void decideDoesNotMutatePayload() {
            NBTTagCompound payload = SettingSync.encode(settingsSample());
            String before = payload.toString();

            SettingSync.decide(operator(), payload);

            assertEquals(before, payload.toString());
        }

        @Test
        void decideDoesNotMutateSettingsCompound() {
            NBTTagCompound settings = settingsSample();
            String before = settings.toString();

            NBTTagCompound payload = SettingSync.encode(settings);
            SettingSync.decide(operator(), payload);

            assertEquals(before, settings.toString());
            assertEquals(3, settings.getInteger("lives"));
        }

        private void assertRejectedSilently(NBTTagCompound payload) {
            SettingSync.Outcome outcome = SettingSync.decide(operator(), payload);

            assertEquals(SettingSync.Action.REJECT_BAD_PAYLOAD, outcome.action());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
            assertFalse(outcome.resyncSender());
        }
    }

    private static NBTTagCompound settingsSample() {
        NBTTagCompound settings = new NBTTagCompound();
        settings.setString("title", "Pack");
        settings.setInteger("lives", 3);
        settings.setBoolean("hardcore", true);
        return settings;
    }

    private static NBTTagCompound payloadWithData(NBTBase data) {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setTag(SettingSync.DATA_KEY, data);
        return payload;
    }

    private static SettingSync.Sender operator() {
        return new SettingSync.Sender(true, "Op", "uuid-op");
    }

    private static SettingSync.Sender nonOperator() {
        return new SettingSync.Sender(false, "Alex", "uuid-1");
    }
}
