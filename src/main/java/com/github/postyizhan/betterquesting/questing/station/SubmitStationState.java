package com.github.postyizhan.betterquesting.questing.station;

import java.util.Optional;
import java.util.UUID;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;

import net.minecraft.NBTTagCompound;

/**
 * Platform-independent state holder that mirrors the behavior of the upstream
 * {@code TileSubmitStation} (BetterQuesting-master, blocks/TileSubmitStation.java)
 * without containing any platform-specific types such as {@code ItemStack},
 * {@code TileEntity}, or {@code EntityPlayer}.
 * <p>
 * This class intentionally contains no platform types. The caller (platform layer)
 * is responsible for translating between {@code ItemStack} and {@code NBTTagCompound}
 * before handing data to this class; slot payloads are stored here purely as
 * detached NBT copies.
 * <p>
 * Behavior is replicated item-by-item from the upstream tile entity:
 * <ul>
 *   <li>{@link #SLOT_INPUT} / {@link #SLOT_OUTPUT} / {@link #SLOT_COUNT} mirror
 *       {@code SLOT_INPUT}, {@code SLOT_OUTPUT}, {@code SIZE_INVENTORY}.</li>
 *   <li>{@link #isValidSlot(int)} mirrors {@code isValidSlot}.</li>
 *   <li>{@link #inventoryStackLimit(boolean, boolean)} mirrors
 *       {@code getInventoryStackLimit}: 0 when not set up, 1 for fluid tasks
 *       (items must be submitted one by one), 64 for item tasks, 0 otherwise.</li>
 *   <li>{@link #isItemValidForSlot(int, boolean, boolean, boolean, boolean)} mirrors
 *       {@code isItemValidForSlot}: only the input slot accepts items, and only
 *       when there is an item task, the slot is empty, the task is incomplete,
 *       and the task can accept the item.</li>
 *   <li>{@link #canInsertItem(int, boolean, boolean, boolean, boolean)} delegates
 *       to {@code isItemValidForSlot}, exactly like upstream.</li>
 *   <li>{@link #canExtractItem(int)} returns true only for the output slot.</li>
 *   <li>{@link #isUseableByPlayer(UUID, double)} mirrors
 *       {@code isUseableByPlayer}: unbound stations are usable by anyone; bound
 *       stations only by their owner; distance must be strictly less than
 *       {@link #USE_DISTANCE_SQ} (256).</li>
 *   <li>{@link #accessibleSlotsFromSide()} mirrors
 *       {@code getAccessibleSlotsFromSide(int side)} which returns the same
 *       {@code {SLOT_INPUT, SLOT_OUTPUT}} pair regardless of side. Here a fresh
 *       array is returned each call so callers may mutate it freely.</li>
 *   <li>{@link #setup(UUID, UUID, int)} mirrors {@code setupTask}: any invalid
 *       argument triggers a full metadata reset (returning false), otherwise the
 *       values are stored. Unlike upstream, quest database resolution is the
 *       caller's responsibility; this class performs no database lookups.</li>
 *   <li>{@link #reset()} mirrors upstream {@code reset()}: it clears
 *       {@code owner}, {@code questId} and {@code taskId} but <b>does not touch
 *       the item slots</b>. This quirk is intentional and preserved.</li>
 *   <li>{@link #writeToNBT(NBTTagCompound)} / {@link #readFromNBT(NBTTagCompound)}
 *       mirror upstream NBT round-tripping, including the second quirk: when the
 *       {@code "owner"} string fails to parse as a UUID, the already-read item
 *       slots are <b>kept</b> while the metadata is cleared (upstream reads items
 *       first, then resets on parse failure).</li>
 * </ul>
 * <p>
 * Hardening beyond upstream (documented intentionally):
 * {@link #readFromNBT(NBTTagCompound)} is fail-safe against malformed NBT.
 * Upstream would throw on a negative legacy {@code "questID"} integer; this class
 * treats any conversion failure as an unbound quest instead of propagating the
 * exception. Slot tags are only accepted when they are non-empty compound tags,
 * and empty compounds are normalized to {@code null} slots.
 */
public final class SubmitStationState {

    /** Index of the input slot, mirroring upstream {@code SLOT_INPUT}. */
    public static final int SLOT_INPUT = 0;
    /** Index of the output slot, mirroring upstream {@code SLOT_OUTPUT}. */
    public static final int SLOT_OUTPUT = 1;
    /** Total slot count, mirroring upstream {@code SIZE_INVENTORY}. */
    public static final int SLOT_COUNT = 2;
    /** Stack limit when an item task is present, mirroring upstream's 64. */
    public static final int ITEM_STACK_LIMIT = 64;
    /** Stack limit when a fluid task is present (submit one by one), mirroring upstream's 1. */
    public static final int FLUID_STACK_LIMIT = 1;
    /** Maximum usage distance squared, mirroring upstream's strict {@code < 256} check. */
    public static final double USE_DISTANCE_SQ = 256.0D;

