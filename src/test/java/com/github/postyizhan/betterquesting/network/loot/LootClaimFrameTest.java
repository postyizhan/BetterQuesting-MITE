package com.github.postyizhan.betterquesting.network.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

class LootClaimFrameTest {

    private static ItemTypeSpec spec(String itemId, int meta, int amount, String oreDict) {
        ItemTypeSpec s = new ItemTypeSpec();
        s.itemId = itemId;
        s.meta = meta;
        s.amount = amount;
        s.oreDict = oreDict;
        return s;
    }

    private static ItemTypeSpec validSpec() {
        return spec("minecraft:diamond", 3, 7, "gemDiamond");
    }

    private static List<ItemTypeSpec> validSpecs(int count) {
        List<ItemTypeSpec> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(validSpec());
        }
        return out;
    }

    private static NBTTagCompound validPacket() {
        return LootClaimFrame.of("Loot", List.of(validSpec())).writeToNBT(new NBTTagCompound());
    }

    private static NBTTagList compoundListOf(int count) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < count; i++) {
            list.appendTag(validSpec().writeToNBT(new NBTTagCompound()));
        }
        return list;
    }

    private static void assertEmpty(NBTTagCompound tags) {
        Optional<LootClaimFrame> result = LootClaimFrame.decode(tags);
        assertFalse(result.isPresent());
    }

    @Nested
    class Build {

        @Test
        void emptyTitleAndEmptyRewardsAreAllowed() {
            LootClaimFrame frame = LootClaimFrame.of("", List.of());
            assertEquals("", frame.title());
            assertTrue(frame.rewards().isEmpty());
        }

        @Test
        void nullArgumentsThrowNullPointerException() {
            NullPointerException e1 = assertThrows(NullPointerException.class,
                    () -> LootClaimFrame.of(null, List.of()));
            assertTrue(e1.getMessage().contains("title"));

            NullPointerException e2 = assertThrows(NullPointerException.class,
                    () -> LootClaimFrame.of("t", null));
            assertTrue(e2.getMessage().contains("rewards"));

            List<ItemTypeSpec> withNull = new ArrayList<>();
            withNull.add(validSpec());
            withNull.add(null);
            NullPointerException e3 = assertThrows(NullPointerException.class,
                    () -> LootClaimFrame.of("t", withNull));
            assertTrue(e3.getMessage().contains("rewards["));
        }

        @Test
        void titleAtLimitIsAllowedAndAboveLimitIsRejected() {
            String atLimit = "x".repeat(LootClaimFrame.MAX_TITLE_CHARS);
            assertEquals(atLimit, LootClaimFrame.of(atLimit, List.of()).title());

            String overLimit = "x".repeat(LootClaimFrame.MAX_TITLE_CHARS + 1);
            assertThrows(IllegalArgumentException.class, () -> LootClaimFrame.of(overLimit, List.of()));
        }

        @Test
        void rewardsAtLimitAreAllowedAndAboveLimitIsRejected() {
            LootClaimFrame frame = LootClaimFrame.of("t", validSpecs(LootClaimFrame.MAX_REWARDS));
            assertEquals(LootClaimFrame.MAX_REWARDS, frame.rewards().size());

            assertThrows(IllegalArgumentException.class,
                    () -> LootClaimFrame.of("t", validSpecs(LootClaimFrame.MAX_REWARDS + 1)));
        }

        @Test
        void writeToNbtNullThrowsNullPointerException() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of());
            NullPointerException e = assertThrows(NullPointerException.class, () -> frame.writeToNBT(null));
            assertTrue(e.getMessage().contains("tags"));
        }

        @Test
        void writeToNbtRejectsBlankItemId() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(spec("   ", 0, 1, "")));
            assertThrows(IllegalArgumentException.class, () -> frame.writeToNBT(new NBTTagCompound()));
        }

        @Test
        void writeToNbtRejectsNegativeAmount() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(spec("minecraft:stone", 0, -1, "")));
            assertThrows(IllegalArgumentException.class, () -> frame.writeToNBT(new NBTTagCompound()));
        }

        @Test
        void writeToNbtRejectsNullItemId() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(spec(null, 0, 1, "")));
            assertThrows(IllegalArgumentException.class, () -> frame.writeToNBT(new NBTTagCompound()));
        }

        @Test
        void rejectedWriteDoesNotPartiallyWriteTags() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(spec("", 0, 1, "")));
            NBTTagCompound tags = new NBTTagCompound();

            assertThrows(IllegalArgumentException.class, () -> frame.writeToNBT(tags));

            assertEquals(0, NbtCompat.getTagId(tags, "title"));
            assertEquals(0, NbtCompat.getTagId(tags, "rewards"));
        }
    }

    @Nested
    class RoundTrip {

        @Test
        void roundTripPreservesAllFields() {
            ItemTypeSpec original = spec("minecraft:diamond_sword", 12, 3, "gemDiamond");
            original.tags.setString("ench", "sharpness");

            NBTTagCompound wire = LootClaimFrame.of("My Loot", List.of(original)).writeToNBT(new NBTTagCompound());
            LootClaimFrame decoded = LootClaimFrame.decode(wire).orElseThrow();

            assertEquals("My Loot", decoded.title());
            assertEquals(1, decoded.rewards().size());
            ItemTypeSpec out = decoded.rewards().get(0);
            assertEquals("minecraft:diamond_sword", out.itemId);
            assertEquals(12, out.meta);
            assertEquals(3, out.amount);
            assertEquals("gemDiamond", out.oreDict);
            assertEquals("sharpness", out.tags.getString("ench"));
        }

        @Test
        void emptyRewardsListRoundTripsAsEmptyListTag() {
            NBTTagCompound wire = LootClaimFrame.of("Empty", List.of()).writeToNBT(new NBTTagCompound());
            assertEquals(9, NbtCompat.getTagId(wire, "rewards"));
            assertEquals(0, NbtCompat.getListOrEmpty(wire, "rewards").tagCount());

            LootClaimFrame decoded = LootClaimFrame.decode(wire).orElseThrow();
            assertEquals("Empty", decoded.title());
            assertTrue(decoded.rewards().isEmpty());
        }

        @Test
        void writtenTagIdsMatchUpstreamLayout() {
            NBTTagCompound wire = LootClaimFrame.of("t", List.of(validSpec())).writeToNBT(new NBTTagCompound());
            assertEquals(8, NbtCompat.getTagId(wire, "title"));
            assertEquals(9, NbtCompat.getTagId(wire, "rewards"));
            assertEquals(10, NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(wire, "rewards"), 0).getId());
        }

        @Test
        void writeToNbtReturnsSameInstanceAndLeavesFrameUnchanged() {
            LootClaimFrame frame = LootClaimFrame.of("Stable", List.of(validSpec()));
            NBTTagCompound first = new NBTTagCompound();
            assertSame(first, frame.writeToNBT(first));

            NBTTagCompound second = frame.writeToNBT(new NBTTagCompound());
            assertEquals(first.getString("title"), second.getString("title"));
            assertEquals(NbtCompat.getListOrEmpty(first, "rewards").tagCount(),
                    NbtCompat.getListOrEmpty(second, "rewards").tagCount());
            assertEquals("Stable", frame.title());
            assertEquals(1, frame.rewards().size());
        }

        @Test
        void decodeAcceptsBoundaryTitleAndRewardCount() {
            String title = "y".repeat(LootClaimFrame.MAX_TITLE_CHARS);
            NBTTagCompound wire = LootClaimFrame.of(title, validSpecs(LootClaimFrame.MAX_REWARDS))
                    .writeToNBT(new NBTTagCompound());

            LootClaimFrame decoded = LootClaimFrame.decode(wire).orElseThrow();

            assertEquals(title, decoded.title());
            assertEquals(LootClaimFrame.MAX_REWARDS, decoded.rewards().size());
        }

        @Test
        void decodeIgnoresUnknownKeys() {
            NBTTagCompound wire = validPacket();
            wire.setString("extra", "ignored");
            wire.setInteger("count", 99);

            LootClaimFrame decoded = LootClaimFrame.decode(wire).orElseThrow();

            assertEquals("Loot", decoded.title());
            assertEquals(1, decoded.rewards().size());
        }
    }

    @Nested
    class DecodeRejections {

        @Test
        void nullTagsYieldEmpty() {
            assertEmpty(null);
        }

        @Test
        void missingTitleYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            tags.removeTag("title");
            assertEmpty(tags);
        }

        @Test
        void integerTitleYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            tags.setInteger("title", 42);
            assertEmpty(tags);
        }

        @Test
        void oversizedTitleYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            tags.setString("title", "x".repeat(LootClaimFrame.MAX_TITLE_CHARS + 1));
            assertEmpty(tags);
        }

        @Test
        void missingRewardsYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            tags.removeTag("rewards");
            assertEmpty(tags);
        }

        @Test
        void compoundRewardsInsteadOfListYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            tags.setTag("rewards", new NBTTagCompound());
            assertEmpty(tags);
        }

        @Test
        void oversizedRewardsListYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            tags.setTag("rewards", compoundListOf(LootClaimFrame.MAX_REWARDS + 1));
            assertEmpty(tags);
        }

        @Test
        void nonCompoundListEntriesYieldEmpty() {
            NBTTagCompound stringEntry = validPacket();
            NBTTagList strings = new NBTTagList();
            strings.appendTag(new NBTTagString("oops"));
            stringEntry.setTag("rewards", strings);
            assertEmpty(stringEntry);

            NBTTagCompound intEntry = validPacket();
            NBTTagList ints = new NBTTagList();
            ints.appendTag(new NBTTagInt("", 1));
            intEntry.setTag("rewards", ints);
            assertEmpty(intEntry);
        }

        @Test
        void entryWithBlankItemIdYieldsEmpty() {
            NBTTagCompound tags = validPacket();
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagCompound());
            tags.setTag("rewards", list);
            assertEmpty(tags);
        }

        @Test
        void entryWithNegativeAmountYieldsEmpty() {
            NBTTagCompound entry = validSpec().writeToNBT(new NBTTagCompound());
            entry.setInteger("Count", -1);
            NBTTagCompound tags = validPacket();
            NBTTagList list = new NBTTagList();
            list.appendTag(entry);
            tags.setTag("rewards", list);
            assertEmpty(tags);
        }

        @Test
        void entryWithWhitespaceOnlyIdYieldsEmpty() {
            NBTTagCompound entry = validSpec().writeToNBT(new NBTTagCompound());
            entry.setString("id", "   ");
            NBTTagCompound tags = validPacket();
            NBTTagList list = new NBTTagList();
            list.appendTag(entry);
            tags.setTag("rewards", list);
            assertEmpty(tags);
        }

        @Test
        void entryWithNonStringNonNumericIdYieldsEmpty() {
            NBTTagCompound entry = validSpec().writeToNBT(new NBTTagCompound());
            entry.setTag("id", new NBTTagCompound());
            NBTTagCompound tags = validPacket();
            NBTTagList list = new NBTTagList();
            list.appendTag(entry);
            tags.setTag("rewards", list);
            assertEmpty(tags);
        }
    }

    @Nested
    class DefensiveCopies {

        @Test
        void mutatingInputSpecDoesNotAffectFrame() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(input));
            input.itemId = "minecraft:changed";
            assertEquals("minecraft:gold_ingot", frame.rewards().get(0).itemId);
        }

        @Test
        void mutatingReturnedSpecDoesNotAffectFrame() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(validSpec()));
            frame.rewards().get(0).itemId = "minecraft:mutated";
            assertEquals("minecraft:diamond", frame.rewards().get(0).itemId);
        }

        @Test
        void returnedListIsUnmodifiable() {
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(validSpec()));
            assertThrows(UnsupportedOperationException.class,
                    () -> frame.rewards().add(validSpec()));
        }

        @Test
        void mutatingInputSpecTagsDoesNotAffectFrame() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            input.tags.setString("ench", "original");
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(input));

            input.tags.setString("ench", "mutated");

            assertEquals("original", frame.rewards().get(0).tags.getString("ench"));
        }

        @Test
        void mutatingReturnedSpecTagsDoesNotAffectFrame() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            input.tags.setString("ench", "original");
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(input));

            frame.rewards().get(0).tags.setString("ench", "mutated");

            assertEquals("original", frame.rewards().get(0).tags.getString("ench"));
        }

        @Test
        void mutatingWrittenTagDoesNotAffectFrame() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            input.tags.setString("ench", "original");
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(input));

            NBTTagCompound wire = frame.writeToNBT(new NBTTagCompound());
            NBTTagCompound entry = NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(wire, "rewards"), 0);
            entry.getCompoundTag("tag").setString("ench", "mutated");

            assertEquals("original", frame.rewards().get(0).tags.getString("ench"));
        }

        @Test
        void mutatingWireTagAfterDecodeDoesNotAffectFrame() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            input.tags.setString("ench", "original");
            NBTTagCompound wire = LootClaimFrame.of("t", List.of(input)).writeToNBT(new NBTTagCompound());

            LootClaimFrame decoded = LootClaimFrame.decode(wire).orElseThrow();
            NBTTagCompound entry = NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(wire, "rewards"), 0);
            entry.getCompoundTag("tag").setString("ench", "mutated");

            assertEquals("original", decoded.rewards().get(0).tags.getString("ench"));
        }

        @Test
        void nestedTagIsCopiedDeeply() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            NBTTagCompound display = new NBTTagCompound();
            display.setString("Name", "original");
            input.tags.setTag("display", display);
            LootClaimFrame frame = LootClaimFrame.of("t", List.of(input));

            NBTTagCompound returnedDisplay = frame.rewards().get(0).tags.getCompoundTag("display");
            returnedDisplay.setString("Name", "mutated");

            assertEquals("original",
                    frame.rewards().get(0).tags.getCompoundTag("display").getString("Name"));
        }

        @Test
        void specWithNullTagsIsAcceptedAndWritten() {
            ItemTypeSpec input = spec("minecraft:gold_ingot", 0, 5, "");
            input.tags = null;

            LootClaimFrame frame = LootClaimFrame.of("t", List.of(input));
            NBTTagCompound wire = frame.writeToNBT(new NBTTagCompound());

            assertNotNull(frame.rewards().get(0).tags);
            assertEquals("minecraft:gold_ingot",
                    NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(wire, "rewards"), 0).getString("id"));
        }
    }
}
