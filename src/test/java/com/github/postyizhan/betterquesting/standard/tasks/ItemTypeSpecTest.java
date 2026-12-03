package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ItemTypeSpecTest {
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";

    @Nested
    class CodecTest {

        @Test
        void newSpecHasDefaults() {
            ItemTypeSpec spec = new ItemTypeSpec();

            assertEquals("", spec.itemId);
            assertEquals(0, spec.meta);
            assertEquals(0, spec.amount);
            assertEquals("", spec.oreDict);
            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            ItemTypeSpec source = new ItemTypeSpec();
            source.itemId = STONE;
            source.meta = 3;
            source.amount = 7;
            source.oreDict = "logWood";
            source.tags.setInteger("a", 1);
            source.tags.setString("CustomName", "Bob");

            ItemTypeSpec loaded = new ItemTypeSpec();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(STONE, loaded.itemId);
            assertEquals(3, loaded.meta);
            assertEquals(7, loaded.amount);
            assertEquals("logWood", loaded.oreDict);
            assertEquals(1, loaded.tags.getInteger("a"));
            assertEquals("Bob", loaded.tags.getString("CustomName"));
        }

        @Test
        void readingEmptyCompoundYieldsDefaults() {
            ItemTypeSpec spec = specOf(STONE, 3, 7, "logWood");
            spec.tags.setInteger("a", 1);

            spec.readFromNBT(new NBTTagCompound());

            assertEquals("", spec.itemId);
            assertEquals(0, spec.meta);
            assertEquals(0, spec.amount);
            assertEquals("", spec.oreDict);
            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }

        @Test
        void writeToNbtAlwaysWritesEveryKeyIncludingEmptyTag() {
            ItemTypeSpec spec = new ItemTypeSpec();
            NBTTagCompound target = new NBTTagCompound();

            NBTTagCompound written = spec.writeToNBT(target);

            assertSame(target, written);
            assertEquals(8, NbtCompat.getTagId(written, "id"));
            assertEquals(3, NbtCompat.getTagId(written, "Count"));
            assertEquals(3, NbtCompat.getTagId(written, "Damage"));
            assertEquals(8, NbtCompat.getTagId(written, "OreDict"));
            assertEquals(10, NbtCompat.getTagId(written, "tag"));
            assertEquals("", written.getString("id"));
            assertEquals(0, written.getInteger("Count"));
            assertEquals(0, written.getInteger("Damage"));
            assertEquals("", written.getString("OreDict"));
            assertTrue(written.getCompoundTag("tag").getTags().isEmpty());
        }

        @Test
        void writeToNbtWritesValuesUnderUpstreamKeyNames() {
            NBTTagCompound written = specOf(STONE, 3, 300, "logWood").writeToNBT(new NBTTagCompound());

            assertEquals(STONE, written.getString("id"));
            assertEquals(300, written.getInteger("Count"));
            assertEquals(3, written.getInteger("Damage"));
            assertEquals("logWood", written.getString("OreDict"));
        }

        @Test
        void writeToNbtReplacesExistingKeysInTarget() {
            NBTTagCompound target = specOf(LOG, 1, 1, "ingotIron").writeToNBT(new NBTTagCompound());
            target.getCompoundTag("tag").setInteger("stale", 1);

            specOf(STONE, 3, 7, "").writeToNBT(target);

            assertEquals(STONE, target.getString("id"));
            assertEquals(3, target.getInteger("Damage"));
            assertEquals(7, target.getInteger("Count"));
            assertEquals("", target.getString("OreDict"));
            assertFalse(target.getCompoundTag("tag").hasKey("stale"));
        }

        @Test
        void nullFieldsStillWriteWellFormedValues() {
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.itemId = null;
            spec.oreDict = null;
            spec.tags = null;

            NBTTagCompound written = spec.writeToNBT(new NBTTagCompound());

            assertEquals("", written.getString("id"));
            assertEquals("", written.getString("OreDict"));
            assertEquals(10, NbtCompat.getTagId(written, "tag"));
            assertTrue(written.getCompoundTag("tag").getTags().isEmpty());
        }

        @Test
        void numericIdTagReadsAsDecimalString() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("id", new NBTTagInt("id", 5));
            ItemTypeSpec spec = specOf(STONE, 3, 7, "");

            spec.readFromNBT(nbt);

            assertEquals("5", spec.itemId);
        }

        @Test
        void numericIdTagOfEveryWidthReadsAsDecimalString() {
            NBTTagCompound byteId = new NBTTagCompound();
            byteId.setTag("id", new NBTTagByte("id", (byte) 5));
            NBTTagCompound shortId = new NBTTagCompound();
            shortId.setTag("id", new NBTTagShort("id", (short) 265));
            ItemTypeSpec fromByte = new ItemTypeSpec();
            ItemTypeSpec fromShort = new ItemTypeSpec();

            fromByte.readFromNBT(byteId);
            fromShort.readFromNBT(shortId);

            assertEquals("5", fromByte.itemId);
            assertEquals("265", fromShort.itemId);
        }

        @Test
        void numericIdSurvivesWriteReadCycleAsString() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("id", new NBTTagInt("id", 5));
            ItemTypeSpec first = new ItemTypeSpec();
            first.readFromNBT(nbt);

            ItemTypeSpec second = new ItemTypeSpec();
            second.readFromNBT(first.writeToNBT(new NBTTagCompound()));

            assertEquals(8, NbtCompat.getTagId(first.writeToNBT(new NBTTagCompound()), "id"));
            assertEquals("5", second.itemId);
        }

        @Test
        void stringIdIsKeptVerbatimEvenWhenNumeric() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("id", "5");
            ItemTypeSpec spec = new ItemTypeSpec();

            spec.readFromNBT(nbt);

            assertEquals("5", spec.itemId);
        }

        @Test
        void nonStringNonNumericIdReadsAsEmpty() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("id", new NBTTagCompound("id"));
            ItemTypeSpec spec = specOf(STONE, 3, 7, "");

            spec.readFromNBT(nbt);

            assertEquals("", spec.itemId);
        }

        @Test
        void nonStringOreDictReadsAsEmpty() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("OreDict", new NBTTagString("OreDict", "logWood"));
            ItemTypeSpec spec = specOf(STONE, 3, 7, "");
            spec.readFromNBT(nbt);
            assertEquals("logWood", spec.oreDict);

            nbt.setInteger("OreDict", 5);
            assertEquals(3, NbtCompat.getTagId(nbt, "OreDict"));
            spec.readFromNBT(nbt);

            assertEquals("", spec.oreDict);
        }

        @Test
        void damageByteTagReadsAsInt() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("id", new NBTTagInt("id", 5));
            nbt.setTag("Damage", new NBTTagByte("Damage", (byte) 3));
            ItemTypeSpec spec = new ItemTypeSpec();

            spec.readFromNBT(nbt);

            assertEquals(3, spec.meta);
        }

        @Test
        void negativeDamageShortTagReadsAsWildcardMeta() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("Damage", new NBTTagShort("Damage", (short) -1));
            ItemTypeSpec spec = new ItemTypeSpec();

            spec.readFromNBT(nbt);

            assertEquals(32767, spec.meta);
        }

        @Test
        void zeroDamageReadsAsZero() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("Damage", new NBTTagShort("Damage", (short) 0));
            ItemTypeSpec spec = specOf(STONE, 32767, 7, "");

            spec.readFromNBT(nbt);

            assertEquals(0, spec.meta);
        }

        @Test
        void countShortTagReadsAsInt() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("Count", new NBTTagShort("Count", (short) 300));
            ItemTypeSpec spec = new ItemTypeSpec();

            spec.readFromNBT(nbt);

            assertEquals(300, spec.amount);
        }

        @Test
        void nonNumericCountAndDamageReadAsZero() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("Count", "junk");
            nbt.setString("Damage", "junk");
            ItemTypeSpec spec = specOf(STONE, 3, 7, "");

            spec.readFromNBT(nbt);

            assertEquals(0, spec.meta);
            assertEquals(0, spec.amount);
        }

        @Test
        void nonCompoundTagReadsAsEmptyCompound() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("id", STONE);
            nbt.setString("tag", "junk");
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.tags.setInteger("a", 1);

            spec.readFromNBT(nbt);

            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }

        @Test
        void missingTagKeyReadsAsEmptyCompound() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("id", STONE);
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.tags.setInteger("a", 1);

            spec.readFromNBT(nbt);

            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }
    }

    @Nested
    class AliasingTest {

        @Test
        void writeToNbtDetachesTagsFromTheSpec() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);

            NBTTagCompound written = spec.writeToNBT(new NBTTagCompound());
            NBTTagCompound writtenTag = written.getCompoundTag("tag");

            assertNotSame(spec.tags, writtenTag);
            spec.tags.setInteger("a", 2);
            spec.tags.setInteger("added", 1);
            assertEquals(1, writtenTag.getInteger("a"));
            assertFalse(writtenTag.hasKey("added"));

            writtenTag.setInteger("a", 3);
            writtenTag.setInteger("added", 1);
            assertEquals(2, spec.tags.getInteger("a"));
            assertTrue(spec.tags.hasKey("added"));
            assertEquals(1, spec.tags.getInteger("added"));
        }

        @Test
        void readFromNbtDetachesTagsFromTheSource() {
            NBTTagCompound source = new NBTTagCompound();
            source.setString("id", STONE);
            NBTTagCompound sourceTag = new NBTTagCompound();
            sourceTag.setInteger("b", 2);
            source.setTag("tag", sourceTag);
            ItemTypeSpec spec = new ItemTypeSpec();

            spec.readFromNBT(source);

            assertNotSame(sourceTag, spec.tags);
            sourceTag.setInteger("b", 3);
            sourceTag.setInteger("added", 1);
            assertEquals(2, spec.tags.getInteger("b"));
            assertFalse(spec.tags.hasKey("added"));

            spec.tags.setInteger("b", 4);
            spec.tags.setInteger("added", 2);
            assertEquals(3, sourceTag.getInteger("b"));
            assertEquals(1, sourceTag.getInteger("added"));
        }

        @Test
        void nestedCompoundsAreDeepCopied() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            NBTTagCompound display = new NBTTagCompound();
            display.setString("Name", "Bob");
            spec.tags.setTag("display", display);

            NBTTagCompound written = spec.writeToNBT(new NBTTagCompound());
            ItemTypeSpec loaded = new ItemTypeSpec();
            loaded.readFromNBT(written);

            NBTTagCompound writtenDisplay = written.getCompoundTag("tag").getCompoundTag("display");
            NBTTagCompound loadedDisplay = loaded.tags.getCompoundTag("display");
            assertNotSame(display, writtenDisplay);
            assertNotSame(writtenDisplay, loadedDisplay);

            assertEquals("Bob", writtenDisplay.getString("Name"));
            assertEquals("Bob", loadedDisplay.getString("Name"));

            display.setString("Name", "Carol");
            assertEquals("Bob", writtenDisplay.getString("Name"));
            assertEquals("Bob", loadedDisplay.getString("Name"));

            loadedDisplay.setString("Name", "Dave");
            assertEquals("Carol", display.getString("Name"));
            assertEquals("Bob", writtenDisplay.getString("Name"));

            writtenDisplay.setString("Name", "Eve");
            assertEquals("Carol", display.getString("Name"));
            assertEquals("Dave", loadedDisplay.getString("Name"));
        }

        @Test
        void twoWritesProduceIndependentTrees() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);

            NBTTagCompound first = spec.writeToNBT(new NBTTagCompound());
            NBTTagCompound second = spec.writeToNBT(new NBTTagCompound());

            NBTTagCompound firstTag = first.getCompoundTag("tag");
            NBTTagCompound secondTag = second.getCompoundTag("tag");
            assertNotSame(firstTag, secondTag);
            assertNotSame(spec.tags, firstTag);
            assertNotSame(spec.tags, secondTag);

            firstTag.setInteger("a", 2);
            firstTag.setInteger("added", 1);

            assertEquals(2, firstTag.getInteger("a"));
            assertEquals(1, secondTag.getInteger("a"));
            assertFalse(secondTag.hasKey("added"));
            assertEquals(1, spec.tags.getInteger("a"));
            assertFalse(spec.tags.hasKey("added"));
        }
    }

    @Nested
    class MatchesTest {

        @Test
        void matchesSameIdAndMeta() {
            assertTrue(specOf(STONE, 3, 1, "").matches(STONE, 3, false, false, false, null));
        }

        @Test
        void rejectsDifferentMeta() {
            assertFalse(specOf(STONE, 3, 1, "").matches(STONE, 2, false, false, false, null));
        }

        @Test
        void rejectsDifferentId() {
            assertFalse(specOf(STONE, 3, 1, "").matches(LOG, 3, false, false, false, null));
        }

        @Test
        void idIsCaseSensitive() {
            assertFalse(specOf(STONE, 0, 1, "").matches("Minecraft:Stone", 0, false, false, false, null));
            assertFalse(specOf(STONE, 0, 1, "").matches("minecraft:Stone", 0, false, false, false, null));
        }

        @Test
        void wildcardMetaMatchesAnyCandidateMeta() {
            ItemTypeSpec spec = specOf(STONE, ItemTypeSpec.WILDCARD_META, 1, "");

            assertEquals(32767, ItemTypeSpec.WILDCARD_META);
            assertTrue(spec.matches(STONE, 0, false, false, false, null));
            assertTrue(spec.matches(STONE, 3, false, false, false, null));
            assertTrue(spec.matches(STONE, 32767, false, false, false, null));
            assertFalse(spec.matches(LOG, 3, false, false, false, null));
        }

        @Test
        void candidateWildcardMetaDoesNotSatisfyExactTarget() {
            assertFalse(specOf(STONE, 0, 1, "").matches(STONE, 32767, false, false, false, null));
        }

        @Test
        void negativeMetaIsNotWildcard() {
            assertFalse(specOf(STONE, -1, 1, "").matches(STONE, 0, false, false, false, null));
            assertFalse(specOf(STONE, -1, 1, "").matches(STONE, 3, false, false, false, null));
        }

        @Test
        void damageableTargetIgnoresMeta() {
            assertTrue(specOf(STONE, 3, 1, "").matches(STONE, 2, true, false, false, null));
            assertTrue(specOf(STONE, 3, 1, "").matches(STONE, 0, true, false, false, null));
            assertTrue(specOf(STONE, 3, 1, "").matches(STONE, 32767, true, false, false, null));
        }

        @Test
        void damageableTargetStillRequiresSameId() {
            assertFalse(specOf(STONE, 3, 1, "").matches(LOG, 3, true, false, false, null));
            assertFalse(specOf(STONE, 3, 1, "").matches(null, 3, true, false, false, null));
        }

        @Test
        void damageableTargetStillChecksNbt() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(spec.matches(STONE, 2, true, false, false, candidate));
        }

        @Test
        void ignoreNbtSkipsTagComparison() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertTrue(spec.matches(STONE, 3, false, true, false, candidate));
            assertTrue(spec.matches(STONE, 3, false, true, false, null));
            assertTrue(specOf(STONE, 0, 1, "").matches(STONE, 0, false, true, false, candidate));
        }

        @Test
        void ignoreNbtDoesNotBypassDamageGate() {
            assertFalse(specOf(STONE, 3, 1, "").matches(STONE, 2, false, true, false, null));
        }

        @Test
        void nbtMismatchRejects() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(spec.matches(STONE, 3, false, false, false, candidate));
            assertFalse(spec.matches(STONE, 3, false, false, true, candidate));
        }

        @Test
        void missingRequiredKeyRejects() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("b", 1);

            assertFalse(spec.matches(STONE, 3, false, false, true, candidate));
        }

        @Test
        void nbtEqualAccepts() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertTrue(spec.matches(STONE, 3, false, false, false, candidate));
            assertTrue(spec.matches(STONE, 3, false, false, true, candidate));
        }

        @Test
        void partialAllowsExtraCandidateKeys() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);
            candidate.setString("extra", "ignored");

            assertTrue(spec.matches(STONE, 3, false, false, true, candidate));
        }

        @Test
        void nonPartialAlsoAllowsExtraCandidateKeys() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);
            candidate.setString("extra", "ignored");

            assertTrue(spec.matches(STONE, 3, false, false, false, candidate));
        }

        @Test
        void nullCandidateIdNeverMatches() {
            assertFalse(specOf(STONE, 3, 1, "").matches(null, 3, false, false, false, null));
            assertFalse(specOf(STONE, 3, 1, "").matches(null, 3, false, true, false, new NBTTagCompound()));
            assertFalse(specOf(STONE, 3, 1, "").matches(null, 3, true, true, false, null));
        }

        @Test
        void nullCandidateTagsAgainstEmptySpecTagsMatches() {
            assertTrue(specOf(STONE, 3, 1, "").matches(STONE, 3, false, false, false, null));
            assertTrue(specOf(STONE, 0, 1, "").matches(STONE, 0, false, false, false, null));
        }

        @Test
        void emptyCandidateTagsAgainstEmptySpecTagsMatches() {
            assertTrue(specOf(STONE, 3, 1, "").matches(STONE, 3, false, false, false, new NBTTagCompound()));
        }

        @Test
        void nullCandidateTagsAgainstRequiredTagsRejects() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags.setInteger("a", 1);

            assertFalse(spec.matches(STONE, 3, false, false, false, null));
            assertFalse(spec.matches(STONE, 3, false, false, true, null));
        }

        @Test
        void candidateTagsAgainstNullSpecTagsRejects() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.tags = null;
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertFalse(spec.matches(STONE, 3, false, false, false, candidate));
            assertTrue(spec.matches(STONE, 3, false, false, false, null));
        }

        @Test
        void candidateTagsAgainstEmptySpecTagsRejects() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertFalse(spec.matches(STONE, 3, false, false, false, candidate));
        }

        @Test
        void nullItemIdNeverMatches() {
            ItemTypeSpec spec = specOf(STONE, 3, 1, "");
            spec.itemId = null;

            assertFalse(spec.matches(STONE, 3, false, false, false, null));
            assertFalse(spec.matches(null, 3, false, false, false, null));
        }

        @Test
        void amountAndOreDictDoNotAffectMatches() {
            assertTrue(specOf(STONE, 3, 0, "logWood").matches(STONE, 3, false, false, false, null));
            assertTrue(specOf(STONE, 0, 99, "logWood").matches(STONE, 0, false, false, false, null));
        }
    }

    @Nested
    class MatchesOreDictTest {

        @Test
        void rejectsWhenCandidateIsNotInOreEntry() {
            assertFalse(specOf("", 0, 1, "logWood").matchesOreDict(false, false, false, null));
            assertFalse(specOf("", 0, 1, "logWood").matchesOreDict(false, true, false, new NBTTagCompound()));
        }

        @Test
        void acceptsWhenCandidateIsInOreEntryAndNbtIgnored() {
            assertTrue(specOf("", 0, 1, "logWood").matchesOreDict(true, true, false, null));
        }

        @Test
        void acceptsWhenCandidateIsInOreEntryAndNbtIgnoredDespiteTagMismatch() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertTrue(spec.matchesOreDict(true, true, false, candidate));
        }

        /**
         * Reverse semantics of upstream OreDictionaryMatch: the candidate's tags are the required
         * compound and this spec's tags are the sample. A spec with empty tags therefore needs a
         * candidate with no tags at all; extra candidate keys make it fail, even with partial.
         */
        @Test
        void extraCandidateTagsRejectWhenSpecTagsAreEmpty() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertFalse(spec.matchesOreDict(true, false, false, candidate));
            assertFalse(spec.matchesOreDict(true, false, true, candidate));
        }

        @Test
        void missingCandidateTagsRejectWhenSpecTagsAreNotEmpty() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags.setInteger("a", 1);

            assertFalse(spec.matchesOreDict(true, false, false, null));
            assertFalse(spec.matchesOreDict(true, false, true, null));
            assertFalse(spec.matchesOreDict(true, false, false, new NBTTagCompound()));
        }

        @Test
        void bothEmptyAccepts() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");

            assertTrue(spec.matchesOreDict(true, false, false, null));
            assertTrue(spec.matchesOreDict(true, false, true, null));
            assertTrue(spec.matchesOreDict(true, false, false, new NBTTagCompound()));
        }

        @Test
        void nullSpecTagsAgainstEmptyCandidateAccepts() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags = null;

            assertTrue(spec.matchesOreDict(true, false, false, null));
            assertTrue(spec.matchesOreDict(true, false, false, new NBTTagCompound()));

            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);
            assertFalse(spec.matchesOreDict(true, false, false, candidate));
        }

        @Test
        void equalTagsAccepts() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertTrue(spec.matchesOreDict(true, false, false, candidate));
        }

        @Test
        void valueMismatchRejects() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(spec.matchesOreDict(true, false, false, candidate));
            assertFalse(spec.matchesOreDict(true, false, true, candidate));
        }

        @Test
        void extraSpecTagKeysAreIgnored() {
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags.setInteger("a", 1);
            spec.tags.setString("extra", "ignored");
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertTrue(spec.matchesOreDict(true, false, false, candidate));
        }

        @Test
        void candidateIsNotComparedAgainstItemIdOrMeta() {
            assertTrue(specOf(STONE, 3, 1, "logWood").matchesOreDict(true, false, false, null));
        }

        @Test
        void oreDictionaryFlagIsNotRechecked() {
            assertTrue(specOf(STONE, 3, 1, "").matchesOreDict(true, false, false, null));
        }
    }

    @Nested
    class HasOreDictTest {

        @Test
        void emptyOreDictIsFalse() {
            assertFalse(new ItemTypeSpec().hasOreDict());
        }

        @Test
        void nonEmptyOreDictIsTrue() {
            assertTrue(specOf(STONE, 0, 1, "logWood").hasOreDict());
        }

        @Test
        void nullOreDictIsFalse() {
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.oreDict = null;

            assertFalse(spec.hasOreDict());
        }
    }

    private static ItemTypeSpec specOf(String itemId, int meta, int amount, String oreDict) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.meta = meta;
        spec.amount = amount;
        spec.oreDict = oreDict;
        return spec;
    }
}