    /** Bound owner UUID, or null when unbound. */
    private UUID owner;
    /** Bound quest UUID, or null when unbound. */
    private UUID questId;
    /** Bound task id, or -1 when unbound. */
    private int taskId = -1;
    /** Input slot payload; null for an empty slot, otherwise a detached copy. */
    private NBTTagCompound input;
    /** Output slot payload; null for an empty slot, otherwise a detached copy. */
    private NBTTagCompound output;

    /**
     * Mirrors upstream {@code isSetup()}: the station is considered set up only
     * when the owner and quest are bound and the task id is non-negative.
     *
     * @return true when fully bound
     */
    public boolean isSetup() {
        return owner != null && questId != null && taskId >= 0;
    }

    /**
     * @return the bound owner UUID, or null when unbound
     */
    public UUID owner() {
        return owner;
    }

    /**
     * @return the bound quest UUID, or null when unbound
     */
    public UUID questId() {
        return questId;
    }

    /**
     * @return the bound task id, or -1 when unbound
     */
    public int taskId() {
        return taskId;
    }

    /** Includes opaque slot data retained when the current game cannot load a saved item. */
    public boolean hasStoredItems() {
        return input != null || output != null;
    }

    /**
     * Mirrors the valid/invalid branches of upstream {@code setupTask}: when any
     * argument is invalid ({@code owner == null}, {@code questId == null}, or
     * {@code taskId < 0}) the metadata is reset and false is returned; otherwise
     * all values are stored and true is returned. Unlike upstream, no quest
     * database lookup is performed here - validating that {@code questId} exists
     * in the database is the caller's responsibility.
     *
     * @param owner  the owning player's UUID
     * @param questId the quest UUID
     * @param taskId  the task id within the quest
     * @return true when the station was successfully bound
     */
    public boolean setup(UUID owner, UUID questId, int taskId) {
        if (owner == null || questId == null || taskId < 0) {
            reset();
            return false;
        }
        this.owner = owner;
        this.questId = questId;
        this.taskId = taskId;
        return true;
    }

    /**
     * Mirrors upstream {@code reset()}: clears owner, quest and task id but
     * deliberately leaves the item slots untouched. This quirk (items surviving
     * a reset) exists in the original tile entity and is preserved here.
     */
    public void reset() {
        resetMetadata();
    }

    /**
     * Mirrors upstream {@code isValidSlot(int)}.
     *
     * @param slot the slot index to test
     * @return true when {@code 0 <= slot < SLOT_COUNT}
     */
    public static boolean isValidSlot(int slot) {
        return 0 <= slot && slot < SLOT_COUNT;
    }

    /**
     * Mirrors upstream {@code getInventoryStackLimit()}: 0 when not set up,
     * {@link #FLUID_STACK_LIMIT} (1) when a fluid task is present (items must be
     * submitted one by one), {@link #ITEM_STACK_LIMIT} (64) when an item task is
     * present, and 0 otherwise. Fluid takes priority, matching the upstream
     * if/else ordering.
     *
     * @param hasFluidTask whether the bound task is a fluid task
     * @param hasItemTask  whether the bound task is an item task
     * @return the effective stack limit for this station
     */
    public int inventoryStackLimit(boolean hasFluidTask, boolean hasItemTask) {
        if (!isSetup()) return 0;
        if (hasFluidTask) return FLUID_STACK_LIMIT;
        if (hasItemTask) return ITEM_STACK_LIMIT;
        return 0;
    }

    /**
     * Mirrors upstream {@code isItemValidForSlot(int, ItemStack)}: only the input
     * slot may accept items, and only when there is an item task, the slot is
     * empty, the task is incomplete, and the task accepts the offered item.
     * The caller supplies the pre-computed task answers since this class holds no
     * quest/task references. When the station is not set up the caller must pass
     * {@code hasItemTask == false}: upstream {@code getItemTask()} returns null
     * for an unbound station, so no item task can be present.
     *
     * @param slot          the slot index
     * @param hasItemTask   whether the bound task is an item task
     * @param inputOccupied whether the input slot currently holds an item
     * @param taskComplete  whether the bound task is already complete
     * @param taskAccepts   whether the bound task can accept the offered item
     * @return true when the item may be placed into the slot
     */
    public boolean isItemValidForSlot(int slot, boolean hasItemTask, boolean inputOccupied,
                                      boolean taskComplete, boolean taskAccepts) {
        if (slot != SLOT_INPUT) {
            return false;
        }
        return hasItemTask && !inputOccupied && !taskComplete && taskAccepts;
    }

