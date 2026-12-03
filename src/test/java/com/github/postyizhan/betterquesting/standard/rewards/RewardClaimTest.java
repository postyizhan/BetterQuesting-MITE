package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RewardClaimTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";

    /** One recorded giveItem call. */
    static final class Given {
        final String itemId;
        final int meta;
        final int amount;
        final NBTTagCompound tags;

        Given(String itemId, int meta, int amount, NBTTagCompound tags) {
            this.itemId = itemId;
            this.meta = meta;
            this.amount = amount;
            this.tags = tags;
        }
    }

    /** One recorded runCommand call. */
    static final class Command {
        final String command;
        final boolean asPlayer;

        Command(String command, boolean asPlayer) {
            this.command = command;
            this.asPlayer = asPlayer;
        }
    }

    /** One recorded setScore call. */
    static final class Score {
        final String name;
        final int value;
        final boolean relative;

        Score(String name, int value, boolean relative) {
            this.name = name;
            this.value = value;
            this.relative = relative;
        }
    }

    /** One recorded completeQuest call. */
    static final class Completion {
        final UUID questId;
        final long timestamp;

        Completion(UUID questId, long timestamp) {
            this.questId = questId;
            this.timestamp = timestamp;
        }
    }

    /**
     * Records every call; giveItem answers by position (default true), grantXp by a flag, the
     * other capabilities by a flag each. {@code nowMillis} returns a fixed {@link #NOW}.
     */
    static final class RecordingTarget implements RewardClaimTarget {
        static final long NOW = 1234L;

        final List<Given> given = new ArrayList<>();
        final List<Long> xpCalls = new ArrayList<>();
        final List<Command> commands = new ArrayList<>();
        final List<Score> scores = new ArrayList<>();
        final List<Completion> completions = new ArrayList<>();
        /** Result of giveItem for the n-th call; an index past the end answers {@code defaultGive}. */
        final List<Boolean> giveResults = new ArrayList<>();
        boolean defaultGive = true;
        boolean xpResult = true;
        boolean commandResult = true;
        boolean scoreResult = true;
        boolean completeResult = true;

        @Override
        public UUID playerId() {
            return PLAYER;
        }

        @Override
        public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) {
            int index = given.size();
            given.add(new Given(itemId, meta, amount, tags));
            return index < giveResults.size() ? giveResults.get(index) : defaultGive;
        }

        @Override
        public boolean grantXp(long xp) {
            xpCalls.add(xp);
            return xpResult;
        }

        @Override
        public boolean runCommand(String command, boolean asPlayer) {
            commands.add(new Command(command, asPlayer));
            return commandResult;
        }

        @Override
        public boolean setScore(String scoreName, int value, boolean relative) {
            scores.add(new Score(scoreName, value, relative));
            return scoreResult;
        }

        @Override
        public boolean completeQuest(UUID questId, long timestamp) {
            completions.add(new Completion(questId, timestamp));
            return completeResult;
        }

        @Override
        public long nowMillis() {
            return NOW;
        }
    }

    @Nested
    class RewardItemClaim {

        @Test
        void allItemsGivenReturnsTrueAndForwardsEveryArgument() {
            RewardItem reward = new RewardItem();
            ItemTypeSpec first = specOf(STONE, 0, 5);
            ItemTypeSpec second = specOf(LOG, 2, 3);
            second.tags.setString("display", "Oak");
            reward.items.add(first);
            reward.items.add(second);
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(2, target.given.size());
            assertEquals(STONE, target.given.get(0).itemId);
            assertEquals(0, target.given.get(0).meta);
            assertEquals(5, target.given.get(0).amount);
            // The reward now forwards a detached copy so VAR_NAME / VAR_UUID substitution
            // can never mutate the persisted template (see RewardTagSubstitution.substitute).
            assertEquals(first.tags, target.given.get(0).tags);
            assertTrue(first.tags.getTags().isEmpty());
            assertEquals(LOG, target.given.get(1).itemId);
            assertEquals(2, target.given.get(1).meta);
            assertEquals(3, target.given.get(1).amount);
            assertEquals(second.tags, target.given.get(1).tags);
            assertEquals(1, second.tags.getTags().size());
            assertEquals("Oak", target.given.get(1).tags.getString("display"));
            assertTrue(target.xpCalls.isEmpty());
        }

        @Test
        void secondItemFailingReturnsFalseButBothCallsHappened() {
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 0, 5));
            reward.items.add(specOf(LOG, 2, 3));
            RecordingTarget target = new RecordingTarget();
            target.giveResults.add(true);
            target.giveResults.add(false);

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(2, target.given.size());
            assertEquals(STONE, target.given.get(0).itemId);
            assertEquals(LOG, target.given.get(1).itemId);
        }

        @Test
        void firstItemFailingStillHandsOutTheRest() {
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 0, 5));
            reward.items.add(specOf(LOG, 2, 3));
            RecordingTarget target = new RecordingTarget();
            target.giveResults.add(false);

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(2, target.given.size());
            assertEquals(LOG, target.given.get(1).itemId);
            assertEquals(3, target.given.get(1).amount);
        }

        @Test
        void emptyListReturnsTrueWithoutCallingTheTarget() {
            RecordingTarget target = new RecordingTarget();

            assertTrue(new RewardItem().claim(PLAYER, target));

            assertTrue(target.given.isEmpty());
            assertTrue(target.xpCalls.isEmpty());
        }

        @Test
        void nullPlayerIdReturnsFalseWithoutCallingTheTarget() {
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 0, 5));
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(null, target));

            assertTrue(target.given.isEmpty());
        }

        @Test
        void nullTargetReturnsFalse() {
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 0, 5));

            assertFalse(reward.claim(PLAYER, null));
        }

        @Test
        void nullTagsAreForwardedAsNull() {
            RewardItem reward = new RewardItem();
            ItemTypeSpec spec = specOf(STONE, 0, 1);
            spec.tags = null;
            reward.items.add(spec);
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.given.size());
            assertNull(target.given.get(0).tags);
        }

        @Test
        void canClaimUsesTheDefaultTrue() {
            assertTrue(new RewardItem().canClaim(PLAYER));
            assertTrue(new RewardItem().canClaim(null));
        }
    }

    @Nested
    class RewardXPClaim {

        @Test
        void rawAmountIsGrantedAsIs() {
            RewardXP reward = new RewardXP();
            reward.levels = false;
            reward.amount = 42;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(42L, target.xpCalls.get(0));
            assertTrue(target.given.isEmpty());
        }

        @Test
        void levelsAreConvertedThroughXpCurve() {
            RewardXP reward = new RewardXP();
            reward.levels = true;
            reward.amount = 16;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(352L, target.xpCalls.get(0));
        }

        @Test
        void zeroLevelsGrantZero() {
            RewardXP reward = new RewardXP();
            reward.levels = true;
            reward.amount = 0;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(0L, target.xpCalls.get(0));
        }

        @Test
        void negativeLevelsGrantZeroAndReturnTheTargetResult() {
            // XpCurve.levelXp returns 0 for a negative level, so a negative level reward is
            // equivalent to granting nothing: grantXp(0) is called and its result is returned.
            RewardXP reward = new RewardXP();
            reward.levels = true;
            reward.amount = -3;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(0L, target.xpCalls.get(0));
            assertTrue(target.given.isEmpty());
        }

        @Test
        void negativeLevelsPassTheTargetFailureThrough() {
            // Same as above: the single grantXp(0) call decides, so a target answering false
            // for 0 makes the claim false.
            RewardXP reward = new RewardXP();
            reward.levels = true;
            reward.amount = -3;
            RecordingTarget target = new RecordingTarget();
            target.xpResult = false;

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(0L, target.xpCalls.get(0));
        }

        @Test
        void negativeRawAmountIsClampedToZero() {
            RewardXP reward = new RewardXP();
            reward.levels = false;
            reward.amount = -7;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(0L, target.xpCalls.get(0));
        }

        @Test
        void grantXpFailureIsReturned() {
            RewardXP reward = new RewardXP();
            reward.levels = false;
            reward.amount = 42;
            RecordingTarget target = new RecordingTarget();
            target.xpResult = false;

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(1, target.xpCalls.size());
            assertEquals(42L, target.xpCalls.get(0));
        }

        @Test
        void nullArgumentsReturnFalseWithoutCallingTheTarget() {
            RewardXP reward = new RewardXP();
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(null, target));
            assertFalse(reward.claim(PLAYER, null));

            assertTrue(target.xpCalls.isEmpty());
            assertTrue(target.given.isEmpty());
        }

        @Test
        void canClaimUsesTheDefaultTrue() {
            assertTrue(new RewardXP().canClaim(PLAYER));
        }
    }

    @Nested
    class RewardCommandClaim {

        @Test
        void commandIsForwardedWithViaPlayerFalse() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say hi";
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.commands.size());
            assertEquals("say hi", target.commands.get(0).command);
            assertFalse(target.commands.get(0).asPlayer);
            assertNothingButCommands(target);
        }

        @Test
        void viaPlayerIsForwardedAsTrue() {
            RewardCommand reward = new RewardCommand();
            reward.command = "give VAR_NAME bread 1";
            reward.viaPlayer = true;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.commands.size());
            assertEquals("give VAR_NAME bread 1", target.commands.get(0).command);
            assertTrue(target.commands.get(0).asPlayer);
        }

        @Test
        void commandIsForwardedVerbatimWithoutVariableSubstitution() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say VAR_NAME VAR_UUID";
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals("say VAR_NAME VAR_UUID", target.commands.get(0).command);
        }

        @Test
        void runCommandFailureIsReturned() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say hi";
            RecordingTarget target = new RecordingTarget();
            target.commandResult = false;

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(1, target.commands.size());
            assertEquals("say hi", target.commands.get(0).command);
        }

        @Test
        void nullPlayerIdReturnsFalseWithoutCallingTheTarget() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say hi";
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(null, target));

            assertTrue(target.commands.isEmpty());
        }

        @Test
        void nullTargetReturnsFalse() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say hi";

            assertFalse(reward.claim(PLAYER, null));
        }

        @Test
        void bareTargetMakesTheClaimFalse() {
            assertFalse(new RewardCommand().claim(PLAYER, new RewardClaimTarget() {}));
        }
    }

    @Nested
    class RewardScoreboardClaim {

        private RewardScoreboard rewardOf(String score, int value, boolean relative) {
            RewardScoreboard reward = new RewardScoreboard();
            reward.score = score;
            reward.value = value;
            reward.relative = relative;
            return reward;
        }

        @Test
        void scoreValueAndRelativeAreForwarded() {
            RecordingTarget target = new RecordingTarget();

            assertTrue(rewardOf("kills", 7, true).claim(PLAYER, target));

            assertEquals(1, target.scores.size());
            assertEquals("kills", target.scores.get(0).name);
            assertEquals(7, target.scores.get(0).value);
            assertTrue(target.scores.get(0).relative);
            assertNothingButScores(target);
        }

        @Test
        void absoluteScoreIsForwardedWithRelativeFalse() {
            RecordingTarget target = new RecordingTarget();

            assertTrue(rewardOf("deaths", 0, false).claim(PLAYER, target));

            assertEquals(1, target.scores.size());
            assertEquals("deaths", target.scores.get(0).name);
            assertEquals(0, target.scores.get(0).value);
            assertFalse(target.scores.get(0).relative);
        }

        @Test
        void setScoreFailureIsReturned() {
            RecordingTarget target = new RecordingTarget();
            target.scoreResult = false;

            assertFalse(rewardOf("kills", 7, true).claim(PLAYER, target));

            assertEquals(1, target.scores.size());
            assertEquals("kills", target.scores.get(0).name);
        }

        @Test
        void nullPlayerIdReturnsFalseWithoutCallingTheTarget() {
            RecordingTarget target = new RecordingTarget();

            assertFalse(rewardOf("kills", 7, true).claim(null, target));

            assertTrue(target.scores.isEmpty());
        }

        @Test
        void nullTargetReturnsFalse() {
            assertFalse(rewardOf("kills", 7, true).claim(PLAYER, null));
        }

        @Test
        void bareTargetMakesTheClaimFalse() {
            assertFalse(rewardOf("kills", 7, true).claim(PLAYER, new RewardClaimTarget() {}));
        }
    }

    @Nested
    class RewardQuestCompletionClaim {

        private static final UUID QUEST = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

        @Test
        void questIdIsCompletedWithTheTargetsClock() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.completions.size());
            assertEquals(QUEST, target.completions.get(0).questId);
            assertEquals(1234L, target.completions.get(0).timestamp);
            assertNothingButCompletions(target);
        }

        @Test
        void isSilentDoesNotChangeTheCallOrTheResult() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST;
            reward.isSilent = true;
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.completions.size());
            assertEquals(QUEST, target.completions.get(0).questId);
            assertEquals(1234L, target.completions.get(0).timestamp);
        }

        @Test
        void completeQuestFailureIsReturned() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST;
            RecordingTarget target = new RecordingTarget();
            target.completeResult = false;

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(1, target.completions.size());
            assertEquals(QUEST, target.completions.get(0).questId);
        }

        @Test
        void nullQuestNumReturnsFalseWithoutCallingTheTarget() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = null;
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(PLAYER, target));

            assertTrue(target.completions.isEmpty());
        }

        @Test
        void nullPlayerIdReturnsFalseWithoutCallingTheTarget() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST;
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(null, target));

            assertTrue(target.completions.isEmpty());
        }

        @Test
        void nullTargetReturnsFalse() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST;

            assertFalse(reward.claim(PLAYER, null));
        }

        @Test
        void bareTargetMakesTheClaimFalse() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST;

            assertFalse(reward.claim(PLAYER, new RewardClaimTarget() {}));
        }
    }

    @Nested
    class RewardChoiceClaim {

        private RewardChoice rewardOfThree() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 5));
            reward.choices.add(specOf(LOG, 2, 3));
            reward.choices.add(specOf("minecraft:bread", 0, 1));
            return reward;
        }

        @Test
        void recordedSelectionIsGiven() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 1);
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.given.size());
            assertEquals(LOG, target.given.get(0).itemId);
            assertEquals(2, target.given.get(0).meta);
            assertEquals(3, target.given.get(0).amount);
            // A detached, substituted copy is forwarded now; see RewardTagSubstitution.
            assertEquals(reward.choices.get(1).tags, target.given.get(0).tags);
            assertNotSame(reward.choices.get(1).tags, target.given.get(0).tags);
            assertNothingButGiven(target);
        }

        @Test
        void giveItemFailureIsReturned() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 1);
            RecordingTarget target = new RecordingTarget();
            target.defaultGive = false;

            assertFalse(reward.claim(PLAYER, target));

            assertEquals(1, target.given.size());
            assertEquals(LOG, target.given.get(0).itemId);
        }

        @Test
        void noSelectionReturnsFalseWithoutCallingTheTarget() {
            RewardChoice reward = rewardOfThree();
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(PLAYER, target));

            assertTrue(target.given.isEmpty());
        }

        @Test
        void negativeSelectionReturnsFalseWithoutCallingTheTarget() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, -1);
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(PLAYER, target));

            assertTrue(target.given.isEmpty());
        }

        @Test
        void selectionOfAnotherPlayerReturnsFalseWithoutCallingTheTarget() {
            UUID other = UUID.fromString("00000000-0000-0000-0000-000000000002");
            RewardChoice reward = rewardOfThree();
            reward.setSelection(other, 1);
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(PLAYER, target));

            assertTrue(target.given.isEmpty());
        }

        @Test
        void selectionPastTheEndReturnsFalseWithoutCallingTheTarget() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 3);
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(PLAYER, target));

            assertTrue(target.given.isEmpty());
        }

        @Test
        void firstAndLastIndexAreAccepted() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 0);
            RecordingTarget first = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, first));

            assertEquals(1, first.given.size());
            assertEquals(STONE, first.given.get(0).itemId);

            reward.setSelection(PLAYER, 2);
            RecordingTarget last = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, last));

            assertEquals(1, last.given.size());
            assertEquals("minecraft:bread", last.given.get(0).itemId);
            assertEquals(1, last.given.get(0).amount);
        }

        @Test
        void latestSelectionWins() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 0);
            reward.setSelection(PLAYER, 1);
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.claim(PLAYER, target));

            assertEquals(1, target.given.size());
            assertEquals(LOG, target.given.get(0).itemId);
        }

        @Test
        void nullPlayerIdReturnsFalseWithoutCallingTheTarget() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 1);
            RecordingTarget target = new RecordingTarget();

            assertFalse(reward.claim(null, target));

            assertTrue(target.given.isEmpty());
        }

        @Test
        void nullTargetReturnsFalse() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 1);

            assertFalse(reward.claim(PLAYER, null));
        }

        @Test
        void bareTargetMakesTheClaimFalseWithoutGiving() {
            RewardChoice reward = rewardOfThree();
            reward.setSelection(PLAYER, 1);

            assertFalse(reward.claim(PLAYER, new RewardClaimTarget() {}));
        }
    }

    @Nested
    class DefaultMethods {

        @Test
        void unimplementedRewardClaimsNothingAndCanBeClaimed() {
            IReward reward = new IReward() {
                @Override
                public String getUnlocalisedName() {
                    return "test.reward";
                }

                @Override
                public ResourceKey getFactoryID() {
                    return ResourceKey.parse("test:reward");
                }

                @Override
                public void readFromNBT(NBTTagCompound nbt) {}

                @Override
                public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
                    return nbt;
                }
            };
            RecordingTarget target = new RecordingTarget();

            assertTrue(reward.canClaim(PLAYER));
            assertTrue(reward.canClaim(null));
            assertFalse(reward.claim(PLAYER, target));

            assertTrue(target.given.isEmpty());
            assertTrue(target.xpCalls.isEmpty());
        }

        @Test
        void bareTargetAnswersCannotDo() {
            RewardClaimTarget target = new RewardClaimTarget() {};

            assertNull(target.playerId());
            assertEquals("", target.playerName());
            assertFalse(target.giveItem(STONE, 0, 1, null));
            assertFalse(target.grantXp(1L));
            assertFalse(target.runCommand("say hi", false));
            assertFalse(target.setScore("kills", 7, true));
            assertFalse(target.completeQuest(PLAYER, 1234L));
            assertEquals(0L, target.nowMillis());
        }

        @Test
        void rewardsFailAgainstBareTargetInsteadOfFakingSuccess() {
            RewardItem items = new RewardItem();
            items.items.add(specOf(STONE, 0, 5));
            RewardXP xp = new RewardXP();
            RewardQuestCompletion completion = new RewardQuestCompletion();
            completion.questNum = PLAYER;
            RewardClaimTarget bare = new RewardClaimTarget() {};

            assertFalse(items.claim(PLAYER, bare));
            assertFalse(xp.claim(PLAYER, bare));
            assertFalse(new RewardCommand().claim(PLAYER, bare));
            assertFalse(new RewardScoreboard().claim(PLAYER, bare));
            assertFalse(completion.claim(PLAYER, bare));
        }
    }

    /** Asserts that none of the capabilities the other reward kinds use was touched. */
    private static void assertNothingButCommands(RecordingTarget target) {
        assertTrue(target.given.isEmpty());
        assertTrue(target.xpCalls.isEmpty());
        assertTrue(target.scores.isEmpty());
            assertTrue(target.completions.isEmpty());
        }


    private static void assertNothingButScores(RecordingTarget target) {
        assertTrue(target.given.isEmpty());
        assertTrue(target.xpCalls.isEmpty());
        assertTrue(target.commands.isEmpty());
            assertTrue(target.completions.isEmpty());
        }


    private static void assertNothingButCompletions(RecordingTarget target) {
        assertTrue(target.given.isEmpty());
        assertTrue(target.xpCalls.isEmpty());
        assertTrue(target.commands.isEmpty());
        assertTrue(target.scores.isEmpty());
    }

    private static void assertNothingButGiven(RecordingTarget target) {
        assertTrue(target.xpCalls.isEmpty());
        assertTrue(target.commands.isEmpty());
        assertTrue(target.scores.isEmpty());
        assertTrue(target.completions.isEmpty());
    }

    private static ItemTypeSpec specOf(String itemId, int meta, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.meta = meta;
        spec.amount = amount;
        return spec;
    }
}
