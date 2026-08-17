package com.github.postyizhan.betterquesting.network.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

class LoginQuestSnapshotCodecTest {
    private static final UUID NATURAL_FIRST =
        UUID.fromString("80000000-0000-0000-0000-000000000001");
    private static final UUID NATURAL_SECOND =
        UUID.fromString("7fffffff-ffff-ffff-ffff-ffffffffffff");
    private static final UUID REQUIREMENT_FIRST =
        UUID.fromString("80000000-0000-0000-0000-000000000010");
    private static final UUID REQUIREMENT_SECOND =
        UUID.fromString("7fffffff-ffff-ffff-ffff-fffffffffff0");
    private static final NbtLimits WIDE = new NbtLimits(
        16, 2_000, 20, 200, 20_000, 100, 100, 2_000_000L);

    @Test
    void roundTripsAnImmutableSnapshotInStrictNaturalUuidOrder() {
        List<LoginQuestSnapshot.Requirement> mutableRequirements = new ArrayList<>();
        mutableRequirements.add(new LoginQuestSnapshot.Requirement(
            REQUIREMENT_SECOND, IQuest.RequirementType.HIDDEN));
        mutableRequirements.add(new LoginQuestSnapshot.Requirement(
            REQUIREMENT_FIRST, IQuest.RequirementType.IMPLICIT));
        List<LoginQuestSnapshot.Quest> mutableQuests = new ArrayList<>();
        mutableQuests.add(quest(NATURAL_SECOND, "Second", List.of()));
        mutableQuests.add(quest(NATURAL_FIRST, "First", mutableRequirements));

        LoginQuestSnapshot snapshot = new LoginQuestSnapshot(mutableQuests);
        mutableRequirements.clear();
        mutableQuests.clear();
        LoginQuestSnapshot decoded = LoginQuestSnapshotCodec.decode(
            LoginQuestSnapshotCodec.encode(snapshot)).orElseThrow();

        assertEquals(List.of(NATURAL_FIRST, NATURAL_SECOND), decoded.quests().stream()
            .map(LoginQuestSnapshot.Quest::questId).toList());
        assertEquals(List.of(REQUIREMENT_FIRST, REQUIREMENT_SECOND),
            decoded.quests().get(0).requirements().stream()
                .map(LoginQuestSnapshot.Requirement::questId).toList());
        assertEquals(snapshot, decoded);
        assertEquals("betterquesting:login_quest", snapshot.formatId());
        assertEquals(1, snapshot.formatVersion());
        assertThrows(UnsupportedOperationException.class, () -> decoded.quests().clear());
        assertThrows(UnsupportedOperationException.class,
            () -> decoded.quests().get(0).requirements().clear());
    }

    @Test
    void emptySnapshotAndPublishedLimitsMatchTheAuditExactly() {
        byte[] encoded = LoginQuestSnapshotCodec.encode(new LoginQuestSnapshot(List.of()));

        assertEquals(18, encoded.length);
        assertEquals(18, LoginQuestSnapshotCodec.MIN_ENCODED_BYTES);
        assertEquals(8_388_544, LoginQuestSnapshotCodec.MAX_ENCODED_BYTES);
        assertEquals(65_536, LoginQuestSnapshot.MAX_QUESTS);
        assertEquals(16_384, LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST);
        assertEquals(65_536, LoginQuestSnapshot.MAX_TOTAL_REQUIREMENTS);
        assertEquals(new LoginQuestSnapshot(List.of()),
            LoginQuestSnapshotCodec.decode(encoded).orElseThrow());
    }

