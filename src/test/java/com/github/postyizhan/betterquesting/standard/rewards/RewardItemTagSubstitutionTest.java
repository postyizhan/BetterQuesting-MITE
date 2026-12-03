package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks the {@code VAR_NAME} / {@code VAR_UUID} substitution of upstream
 * {@code RewardItem.claimReward0} as applied by {@link RewardItem#claim}.
 */
class RewardItemTagSubstitutionTest {

    private static final UUID PLAYER = UUID.fromString("11111111-2222-3333-4444-555555555555");

    /** Records what the reward handed out. */
    private static final class Recorder implements RewardClaimTarget {
        private final List<NBTTagCompound> tags = new ArrayList<>();
        private final List<String> itemIds = new ArrayList<>();
        private String name = "Steve";
        private boolean firstFails;

        @Override
        public UUID playerId() {
            return PLAYER;
        }

        @Override
        public String playerName() {
            return name;
        }

        @Override
        public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound stackTags) {
            itemIds.add(itemId);
            tags.add(stackTags);
            if (firstFails && tags.size() == 1) {
                return false;
            }
            return true;
        }
    }

    private static ItemTypeSpec spec(String itemId, NBTTagCompound tags) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.amount = 1;
        spec.tags = tags;
        return spec;
    }

    @Test
    void substitutesNameAndUuidInNestedTags() {
        NBTTagCompound inner = new NBTTagCompound();
        inner.setString("owner", "VAR_NAME");
        inner.setString("id", "VAR_UUID");
        NBTTagCompound tags = new NBTTagCompound();
        tags.setTag("display", inner);
        RewardItem reward = new RewardItem();
        reward.items.add(spec("minecraft:stone", tags));
        Recorder recorder = new Recorder();

        assertTrue(reward.claim(PLAYER, recorder));

        NBTTagCompound given = recorder.tags.get(0);
        NBTTagCompound givenInner = (NBTTagCompound) given.getTag("display");
        assertEquals("Steve", givenInner.getString("owner"));
        assertEquals(PLAYER.toString(), givenInner.getString("id"));
        assertEquals("VAR_NAME", ((NBTTagCompound) tags.getTag("display")).getString("owner"),
                "the reward template must stay reusable");
    }

    @Test
    void everyItemIsSubstitutedIndependently() {
        RewardItem reward = new RewardItem();
        NBTTagCompound first = new NBTTagCompound();
        first.setString("who", "VAR_NAME");
        NBTTagCompound second = new NBTTagCompound();
        second.setString("who", "VAR_UUID");
        reward.items.add(spec("minecraft:stone", first));
        reward.items.add(spec("minecraft:dirt", second));
        Recorder recorder = new Recorder();

        assertTrue(reward.claim(PLAYER, recorder));

        assertEquals(List.of("minecraft:stone", "minecraft:dirt"), recorder.itemIds);
        assertEquals("Steve", recorder.tags.get(0).getString("who"));
        assertEquals(PLAYER.toString(), recorder.tags.get(1).getString("who"));
    }

    @Test
    void emptyPlayerNameLeavesTheNameTokenUntouched() {
        RewardItem reward = new RewardItem();
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("who", "VAR_NAME");
        tags.setString("id", "VAR_UUID");
        reward.items.add(spec("minecraft:stone", tags));
        Recorder recorder = new Recorder();
        recorder.name = "";

        assertTrue(reward.claim(PLAYER, recorder));

        assertEquals("VAR_NAME", recorder.tags.get(0).getString("who"));
        assertEquals(PLAYER.toString(), recorder.tags.get(0).getString("id"),
                "the UUID token is still substituted");
    }

    @Test
    void dollarSignsAndBackslashesInTheNameAreLiteral() {
        RewardItem reward = new RewardItem();
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("who", "VAR_NAME");
        reward.items.add(spec("minecraft:stone", tags));
        Recorder recorder = new Recorder();
        recorder.name = "a$b\\c";

        assertTrue(reward.claim(PLAYER, recorder));

        assertEquals("a$b\\c", recorder.tags.get(0).getString("who"));
    }

    @Test
    void nullTemplateTagsStayNull() {
        RewardItem reward = new RewardItem();
        reward.items.add(spec("minecraft:stone", null));
        Recorder recorder = new Recorder();

        assertTrue(reward.claim(PLAYER, recorder));

        assertNull(recorder.tags.get(0), "a stack without tags keeps having none");
    }

    @Test
    void partialFailureStillSubstitutesTheFollowingItems() {
        RewardItem reward = new RewardItem();
        NBTTagCompound first = new NBTTagCompound();
        first.setString("who", "VAR_NAME");
        NBTTagCompound second = new NBTTagCompound();
        second.setString("who", "VAR_NAME");
        reward.items.add(spec("minecraft:stone", first));
        reward.items.add(spec("minecraft:dirt", second));
        Recorder recorder = new Recorder();
        recorder.firstFails = true;

        assertFalse(reward.claim(PLAYER, recorder));

        assertEquals(2, recorder.tags.size());
        assertEquals("Steve", recorder.tags.get(1).getString("who"));
    }

    @Test
    void nullTargetOrPlayerIsRejectedBeforeAnySubstitution() {
        RewardItem reward = new RewardItem();
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("who", "VAR_NAME");
        reward.items.add(spec("minecraft:stone", tags));

        assertFalse(reward.claim(null, new Recorder()));
        assertFalse(reward.claim(PLAYER, null));
        assertEquals("VAR_NAME", tags.getString("who"));
    }

    @Test
    void nullPlayerNameAlsoLeavesTheNameTokenUntouched() {
        RewardItem reward = new RewardItem();
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("who", "VAR_NAME");
        reward.items.add(spec("minecraft:stone", tags));
        Recorder recorder = new Recorder();
        recorder.name = null;

        assertTrue(reward.claim(PLAYER, recorder));

        assertEquals("VAR_NAME", recorder.tags.get(0).getString("who"));
    }
}
