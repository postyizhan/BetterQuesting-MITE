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

class RewardCommandTest {

    @Nested
    class ConfigTest {

        @Test
        void newRewardHasFieldDefaults() {
            RewardCommand reward = new RewardCommand();

            assertEquals("", reward.command);
            assertFalse(reward.hideCmd);
            assertFalse(reward.viaPlayer);
            assertTrue(reward.ignoreDisabled, "upstream RewardCommand overrides getDefaultIgnoreDisabled to true");
        }

        @Test
        void rewardReportsFactoryIdAndName() {
            RewardCommand reward = new RewardCommand();

            assertEquals(ResourceKey.parse("bq_standard:command"), reward.getFactoryID());
            assertEquals("bq_standard.reward.command", reward.getUnlocalisedName());
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            RewardCommand source = new RewardCommand();
            source.command = "say hello <player>";
            source.hideCmd = true;
            source.viaPlayer = true;
            source.ignoreDisabled = false;

            RewardCommand loaded = new RewardCommand();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals("say hello <player>", loaded.command);
            assertTrue(loaded.hideCmd);
            assertTrue(loaded.viaPlayer);
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void writeToNbtAlwaysWritesAllFourKeys() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say hello <player>";
            reward.hideCmd = true;
            reward.viaPlayer = true;
            reward.ignoreDisabled = true;
            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            assertEquals(1, NbtCompat.getTagId(written, "ignoreDisabled"));
            assertTrue(written.getBoolean("ignoreDisabled"));
            assertEquals(8, NbtCompat.getTagId(written, "command"));
            assertEquals("say hello <player>", written.getString("command"));
            assertEquals(1, NbtCompat.getTagId(written, "hideCommand"));
            assertTrue(written.getBoolean("hideCommand"));
            assertEquals(1, NbtCompat.getTagId(written, "viaPlayer"));
            assertTrue(written.getBoolean("viaPlayer"));
            assertEquals(4, written.getTags().size());
        }

        @Test
        void writeToNbtWritesDefaultBooleansAndEmptyCommandUnconditionally() {
            NBTTagCompound written = new RewardCommand().writeToNBT(new NBTTagCompound());

            assertTrue(written.hasKey("ignoreDisabled"));
            assertTrue(written.getBoolean("ignoreDisabled"));
            assertTrue(written.hasKey("command"));
            assertEquals("", written.getString("command"));
            assertTrue(written.hasKey("hideCommand"));
            assertFalse(written.getBoolean("hideCommand"));
            assertTrue(written.hasKey("viaPlayer"));
            assertFalse(written.getBoolean("viaPlayer"));
        }

        @Test
        void writeToNbtKeepsCallerCompoundKeysOutsideItsOwn() {
            NBTTagCompound target = new NBTTagCompound();
            target.setInteger("index", 7);

            NBTTagCompound written = new RewardCommand().writeToNBT(target);

            assertSame(target, written);
            assertEquals(7, written.getInteger("index"));
            assertTrue(written.hasKey("ignoreDisabled"));
            assertTrue(written.hasKey("command"));
            assertTrue(written.hasKey("hideCommand"));
            assertTrue(written.hasKey("viaPlayer"));
        }

        /**
         * Mirrors upstream {@code RewardCommand.readFromNBT} (RewardCommand.java:84-89), which
         * reads every key unconditionally, plus {@code AbstractReward.readFromNBT}
         * (AbstractReward.java:33-36), whose absent-key default is {@code getDefaultIgnoreDisabled()}.
         * An empty compound therefore yields {@code command == ""}, {@code hideCmd == false},
         * {@code viaPlayer == false}, {@code ignoreDisabled == true}.
         *
         * <p>{@code ignoreDisabled == true} differs from {@code RewardItem} and {@code RewardXP},
         * which read an empty compound as {@code false}: upstream {@code RewardCommand} overrides
         * {@code getDefaultIgnoreDisabled()} to return {@code true} (RewardCommand.java:49-52) while
         * those two keep the {@code AbstractReward} base value {@code false} (AbstractReward.java:26-28).
         *
         * <p>These happen to equal this class's field defaults. That is a coincidence: the reader
         * assigns constants for missing keys and never consults the field values, which is why the
         * reward is pre-loaded with non-default values here to prove they are overwritten.
         */
        @Test
        void readingEmptyCompoundYieldsEmptyCommandAndDefaultBooleans() {
            RewardCommand reward = new RewardCommand();
            reward.command = "say hello <player>";
            reward.hideCmd = true;
            reward.viaPlayer = true;
            reward.ignoreDisabled = false;

            reward.readFromNBT(new NBTTagCompound());

            assertEquals("", reward.command);
            assertFalse(reward.hideCmd);
            assertFalse(reward.viaPlayer);
            assertTrue(reward.ignoreDisabled);
        }

        @Test
        void nonStringCommandTagReadsAsEmpty() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("command", 42);
            RewardCommand reward = new RewardCommand();
            reward.command = "say hello <player>";

            reward.readFromNBT(intTag);

            assertEquals("", reward.command);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must not crash on load. {@code hideCommand} and {@code viaPlayer} read
         * as {@code false}; {@code ignoreDisabled} falls back to this reward's default
         * {@code true}, like an absent key.
         */
        @Test
        void intTypedBooleanKeysReadAsFalseExceptIgnoreDisabled() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("ignoreDisabled", 1);
            intTag.setInteger("hideCommand", 1);
            intTag.setInteger("viaPlayer", 1);
            RewardCommand reward = new RewardCommand();
            reward.hideCmd = true;
            reward.viaPlayer = true;
            reward.ignoreDisabled = false;

