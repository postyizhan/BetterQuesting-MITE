package com.github.postyizhan.betterquesting.storage;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.questing.rewards.RewardStorage;
import com.github.postyizhan.betterquesting.questing.tasks.TaskStorage;
import com.github.postyizhan.betterquesting.standard.tasks.ScoreOperation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

class NbtHardeningBatch2Test {
    @Test
    void miteItemLookupHandlesNullId() {
        assertNull(MiteItemLookup.findTaskItem(null));
    }

    @Test
    void taskLocationAndScoreboardIgnoreWronglyTypedTags() {
        NBTTagCompound locTag = new NBTTagCompound();
        locTag.setInteger("name", 123);
        locTag.setString("posX", "bad");
        locTag.setString("posY", "bad");
        locTag.setString("posZ", "bad");
        locTag.setString("dimension", "bad");
        locTag.setString("biome", "bad");
        locTag.setInteger("structure", 456);
        locTag.setString("range", "bad");
        locTag.setString("visible", "yes");
        locTag.setString("hideInfo", "yes");
        locTag.setString("invert", "yes");
        locTag.setString("invertDistance", "yes");
        locTag.setString("taxiCabDist", "yes");

        TaskLocation location = new TaskLocation();
        assertDoesNotThrow(() -> location.readFromNBT(locTag));
        assertEquals("", location.name);
        assertEquals("", location.structure);
        assertEquals(0, location.x);
        assertEquals(0, location.y);
        assertEquals(0, location.z);
        assertEquals(0, location.dim);
        assertEquals(-1, location.biome);
        assertEquals(0, location.range);
        assertFalse(location.visible);
        assertFalse(location.hideInfo);
        assertFalse(location.invert);
        assertFalse(location.taxiCab);

        NBTTagCompound scoreTag = new NBTTagCompound();
        scoreTag.setInteger("scoreName", 1);
        scoreTag.setInteger("scoreDisp", 2);
        scoreTag.setInteger("type", 3);
        scoreTag.setString("target", "bad");
        scoreTag.setString("unitConversion", "bad");
        scoreTag.setInteger("unitSuffix", 4);
        scoreTag.setInteger("operation", 5);

        TaskScoreboard scoreboard = new TaskScoreboard();
        assertDoesNotThrow(() -> scoreboard.readFromNBT(scoreTag));
        assertEquals("", scoreboard.scoreName);
        assertEquals("", scoreboard.scoreDisp);
        assertEquals("dummy", scoreboard.type);
        assertEquals(0, scoreboard.target);
        assertEquals(0F, scoreboard.conversion);
        assertEquals("", scoreboard.suffix);
        assertEquals(ScoreOperation.MORE_OR_EQUAL, scoreboard.operation);

        NBTTagCompound narrowConv = new NBTTagCompound();
        narrowConv.setByte("unitConversion", (byte) 4);
        scoreboard.readFromNBT(narrowConv);
        assertEquals(4F, scoreboard.conversion);

        narrowConv.setShort("unitConversion", (short) 9);
        scoreboard.readFromNBT(narrowConv);
        assertEquals(9F, scoreboard.conversion);

        narrowConv.setInteger("unitConversion", 12);
        scoreboard.readFromNBT(narrowConv);
        assertEquals(12F, scoreboard.conversion);

        narrowConv.setLong("unitConversion", 25L);
        scoreboard.readFromNBT(narrowConv);
        assertEquals(25F, scoreboard.conversion);

        narrowConv.setDouble("unitConversion", 1.5D);
        scoreboard.readFromNBT(narrowConv);
        assertEquals(1.5F, scoreboard.conversion);
    }

    @Test
    void questLineModelsIgnoreWronglyTypedTagsAndAcceptNarrowNumerics() {
        NBTTagCompound entryBad = new NBTTagCompound();
        entryBad.setString("size", "bad");
        entryBad.setString("sizeX", "bad");
        entryBad.setString("sizeY", "bad");
        entryBad.setString("x", "bad");
        entryBad.setString("y", "bad");
        QuestLineEntry entry = new QuestLineEntry(0, 0);
        assertDoesNotThrow(() -> entry.readFromNBT(entryBad));
        assertEquals(0, entry.getSizeX());
        assertEquals(0, entry.getSizeY());
        assertEquals(0, entry.getPosX());
        assertEquals(0, entry.getPosY());

        NBTTagCompound entryByte = new NBTTagCompound();
        entryByte.setByte("size", (byte) 20);
        entryByte.setShort("x", (short) 12);
        entryByte.setByte("y", (byte) -5);
        entry.readFromNBT(entryByte);
        assertEquals(20, entry.getSizeX());
        assertEquals(20, entry.getSizeY());
        assertEquals(12, entry.getPosX());
        assertEquals(-5, entry.getPosY());

        NBTTagCompound lineTag = new NBTTagCompound();
        lineTag.setString("properties", "not-a-compound");
        lineTag.setByte("lineID", (byte) 7);
        lineTag.setShort("order", (short) 3);
        lineTag.setString("miteOrderedQuests", "not-a-bool");
        NBTTagList quests = new NBTTagList();
        NBTTagCompound qEntry = new NBTTagCompound();
        qEntry.setByte("id", (byte) 11);
        qEntry.setByte("size", (byte) 24);
        quests.appendTag(qEntry);
        lineTag.setTag("quests", quests);

        NBTTagList lineList = new NBTTagList();
        lineList.appendTag(lineTag);
        QuestLineDatabase lineDb = new QuestLineDatabase();
        assertDoesNotThrow(() -> lineDb.readFromNBT(lineList, false));
        assertEquals(1, lineDb.size());
        assertEquals(1, lineDb.getOrderedEntries().get(0).getValue().size());
    }

