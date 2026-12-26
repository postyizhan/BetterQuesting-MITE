package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationPump;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationState;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.EntityPlayer;
import net.minecraft.ISidedInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.MinecraftException;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.WorldServer;

import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_COUNT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_INPUT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_OUTPUT;

public final class TileSubmitStation extends TileEntity implements ISidedInventory {
    public static final String ID = "submit_station";
    static final String TITLE = "betterquesting.title.submit_station";
    private static final String STATION_OWNER_TAG = "stationOwner";

    private final SubmitStationState state = new SubmitStationState();
    private final ItemStack[] stacks = new ItemStack[SLOT_COUNT];
    private UUID stationOwner;

    /** Binds a task selected by a trusted server caller. */
    public void setupTask(UUID owner, UUID questId, int taskId) {
        if (worldObj == null || worldObj.isRemote) return;
        bindTask(owner, questId, taskId);
        onInventoryChanged();
    }

    private void bindTask(UUID owner, UUID questId, int taskId) {
        if (state.setup(owner, questId, taskId) && stationOwner == null) stationOwner = owner;
    }

    void recordPlacement(UUID placer) {
        if (stationOwner == null) {
            stationOwner = placer;
            onInventoryChanged();
        }
    }

    UUID stationOwner() {
        return stationOwner;
    }

    boolean hasItems() {
        return stacks[SLOT_INPUT] != null || stacks[SLOT_OUTPUT] != null || state.hasStoredItems();
    }

    /** The edit handler has checked that both slots are empty and the binding is valid. */
    void editBinding(UUID owner, UUID questId, int taskId, ChunkSave save) throws IOException, MinecraftException {
        UUID previousOwner = state.owner();
        UUID previousQuest = state.questId();
        int previousTask = state.taskId();
        UUID previousStationOwner = stationOwner;
        if (owner == null) {
            // Both slots are already empty, including any retained slot NBT.
            state.reset();
        } else {
            bindTask(owner, questId, taskId);
        }
        try {
            save.save();
        } catch (IOException | MinecraftException | RuntimeException failure) {
            state.setup(previousOwner, previousQuest, previousTask);
            stationOwner = previousStationOwner;
            throw failure;
        }
    }

    @FunctionalInterface
    interface ChunkSave {
        void save() throws IOException, MinecraftException;
    }

    boolean isSetup() {
        return state.isSetup();
    }

    public UUID boundQuestId() {
        return state.questId();
    }

    public int boundTaskId() {
        return state.taskId();
    }

    public UUID boundOwner() {
        return state.owner();
    }

