package com.github.postyizhan.betterquesting.api.util;

import java.util.List;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

/**
 * Recursively replaces text in the string values of an NBT tree, ported from
 * upstream {@code bq_standard.NBTReplaceUtil.replaceStrings}.
 *
 * <p>Upstream walks compounds and lists, and for every {@link NBTTagString}
 * rewrites its value with {@link String#replaceAll(String, String)}. It is used
 * by item rewards to substitute {@code VAR_NAME} / {@code VAR_UUID} in the
 * granted stack's NBT with the receiving player's name and UUID.</p>
 *
 * <p><b>Deliberate divergence: this port never mutates its input.</b> Upstream
 * mutates compounds and lists in place (it can, because {@code NBTTagList}
 * exposes its backing list). MITE's {@link NBTTagList} has no element setter, so
 * a faithful in-place implementation would have to rebuild the list anyway;
 * returning a fresh tree makes both cases consistent and keeps the caller's
 * template reusable. Callers that want a modified stack must assign the result,
 * e.g. {@code stack.setTag((NBTTagCompound) NbtStringReplacement.replace(tag, ...))}.</p>
 *
 * <p><b>Pattern semantics are regex.</b> Both arguments are passed straight to
 * {@link String#replaceAll(String, String)}: {@code pattern} is a regular
 * expression, and {@code replacement} treats {@code $} and {@code \} specially.
 * An invalid pattern throws {@link java.util.regex.PatternSyntaxException}, and
 * a replacement that references a non-existent group throws
 * {@link IndexOutOfBoundsException} — both propagate unchanged, exactly as
 * upstream. An empty pattern matches at every position.</p>
 */
public final class NbtStringReplacement {

    private NbtStringReplacement() {
    }

    /**
     * Returns a detached copy of {@code tag} with every string value rewritten
     * by {@code value.replaceAll(pattern, replacement)}.
     *
     * <p>The tag's own name is preserved on the returned copy (MITE keeps the
     * name on every {@link NBTBase}); child names are re-assigned by
     * {@code setTag} as usual.</p>
     *
     * @param tag         the tree to copy and rewrite; {@code null} yields
     *                    {@code null} without validating the other arguments
     *                    (upstream returns {@code null} before touching them)
     * @param pattern     the regular expression to search for
     * @param replacement the replacement string, using {@link String#replaceAll} syntax
     * @return a new tree with replaced strings, or {@code null} for a null input
     */
    public static NBTBase replace(NBTBase tag, String pattern, String replacement) {
        if (tag == null) {
            return null;
        }
        if (pattern == null) {
            throw new NullPointerException("pattern");
        }
        if (replacement == null) {
            throw new NullPointerException("replacement");
        }
        switch (tag.getId()) {
            case 8: {
                String value = ((NBTTagString) tag).data;
                // A MITE string tag built by the single-argument constructor carries a null value.
                // Treat it as empty and skip the regex call, matching "nothing to replace"; this is
                // slightly more lenient than upstream, which would NPE on the null value.
                return new NBTTagString(
                        tag.getName(), value == null ? "" : value.replaceAll(pattern, replacement));
            }
            case 10: {
                NBTTagCompound source = (NBTTagCompound) tag;
                NBTTagCompound copy = new NBTTagCompound(tag.getName());
                for (String key : NbtCompat.sortedKeys(source)) {
                    copy.setTag(key, replace(source.getTag(key), pattern, replacement));
                }
                return copy;
            }
            case 9: {
                NBTTagList source = (NBTTagList) tag;
                NBTTagList copy = new NBTTagList(tag.getName());
                List<NBTBase> elements = NbtCompat.elements(source);
                for (NBTBase element : elements) {
                    copy.appendTag(replace(element, pattern, replacement));
                }
                return copy;
            }
            default:
                // Non-string scalars are copied so the result never shares state with the input.
                return tag.copy();
        }
    }
}
