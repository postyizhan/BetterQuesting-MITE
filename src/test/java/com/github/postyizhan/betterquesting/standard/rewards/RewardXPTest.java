package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RewardXPTest {

    @Nested
    class ConfigTest {

        @Test
        void newRewardHasUpstreamFieldDefaults() {
            RewardXP reward = new RewardXP();

            assertEquals(1, reward.amount);
            assertTrue(reward.levels);
            assertFalse(reward.ignoreDisabled);
        }

        @Test
        void rewardReportsFactoryIdAndName() {
            RewardXP reward = new RewardXP();

            assertEquals(ResourceKey.parse("bq_standard:xp"), reward.getFactoryID());
            assertEquals("bq_standard.reward.xp", reward.getUnlocalisedName());
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            RewardXP source = new RewardXP();
            source.amount = 42;
            source.levels = false;
            source.ignoreDisabled = true;

            RewardXP loaded = new RewardXP();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(42, loaded.amount);
            assertFalse(loaded.levels);
            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void writeToNbtAlwaysWritesAllThreeKeys() {
            NBTTagCompound written = new RewardXP().writeToNBT(new NBTTagCompound());

            assertEquals(1, NbtCompat.getTagId(written, "ignoreDisabled"));
            assertFalse(written.getBoolean("ignoreDisabled"));
            assertEquals(3, NbtCompat.getTagId(written, "amount"));
            assertEquals(1, written.getInteger("amount"));
            assertEquals(1, NbtCompat.getTagId(written, "isLevels"));
            assertTrue(written.getBoolean("isLevels"));
            assertEquals(3, written.getTags().size());
        }

        @Test
        void writeToNbtKeepsCallerCompoundKeysOutsideItsOwn() {
            NBTTagCompound target = new NBTTagCompound();
            target.setInteger("index", 7);

            NBTTagCompound written = new RewardXP().writeToNBT(target);

            assertSame(target, written);
            assertEquals(7, written.getInteger("index"));
            assertTrue(written.hasKey("ignoreDisabled"));
            assertTrue(written.hasKey("amount"));
            assertTrue(written.hasKey("isLevels"));
        }

        /**
         * Mirrors upstream {@code RewardXP.readFromNBT} (RewardXP.java:48-52), which reads
         * {@code amount} with {@code getInteger} and {@code levels} with {@code getBoolean}
         * unconditionally, plus {@code AbstractReward.readFromNBT} (AbstractReward.java:33-36)
         * whose absent-key default is {@code getDefaultIgnoreDisabled() == false}. So an empty
         * compound yields {@code amount == 0}, {@code levels == false},
         * {@code ignoreDisabled == false}, unlike the field defaults {@code 1} / {@code true}.
         * This is the upstream contract, not a bug.
         */
        @Test
        void readingEmptyCompoundYieldsZeroFalseFalse() {
            RewardXP reward = new RewardXP();
            reward.amount = 99;
            reward.levels = false;
            reward.ignoreDisabled = true;

            reward.readFromNBT(new NBTTagCompound());

            assertEquals(0, reward.amount);
            assertFalse(reward.levels);
            assertFalse(reward.ignoreDisabled);
        }

        /**
         * MITE's {@code getInteger} throws on a byte tag, so the reader must go through the
         * numeric-id-agnostic path and read it as a value.
         */
        @Test
        void amountAcceptsByteTag() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("amount", (byte) 42);
            RewardXP reward = new RewardXP();

            reward.readFromNBT(byteTag);

            assertEquals(42, reward.amount);
        }

        @Test
        void amountAcceptsShortAndLongTags() {
            NBTTagCompound shortTag = new NBTTagCompound();
            shortTag.setShort("amount", (short) 300);
            NBTTagCompound longTag = new NBTTagCompound();
            longTag.setLong("amount", 4294967338L);
            RewardXP fromShort = new RewardXP();
            RewardXP fromLong = new RewardXP();

            fromShort.readFromNBT(shortTag);
            fromLong.readFromNBT(longTag);

            assertEquals(300, fromShort.amount);
            assertEquals(42, fromLong.amount);
        }

        @Test
        void stringAmountReadsAsZero() {
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("amount", "42");
            RewardXP reward = new RewardXP();
            reward.amount = 99;

            reward.readFromNBT(stringTag);

            assertEquals(0, reward.amount);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must read as {@code false} instead of crashing on load.
         */
        @Test
        void wronglyTypedBooleansReadAsFalse() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("isLevels", 1);
            intTag.setInteger("ignoreDisabled", 1);
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("isLevels", "true");
            stringTag.setString("ignoreDisabled", "true");
            RewardXP fromInt = new RewardXP();
            RewardXP fromString = new RewardXP();
            fromInt.levels = true;
            fromInt.ignoreDisabled = true;
            fromString.levels = true;
            fromString.ignoreDisabled = true;

            fromInt.readFromNBT(intTag);
            fromString.readFromNBT(stringTag);

            assertFalse(fromInt.levels);
            assertFalse(fromInt.ignoreDisabled);
            assertFalse(fromString.levels);
            assertFalse(fromString.ignoreDisabled);
        }

        @Test
        void readingUpstreamShapedCompoundWithoutIgnoreDisabledReadsFalse() {
            NBTTagCompound upstream = new NBTTagCompound();
            upstream.setInteger("amount", 42);
            upstream.setBoolean("isLevels", true);
            RewardXP reward = new RewardXP();

            reward.readFromNBT(upstream);

            assertEquals(42, reward.amount);
            assertTrue(reward.levels);
            assertFalse(reward.ignoreDisabled);
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesUpstreamXpRegistryName() {
            assertEquals("bq_standard:xp", FactoryRewardXP.INSTANCE.getRegistryName().toString());
            assertEquals("bq_standard", FactoryRewardXP.INSTANCE.getRegistryName().getDomain());
            assertEquals("xp", FactoryRewardXP.INSTANCE.getRegistryName().getPath());
        }

        @Test
        void factoryCreatesXpRewards() {
            RewardXP first = FactoryRewardXP.INSTANCE.createNew();
            RewardXP second = FactoryRewardXP.INSTANCE.createNew();

            assertTrue(first instanceof RewardXP);
            assertEquals(1, first.amount);
            assertTrue(first.levels);
            assertFalse(first.ignoreDisabled);
            assertNotSame(first, second);
        }

        @Test
        void loadFromDataFromEmptyCompoundYieldsZeroFalseFalse() {
            RewardXP loaded = FactoryRewardXP.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(loaded instanceof RewardXP);
            assertEquals(0, loaded.amount);
            assertFalse(loaded.levels);
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void loadFromDataRebuildsConfiguration() {
            RewardXP source = new RewardXP();
            source.amount = 42;
            source.levels = false;
            source.ignoreDisabled = true;

            RewardXP loaded = FactoryRewardXP.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardXP);
            assertEquals(42, loaded.amount);
            assertFalse(loaded.levels);
            assertTrue(loaded.ignoreDisabled);
            assertEquals(FactoryRewardXP.INSTANCE.getRegistryName(), loaded.getFactoryID());
        }

        @Test
        void registrationIsIdempotentTogetherWithRewardItem() {
            StandardRewardFactories.register();
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertEquals(1, countRegistrations("bq_standard:item"));

            StandardRewardFactories.register();
            StandardRewardFactories.register();

            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertEquals(1, countRegistrations("bq_standard:item"));
        }

        @Test
        void bothFactoryIdsAreDistinctAndResolvableFromRegistry() {
            StandardRewardFactories.register();

            ResourceKey itemId = FactoryRewardItem.INSTANCE.getRegistryName();
            ResourceKey xpId = FactoryRewardXP.INSTANCE.getRegistryName();
            assertNotEquals(itemId, xpId);
            assertNotEquals(itemId.toString(), xpId.toString());
            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(itemId));
            assertSame(FactoryRewardXP.INSTANCE, RewardRegistry.INSTANCE.getFactory(xpId));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardItem.INSTANCE));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardXP.INSTANCE));
        }

        @Test
        void registryCreatesXpRewardById() {
            StandardRewardFactories.register();

            Object reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:xp"));

            assertTrue(reward instanceof RewardXP);
            assertEquals(FactoryRewardXP.INSTANCE.getRegistryName(), ((RewardXP) reward).getFactoryID());
        }

        @Test
        void registryResolvesEachRewardToItsOwnFactory() {
            StandardRewardFactories.register();

            assertSame(FactoryRewardXP.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardXP().getFactoryID()));
            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardItem().getFactoryID()));
        }

        private long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return RewardRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
        }
    }
}
