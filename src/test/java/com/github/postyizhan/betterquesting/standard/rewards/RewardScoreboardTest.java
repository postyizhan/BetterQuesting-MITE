package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RewardScoreboardTest {

    @Nested
    class ConfigTest {

        @Test
        void newRewardHasFieldDefaults() {
            RewardScoreboard reward = new RewardScoreboard();

            assertEquals("Reputation", reward.score);
            assertEquals("dummy", reward.type);
            assertEquals(1, reward.value);
            assertTrue(reward.relative);
            assertTrue(reward.ignoreDisabled, "upstream RewardScoreboard overrides getDefaultIgnoreDisabled to true");
        }

        @Test
        void rewardReportsFactoryIdAndName() {
            RewardScoreboard reward = new RewardScoreboard();

            assertEquals(ResourceKey.parse("bq_standard:scoreboard"), reward.getFactoryID());
            assertEquals("bq_standard.reward.scoreboard", reward.getUnlocalisedName());
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            RewardScoreboard source = new RewardScoreboard();
            source.score = "kills";
            source.value = 42;
            source.relative = false;
            source.ignoreDisabled = false;

            RewardScoreboard loaded = new RewardScoreboard();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals("kills", loaded.score);
            assertEquals("dummy", loaded.type);
            assertEquals(42, loaded.value);
            assertFalse(loaded.relative);
            assertFalse(loaded.ignoreDisabled);
        }

        /**
         * Upstream {@code RewardScoreboard.writeToNBT} hardcodes the criteria name:
         * {@code json.setString("type", "dummy")} (RewardScoreboard.java:102). Whatever {@code type}
         * was read from a compound (line 93 reads it as a plain string) is never written back, so
         * a save / load round trip through NBT always ends with {@code "dummy"}. This is upstream
         * behaviour and is locked here on purpose so it is not "fixed" by accident.
         */
        @Test
        void nonDummyTypeIsWrittenBackAsDummy() {
            NBTTagCompound legacy = new NBTTagCompound();
            legacy.setString("score", "kills");
            legacy.setString("type", "kills");
            RewardScoreboard reward = new RewardScoreboard();
            reward.readFromNBT(legacy);
            assertEquals("kills", reward.type);

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            assertEquals(8, NbtCompat.getTagId(written, "type"));
            assertEquals("dummy", written.getString("type"));

            RewardScoreboard reloaded = new RewardScoreboard();
            reloaded.readFromNBT(written);
            assertEquals("dummy", reloaded.type);
            assertEquals("kills", reloaded.score);
        }

        @Test
        void defaultTypeIsWrittenAsDummy() {
            NBTTagCompound written = new RewardScoreboard().writeToNBT(new NBTTagCompound());

            assertEquals("dummy", written.getString("type"));
        }

        @Test
        void writeToNbtAlwaysWritesAllFiveKeys() {
            RewardScoreboard reward = new RewardScoreboard();
            reward.score = "kills";
            reward.value = 42;
            reward.relative = true;
            reward.ignoreDisabled = true;
            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            assertEquals(1, NbtCompat.getTagId(written, "ignoreDisabled"));
            assertTrue(written.getBoolean("ignoreDisabled"));
            assertEquals(8, NbtCompat.getTagId(written, "score"));
            assertEquals("kills", written.getString("score"));
            assertEquals(8, NbtCompat.getTagId(written, "type"));
            assertEquals("dummy", written.getString("type"));
            assertEquals(3, NbtCompat.getTagId(written, "value"));
            assertEquals(42, written.getInteger("value"));
            assertEquals(1, NbtCompat.getTagId(written, "relative"));
            assertTrue(written.getBoolean("relative"));
            assertEquals(5, written.getTags().size());
        }

        @Test
        void writeToNbtKeepsCallerCompoundKeysOutsideItsOwn() {
            NBTTagCompound target = new NBTTagCompound();
            target.setInteger("index", 7);

            NBTTagCompound written = new RewardScoreboard().writeToNBT(target);

            assertSame(target, written);
            assertEquals(7, written.getInteger("index"));
            assertTrue(written.hasKey("ignoreDisabled"));
            assertTrue(written.hasKey("score"));
            assertTrue(written.hasKey("type"));
            assertTrue(written.hasKey("value"));
            assertTrue(written.hasKey("relative"));
        }

        /**
         * Mirrors upstream {@code RewardScoreboard.readFromNBT} (RewardScoreboard.java:90-96),
         * which reads every key unconditionally, plus {@code AbstractReward.readFromNBT}
         * (AbstractReward.java:33-36), whose absent-key default is {@code getDefaultIgnoreDisabled()}.
         * An empty compound therefore yields {@code score == "Reputation"}, {@code type == ""},
         * {@code value == 1}, {@code relative == true}, {@code ignoreDisabled == true}.
         *
         * <p>{@code ignoreDisabled == true} differs from {@code RewardItem} and {@code RewardXP},
         * which read an empty compound as {@code false}: upstream {@code RewardScoreboard} overrides
         * {@code getDefaultIgnoreDisabled()} to return {@code true} (RewardScoreboard.java:52-55)
         * while those two keep the {@code AbstractReward} base value {@code false}
         * (AbstractReward.java:26-28).
         *
         * <p>Every value here happens to equal this class's field defaults. That is a coincidence:
         * the reader assigns constants for missing keys and never consults the field values, which
         * is why the reward is pre-loaded with non-default values to prove they are overwritten.
         */
        @Test
        void readingEmptyCompoundYieldsUpstreamDefaults() {
            RewardScoreboard reward = new RewardScoreboard();
            reward.score = "kills";
            reward.type = "health";
            reward.value = 99;
            reward.relative = false;
            reward.ignoreDisabled = false;

            reward.readFromNBT(new NBTTagCompound());

            assertEquals("Reputation", reward.score);
            assertEquals("", reward.type);
            assertEquals(1, reward.value);
            assertTrue(reward.relative);
            assertTrue(reward.ignoreDisabled);
        }

        /**
         * MITE's {@code getInteger} throws on a byte tag, so the reader must go through the
         * numeric-id-agnostic path and read it as a value.
         */
        @Test
        void valueAcceptsByteTag() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("value", (byte) 42);
            RewardScoreboard reward = new RewardScoreboard();

            reward.readFromNBT(byteTag);

            assertEquals(42, reward.value);
        }

        @Test
        void stringTypedValueReadsAsZero() {
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("value", "42");
            RewardScoreboard reward = new RewardScoreboard();
            reward.value = 99;

            reward.readFromNBT(stringTag);

            assertEquals(0, reward.value);
        }

        @Test
        void negativeValueRoundTripsThroughNbt() {
            RewardScoreboard source = new RewardScoreboard();
            source.value = -7;
            source.relative = false;

            RewardScoreboard loaded = new RewardScoreboard();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(-7, loaded.value);
            assertFalse(loaded.relative);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must not crash on load. {@code relative} keeps upstream's
         * {@code getBoolean} result {@code false} for a wrong type; {@code ignoreDisabled} falls
         * back to this reward's default {@code true}, like an absent key.
         */
        @Test
        void wronglyTypedBooleansReadAsFalseExceptIgnoreDisabled() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("relative", 1);
            intTag.setInteger("ignoreDisabled", 1);
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("relative", "true");
            stringTag.setString("ignoreDisabled", "true");
            RewardScoreboard fromInt = new RewardScoreboard();
            RewardScoreboard fromString = new RewardScoreboard();
            fromInt.relative = true;
            fromInt.ignoreDisabled = false;
            fromString.relative = true;
            fromString.ignoreDisabled = false;

            fromInt.readFromNBT(intTag);
            fromString.readFromNBT(stringTag);

            assertFalse(fromInt.relative);
            assertTrue(fromInt.ignoreDisabled);
            assertFalse(fromString.relative);
            assertTrue(fromString.ignoreDisabled);
        }

        @Test
        void nonStringScoreAndTypeReadAsEmpty() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("score", 1);
            intTag.setInteger("type", 1);
            RewardScoreboard reward = new RewardScoreboard();

            reward.readFromNBT(intTag);

            assertEquals("", reward.score);
            assertEquals("", reward.type);
        }

        /**
         * The {@code ignoreDisabled} key is absent here, so the value comes from upstream's
         * {@code getDefaultIgnoreDisabled()}, which {@code RewardScoreboard} overrides to
         * {@code true} (RewardScoreboard.java:52-55). {@code RewardItem} / {@code RewardXP} read the
         * same omission as {@code false} because they keep the {@code AbstractReward} base value.
         */
        @Test
        void readingUpstreamShapedCompoundWithoutIgnoreDisabledReadsTrue() {
            NBTTagCompound upstream = new NBTTagCompound();
            upstream.setString("score", "Reputation");
            upstream.setString("type", "dummy");
            upstream.setInteger("value", 1);
            upstream.setBoolean("relative", true);
            RewardScoreboard reward = new RewardScoreboard();
            reward.ignoreDisabled = false;

            reward.readFromNBT(upstream);

            assertEquals("Reputation", reward.score);
            assertEquals("dummy", reward.type);
            assertEquals(1, reward.value);
            assertTrue(reward.relative);
            assertTrue(reward.ignoreDisabled);
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesUpstreamScoreboardRegistryName() {
            assertEquals("bq_standard:scoreboard", FactoryRewardScoreboard.INSTANCE.getRegistryName().toString());
            assertEquals("bq_standard", FactoryRewardScoreboard.INSTANCE.getRegistryName().getDomain());
            assertEquals("scoreboard", FactoryRewardScoreboard.INSTANCE.getRegistryName().getPath());
        }

        @Test
        void factoryCreatesScoreboardRewards() {
            RewardScoreboard first = FactoryRewardScoreboard.INSTANCE.createNew();
            RewardScoreboard second = FactoryRewardScoreboard.INSTANCE.createNew();

            assertTrue(first instanceof RewardScoreboard);
            assertEquals("Reputation", first.score);
            assertEquals("dummy", first.type);
            assertEquals(1, first.value);
            assertTrue(first.relative);
            assertTrue(first.ignoreDisabled);
            assertNotSame(first, second);
        }

        @Test
        void loadFromDataFromEmptyCompoundYieldsUpstreamDefaults() {
            RewardScoreboard loaded = FactoryRewardScoreboard.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(loaded instanceof RewardScoreboard);
            assertEquals("Reputation", loaded.score);
            assertEquals("", loaded.type);
            assertEquals(1, loaded.value);
            assertTrue(loaded.relative);
            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void loadFromDataRebuildsConfiguration() {
            RewardScoreboard source = new RewardScoreboard();
            source.score = "kills";
            source.value = 42;
            source.relative = true;
            source.ignoreDisabled = true;

            RewardScoreboard loaded = FactoryRewardScoreboard.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardScoreboard);
            assertEquals("kills", loaded.score);
            assertEquals(42, loaded.value);
            assertTrue(loaded.relative);
            assertTrue(loaded.ignoreDisabled);
            assertEquals(FactoryRewardScoreboard.INSTANCE.getRegistryName(), loaded.getFactoryID());
        }

        @Test
        void loadFromDataKeepsFalseRelativeAndIgnoreDisabled() {
            RewardScoreboard source = new RewardScoreboard();
            source.score = "kills";
            source.relative = false;
            source.ignoreDisabled = false;

            RewardScoreboard loaded = FactoryRewardScoreboard.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardScoreboard);
            assertEquals("kills", loaded.score);
            assertFalse(loaded.relative);
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void loadFromDataKeepsNonDummyTypeFromLegacyCompound() {
            NBTTagCompound legacy = new NBTTagCompound();
            legacy.setString("score", "kills");
            legacy.setString("type", "kills");

            RewardScoreboard loaded = FactoryRewardScoreboard.INSTANCE.loadFromData(legacy);

            assertEquals("kills", loaded.type);
        }

        @Test
        void registrationIsIdempotentAndAllFourIdsResolve() {
            StandardRewardFactories.register();
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));

            StandardRewardFactories.register();
            StandardRewardFactories.register();

            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertSame(FactoryRewardScoreboard.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:scoreboard")));
            assertSame(FactoryRewardCommand.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:command")));
            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:item")));
            assertSame(FactoryRewardXP.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:xp")));
        }

        @Test
        void allFourFactoryIdsAreDistinct() {
            ResourceKey command = FactoryRewardCommand.INSTANCE.getRegistryName();
            ResourceKey scoreboard = FactoryRewardScoreboard.INSTANCE.getRegistryName();
            ResourceKey item = FactoryRewardItem.INSTANCE.getRegistryName();
            ResourceKey xp = FactoryRewardXP.INSTANCE.getRegistryName();

            assertNotEquals(command, scoreboard);
            assertNotEquals(command, item);
            assertNotEquals(command, xp);
            assertNotEquals(scoreboard, item);
            assertNotEquals(scoreboard, xp);
            assertNotEquals(item, xp);
        }

        @Test
        void registryCreatesScoreboardRewardById() {
            StandardRewardFactories.register();

            Object reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:scoreboard"));

            assertTrue(reward instanceof RewardScoreboard);
            assertEquals(FactoryRewardScoreboard.INSTANCE.getRegistryName(), ((RewardScoreboard) reward).getFactoryID());
        }

        @Test
        void registryResolvesScoreboardRewardToItsOwnFactory() {
            StandardRewardFactories.register();

            assertSame(FactoryRewardScoreboard.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardScoreboard().getFactoryID()));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardScoreboard.INSTANCE));
        }

        private long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return RewardRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
        }
    }
}
