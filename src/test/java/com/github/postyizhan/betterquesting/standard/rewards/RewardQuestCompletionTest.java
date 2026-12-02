package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RewardQuestCompletionTest {
    private static final UUID QUEST_ID = UUID.fromString("00000001-0000-0001-0000-000000000005");

    @Nested
    class ConfigTest {

        @Test
        void newRewardHasUpstreamFieldDefaults() {
            RewardQuestCompletion reward = new RewardQuestCompletion();

            assertNull(reward.questNum);
            assertFalse(reward.isSilent);
            assertTrue(reward.ignoreDisabled, "upstream RewardQuestCompletion overrides getDefaultIgnoreDisabled to true");
        }

        @Test
        void rewardReportsFactoryIdAndName() {
            RewardQuestCompletion reward = new RewardQuestCompletion();

            assertEquals(ResourceKey.parse("bq_standard:questcompletion"), reward.getFactoryID());
            assertEquals("bq_standard.reward.questcompletion", reward.getUnlocalisedName());
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            RewardQuestCompletion source = new RewardQuestCompletion();
            source.questNum = QUEST_ID;
            source.isSilent = true;
            source.ignoreDisabled = false;

            NBTTagCompound written = source.writeToNBT(new NBTTagCompound());

            assertEquals(8, NbtCompat.getTagId(written, "questID"));
            assertEquals(UuidConverter.encodeUuid(QUEST_ID), written.getString("questID"));

            RewardQuestCompletion loaded = new RewardQuestCompletion();
            loaded.readFromNBT(written);

            assertEquals(QUEST_ID, loaded.questNum);
            assertTrue(loaded.isSilent);
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void isSilentFalseRoundTripsThroughNbt() {
            RewardQuestCompletion source = new RewardQuestCompletion();
            source.questNum = QUEST_ID;
            source.isSilent = false;
            source.ignoreDisabled = true;

            RewardQuestCompletion loaded = new RewardQuestCompletion();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(QUEST_ID, loaded.questNum);
            assertFalse(loaded.isSilent);
            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void isSilentTrueRoundTripsThroughNbt() {
            RewardQuestCompletion source = new RewardQuestCompletion();
            source.isSilent = true;

            RewardQuestCompletion loaded = new RewardQuestCompletion();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded.isSilent);
        }

        @Test
        void nullQuestWritesEmptyStringAndReadsBackNull() {
            RewardQuestCompletion source = new RewardQuestCompletion();

            NBTTagCompound written = source.writeToNBT(new NBTTagCompound());

            assertTrue(written.hasKey("questID"));
            assertEquals(8, NbtCompat.getTagId(written, "questID"));
            assertEquals("", written.getString("questID"));

            RewardQuestCompletion loaded = new RewardQuestCompletion();
            loaded.questNum = QUEST_ID;
            loaded.readFromNBT(written);

            assertNull(loaded.questNum);
        }

        @Test
        void writeToNbtAlwaysWritesThreeKeys() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST_ID;
            reward.isSilent = true;
            reward.ignoreDisabled = false;
            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            assertEquals(1, NbtCompat.getTagId(written, "ignoreDisabled"));
            assertFalse(written.getBoolean("ignoreDisabled"));
            assertEquals(1, NbtCompat.getTagId(written, "isSilent"));
            assertTrue(written.getBoolean("isSilent"));
            assertEquals(8, NbtCompat.getTagId(written, "questID"));
            assertEquals(UuidConverter.encodeUuid(QUEST_ID), written.getString("questID"));
            assertEquals(3, written.getTags().size());
        }

        @Test
        void writeToNbtNeverWritesLegacyQuestKey() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = UuidConverter.convertLegacyId(5);

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            assertFalse(written.hasKey("quest"));
            assertEquals(UuidConverter.encodeUuid(UuidConverter.convertLegacyId(5)), written.getString("questID"));
        }

        @Test
        void writeToNbtKeepsCallerCompoundKeysOutsideItsOwn() {
            NBTTagCompound target = new NBTTagCompound();
            target.setInteger("index", 7);

            NBTTagCompound written = new RewardQuestCompletion().writeToNBT(target);

            assertSame(target, written);
            assertEquals(7, written.getInteger("index"));
            assertTrue(written.hasKey("ignoreDisabled"));
            assertTrue(written.hasKey("isSilent"));
            assertTrue(written.hasKey("questID"));
        }

        /**
         * Mirrors upstream {@code RewardQuestCompletion.readFromNBT} (RewardQuestCompletion.java:83-96)
         * plus {@code AbstractReward.readFromNBT} (AbstractReward.java:33-36), whose absent-key
         * default is {@code getDefaultIgnoreDisabled()}, overridden to {@code true} by this reward
         * (RewardQuestCompletion.java:47-50). The reward is pre-loaded with non-default values to
         * prove the reader overwrites them rather than keeping field state.
         */
        @Test
        void readingEmptyCompoundYieldsDefaults() {
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST_ID;
            reward.isSilent = true;
            reward.ignoreDisabled = false;

            reward.readFromNBT(new NBTTagCompound());

            assertNull(reward.questNum);
            assertFalse(reward.isSilent);
            assertTrue(reward.ignoreDisabled);
        }

        @Test
        void legacyIntQuestTagReadsAsConvertedLegacyId() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("quest", 5);
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = null;

            reward.readFromNBT(nbt);

            assertEquals(UuidConverter.convertLegacyId(5), reward.questNum);
        }

        @Test
        void legacyByteAndShortQuestTagsReadAsConvertedLegacyId() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("quest", (byte) 3);
            NBTTagCompound shortTag = new NBTTagCompound();
            shortTag.setShort("quest", (short) 300);
            RewardQuestCompletion fromByte = new RewardQuestCompletion();
            RewardQuestCompletion fromShort = new RewardQuestCompletion();

            fromByte.readFromNBT(byteTag);
            fromShort.readFromNBT(shortTag);

            assertEquals(UuidConverter.convertLegacyId(3), fromByte.questNum);
            assertEquals(UuidConverter.convertLegacyId(300), fromShort.questNum);
        }

        @Test
        void stringTypedQuestTagReadsAsNull() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("quest", "5");
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST_ID;

            reward.readFromNBT(nbt);

            assertNull(reward.questNum);
        }

        @Test
        void questIdStringTakesPriorityOverLegacyQuestTag() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("quest", 5);
            nbt.setString("questID", UuidConverter.encodeUuid(QUEST_ID));
            RewardQuestCompletion reward = new RewardQuestCompletion();

            reward.readFromNBT(nbt);

            assertEquals(QUEST_ID, reward.questNum);
        }

        @Test
        void nonStringQuestIdFallsBackToLegacyQuestTag() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("questID", 99);
            nbt.setInteger("quest", 5);
            RewardQuestCompletion reward = new RewardQuestCompletion();

            reward.readFromNBT(nbt);

            assertEquals(UuidConverter.convertLegacyId(5), reward.questNum);
        }

        @Test
        void emptyQuestIdStringFallsBackToLegacyQuestTag() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("questID", "");
            nbt.setInteger("quest", 5);
            RewardQuestCompletion reward = new RewardQuestCompletion();

            reward.readFromNBT(nbt);

            assertEquals(UuidConverter.convertLegacyId(5), reward.questNum);
        }

        @Test
        void emptyQuestIdStringWithoutLegacyTagReadsAsNull() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("questID", "");
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.questNum = QUEST_ID;

            reward.readFromNBT(nbt);

            assertNull(reward.questNum);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must not crash on load. {@code isSilent} reads as {@code false};
         * {@code ignoreDisabled} falls back to this reward's default {@code true}.
         */
        @Test
        void wronglyTypedBooleanKeysReadAsDefaults() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("ignoreDisabled", 0);
            intTag.setInteger("isSilent", 1);
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("ignoreDisabled", "false");
            stringTag.setString("isSilent", "true");
            RewardQuestCompletion fromInt = new RewardQuestCompletion();
            RewardQuestCompletion fromString = new RewardQuestCompletion();
            fromInt.ignoreDisabled = false;
            fromString.ignoreDisabled = false;

            fromInt.readFromNBT(intTag);
            fromString.readFromNBT(stringTag);

            assertTrue(fromInt.ignoreDisabled);
            assertFalse(fromInt.isSilent);
            assertTrue(fromString.ignoreDisabled);
            assertFalse(fromString.isSilent);
        }

        @Test
        void readingUpstreamShapedCompoundWithoutIgnoreDisabledReadsTrue() {
            NBTTagCompound upstream = new NBTTagCompound();
            upstream.setString("questID", UuidConverter.encodeUuid(QUEST_ID));
            upstream.setBoolean("isSilent", true);
            RewardQuestCompletion reward = new RewardQuestCompletion();
            reward.ignoreDisabled = false;

            reward.readFromNBT(upstream);

            assertEquals(QUEST_ID, reward.questNum);
            assertTrue(reward.isSilent);
            assertTrue(reward.ignoreDisabled);
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesUpstreamQuestCompletionRegistryName() {
            assertEquals("bq_standard:questcompletion", FactoryRewardQuestCompletion.INSTANCE.getRegistryName().toString());
            assertEquals("bq_standard", FactoryRewardQuestCompletion.INSTANCE.getRegistryName().getDomain());
            assertEquals("questcompletion", FactoryRewardQuestCompletion.INSTANCE.getRegistryName().getPath());
        }

        @Test
        void factoryCreatesQuestCompletionRewards() {
            RewardQuestCompletion first = FactoryRewardQuestCompletion.INSTANCE.createNew();
            RewardQuestCompletion second = FactoryRewardQuestCompletion.INSTANCE.createNew();

            assertTrue(first instanceof RewardQuestCompletion);
            assertNull(first.questNum);
            assertFalse(first.isSilent);
            assertTrue(first.ignoreDisabled);
            assertNotSame(first, second);
        }

        @Test
        void loadFromDataFromEmptyCompoundYieldsDefaults() {
            RewardQuestCompletion loaded = FactoryRewardQuestCompletion.INSTANCE.loadFromData(new NBTTagCompound());

            assertNull(loaded.questNum);
            assertFalse(loaded.isSilent);
            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void loadFromDataRebuildsConfiguration() {
            RewardQuestCompletion source = new RewardQuestCompletion();
            source.questNum = QUEST_ID;
            source.isSilent = true;
            source.ignoreDisabled = false;

            RewardQuestCompletion loaded = FactoryRewardQuestCompletion.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardQuestCompletion);
            assertEquals(QUEST_ID, loaded.questNum);
            assertTrue(loaded.isSilent);
            assertFalse(loaded.ignoreDisabled);
            assertEquals(FactoryRewardQuestCompletion.INSTANCE.getRegistryName(), loaded.getFactoryID());
        }

        @Test
        void loadFromDataReadsLegacyIntQuestTag() {
            NBTTagCompound legacy = new NBTTagCompound();
            legacy.setInteger("quest", 5);

            RewardQuestCompletion loaded = FactoryRewardQuestCompletion.INSTANCE.loadFromData(legacy);

            assertEquals(UuidConverter.convertLegacyId(5), loaded.questNum);
            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void registrationIsIdempotentAndAllSixIdsResolve() {
            StandardRewardFactories.register();
            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertEquals(1, countRegistrations("bq_standard:questcompletion"));
            assertEquals(1, countRegistrations("bq_standard:choice"));

            StandardRewardFactories.register();
            StandardRewardFactories.register();

            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertEquals(1, countRegistrations("bq_standard:questcompletion"));
            assertEquals(1, countRegistrations("bq_standard:choice"));
            assertSame(FactoryRewardCommand.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:command")));
            assertSame(FactoryRewardScoreboard.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:scoreboard")));
            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:item")));
            assertSame(FactoryRewardXP.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:xp")));
            assertSame(FactoryRewardQuestCompletion.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:questcompletion")));
            assertSame(FactoryRewardChoice.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:choice")));
        }

        @Test
        void allSixFactoryIdsAreDistinct() {
            ResourceKey command = FactoryRewardCommand.INSTANCE.getRegistryName();
            ResourceKey scoreboard = FactoryRewardScoreboard.INSTANCE.getRegistryName();
            ResourceKey item = FactoryRewardItem.INSTANCE.getRegistryName();
            ResourceKey xp = FactoryRewardXP.INSTANCE.getRegistryName();
            ResourceKey questCompletion = FactoryRewardQuestCompletion.INSTANCE.getRegistryName();
            ResourceKey choice = FactoryRewardChoice.INSTANCE.getRegistryName();

            assertNotEquals(command, scoreboard);
            assertNotEquals(command, item);
            assertNotEquals(command, xp);
            assertNotEquals(command, questCompletion);
            assertNotEquals(command, choice);
            assertNotEquals(scoreboard, item);
            assertNotEquals(scoreboard, xp);
            assertNotEquals(scoreboard, questCompletion);
            assertNotEquals(scoreboard, choice);
            assertNotEquals(item, xp);
            assertNotEquals(item, questCompletion);
            assertNotEquals(item, choice);
            assertNotEquals(xp, questCompletion);
            assertNotEquals(xp, choice);
            assertNotEquals(questCompletion, choice);
        }

        @Test
        void registryCreatesQuestCompletionRewardById() {
            StandardRewardFactories.register();

            Object reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:questcompletion"));

            assertTrue(reward instanceof RewardQuestCompletion);
            assertEquals(FactoryRewardQuestCompletion.INSTANCE.getRegistryName(), ((RewardQuestCompletion) reward).getFactoryID());
        }

        @Test
        void registryResolvesQuestCompletionRewardToItsOwnFactory() {
            StandardRewardFactories.register();

            assertSame(FactoryRewardQuestCompletion.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardQuestCompletion().getFactoryID()));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardQuestCompletion.INSTANCE));
        }

        private long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return RewardRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
        }
    }
}