    @Test
    void questInstanceTaskStorageAndRewardStorageIgnoreWronglyTypedTags() {
        NBTTagCompound qTag = new NBTTagCompound();
        qTag.setString("properties", "not-a-compound");
        NBTTagList prereqs = new NBTTagList();
        NBTTagCompound req = UuidValueType.QUEST.writeId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        req.setInteger("type", 2);
        prereqs.appendTag(req);
        qTag.setTag("preRequisites", prereqs);

        QuestInstance quest = new QuestInstance();
        assertDoesNotThrow(() -> quest.readFromNBT(qTag));
        assertEquals(1, quest.getRequirements().size());

        NBTTagList taskList = new NBTTagList();
        NBTTagCompound taskTag = new NBTTagCompound();
        taskTag.setByte("index", (byte) 2);
        taskTag.setInteger("taskID", 99);
        taskTag.setString("orig_data", "not-a-compound");
        taskList.appendTag(taskTag);
        NBTTagCompound placeholderTask = new NBTTagCompound();
        placeholderTask.setShort("index", (short) 3);
        placeholderTask.setString("taskID", "betterquesting:placeholder");
        placeholderTask.setString("orig_data", "not-a-compound");
        taskList.appendTag(placeholderTask);

        TaskStorage tasks = new TaskStorage();
        assertDoesNotThrow(() -> tasks.readFromNBT(taskList, false));
        assertEquals(2, tasks.size());

        NBTTagList progList = new NBTTagList();
        NBTTagCompound progTag = new NBTTagCompound();
        progTag.setByte("index", (byte) 2);
        progTag.setInteger("taskID", 123);
        progTag.setString("orig_prog", "not-a-compound");
        progList.appendTag(progTag);
        assertDoesNotThrow(() -> tasks.readProgressFromNBT(progList, false));

        NBTTagList rewardList = new NBTTagList();
        NBTTagCompound rewardTag = new NBTTagCompound();
        rewardTag.setByte("index", (byte) 4);
        rewardTag.setInteger("rewardID", 88);
        rewardTag.setString("orig_data", "not-a-compound");
        rewardList.appendTag(rewardTag);
        NBTTagCompound placeholderReward = new NBTTagCompound();
        placeholderReward.setShort("index", (short) 5);
        placeholderReward.setString("rewardID", "betterquesting:placeholder");
        placeholderReward.setString("orig_data", "not-a-compound");
        rewardList.appendTag(placeholderReward);

        RewardStorage rewards = new RewardStorage();
        assertDoesNotThrow(() -> rewards.readFromNBT(rewardList, false));
        assertEquals(2, rewards.size());
    }

    @Test
    void partyAndPropertyContainerIgnoreWronglyTypedTags() {
        NBTTagCompound partyTag = new NBTTagCompound();
        partyTag.setByte("partyID", (byte) 5);
        partyTag.setInteger("name", 777);
        NBTTagList members = new NBTTagList();
        NBTTagCompound member = new NBTTagCompound();
        member.setString("uuid", UUID.fromString("22222222-2222-2222-2222-222222222222").toString());
        member.setString("status", "OWNER");
        members.appendTag(member);
        NBTTagCompound badMember = new NBTTagCompound();
        badMember.setString("uuid", UUID.fromString("33333333-3333-3333-3333-333333333333").toString());
        badMember.setInteger("status", 99);
        members.appendTag(badMember);
        partyTag.setTag("members", members);

        PartyInstance party = new PartyInstance();
        assertDoesNotThrow(() -> party.readFromNBT(partyTag));
        assertEquals("", party.getProperties().getProperty(NativeProps.NAME));
        assertEquals(1, party.getMembers().size());

        NBTTagList partyList = new NBTTagList();
        partyList.appendTag(partyTag);
        PartyManager manager = new PartyManager();
        assertDoesNotThrow(() -> manager.readFromNBT(partyList, false));
        assertNotNull(manager.getValue(5));

        PropertyContainer props = new PropertyContainer();
        NBTTagCompound corruptRoot = new NBTTagCompound();
        corruptRoot.setString(NativeProps.NAME.getKey().getResourceDomain(), "not-a-compound");
        props.readFromNBT(corruptRoot);
        assertEquals("fallback", props.getProperty(NativeProps.NAME, "fallback"));
        assertFalse(props.hasProperty(NativeProps.NAME));
        assertDoesNotThrow(() -> props.removeProperty(NativeProps.NAME));
        props.setProperty(NativeProps.NAME, "recovered");
        assertTrue(props.hasProperty(NativeProps.NAME));
        assertEquals("recovered", props.getProperty(NativeProps.NAME));
    }
}
