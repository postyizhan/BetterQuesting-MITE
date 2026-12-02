package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestInstance#isUnlocked(UUID, Predicate)} to upstream
 * {@code betterquesting.questing.QuestInstance.isUnlocked(UUID)} (QuestInstance.java:328-339) and
 * {@link QuestInstance#isUnlockable(UUID, Predicate)} to upstream
 * {@code betterquesting.questing.QuestInstance.isUnlockable(UUID)} (QuestInstance.java:368-386), with the
 * prerequisite completion lookup injected by the caller instead of the QuestDatabase singleton.
 */
class QuestInstanceUnlockTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final UUID PREREQ_A = UUID.nameUUIDFromBytes("prereq-a".getBytes());
    private static final UUID PREREQ_B = UUID.nameUUIDFromBytes("prereq-b".getBytes());
    private static final UUID UNRELATED = UUID.nameUUIDFromBytes("unrelated".getBytes());

    private static QuestInstance questWith(EnumLogic logic, UUID... requirements) {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.LOGIC_QUEST, logic);
        quest.setRequirements(Arrays.asList(requirements));
        return quest;
    }

    private static Predicate<UUID> completed(UUID... ids) {
        List<UUID> done = Arrays.asList(ids);
        return id -> done.contains(id);
    }

    @Nested
    class Unlocked {
        @Test
        void noRequirementsIsUnlockedWithoutConsultingPredicate() {
            QuestInstance quest = new QuestInstance();
            AtomicInteger calls = new AtomicInteger();

            assertTrue(quest.isUnlocked(ALICE, id -> {
                calls.incrementAndGet();
                return false;
            }));
            assertEquals(0, calls.get());
        }

        @Test
        void singleRequirementWithAndLogic() {
            QuestInstance quest = questWith(EnumLogic.AND, PREREQ_A);
            assertEquals(EnumLogic.AND, quest.getProperty(NativeProps.LOGIC_QUEST));
            assertEquals(1, quest.getRequirements().size());

            assertTrue(quest.isUnlocked(ALICE, completed(PREREQ_A)));
            assertFalse(quest.isUnlocked(ALICE, completed()));
        }

        @Test
        void twoRequirementsWithOrLogic() {
            QuestInstance quest = questWith(EnumLogic.OR, PREREQ_A, PREREQ_B);
            assertEquals(2, quest.getRequirements().size());

            assertTrue(quest.isUnlocked(ALICE, completed(PREREQ_A)));
            assertTrue(quest.isUnlocked(ALICE, completed(PREREQ_B)));
            assertFalse(quest.isUnlocked(ALICE, completed()));
        }

        @Test
        void twoRequirementsWithXorLogic() {
            QuestInstance quest = questWith(EnumLogic.XOR, PREREQ_A, PREREQ_B);
            assertEquals(2, quest.getRequirements().size());

            assertTrue(quest.isUnlocked(ALICE, completed(PREREQ_A)));
            assertTrue(quest.isUnlocked(ALICE, completed(PREREQ_B)));
            assertFalse(quest.isUnlocked(ALICE, completed(PREREQ_A, PREREQ_B)));
            assertFalse(quest.isUnlocked(ALICE, completed()));
        }

        @Test
        void onlyRequirementsAreAskedAndEachOnce() {
            QuestInstance quest = questWith(EnumLogic.AND, PREREQ_A, PREREQ_B);
            AtomicInteger calls = new AtomicInteger();
            Predicate<UUID> predicate = id -> {
                calls.incrementAndGet();
                return id.equals(PREREQ_A) || id.equals(PREREQ_B) || id.equals(UNRELATED);
            };

            assertTrue(quest.isUnlocked(ALICE, predicate));
            assertEquals(2, calls.get());
        }

        @Test
        void nullUuidIsStillEvaluated() {
            QuestInstance quest = questWith(EnumLogic.AND, PREREQ_A);

            assertTrue(quest.isUnlocked(null, completed(PREREQ_A)));
            assertFalse(quest.isUnlocked(null, completed()));
        }

        @Test
        void nullPredicateIsAProgrammingError() {
            QuestInstance quest = questWith(EnumLogic.AND, PREREQ_A);

            assertThrows(IllegalArgumentException.class, () -> quest.isUnlocked(ALICE, null));
        }
    }

    @Nested
    class Unlockable {
        @Test
        void noRequirementsIsUnlockableWithoutConsultingPredicate() {
            QuestInstance quest = questWith(EnumLogic.NOR);
            AtomicInteger calls = new AtomicInteger();

            assertTrue(quest.isUnlockable(ALICE, id -> {
                calls.incrementAndGet();
                return false;
            }));
            assertEquals(0, calls.get());
        }

        @Test
        void andLogicIsTriviallyUnlockable() {
            QuestInstance quest = questWith(EnumLogic.AND, PREREQ_A, PREREQ_B);
            assertTrue(quest.getProperty(NativeProps.LOGIC_QUEST).isTrivial());

            assertTrue(quest.isUnlockable(ALICE, completed()));
            assertFalse(quest.isUnlocked(ALICE, completed()));
        }

        @Test
        void norLogicIsOnlyUnlockableWhileNothingIsComplete() {
            QuestInstance quest = questWith(EnumLogic.NOR, PREREQ_A, PREREQ_B);
            assertFalse(quest.getProperty(NativeProps.LOGIC_QUEST).isTrivial());

            assertTrue(quest.isUnlockable(ALICE, completed()));
            assertFalse(quest.isUnlockable(ALICE, completed(PREREQ_A)));
            assertFalse(quest.isUnlockable(ALICE, completed(PREREQ_A, PREREQ_B)));
        }

        @Test
        void nandLogicStaysUnlockableUntilEverythingIsComplete() {
            QuestInstance quest = questWith(EnumLogic.NAND, PREREQ_A, PREREQ_B);
            assertFalse(quest.getProperty(NativeProps.LOGIC_QUEST).isTrivial());

            assertTrue(quest.isUnlockable(ALICE, completed(PREREQ_A)));
            assertTrue(quest.isUnlockable(ALICE, completed(PREREQ_B)));
            assertFalse(quest.isUnlockable(ALICE, completed(PREREQ_A, PREREQ_B)));
        }

        @Test
        void nullUuidIsStillEvaluated() {
            QuestInstance quest = questWith(EnumLogic.NOR, PREREQ_A);

            assertTrue(quest.isUnlockable(null, completed()));
            assertFalse(quest.isUnlockable(null, completed(PREREQ_A)));
        }

        @Test
        void nullPredicateIsAProgrammingError() {
            QuestInstance quest = questWith(EnumLogic.NOR, PREREQ_A);

            assertThrows(IllegalArgumentException.class, () -> quest.isUnlockable(ALICE, null));
        }
    }
}