    @Test
    void constructionRejectsDuplicateNullAndInvalidTextValues() {
        LoginQuestSnapshot.Quest first = quest(NATURAL_FIRST, "First", List.of());
        assertThrows(IllegalArgumentException.class,
            () -> new LoginQuestSnapshot(List.of(first, first)));
        assertThrows(IllegalArgumentException.class, () -> quest(NATURAL_FIRST, "duplicate",
            List.of(
                new LoginQuestSnapshot.Requirement(
                    REQUIREMENT_FIRST, IQuest.RequirementType.NORMAL),
                new LoginQuestSnapshot.Requirement(
                    REQUIREMENT_FIRST, IQuest.RequirementType.HIDDEN))));
        assertThrows(IllegalArgumentException.class,
            () -> quest(NATURAL_FIRST, "x".repeat(257), List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> new LoginQuestSnapshot.Quest(
                NATURAL_FIRST, "name", "x".repeat(16_385), EnumQuestVisibility.NORMAL,
                EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
                false, false, false, false, true, List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> quest(NATURAL_FIRST, "bad\ud800", List.of()));
        assertThrows(NullPointerException.class,
            () -> new LoginQuestSnapshot.Requirement(null, IQuest.RequirementType.NORMAL));
    }

    @Test
    void captureStopsBeforeInheritedOrderingMaterializesAnOversizedQuestDatabase() {
        AtomicInteger visited = new AtomicInteger();
        QuestInstance quest = new QuestInstance();
        QuestDatabase database = new QuestDatabase() {
            @Override
            public int size() {
                return 0;
            }

            @Override
            public Set<Map.Entry<UUID, IQuest>> entrySet() {
                return new AbstractSet<>() {
                    @Override
                    public Iterator<Map.Entry<UUID, IQuest>> iterator() {
                        return new Iterator<>() {
                            private int index;

                            @Override
                            public boolean hasNext() {
                                return index < LoginQuestSnapshot.MAX_QUESTS + 256;
                            }

                            @Override
                            public Map.Entry<UUID, IQuest> next() {
                                if (!hasNext()) throw new java.util.NoSuchElementException();
                                int count = visited.incrementAndGet();
                                if (count > LoginQuestSnapshot.MAX_QUESTS) {
                                    throw new AssertionError(
                                        "capture materialized the sorted source past its bound");
                                }
                                return Map.entry(new UUID(0L, ++index), (IQuest) quest);
                            }
                        };
                    }

                    @Override
                    public int size() {
                        return LoginQuestSnapshot.MAX_QUESTS + 256;
                    }
                };
            }
        };

        assertThrows(IllegalArgumentException.class, () -> LoginQuestSnapshot.capture(database));
        assertEquals(LoginQuestSnapshot.MAX_QUESTS, visited.get());
    }

    @Test
    void captureStopsBeforeCopyingAnOversizedRequirementSet() {
        AtomicInteger visited = new AtomicInteger();
        UUID questId = UUID.fromString("00000000-0000-0000-0000-000000000100");
        QuestInstance oversized = new QuestInstance() {
            @Override
            public Set<UUID> getRequirements() {
                return new AbstractSet<>() {
                    @Override
                    public Iterator<UUID> iterator() {
                        return IntStream.range(0,
                                LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST + 256)
                            .mapToObj(index -> {
                                visited.incrementAndGet();
                                return new UUID(1L, index + 1L);
                            })
                            .iterator();
                    }

                    @Override
                    public int size() {
                        return LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST + 256;
                    }
                };
            }
        };
        QuestDatabase database = new QuestDatabase() {
            @Override
            public Set<Map.Entry<UUID, IQuest>> entrySet() {
                return Set.of(Map.entry(questId, (IQuest) oversized));
            }
        };

        assertThrows(IllegalArgumentException.class, () -> LoginQuestSnapshot.capture(database));
        assertTrue(visited.get() <= LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST + 1,
            "capture copied the entire oversized requirement set");
    }

    @Test
    void rejectsExtraWrongTagsUnknownEnumsAndNonCanonicalUuidValuesOrOrder() {
        NBTTagCompound named = root();
        named.setName("login");
        assertRejected(named);

        NBTTagCompound missing = new NBTTagCompound();
        assertRejected(missing);

        NBTTagCompound extra = root();
        extra.setInteger("extra", 1);
        assertRejected(extra);

        NBTTagCompound wrongRootType = new NBTTagCompound();
        wrongRootType.setString("quests", "wrong");
        assertRejected(wrongRootType);

        byte[] wrongEmptyListType = LoginQuestSnapshotCodec.encode(
            new LoginQuestSnapshot(List.of()));
        wrongEmptyListType[12] = 125;
        assertTrue(LoginQuestSnapshotCodec.decode(wrongEmptyListType).isEmpty());

        assertRejected(root(questTag(NATURAL_FIRST, "BOGUS", "AND", "AND", List.of())));
        assertRejected(root(questTag(NATURAL_FIRST, "NORMAL", "BOGUS", "AND", List.of())));
        assertRejected(root(questTag(NATURAL_FIRST, "NORMAL", "AND", "BOGUS", List.of())));

        NBTTagCompound wrongBoolean = root(
            questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of()));
        ((NBTTagCompound) wrongBoolean.getTagList("quests").tagAt(0))
            .setString("autoClaim", "false");
        assertRejected(wrongBoolean);

        NBTTagCompound nonCanonical = root(
            questTag(NATURAL_SECOND, "NORMAL", "AND", "AND", List.of()));
        ((NBTTagCompound) nonCanonical.getTagList("quests").tagAt(0))
            .setString("questId", NATURAL_SECOND.toString().toUpperCase());
        assertRejected(nonCanonical);

        assertRejected(root(
            questTag(NATURAL_SECOND, "NORMAL", "AND", "AND", List.of()),
            questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of())));
        assertRejected(root(questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of(
            requirementTag(REQUIREMENT_SECOND, "NORMAL"),
            requirementTag(REQUIREMENT_FIRST, "NORMAL")))));
    }

    @Test
    void rejectsDuplicateIdsArraysInvalidRequirementsUtf16TruncationAndTrailingData() {
        assertRejected(root(
            questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of()),
            questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of())));
        assertRejected(root(questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of(
            requirementTag(REQUIREMENT_FIRST, "NORMAL"),
            requirementTag(REQUIREMENT_FIRST, "NORMAL")))));
        assertRejected(root(questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of(
            requirementTag(REQUIREMENT_FIRST, "BOGUS")))));

        NBTTagCompound array = new NBTTagCompound();
        array.setIntArray("quests", new int[0]);
        assertRejected(array);

        NBTTagCompound invalidUtf16 = root(
            questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of()));
        ((NBTTagCompound) invalidUtf16.getTagList("quests").tagAt(0))
            .setString("description", "bad\udc00");
        assertRejected(invalidUtf16);

        byte[] encoded = LoginQuestSnapshotCodec.encode(new LoginQuestSnapshot(List.of(
            quest(NATURAL_FIRST, "Quest", List.of(new LoginQuestSnapshot.Requirement(
                REQUIREMENT_FIRST, IQuest.RequirementType.HIDDEN))))));
        assertTrue(LoginQuestSnapshotCodec.decode(null).isEmpty());
        for (int length = 0; length < encoded.length; length++) {
            assertTrue(LoginQuestSnapshotCodec.decode(Arrays.copyOf(encoded, length)).isEmpty(),
                "accepted truncation at byte " + length);
        }
        assertTrue(LoginQuestSnapshotCodec.decode(
            Arrays.copyOf(encoded, encoded.length + 1)).isEmpty());
        assertTrue(LoginQuestSnapshotCodec.decode(
            new byte[LoginQuestSnapshotCodec.MAX_ENCODED_BYTES + 1]).isEmpty());
    }

    @Test
    void rejectsAnOversizedQuestNameBeforeNativeNbtMaterialization() {
        NBTTagCompound oversized = root(
            questTag(NATURAL_FIRST, "NORMAL", "AND", "AND", List.of()));
        ((NBTTagCompound) oversized.getTagList("quests").tagAt(0))
            .setString("name", "x".repeat(LoginQuestSnapshot.MAX_NAME_UTF16 + 1));

        byte[] encoded = BoundedNbtWireCodec.encode(oversized, WIDE);
        assertTrue(!LoginQuestSnapshotCodec.passesWirePreflight(encoded));
        assertTrue(LoginQuestSnapshotCodec.decode(encoded).isEmpty());
    }

    private static LoginQuestSnapshot.Quest quest(
        UUID id,
        String name,
        List<LoginQuestSnapshot.Requirement> requirements
    ) {
        return new LoginQuestSnapshot.Quest(
            id, name, "Description", EnumQuestVisibility.SECRET,
            EnumLogic.NAND, EnumLogic.XOR, 37, false, true, true, true,
            true, true, true, true, false, requirements);
    }

    private static void assertRejected(NBTTagCompound root) {
        assertTrue(LoginQuestSnapshotCodec.decode(
            BoundedNbtWireCodec.encode(root, WIDE)).isEmpty());
    }

    private static NBTTagCompound root(NBTTagCompound... quests) {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = compoundList();
        for (NBTTagCompound quest : quests) {
            list.appendTag(quest);
        }
        root.setTag("quests", list);
        return root;
    }

    private static NBTTagCompound questTag(
        UUID id,
        String visibility,
        String questLogic,
        String taskLogic,
        List<NBTTagCompound> requirements
    ) {
        NBTTagCompound quest = new NBTTagCompound();
        quest.setString("questId", id.toString());
        quest.setString("name", "Quest");
        quest.setString("description", "Description");
        quest.setString("visibility", visibility);
        quest.setString("questLogic", questLogic);
        quest.setString("taskLogic", taskLogic);
        quest.setInteger("repeatTime", -1);
        quest.setBoolean("repeatRelative", true);
        quest.setBoolean("lockedProgress", false);
        quest.setBoolean("autoClaim", false);
        quest.setBoolean("silent", false);
        quest.setBoolean("main", false);
        quest.setBoolean("global", false);
        quest.setBoolean("globalShare", false);
        quest.setBoolean("simultaneous", false);
        quest.setBoolean("countAsQuest", true);
        NBTTagList requirementList = compoundList();
        for (NBTTagCompound requirement : requirements) {
            requirementList.appendTag(requirement);
        }
        quest.setTag("requirements", requirementList);
        return quest;
    }

    private static NBTTagCompound requirementTag(UUID id, String type) {
        NBTTagCompound requirement = new NBTTagCompound();
        requirement.setString("questId", id.toString());
        requirement.setString("requirementType", type);
        return requirement;
    }

    private static NBTTagList compoundList() {
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagCompound());
        list.removeTag(0);
        return list;
    }
}