    /**
     * Mirrors upstream {@code canInsertItem}, which simply delegates to
     * {@code isItemValidForSlot}.
     *
     * @param slot          the slot index
     * @param hasItemTask   whether the bound task is an item task
     * @param inputOccupied whether the input slot currently holds an item
     * @param taskComplete  whether the bound task is already complete
     * @param taskAccepts   whether the bound task can accept the offered item
     * @return the result of {@link #isItemValidForSlot(int, boolean, boolean, boolean, boolean)}
     */
    public boolean canInsertItem(int slot, boolean hasItemTask, boolean inputOccupied,
                                 boolean taskComplete, boolean taskAccepts) {
        return isItemValidForSlot(slot, hasItemTask, inputOccupied, taskComplete, taskAccepts);
    }

    /**
     * Mirrors upstream {@code canExtractItem}: only the output slot may be
     * extracted from.
     *
     * @param slot the slot index
     * @return true when {@code slot == SLOT_OUTPUT}
     */
    public boolean canExtractItem(int slot) {
        return slot == SLOT_OUTPUT;
    }

    /**
     * Mirrors upstream {@code isUseableByPlayer(EntityPlayer)}: an unbound station
     * is usable by anyone, a bound station only by its owner, and the squared
     * distance must be strictly less than {@link #USE_DISTANCE_SQ} (256).
     * When the station is bound and {@code player} is null, the result is false
     * (a null UUID can never equal the bound owner).
     *
     * @param player     the interacting player's UUID (may be null)
     * @param distanceSq squared distance from the player to the station
     * @return true when the player may use the station
     */
    public boolean isUseableByPlayer(UUID player, double distanceSq) {
        return (owner == null || owner.equals(player)) && distanceSq < USE_DISTANCE_SQ;
    }

    /**
     * Mirrors upstream {@code getAccessibleSlotsFromSide(int side)}, which returns
     * {@code {SLOT_INPUT, SLOT_OUTPUT}} for every side. A fresh array is returned
     * on each call so callers may mutate it without polluting internal state.
     *
     * @return a new array {@code {SLOT_INPUT, SLOT_OUTPUT}}
     */
    public int[] accessibleSlotsFromSide() {
        return new int[] { SLOT_INPUT, SLOT_OUTPUT };
    }

    /**
     * @return a detached deep copy of the input slot payload, or null when empty
     */
    public NBTTagCompound inputTag() {
        return input == null ? null : (NBTTagCompound) input.copy();
    }

    /**
     * @return a detached deep copy of the output slot payload, or null when empty
     */
    public NBTTagCompound outputTag() {
        return output == null ? null : (NBTTagCompound) output.copy();
    }

    /**
     * Sets the input slot. A null or empty compound clears the slot; any other
     * value is stored as a detached copy, mirroring how upstream keeps an
     * independent {@code ItemStack} in the slot array.
     *
     * @param tag the item payload, or null/empty to clear
     */
    public void setInput(NBTTagCompound tag) {
        this.input = normalizeSlot(tag);
    }

    /**
     * Sets the output slot. A null or empty compound clears the slot; any other
     * value is stored as a detached copy.
     *
     * @param tag the item payload, or null/empty to clear
     */
    public void setOutput(NBTTagCompound tag) {
        this.output = normalizeSlot(tag);
    }

    /**
     * Mirrors upstream {@code writeToNBT(NBTTagCompound)}: writes {@code "owner"}
     * (empty string when unbound), the quest id via
     * {@code NbtUuid.UuidValueType.QUEST.tryWriteId} (omitted when unbound),
     * {@code "task"} as an int, and {@code "input"}/{@code "output"} where empty
     * slots are written as new empty compounds and occupied slots as copies.
     *
     * @param tags the compound to write into
     * @return the same {@code tags} instance, for chaining
     * @throws NullPointerException if {@code tags} is null
     */
    public NBTTagCompound writeToNBT(NBTTagCompound tags) {
        if (tags == null) {
            throw new NullPointerException("tags");
        }
        tags.setString("owner", owner != null ? owner.toString() : "");
        NbtUuid.UuidValueType.QUEST.tryWriteId(questId, tags);
        tags.setInteger("task", taskId);
        tags.setTag("input", input != null ? (NBTTagCompound) input.copy() : new NBTTagCompound());
        tags.setTag("output", output != null ? (NBTTagCompound) output.copy() : new NBTTagCompound());
        return tags;
    }

