package com.github.postyizhan.betterquesting.network.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.loot.LootDatabaseSync.Action;
import com.github.postyizhan.betterquesting.network.loot.LootDatabaseSync.Outcome;
import com.github.postyizhan.betterquesting.network.loot.LootDatabaseSync.RequestKind;
import com.github.postyizhan.betterquesting.network.loot.LootDatabaseSync.Sender;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link LootDatabaseSync}: the decision table shared by the upstream
 * {@code NetLootSync} / {@code NetLootImport} handlers, the {@code "data"} envelope codec and
 * the whole-registry replacement.
 */
class LootDatabaseSyncTest {

    private static final String CHAT = "\u00a7cYou need to be OP to edit loot!";

    private static Sender op() {
        return new Sender(true, true, "Alex", "uuid-1");
    }

    private static Sender nonOp() {
        return new Sender(true, false, "Alex", "uuid-1");
    }

    private static Sender noServer(boolean operator) {
        return new Sender(false, operator, "Alex", "uuid-1");
    }

    private static NBTTagCompound group(int id, String name) {
        NBTTagCompound group = new NBTTagCompound();
        group.setInteger("ID", id);
        group.setString("name", name);
        group.setInteger("weight", 1);
        return group;
    }

    private static NBTTagCompound envelopeOf(NBTTagCompound... groups) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound group : groups) {
            list.appendTag(group);
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setTag("groups", list);
        NBTTagCompound envelope = new NBTTagCompound();
        envelope.setTag(LootDatabaseSync.DATA_KEY, data);
        return envelope;
    }

    private static NBTTagCompound emptyDataEnvelope() {
        NBTTagCompound envelope = new NBTTagCompound();
        envelope.setTag(LootDatabaseSync.DATA_KEY, new NBTTagCompound());
        return envelope;
    }

    private static LootRegistry named(int id, String name) {
        LootRegistry registry = new LootRegistry();
        LootGroup group = registry.createNew(id);
        group.name = name;
        return registry;
    }

    private static void assertNoMessages(Outcome outcome) {
        assertNull(outcome.warnLogMessage(), "warn log must be absent");
        assertNull(outcome.infoLogMessage(), "info log must be absent");
        assertNull(outcome.chatMessage(), "chat message must be absent");
    }

    private static void assertRejectedSilently(Outcome outcome) {
        assertEquals(Action.REJECT_BAD_PAYLOAD, outcome.action());
        assertNoMessages(outcome);
    }

    @Nested
    class DecideGatingAndMessages {

        @Test
        void nullKindIsIgnored() {
            Outcome outcome = LootDatabaseSync.decide(null, op(), envelopeOf(group(0, "A")));

            assertEquals(Action.IGNORE, outcome.action());
            assertNoMessages(outcome);
        }

        @Test
        void nullSenderIsIgnored() {
            Outcome outcome = LootDatabaseSync.decide(RequestKind.EDIT, null, envelopeOf(group(0, "A")));

            assertEquals(Action.IGNORE, outcome.action());
            assertNoMessages(outcome);
        }

        @Test
        void nullKindIsIgnoredEvenForNonOperator() {
            Outcome outcome = LootDatabaseSync.decide(null, nonOp(), envelopeOf(group(0, "A")));

            assertEquals(Action.IGNORE, outcome.action());
            assertNoMessages(outcome);
        }

        @Test
        void nullSenderIsIgnoredEvenWithMalformedPayload() {
            for (RequestKind kind : RequestKind.values()) {
                Outcome outcome = LootDatabaseSync.decide(kind, null, null);

                assertEquals(Action.IGNORE, outcome.action(), kind.name());
                assertNoMessages(outcome);
            }
        }

        @Test
        void missingServerIgnoresEvenForNonOperator() {
            // The missing server must win over the permission check, exactly as upstream's early return does.
            for (RequestKind kind : RequestKind.values()) {
                Outcome outcome = LootDatabaseSync.decide(kind, noServer(false), envelopeOf(group(0, "A")));
                Outcome malformed = LootDatabaseSync.decide(kind, noServer(false), null);

                assertEquals(Action.IGNORE, outcome.action(), kind.name());
                assertNoMessages(outcome);
                assertEquals(Action.IGNORE, malformed.action(), kind.name());
                assertNoMessages(malformed);
            }
        }

        @Test
        void missingServerIgnoresOperatorToo() {
            Outcome outcome = LootDatabaseSync.decide(RequestKind.EDIT, noServer(true), envelopeOf(group(0, "A")));

            assertEquals(Action.IGNORE, outcome.action());
            assertNoMessages(outcome);
        }

        @Test
        void nonOperatorGetsEditWarnings() {
            Outcome outcome = LootDatabaseSync.decide(RequestKind.EDIT, nonOp(), envelopeOf(group(0, "A")));

            assertEquals(Action.REJECT_NOT_OPERATOR, outcome.action());
            assertEquals("Player Alex (UUID:uuid-1) tried to edit loot chests without OP permissions!",
                    outcome.warnLogMessage());
            assertEquals(CHAT, outcome.chatMessage());
            assertNull(outcome.infoLogMessage());
        }

        @Test
        void nonOperatorGetsImportWarnings() {
            Outcome outcome = LootDatabaseSync.decide(RequestKind.IMPORT, nonOp(), envelopeOf(group(0, "A")));

            assertEquals(Action.REJECT_NOT_OPERATOR, outcome.action());
            assertEquals("Player Alex (UUID:uuid-1) tried to import loot without OP permissions!",
                    outcome.warnLogMessage());
            assertEquals(CHAT, outcome.chatMessage());
            assertNull(outcome.infoLogMessage());
        }

        @Test
        void nonOperatorIsRejectedBeforePayloadIsInspected() {
            // Upstream checks the permission first; a malformed envelope must not silence the warning.
            for (RequestKind kind : RequestKind.values()) {
                Outcome outcome = LootDatabaseSync.decide(kind, nonOp(), null);

                assertEquals(Action.REJECT_NOT_OPERATOR, outcome.action(), kind.name());
                assertEquals(CHAT, outcome.chatMessage(), kind.name());
                assertNotNull(outcome.warnLogMessage(), kind.name());
            }
        }

        @Test
        void operatorEditSucceedsAndLogs() {
            Outcome outcome = LootDatabaseSync.decide(RequestKind.EDIT, op(), envelopeOf(group(0, "A")));

            assertEquals(Action.APPLY_AND_BROADCAST, outcome.action());
            assertEquals("Player Alex edited loot chests", outcome.infoLogMessage());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
        }

        @Test
        void operatorImportSucceedsWithoutInfoLog() {
            Outcome outcome = LootDatabaseSync.decide(RequestKind.IMPORT, op(), envelopeOf(group(0, "A")));

            assertEquals(Action.APPLY_AND_BROADCAST, outcome.action());
            assertNull(outcome.infoLogMessage());
            assertNull(outcome.warnLogMessage());
            assertNull(outcome.chatMessage());
        }

        @Test
        void operatorAcceptsWellFormedEmptyData() {
            // An empty compound under "data" is a well-formed envelope: it means "clear everything".
            Outcome edit = LootDatabaseSync.decide(RequestKind.EDIT, op(), emptyDataEnvelope());
            Outcome incoming = LootDatabaseSync.decide(RequestKind.IMPORT, op(), emptyDataEnvelope());

            assertEquals(Action.APPLY_AND_BROADCAST, edit.action());
            assertEquals("Player Alex edited loot chests", edit.infoLogMessage());
            assertNull(edit.warnLogMessage());
            assertNull(edit.chatMessage());

            assertEquals(Action.APPLY_AND_BROADCAST, incoming.action());
            assertNoMessages(incoming);
        }
    }

    @Nested
    class DecideMalformedEnvelope {

        @Test
        void missingDataIsRejected() {
            assertRejectedSilently(LootDatabaseSync.decide(RequestKind.EDIT, op(), new NBTTagCompound()));
            assertRejectedSilently(LootDatabaseSync.decide(RequestKind.IMPORT, op(), new NBTTagCompound()));
        }

        @Test
        void nonCompoundDataIsRejected() {
            NBTTagCompound stringData = new NBTTagCompound();
            stringData.setString(LootDatabaseSync.DATA_KEY, "x");

            NBTTagCompound intData = new NBTTagCompound();
            intData.setTag(LootDatabaseSync.DATA_KEY, new NBTTagInt("", 10));

            NBTTagCompound listData = new NBTTagCompound();
            listData.setTag(LootDatabaseSync.DATA_KEY, new NBTTagList());

            for (RequestKind kind : RequestKind.values()) {
                assertRejectedSilently(LootDatabaseSync.decide(kind, op(), stringData));
                assertRejectedSilently(LootDatabaseSync.decide(kind, op(), intData));
                assertRejectedSilently(LootDatabaseSync.decide(kind, op(), listData));
            }
        }

        @Test
        void nullPayloadIsRejected() {
            assertRejectedSilently(LootDatabaseSync.decide(RequestKind.EDIT, op(), null));
            assertRejectedSilently(LootDatabaseSync.decide(RequestKind.IMPORT, op(), null));
        }

        @Test
        void malformedEnvelopeLeavesDataKeyUntouched() {
            // The rejected payload is handed back to the caller for logging / throttling; it must be intact.
            NBTTagCompound payload = new NBTTagCompound();
            payload.setString(LootDatabaseSync.DATA_KEY, "x");
            payload.setInteger("extra", 7);

            LootDatabaseSync.decide(RequestKind.EDIT, op(), payload);

            assertEquals(8, NbtCompat.getTagId(payload, LootDatabaseSync.DATA_KEY));
            assertEquals("x", payload.getString(LootDatabaseSync.DATA_KEY));
            assertEquals(7, payload.getInteger("extra"));
        }
    }

    @Nested
    class Encode {

        @Test
        void encodeWrapsGroupsUnderDataKey() {
            LootRegistry registry = new LootRegistry();
            registry.add(3, namedGroup("Chest"));
            registry.add(9, namedGroup("Rare"));

            NBTTagCompound envelope = LootDatabaseSync.encode(registry);

            assertEquals(10, NbtCompat.getTagId(envelope, LootDatabaseSync.DATA_KEY));
            NBTTagCompound data = envelope.getCompoundTag(LootDatabaseSync.DATA_KEY);
            assertEquals(9, NbtCompat.getTagId(data, "groups"), "groups must be a list");
            NBTTagList groups = NbtCompat.getListOrEmpty(data, "groups");
            assertEquals(2, groups.tagCount());
            assertEquals(2, registry.size());
        }

        @Test
        void encodeOfEmptyRegistryProducesValidEmptyEnvelope() {
            NBTTagCompound envelope = LootDatabaseSync.encode(new LootRegistry());

            assertEquals(10, NbtCompat.getTagId(envelope, LootDatabaseSync.DATA_KEY));
            assertEquals(0, NbtCompat.getListOrEmpty(envelope.getCompoundTag(LootDatabaseSync.DATA_KEY), "groups").tagCount());

            Outcome outcome = LootDatabaseSync.decide(RequestKind.EDIT, op(), envelope);
            assertEquals(Action.APPLY_AND_BROADCAST, outcome.action());
        }

        @Test
        void encodeIsASnapshotNotAView() {
            LootRegistry registry = new LootRegistry();
            LootGroup group = registry.createNew(0);
            group.name = "Before";

            NBTTagCompound envelope = LootDatabaseSync.encode(registry);

            group.name = "After";
            registry.add(1, namedGroup("Added"));

            NBTTagCompound data = envelope.getCompoundTag(LootDatabaseSync.DATA_KEY);
            NBTTagList groups = NbtCompat.getListOrEmpty(data, "groups");
            assertEquals(1, groups.tagCount(), "the envelope must not see later additions");
            assertEquals("Before", NbtCompat.getCompoundAt(groups, 0).getString("name"));
        }

        @Test
        void encodeReturnsFreshEnvelopeEachCall() {
            LootRegistry registry = new LootRegistry();
            registry.add(0, namedGroup("A"));

            NBTTagCompound first = LootDatabaseSync.encode(registry);
            NBTTagCompound second = LootDatabaseSync.encode(registry);

            assertNotNull(second);
            assertFalse(first == second, "each call must build a new envelope");
            assertFalse(first.getCompoundTag(LootDatabaseSync.DATA_KEY)
                    == second.getCompoundTag(LootDatabaseSync.DATA_KEY));
            assertEquals(first.getCompoundTag(LootDatabaseSync.DATA_KEY).toString(),
                    second.getCompoundTag(LootDatabaseSync.DATA_KEY).toString());
        }

        @Test
        void encodeNullRegistryThrows() {
            NullPointerException e = assertThrows(NullPointerException.class, () -> LootDatabaseSync.encode(null));

            assertEquals("registry", e.getMessage());
        }
    }

    @Nested
    class Apply {

        @Test
        void applyReplacesWholeRegistry() {
            LootRegistry registry = named(1, "Old");

            assertTrue(LootDatabaseSync.apply(registry, envelopeOf(group(2, "New"))));

            assertEquals(1, registry.size());
            assertNull(registry.getValue(1), "the old group must be gone");
            assertEquals("New", registry.getValue(2).name);
        }

        @Test
        void applyEmptyGroupsClearsRegistry() {
            LootRegistry registry = new LootRegistry();
            registry.add(1, namedGroup("Old"));

            assertTrue(LootDatabaseSync.apply(registry, emptyDataEnvelope()));
            assertEquals(0, registry.size());

            LootRegistry withGroup = new LootRegistry();
            withGroup.add(1, namedGroup("Old"));
            NBTTagCompound emptyGroups = new NBTTagCompound();
            NBTTagCompound data = new NBTTagCompound();
            data.setTag("groups", new NBTTagList());
            emptyGroups.setTag(LootDatabaseSync.DATA_KEY, data);

            assertTrue(LootDatabaseSync.apply(withGroup, emptyGroups));
            assertEquals(0, withGroup.size());
        }

        @Test
        void applyRejectsMissingDataAndLeavesRegistryIntact() {
            LootRegistry registry = named(1, "Kept");
            NBTTagCompound payload = new NBTTagCompound();
            payload.setInteger("unrelated", 1);

            assertFalse(LootDatabaseSync.apply(registry, payload));

            assertEquals(1, registry.size());
            assertEquals("Kept", registry.getValue(1).name);
        }

        @Test
        void applyRejectsNullPayloadAndLeavesRegistryIntact() {
            LootRegistry registry = named(1, "Kept");

            assertFalse(LootDatabaseSync.apply(registry, null));

            assertEquals(1, registry.size());
            assertEquals("Kept", registry.getValue(1).name);
        }

        @Test
        void applyRejectsNonCompoundDataAndLeavesRegistryIntact() {
            LootRegistry registry = named(1, "Kept");
            NBTTagCompound payload = new NBTTagCompound();
            payload.setTag(LootDatabaseSync.DATA_KEY, new NBTTagInt("", 10));

            assertFalse(LootDatabaseSync.apply(registry, payload));

            assertEquals(1, registry.size());
            assertEquals("Kept", registry.getValue(1).name);
        }

        @Test
        void applyRejectsStringDataAndLeavesRegistryIntact() {
            LootRegistry registry = named(1, "Kept");
            NBTTagCompound payload = new NBTTagCompound();
            payload.setString(LootDatabaseSync.DATA_KEY, "x");

            assertFalse(LootDatabaseSync.apply(registry, payload));

            assertEquals(1, registry.size());
            assertEquals("Kept", registry.getValue(1).name);
        }

        @Test
        void applyRejectsListDataAndLeavesRegistryIntact() {
            LootRegistry registry = named(1, "Kept");
            NBTTagCompound payload = new NBTTagCompound();
            payload.setTag(LootDatabaseSync.DATA_KEY, new NBTTagList());

            assertFalse(LootDatabaseSync.apply(registry, payload));

            assertEquals(1, registry.size());
            assertEquals("Kept", registry.getValue(1).name);
        }

        @Test
        void applyDoesNotMutatePayload() {
            NBTTagCompound payload = envelopeOf(group(2, "New"));
            String before = payload.toString();

            LootDatabaseSync.apply(new LootRegistry(), payload);

            assertEquals(before, payload.toString());
        }

        @Test
        void applyRoundTripPreservesGroupIdsAndNames() {
            LootRegistry source = new LootRegistry();
            source.add(1, namedGroup("Common"));
            source.add(7, namedGroup("Rare"));
            source.add(12, namedGroup("Boss"));

            LootRegistry target = new LootRegistry();
            assertTrue(LootDatabaseSync.apply(target, LootDatabaseSync.encode(source)));

            assertEquals(3, target.size());
            assertEquals("Common", target.getValue(1).name);
            assertEquals("Rare", target.getValue(7).name);
            assertEquals("Boss", target.getValue(12).name);
        }

        @Test
        void applyNullRegistryThrows() {
            NullPointerException e = assertThrows(NullPointerException.class,
                    () -> LootDatabaseSync.apply(null, envelopeOf(group(0, "A"))));

            assertEquals("registry", e.getMessage());
        }

        @Test
        void applyNullRegistryThrowsEvenForMalformedPayload() {
            assertThrows(NullPointerException.class, () -> LootDatabaseSync.apply(null, null));
        }
    }

    @Nested
    class DecidePurity {

        @Test
        void decideDoesNotMutatePayload() {
            NBTTagCompound payload = envelopeOf(group(5, "Incoming"));
            NBTTagCompound dataBefore = payload.getCompoundTag(LootDatabaseSync.DATA_KEY);
            int countBefore = NbtCompat.getListOrEmpty(dataBefore, "groups").tagCount();
            String textBefore = payload.toString();

            LootDatabaseSync.decide(RequestKind.EDIT, op(), payload);

            assertTrue(payload.getCompoundTag(LootDatabaseSync.DATA_KEY) == dataBefore);
            assertEquals(countBefore, NbtCompat.getListOrEmpty(dataBefore, "groups").tagCount());
            assertEquals(textBefore, payload.toString());
        }
    }

    private static LootGroup namedGroup(String name) {
        LootGroup group = new LootGroup();
        group.name = name;
        return group;
    }
}
