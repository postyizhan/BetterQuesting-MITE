package com.github.postyizhan.betterquesting.network.loot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Strict codec value object for the loot-claim display packet.
 *
 * <p>This is the strict encode/decode counterpart of the upstream
 * {@code NetLootClaim#sendReward} display payload (a "title" string plus a
 * "rewards" list of item compounds). Decoding is fail-closed: any malformed
 * input (missing keys, wrong tag types, oversized payloads, blank item ids,
 * negative amounts) yields {@link Optional#empty()} instead of propagating
 * garbage into the client GUI. All validation performed here beyond what the
 * upstream code does is a hardening measure specific to this repository.</p>
 *
 * <p>Instances are immutable: both the constructor input and the values handed
 * out by {@link #rewards()} are deep copies, so mutating an
 * {@link ItemTypeSpec} obtained from or passed into this class never affects
 * the frame's internal state.</p>
 */
public final class LootClaimFrame {

    /** Maximum number of Java chars allowed in the title. Upstream performs no check; this is a packet bound. */
    public static final int MAX_TITLE_CHARS = 128;
    /** Maximum number of reward entries shown at once (a double chest holds 54 slots). */
    public static final int MAX_REWARDS = 54;

    private static final String KEY_TITLE = "title";
    private static final String KEY_REWARDS = "rewards";

    private static final int TAG_ID_STRING = 8;
    private static final int TAG_ID_LIST = 9;

    private final String title;
    private final List<ItemTypeSpec> rewards;

    private LootClaimFrame(String title, List<ItemTypeSpec> rewards) {
        this.title = title;
        this.rewards = rewards;
    }

    /**
     * Creates a frame from the given title and reward list.
     *
     * @param title   display title, may be empty but never {@code null}, at most {@link #MAX_TITLE_CHARS} chars
     * @param rewards reward entries, never {@code null}, at most {@link #MAX_REWARDS} entries, no {@code null} elements
     * @return a new frame holding deep copies of the given specs; the copy goes through
     *         {@link ItemTypeSpec}'s NBT codec, so a negative {@code meta} is normalised to
     *         {@link ItemTypeSpec#WILDCARD_META} exactly as it would be on a save/load round trip
     * @throws NullPointerException     if {@code title}, {@code rewards} or any reward element is {@code null}
     * @throws IllegalArgumentException if the title or reward count exceeds its bound
     */
    public static LootClaimFrame of(String title, List<ItemTypeSpec> rewards) {
        if (title == null) {
            throw new NullPointerException("title");
        }
        if (title.length() > MAX_TITLE_CHARS) {
            throw new IllegalArgumentException(
                    "title exceeds " + MAX_TITLE_CHARS + " chars: " + title.length());
        }
        if (rewards == null) {
            throw new NullPointerException("rewards");
        }
        if (rewards.size() > MAX_REWARDS) {
            throw new IllegalArgumentException(
                    "rewards exceeds " + MAX_REWARDS + " entries: " + rewards.size());
        }
        List<ItemTypeSpec> copy = new ArrayList<>(rewards.size());
        for (int i = 0; i < rewards.size(); i++) {
            ItemTypeSpec spec = rewards.get(i);
            if (spec == null) {
                throw new NullPointerException("rewards[" + i + "]");
            }
            copy.add(deepCopy(spec));
        }
        return new LootClaimFrame(title, copy);
    }

    /** @return the display title, possibly empty, never {@code null} */
    public String title() {
        return title;
    }

    /**
     * @return an unmodifiable list of deep copies of the reward entries; mutating the returned
     *         elements does not affect this frame
     */
    public List<ItemTypeSpec> rewards() {
        List<ItemTypeSpec> out = new ArrayList<>(rewards.size());
        for (ItemTypeSpec spec : rewards) {
            out.add(deepCopy(spec));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Serializes this frame into the given compound.
     *
     * <p>All entries are validated before anything is written: any spec with a {@code null} or
     * blank {@code itemId}, or a negative {@code amount}, is treated as a caller bug and rejected
     * with an {@link IllegalArgumentException}.</p>
     *
     * @param tags the compound to write into, never {@code null}
     * @return the same {@code tags} instance
     * @throws NullPointerException     if {@code tags} is {@code null}
     * @throws IllegalArgumentException if any reward entry fails pre-encode validation
     */
    public NBTTagCompound writeToNBT(NBTTagCompound tags) {
        if (tags == null) {
            throw new NullPointerException("tags");
        }
        for (int i = 0; i < rewards.size(); i++) {
            ItemTypeSpec spec = rewards.get(i);
            if (spec.itemId == null || spec.itemId.trim().isEmpty()) {
                throw new IllegalArgumentException("rewards[" + i + "].itemId is blank");
            }
            if (spec.amount < 0) {
                throw new IllegalArgumentException("rewards[" + i + "].amount is negative: " + spec.amount);
            }
        }
        tags.setString(KEY_TITLE, title);
        NBTTagList list = new NBTTagList();
        for (ItemTypeSpec spec : rewards) {
            // Write from a detached copy: ItemTypeSpec.writeToNBT stores spec.tags by reference,
            // so writing the internal instance would let the caller mutate our state through the
            // returned tags compound.
            list.appendTag(deepCopy(spec).writeToNBT(new NBTTagCompound()));
        }
        tags.setTag(KEY_REWARDS, list);
        return tags;
    }

    /**
     * Decodes a frame from the given compound.
     *
     * <p>Fail-closed: every structural or semantic violation (missing keys, wrong tag types,
     * oversized title or list, non-compound entries, blank item ids, negative amounts) results
     * in {@link Optional#empty()}. Unknown extra keys are ignored. This method never throws.</p>
     *
     * @param tags the compound to decode, may be {@code null}
     * @return the decoded frame, or {@link Optional#empty()} for any malformed input
     */
    public static Optional<LootClaimFrame> decode(NBTTagCompound tags) {
        if (tags == null) {
            return Optional.empty();
        }
        try {
            if (NbtCompat.getTagId(tags, KEY_TITLE) != TAG_ID_STRING) {
                return Optional.empty();
            }
            String title = tags.getString(KEY_TITLE);
            if (title == null || title.length() > MAX_TITLE_CHARS) {
                return Optional.empty();
            }
            if (NbtCompat.getTagId(tags, KEY_REWARDS) != TAG_ID_LIST) {
                return Optional.empty();
            }
            NBTTagList list = NbtCompat.getListOrEmpty(tags, KEY_REWARDS);
            int count = list.tagCount();
            if (count > MAX_REWARDS) {
                return Optional.empty();
            }
            List<ItemTypeSpec> specs = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                NBTTagCompound entry = NbtCompat.getCompoundAt(list, i);
                if (entry == null) {
                    return Optional.empty();
                }
                ItemTypeSpec spec = new ItemTypeSpec();
                spec.readFromNBT(entry);
                // ItemTypeSpec.readFromNBT keeps the source "tag" compound by reference; detach it
                // so later mutation of the wire packet cannot change this frame.
                spec.tags = (NBTTagCompound) spec.tags.copy();
                if (spec.itemId == null || spec.itemId.trim().isEmpty()) {
                    return Optional.empty();
                }
                if (spec.amount < 0) {
                    return Optional.empty();
                }
                specs.add(spec);
            }
            return Optional.of(new LootClaimFrame(title, specs));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static ItemTypeSpec deepCopy(ItemTypeSpec spec) {
        ItemTypeSpec copy = new ItemTypeSpec();
        copy.readFromNBT(spec.writeToNBT(new NBTTagCompound()));
        // writeToNBT stores the tags compound by reference and readFromNBT keeps that same child
        // object, so without this copy the result would still share the caller's NBT tree.
        copy.tags = (NBTTagCompound) copy.tags.copy();
        return copy;
    }
}