    @Override
    public void updateEntity() {
        if (!(worldObj instanceof WorldServer world) || world.isRemote) return;
        var server = world.getMinecraftServer();
        var bridge = MiteQuestEvents.stationBridge(server);
        if (bridge == null) return;
        tick(world.getTotalWorldTime(), server.getTickCounter(), QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE), bridge);
    }

    void tick(long time, int tick, boolean editMode, QuestEventBridge bridge) {
        UUID owner = state.owner();
        if (!SubmitStationPump.shouldTick(false, state.isSetup(), editMode, time, owner != null)) return;

        // Read the current quest definition on each scheduled tick so edits are visible immediately.
        var ref = bridge.findTask(state.questId(), state.taskId());
        TaskRetrieval task = ref != null && ref.task() instanceof TaskRetrieval retrieval
            ? retrieval : null;
        ItemStack input = stacks[SLOT_INPUT];
        boolean outputPresent = stacks[SLOT_OUTPUT] != null || state.outputTag() != null;
        boolean canAccept = task != null && input != null && !outputPresent && bridge.eligible(ref, owner)
            && accepts(task, owner, input);
        var plan = SubmitStationPump.plan(false, state.isSetup(), editMode, time, owner != null,
            ref != null, task != null, input != null, outputPresent, canAccept);

        boolean inventoryChanged = false;
        boolean taskComplete = task != null && (task.isComplete(owner)
            || task instanceof TaskOptionalRetrieval optional && optional.isSkipped(owner));
        switch (plan.step()) {
            case SUBMIT -> {
                Item item = input.getItem();
                NBTTagCompound tags = input.getTagCompound();
                var sample = new HeldItem(null, input.getItemSubtype(), item.isDamageable(),
                    tags == null ? null : (NBTTagCompound) tags.copy(), matches(item));
                bridge.onSubmit(owner, tick, ref, sample, input.stackSize, taken -> {
                    input.stackSize -= taken;
                    if (input.stackSize == 0) putStack(SLOT_INPUT, null);
                    onInventoryChanged();
                });
                taskComplete = task.isComplete(owner);
            }
            case MOVE_TO_OUTPUT -> {
                putStack(SLOT_OUTPUT, input);
                putStack(SLOT_INPUT, null);
                inventoryChanged = true;
            }
            default -> { }
        }
        boolean reset = SubmitStationPump.postTick(false, ref != null, true, task != null, taskComplete).resetStation();
        if (reset) {
            state.reset();
            if (worldObj instanceof WorldServer world) {
                SubmitStationWindow.syncOpenViewers(world, this);
            }
        }
        if (inventoryChanged || reset) onInventoryChanged();
    }

    @Override
    public int getSizeInventory() {
        return SLOT_COUNT;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return SubmitStationState.isValidSlot(slot) ? stacks[slot] : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack stack = getStackInSlot(slot);
        if (stack == null || amount <= 0) return null;
        if (amount >= stack.stackSize) return getStackInSlotOnClosing(slot);
        ItemStack removed = stack.splitStack(amount);
        onInventoryChanged();
        return removed;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack stack = getStackInSlot(slot);
        if (stack != null) setInventorySlotContents(slot, null);
        return stack;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (!SubmitStationState.isValidSlot(slot)) return;
        putStack(slot, stack != null && stack.stackSize > 0 ? stack : null);
        onInventoryChanged();
    }

    private void putStack(int slot, ItemStack stack) {
        stacks[slot] = stack;
        // The live stack is the source for future saves. Clear any NBT from the previous occupant.
        if (slot == SLOT_INPUT) state.setInput(null);
        else state.setOutput(null);
    }

    @Override
    public String getUnlocalizedInvName() {
        return TITLE;
    }

    @Override
    public int getInventoryStackLimit() {
        return state.inventoryStackLimit(false, liveItemTask() != null);
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.worldObj != worldObj
            || isInvalid() || worldObj == null || worldObj.isRemote || !player.isEntityAlive()
            || !worldObj.blockExists(xCoord, yCoord, zCoord) || worldObj.getBlockTileEntity(xCoord, yCoord, zCoord) != this) {
            return false;
        }
        UUID playerId = state.owner() == null ? null : ServerIdentityContext.current(serverPlayer.mcServer)
            .flatMap(identities -> new MitePlayerIdentityAdapter(identities).resolve(player).identity())
            .map(identity -> identity.id()).orElse(null);
        return state.isUseableByPlayer(playerId, player.getDistanceSq(xCoord, yCoord, zCoord));
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot != SLOT_INPUT || stack == null || stack.stackSize <= 0 || stacks[SLOT_INPUT] != null) return false;
        TaskRetrieval task = liveItemTask();
        return state.isItemValidForSlot(slot, task != null, false, false,
            task != null && accepts(task, state.owner(), stack));
    }

    private TaskRetrieval liveItemTask() {
        if (!state.isSetup() || !(worldObj instanceof WorldServer world) || world.isRemote) return null;
        var bridge = MiteQuestEvents.stationBridge(world.getMinecraftServer());
        var ref = bridge == null ? null : bridge.findTask(state.questId(), state.taskId());
        return ref != null && ref.task() instanceof TaskRetrieval task && bridge.eligible(ref, state.owner()) ? task : null;
    }

    private static boolean accepts(TaskRetrieval task, UUID owner, ItemStack stack) {
        Item item = stack.getItem();
        return item != null && stack.stackSize > 0
            && task.canAcceptItem(owner, matches(item), stack.getItemSubtype(), item.isDamageable(), stack.getTagCompound());
    }

    private static Predicate<String> matches(Item item) {
        return id -> MiteItemLookup.findTaskItem(id) == item;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return state.accessibleSlotsFromSide();
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return state.canExtractItem(slot);
    }

    @Override
    public void openChest() {}

    @Override
    public void closeChest() {}

    @Override
    public void destroyInventory() {
        Arrays.fill(stacks, null);
        state.setInput(null);
        state.setOutput(null);
        onInventoryChanged();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        state.readFromNBT(nbt);
        // Older worlds only saved the player receiving the station's task progress.
        stationOwner = readStationOwner(nbt);
        stacks[SLOT_INPUT] = readStack(state.inputTag());
        stacks[SLOT_OUTPUT] = readStack(state.outputTag());
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        writeContents(nbt);
    }

    void writeContents(NBTTagCompound nbt) {
        // Slot APIs can mutate a returned ItemStack in place. Encode the current stack on save.
        if (stacks[SLOT_INPUT] != null) state.setInput(stacks[SLOT_INPUT].writeToNBT(new NBTTagCompound()));
        if (stacks[SLOT_OUTPUT] != null) state.setOutput(stacks[SLOT_OUTPUT].writeToNBT(new NBTTagCompound()));
        state.writeToNBT(nbt);
        nbt.setString(STATION_OWNER_TAG, stationOwner == null ? "" : stationOwner.toString());
    }

    private UUID readStationOwner(NBTTagCompound nbt) {
        if (!nbt.hasKey(STATION_OWNER_TAG)) return state.owner();
        if (NbtCompat.getTagId(nbt, STATION_OWNER_TAG) != 8) return null;
        String owner = nbt.getString(STATION_OWNER_TAG);
        if (owner.isEmpty()) return null;
        try {
            return UUID.fromString(owner);
        } catch (IllegalArgumentException invalidOwner) {
            return null;
        }
    }

    private static ItemStack readStack(NBTTagCompound nbt) {
        if (nbt == null || NbtCompat.getTagId(nbt, "id") != 2) return null;
        int id = nbt.getShort("id");
        if (id <= 0 || id >= Item.itemsList.length || Item.itemsList[id] == null) return null;
        try {
            ItemStack stack = ItemStack.loadItemStackFromNBT(nbt);
            return stack != null && stack.stackSize > 0 ? stack : null;
        } catch (ClassCastException invalidTag) {
            // Keep the original slot compound in SubmitStationState if MITE cannot decode it.
            return null;
        }
    }
}
