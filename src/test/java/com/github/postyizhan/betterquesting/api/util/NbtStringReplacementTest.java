package com.github.postyizhan.betterquesting.api.util;

import java.util.regex.PatternSyntaxException;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Locks {@link NbtStringReplacement} to upstream
 * {@code bq_standard.NBTReplaceUtil.replaceStrings}, including the regex
 * semantics of {@code replaceAll}.
 */
class NbtStringReplacementTest {

    @Test
    void replacesStringsInNestedCompounds() {
        NBTTagCompound nested = new NBTTagCompound();
        nested.setString("owner", "VAR_NAME");
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("inner", nested);
        root.setString("top", "hello VAR_NAME");

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_NAME", "Steve");

        assertEquals("Steve", ((NBTTagCompound) result.getTag("inner")).getString("owner"));
        assertEquals("hello Steve", result.getString("top"));
    }

    @Test
    void replacesStringsInsideListsAndKeepsOrder() {
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagString("", "VAR_NAME-a"));
        list.appendTag(new NBTTagInt("", 7));
        list.appendTag(new NBTTagString("", "b-VAR_NAME"));
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("items", list);

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_NAME", "Steve");
        NBTTagList replaced = result.getTagList("items");

        assertEquals(3, replaced.tagCount());
        assertEquals("Steve-a", ((NBTTagString) replaced.tagAt(0)).data);
        assertEquals(7, ((NBTTagInt) replaced.tagAt(1)).data);
        assertEquals("b-Steve", ((NBTTagString) replaced.tagAt(2)).data);
    }

    @Test
    void leavesTheInputTreeUntouched() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString("name", "VAR_NAME");

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_NAME", "Steve");

        assertEquals("VAR_NAME", root.getString("name"), "the template must stay reusable");
        assertNotSame(root, result);
        assertEquals("Steve", result.getString("name"));
    }

    @Test
    void patternIsARegularExpression() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString("a", "VAR_NAME");
        root.setString("b", "VAR_UUID");

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_[A-Z]+", "X");

        assertEquals("X", result.getString("a"));
        assertEquals("X", result.getString("b"));
    }

    @Test
    void literalPatternOnlyMatchesTheExactToken() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString("a", "VAR_NAME");
        root.setString("b", "VAR_UUID");

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_NAME", "Steve");

        assertEquals("Steve", result.getString("a"));
        assertEquals("VAR_UUID", result.getString("b"));
    }

    @Test
    void nonStringTagsAreCopiedVerbatim() {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("count", 42);
        root.setFloat("ratio", 0.5f);

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "1", "9");

        assertEquals(42, result.getInteger("count"));
        assertEquals(0.5f, result.getFloat("ratio"));
    }

    @Test
    void nullInputYieldsNull() {
        assertNull(NbtStringReplacement.replace(null, "a", "b"));
    }

    @Test
    void nullPatternOrReplacementIsRejected() {
        NBTTagCompound root = new NBTTagCompound();
        assertThrows(NullPointerException.class, () -> NbtStringReplacement.replace(root, null, "x"));
        assertThrows(NullPointerException.class, () -> NbtStringReplacement.replace(root, "a", null));
    }

    @Test
    void invalidPatternPropagates() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString("a", "text");
        assertThrows(PatternSyntaxException.class, () -> NbtStringReplacement.replace(root, "[", "x"));
    }

    @Test
    void replacementGroupErrorsPropagate() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString("a", "VAR_NAME");
        assertThrows(IndexOutOfBoundsException.class, () -> NbtStringReplacement.replace(root, "VAR_NAME", "$1"));
    }

    @Test
    void resultIsDetachedFromTheInput() {
        NBTTagCompound nested = new NBTTagCompound();
        nested.setString("owner", "VAR_NAME");
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("inner", nested);

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_NAME", "Steve");
        ((NBTTagCompound) result.getTag("inner")).setString("owner", "Alex");

        assertEquals("VAR_NAME", ((NBTTagCompound) root.getTag("inner")).getString("owner"));
    }

    @Test
    void tagNamesSurviveTheCopy() {
        NBTTagCompound root = new NBTTagCompound("root");
        root.setString("a", "VAR_NAME");
        NBTTagList named = new NBTTagList("list");
        named.appendTag(new NBTTagString("namedString", "VAR_NAME"));
        root.setTag("items", named);

        NBTTagCompound result = (NBTTagCompound) NbtStringReplacement.replace(root, "VAR_NAME", "Steve");

        assertEquals("root", result.getName());
        assertEquals("items", result.getTagList("items").getName(),
                "setTag renames the child to its key, so the list's own name is the key");
        assertEquals("namedString", result.getTagList("items").tagAt(0).getName());
        assertEquals("Steve", ((NBTTagString) result.getTagList("items").tagAt(0)).data);
    }
}