    /**
     * Mirrors upstream {@code readFromNBT(NBTTagCompound)}, including both of its
     * quirks:
     * <ol>
     *   <li>Item slots are read first. Only a non-empty compound tag with id 10
     *       is kept (as a copy); anything else - including an empty compound,
     *       which is how empty slots are written - is normalized to null.</li>
     *   <li>Then {@code "owner"} is parsed. If it is a string tag (id 8) its value
     *       is used, otherwise the empty string. If {@code UUID.fromString} fails,
     *       the metadata is cleared and the method returns while <b>keeping the
     *       already-read item slots</b> - exactly like upstream, where items are
     *       loaded before the parse failure triggers {@code reset()}.</li>
     *   <li>{@code questId} is read via {@code NbtUuid.UuidValueType.QUEST.tryReadId};
     *       failing that, a numeric legacy {@code "questID"} key is converted with
     *       {@code UuidConverter.convertLegacyId} for old-world compatibility.</li>
     *   <li>{@code taskId} is read from {@code "task"} only when it is numeric,
     *       otherwise it defaults to -1.</li>
     *   <li>If the resulting state is not fully set up, the metadata is cleared
     *       but the item slots are kept.</li>
     * </ol>
     * Hardening (intentional deviation): a negative or otherwise unconvertible
     * legacy {@code "questID"} leaves the quest unbound instead of propagating
     * the {@code IllegalArgumentException} the upstream code would throw. When
     * {@code tags} is null everything, including slots, is cleared since there is
     * no data at all.
     *
     * @param tags the compound to read from, or null to clear all state
     */
    public void readFromNBT(NBTTagCompound tags) {
        if (tags == null) {
            resetMetadata();
            input = null;
            output = null;
            return;
        }

        // 1) Item slots first, exactly like upstream. Only non-empty compounds survive.
        input = readSlot(tags, "input");
        output = readSlot(tags, "output");

        // 2) Owner: string tag (id 8) or treat as empty; parse failure keeps the slots.
        String ownerStr = NbtCompat.getTagId(tags, "owner") == 8 ? tags.getString("owner") : "";
        try {
            owner = UUID.fromString(ownerStr);
        } catch (Exception e) {
            resetMetadata();
            return;
        }

        // 3) Quest: modern QUEST id first, then legacy numeric fallback.
        questId = null;
        Optional<UUID> questIdOptional = NbtUuid.UuidValueType.QUEST.tryReadId(tags);
        if (questIdOptional.isPresent()) {
            questId = questIdOptional.get();
        } else if (NbtCompat.isNumeric(tags, "questID")) {
            // Old-world compatibility. Upstream would throw on negative ids;
            // here we fail safe and leave the quest unbound.
            try {
                questId = UuidConverter.convertLegacyId(tags.getInteger("questID"));
            } catch (IllegalArgumentException ex) {
                questId = null;
            }
        }

        // 4) Task: numeric only, otherwise -1.
        taskId = NbtCompat.isNumeric(tags, "task") ? tags.getInteger("task") : -1;

        // 5) Incomplete setup clears metadata but keeps the slots.
        if (!isSetup()) {
            resetMetadata();
        }
    }

    /**
     * Clears owner/questId/taskId without touching the item slots. The private
     * twin of the public {@link #reset()}; kept separate to make the call sites
     * inside {@link #readFromNBT(NBTTagCompound)} read as internal bookkeeping.
     */
    private void resetMetadata() {
        owner = null;
        questId = null;
        taskId = -1;
    }

    /**
     * Normalizes an incoming slot payload: null or empty compound becomes null,
     * anything else is stored as a detached copy.
     */
    private static NBTTagCompound normalizeSlot(NBTTagCompound tag) {
        if (tag == null || NbtCompat.sortedKeys(tag).isEmpty()) {
            return null;
        }
        return (NBTTagCompound) tag.copy();
    }

    /**
     * Reads one slot from NBT: only a compound tag (id 10) with at least one key
     * is kept, as a detached copy. Empty compounds (the way empty slots are
     * written) are normalized to null.
     */
    private static NBTTagCompound readSlot(NBTTagCompound tags, String key) {
        if (NbtCompat.getTagId(tags, key) != 10) {
            return null;
        }
        return normalizeSlot(tags.getCompoundTag(key));
    }
}
