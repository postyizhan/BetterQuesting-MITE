package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskBlockBreak;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * Block break task configuration plus the pure value rules upstream applies in
 * {@code onBlockBreak} and {@code detect}.
 *
 * <p>The break event is not wired up yet: this class persists the editor-facing settings, the
 * per-player per-spec break counts, the value-only checks (spec matching, count advancement,
 * completion check) and {@link #applyBlockBreak}, which turns an already-collected break into
 * progress and completion. Resolving {@link BlockTypeSpec#blockId} against the block registry, the ore
 * dictionary lookup and reading the tile entity NBT all need live game objects and are out of
 * scope; the platform layer does that and hands the results to {@link #applyBlockBreak}.
 */
public class TaskBlockBreak extends TaskProgressableBase<int[]> {

    public final List<BlockTypeSpec> blockTypes = new ArrayList<>();

    /**
     * Starts with a single empty spec, exactly like upstream. Its {@link BlockTypeSpec#blockId} is
     * left {@code ""} rather than resolved to a default block: upstream defaults to
     * {@code Blocks.log}, but this class does not consult the block registry, so a later slice
     * that does may fill the default in.
     */
    public TaskBlockBreak() {
        blockTypes.add(new BlockTypeSpec());
    }

    /**
     * Reads the {@code blocks} list and then the legacy flat keys, in that order.
     *
     * <p>{@code blocks} is read through {@link NbtCompat#getListOrEmpty}; only compound elements
     * (id 10) become specs, anything else is skipped. Each spec is read with
     * {@link BlockTypeSpec#readFromNBT}.
     *
     * <p>Legacy: when {@code blockID} holds a string tag (upstream guards with
     * {@code hasKey("blockID", TAG_STRING)}), a spec is built from {@code blockID} /
     * {@code blockMeta} / {@code blockNBT} / {@code amount} and <em>appended</em> to the list end,
     * even when {@code blockID} is {@code ""}, exactly as upstream appends unconditionally. Two
     * deliberate differences: the id is kept as the raw string (upstream resolves it through the
 * block registry and falls back to {@code Blocks.log} when unknown), and {@code blockMeta} /
     * {@code amount} are read through {@link NbtCompat#isNumeric} + {@link NbtNumbers#readAsInt}
     * because MITE's {@code getInteger} throws on byte / short tags; a missing or non-numeric
     * value yields {@code 0}, the same default {@code getInteger} gives. A {@code blockNBT} that
     * is missing or not a compound yields an empty compound.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        blockTypes.clear();
        NBTTagList blockList = NbtCompat.getListOrEmpty(nbt, "blocks");
        for (NBTBase element : NbtCompat.elements(blockList)) {
            if (element.getId() != 10) {
                continue;
            }
            BlockTypeSpec spec = new BlockTypeSpec();
            spec.readFromNBT((NBTTagCompound) element);
            blockTypes.add(spec);
        }

        if (NbtCompat.getTagId(nbt, "blockID") == 8) {
            BlockTypeSpec legacy = new BlockTypeSpec();
            legacy.blockId = nbt.getString("blockID");
            legacy.meta = readNumericOrZero(nbt, "blockMeta");
            legacy.tags = NbtCompat.getTagId(nbt, "blockNBT") == 10
                ? nbt.getCompoundTag("blockNBT")
                : new NBTTagCompound();
            legacy.amount = readNumericOrZero(nbt, "amount");
            blockTypes.add(legacy);
        }
    }

    /**
     * Writes {@code blocks} as a list of one compound per spec, always, even when there are none,
     * so the compound keeps a stable shape. The legacy flat keys are not written back.
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList blockList = new NBTTagList();
        for (BlockTypeSpec spec : blockTypes) {
            blockList.appendTag(spec.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("blocks", blockList);
        return nbt;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskBlockBreak.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.block_break";
    }

    /**
     * Returns a copy of the recorded per-spec counts of {@code uuid}; the array length always
     * equals {@code blockTypes.size()}. A {@code null} uuid, a player without a record, or a
     * record whose length no longer matches the spec list yields a fresh all-zero array, as
     * upstream does. A copy is returned so the caller cannot mutate stored state through it.
     */
    @Override
    public int[] getUsersProgress(UUID uuid) {
        int[] progress = uuid == null ? null : userProgress.get(uuid);
        if (progress == null || progress.length != blockTypes.size()) {
            return new int[blockTypes.size()];
        }
        return Arrays.copyOf(progress, progress.length);
    }

    /**
     * Two shapes, both ending in an array of length {@code blockTypes.size()}:
     * <ul>
     *   <li>Legacy: {@code data} is a list (id 9). Each numeric element is read with
     *       {@link NbtNumbers#readAsInt}; a non-numeric or missing element counts as {@code 0},
     *       whereas upstream would throw a {@code ClassCastException} on a non-primitive element.</li>
     *   <li>Current: {@code data} is an int array (id 11), read with {@code getIntArray}.</li>
     * </ul>
     * Only {@code min(data, specs)} values are copied; the remaining slots stay {@code 0}. A
     * {@code data} key of any other tag type (or absent) yields all zeroes: MITE's
     * {@code getIntArray} / {@code getTagList} throw {@code ReportedException} on a type mismatch,
     * so the tag id is checked before either is called.
     */
    @Override
    public int[] readUserProgressFromNBT(NBTTagCompound nbt) {
        int[] progress = new int[blockTypes.size()];
        int dataId = NbtCompat.getTagId(nbt, "data");
        if (dataId == 9) {
            List<NBTBase> elements = NbtCompat.elements(nbt.getTagList("data"));
            for (int i = 0; i < progress.length && i < elements.size(); i++) {
                NBTBase element = elements.get(i);
                progress[i] = NbtNumbers.isNumeric(element) ? NbtNumbers.readAsInt(element) : 0;
            }
            return progress;
        }
        if (dataId != 11) {
            return progress;
        }
        int[] data = nbt.getIntArray("data");
        System.arraycopy(data, 0, progress, 0, Math.min(data.length, progress.length));
        return progress;
    }

    /**
     * Writes {@code progress} as the {@code data} int array. {@code null} is written as an empty
     * array and a non-null array is copied, so the stored state is never aliased by the compound.
     */
    @Override
    public void writeUserProgressToNBT(NBTTagCompound nbt, int[] progress) {
        nbt.setIntArray("data", progress == null ? new int[0] : Arrays.copyOf(progress, progress.length));
    }

    /**
     * Returns whether the broken block matches the spec at {@code index}. An out-of-range index
     * matches nothing. See {@link BlockTypeSpec#matches} for the rule, which reproduces upstream
     * {@code onBlockBreak} (TaskBlockBreak.java:170-178).
     */
    public boolean matchesSpec(int index, String blockId, int meta, boolean oreDictMatch, NBTTagCompound tags) {
        if (index < 0 || index >= blockTypes.size()) {
            return false;
        }
        return blockTypes.get(index).matches(blockId, meta, oreDictMatch, tags);
    }

    /**
     * Advances {@code progress} for one broken block and reports whether anything changed,
     * reproducing the loop of upstream {@code onBlockBreak} (TaskBlockBreak.java:167-186).
     *
     * <p>The <em>first</em> matching spec is the only one considered (upstream {@code break}s).
     * If that spec is already full ({@code progress[i] >= amount}) the method returns
     * {@code false} without touching the array, and does not fall through to a later spec that
     * might also match. Otherwise {@code progress[i]} is incremented and {@code true} returned.
     *
     * <p>{@code progress == null}, an array whose length differs from {@code blockTypes.size()}
     * or an empty spec list returns {@code false} and modifies nothing.
     */
    public boolean advance(int[] progress, String blockId, int meta, boolean oreDictMatch, NBTTagCompound tags) {
        return advance(progress, index -> matchesSpec(index, blockId, meta, oreDictMatch, tags));
    }

    private boolean advance(int[] progress, IntPredicate matches) {
        if (progress == null || progress.length != blockTypes.size() || blockTypes.isEmpty()) {
            return false;
        }
        for (int i = 0; i < blockTypes.size(); i++) {
            if (!matches.test(i)) {
                continue;
            }
            if (progress[i] >= blockTypes.get(i).amount) {
                return false;
            }
            progress[i]++;
            return true;
        }
        return false;
    }

    /**
     * Applies one already-collected block break to {@code player}: advances the per-spec count and
     * marks the player complete once every spec has reached its {@code amount}. This is the part
     * of upstream {@code onBlockBreak} (TaskBlockBreak.java:164-191) that follows the world
     * lookup, followed by the completion pass of {@code detect} (TaskBlockBreak.java:144-149),
     * for a single player instead of a whole party.
     *
     * <p>The platform layer is responsible for collecting the event data: {@code blockId} is the
     * registry name of the broken block, {@code meta} its metadata, {@code oreDictMatch} whether
     * the block is registered under the ore dictionary entry of any spec, and {@code tags} the
     * tile entity NBT ({@code null} when the block has none).
     *
     * <p>Returns {@code true} when the stored progress changed, {@code false} otherwise. Nothing is
     * written when {@code player} is {@code null}, the player is already complete (a completed
     * task is never advanced again) or the break matches no spec that still has room; see
     * {@link #advance} for the matching rule.
     */
    public boolean applyBlockBreak(UUID player, String blockId, int meta, boolean oreDictMatch, NBTTagCompound tags) {
        return applyBlockBreak(player, progress -> advance(progress, blockId, meta, oreDictMatch, tags));
    }

    /** Applies one break whose registered name also has aliases in saved task definitions. */
    public boolean applyBlockBreak(UUID player, int meta, NBTTagCompound tags, Predicate<String> matchesId) {
        return applyBlockBreak(player, progress -> advance(progress, index -> {
            String id = blockTypes.get(index).blockId;
            return matchesId.test(id) && matchesSpec(index, id, meta, false, tags);
        }));
    }

    private boolean applyBlockBreak(UUID player, Predicate<int[]> advanceProgress) {
        if (player == null || isComplete(player)) {
            return false;
        }
        int[] progress = getUsersProgress(player);
        if (!advanceProgress.test(progress)) {
            return false;
        }
        setUserProgress(player, progress);
        if (isSatisfied(progress)) {
            setComplete(player);
        }
        return true;
    }

    /**
     * Returns whether every spec has reached its {@code amount}, the condition upstream
     * {@code detect} (TaskBlockBreak.java:144-149) uses before {@code setComplete}. An empty spec
     * list is satisfied (upstream's loop does not run and completion is granted).
     *
     * <p>{@code progress == null} or a length mismatch returns {@code false}, except when there are
     * no specs at all, in which case the result is {@code true} regardless.
     */
    public boolean isSatisfied(int[] progress) {
        if (blockTypes.isEmpty()) {
            return true;
        }
        if (progress == null || progress.length != blockTypes.size()) {
            return false;
        }
        for (int i = 0; i < blockTypes.size(); i++) {
            if (progress[i] < blockTypes.get(i).amount) {
                return false;
            }
        }
        return true;
    }

    private static int readNumericOrZero(NBTTagCompound nbt, String key) {
        return NbtCompat.isNumeric(nbt, key) ? NbtNumbers.readAsInt(nbt.getTag(key)) : 0;
    }
}
