package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardTagSubstitution;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks the {@code VAR_NAME} / {@code VAR_UUID} substitution applied by
 * {@link RewardChoice#claim} through {@code RewardTagSubstitution}, mirroring the upstream
 * {@code RewardChoice.claimReward0} behaviour already covered for {@link RewardItem}.
 */
class RewardChoiceTagSubstitutionTest {

    private static final UUID PLAYER = UUID.fromString("99999999-8888-7777-6666-555555555555");

    private static final class Recorder implements RewardClaimTarget {
        private NBTTagCompound givenTags;
        private String name = "Alex";

        @Override
        public String playerName() {
            return name;
        }

        @Override
        public boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) {
            this.givenTags = tags;
            return true;
        }
    }

    @Test
    void selectedChoiceIsSubstitutedOnACopy() {
        RewardChoice reward = new RewardChoice();
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = "minecraft:stone";
        spec.amount = 1;
        spec.tags = new NBTTagCompound();
        spec.tags.setString("owner", "VAR_NAME");
        spec.tags.setString("id", "VAR_UUID");
        reward.choices.add(spec);
        reward.setSelection(PLAYER, 0);
        Recorder recorder = new Recorder();

        assertTrue(reward.claim(PLAYER, recorder));

        assertEquals("Alex", recorder.givenTags.getString("owner"));
        assertEquals(PLAYER.toString(), recorder.givenTags.getString("id"));
        assertEquals("VAR_NAME", spec.tags.getString("owner"), "the template must stay reusable");
    }

    @Test
    void utilityAlwaysReturnsADetachedCopyEvenWithoutTokens() {
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("plain", "text");

        Recorder anonymous = new Recorder();
        anonymous.name = "";
        NBTTagCompound copy = RewardTagSubstitution.substitute(tags, null, anonymous);

        assertEquals(tags, copy);
        assertNotSame(tags, copy);
        assertEquals("text", copy.getString("plain"));
    }

    @Test
    void utilityRejectsANullTargetOnlyWhenThereAreTags() {
        assertThrows(NullPointerException.class,
                () -> RewardTagSubstitution.substitute(new NBTTagCompound(), PLAYER, null));
        org.junit.jupiter.api.Assertions.assertNull(RewardTagSubstitution.substitute(null, PLAYER, null));
    }
}