            reward.readFromNBT(intTag);

            assertTrue(reward.ignoreDisabled);
            assertFalse(reward.hideCmd);
            assertFalse(reward.viaPlayer);
        }

        @Test
        void stringTypedBooleanKeysReadAsFalseExceptIgnoreDisabled() {
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("ignoreDisabled", "true");
            stringTag.setString("hideCommand", "true");
            stringTag.setString("viaPlayer", "true");

            RewardCommand reward = new RewardCommand();
            reward.ignoreDisabled = false;
            reward.readFromNBT(stringTag);

            assertTrue(reward.ignoreDisabled);
            assertFalse(reward.hideCmd);
            assertFalse(reward.viaPlayer);
        }

        /**
         * The {@code ignoreDisabled} key is absent here, so the value comes from upstream's
         * {@code getDefaultIgnoreDisabled()}, which {@code RewardCommand} overrides to {@code true}
         * (RewardCommand.java:49-52). {@code RewardItem} / {@code RewardXP} read the same shape as
         * {@code false} because they keep the {@code AbstractReward} base value.
         */
        @Test
        void readingUpstreamShapedCompoundWithoutIgnoreDisabledReadsTrue() {
            NBTTagCompound upstream = new NBTTagCompound();
            upstream.setString("command", "/say VAR_NAME Claimed a reward");
            upstream.setBoolean("hideCommand", true);
            upstream.setBoolean("viaPlayer", true);
            RewardCommand reward = new RewardCommand();
            reward.ignoreDisabled = false;

            reward.readFromNBT(upstream);

            assertEquals("/say VAR_NAME Claimed a reward", reward.command);
            assertTrue(reward.hideCmd);
            assertTrue(reward.viaPlayer);
            assertTrue(reward.ignoreDisabled);
        }

        @Test
        void hideCmdIsReadFromHideCommandKeyNotHideCmd() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("hideCmd", true);
            RewardCommand reward = new RewardCommand();

            reward.readFromNBT(nbt);

            assertFalse(reward.hideCmd);
        }

        @Test
        void writeToNbtUsesHideCommandKeyNotHideCmd() {
            RewardCommand reward = new RewardCommand();
            reward.hideCmd = true;

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            assertFalse(written.hasKey("hideCmd"));
            assertTrue(written.getBoolean("hideCommand"));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesUpstreamCommandRegistryName() {
            assertEquals("bq_standard:command", FactoryRewardCommand.INSTANCE.getRegistryName().toString());
            assertEquals("bq_standard", FactoryRewardCommand.INSTANCE.getRegistryName().getDomain());
            assertEquals("command", FactoryRewardCommand.INSTANCE.getRegistryName().getPath());
        }

        @Test
        void factoryCreatesCommandRewards() {
            RewardCommand first = FactoryRewardCommand.INSTANCE.createNew();
            RewardCommand second = FactoryRewardCommand.INSTANCE.createNew();

            assertTrue(first instanceof RewardCommand);
            assertEquals("", first.command);
            assertFalse(first.hideCmd);
            assertFalse(first.viaPlayer);
            assertTrue(first.ignoreDisabled);
            assertNotSame(first, second);
        }

        @Test
        void loadFromDataFromEmptyCompoundYieldsDefaults() {
            RewardCommand loaded = FactoryRewardCommand.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(loaded instanceof RewardCommand);
            assertEquals("", loaded.command);
            assertFalse(loaded.hideCmd);
            assertFalse(loaded.viaPlayer);
            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void loadFromDataRebuildsConfiguration() {
            RewardCommand source = new RewardCommand();
            source.command = "say hello <player>";
            source.hideCmd = true;
            source.viaPlayer = true;
            source.ignoreDisabled = true;

            RewardCommand loaded = FactoryRewardCommand.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardCommand);
            assertEquals("say hello <player>", loaded.command);
            assertTrue(loaded.hideCmd);
            assertTrue(loaded.viaPlayer);
            assertTrue(loaded.ignoreDisabled);
            assertEquals(FactoryRewardCommand.INSTANCE.getRegistryName(), loaded.getFactoryID());
        }

        @Test
        void loadFromDataKeepsFalseIgnoreDisabled() {
            RewardCommand source = new RewardCommand();
            source.command = "say hello <player>";
            source.ignoreDisabled = false;

            RewardCommand loaded = FactoryRewardCommand.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardCommand);
            assertEquals("say hello <player>", loaded.command);
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void registrationIsIdempotentAndAllFourIdsResolve() {
            StandardRewardFactories.register();
            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));

            StandardRewardFactories.register();
            StandardRewardFactories.register();

            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertSame(FactoryRewardCommand.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:command")));
            assertSame(FactoryRewardScoreboard.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:scoreboard")));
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
        void registryCreatesCommandRewardById() {
            StandardRewardFactories.register();

            Object reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:command"));

            assertTrue(reward instanceof RewardCommand);
            assertEquals(FactoryRewardCommand.INSTANCE.getRegistryName(), ((RewardCommand) reward).getFactoryID());
        }

        @Test
        void registryResolvesCommandRewardToItsOwnFactory() {
            StandardRewardFactories.register();

            assertSame(FactoryRewardCommand.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardCommand().getFactoryID()));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardCommand.INSTANCE));
        }

        private long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return RewardRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
        }
    }
}
