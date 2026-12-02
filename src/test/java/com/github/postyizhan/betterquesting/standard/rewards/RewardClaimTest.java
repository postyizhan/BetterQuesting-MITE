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

    /** Records every call; giveItem answers by position (default true), grantXp by a flag. */
    static final class RecordingTarget implements RewardClaimTarget {
        final List<Given> given = new ArrayList<>();
        final List<Long> xpCalls = new ArrayList<>();
        /** Result of giveItem for the n-th call; an index past the end answers {@code defaultGive}. */
        final List<Boolean> giveResults = new ArrayList<>();
        boolean defaultGive = true;
        boolean xpResult = true;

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
            assertSame(first.tags, target.given.get(0).tags);
            assertTrue(first.tags.getTags().isEmpty());
            assertEquals(LOG, target.given.get(1).itemId);
            assertEquals(2, target.given.get(1).meta);
            assertEquals(3, target.given.get(1).amount);
            assertSame(second.tags, target.given.get(1).tags);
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
        }

        @Test
        void rewardsFailAgainstBareTargetInsteadOfFakingSuccess() {
            RewardItem items = new RewardItem();
            items.items.add(specOf(STONE, 0, 5));
            RewardXP xp = new RewardXP();
            RewardClaimTarget bare = new RewardClaimTarget() {};

            assertFalse(items.claim(PLAYER, bare));
            assertFalse(xp.claim(PLAYER, bare));
        }
    }

    private static ItemTypeSpec specOf(String itemId, int meta, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.meta = meta;
        spec.amount = amount;
        return spec;
    }
}
