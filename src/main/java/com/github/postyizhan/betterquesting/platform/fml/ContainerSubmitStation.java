package com.github.postyizhan.betterquesting.platform.fml;

import java.util.UUID;
import net.minecraft.Container;
import net.minecraft.EntityPlayer;
import net.minecraft.IInventory;
import net.minecraft.InventoryBasic;
import net.minecraft.InventoryPlayer;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.Slot;

import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_COUNT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_INPUT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_OUTPUT;

public final class ContainerSubmitStation extends Container {
    private static final int FIRST_HOTBAR_SLOT = SLOT_COUNT + 27;
    private static final int END = FIRST_HOTBAR_SLOT + InventoryPlayer.getHotbarSize();
    private static final int BOUND_PROPERTY = 0;

    private final TileSubmitStation station;
    private int stationX;
    private int stationY;
    private int stationZ;
    private boolean bound;
    private UUID questId;
    private int taskId = -1;
    private boolean sentBound;

    ContainerSubmitStation(EntityPlayer player, TileSubmitStation station) {
        super(player);
        this.station = station;
        IInventory inventory = station != null ? station : new InventoryBasic(TileSubmitStation.TITLE, false, SLOT_COUNT);
        addSlotToContainer(new Slot(inventory, SLOT_INPUT, 44, 36) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                // Client-side click prediction uses slot shape only. The server checks the task.
                return station == null ? stack != null && !getHasStack() : station.isItemValidForSlot(SLOT_INPUT, stack);
            }
        });
        addSlotToContainer(new Slot(inventory, SLOT_OUTPUT, 116, 36) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(player.inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < InventoryPlayer.getHotbarSize(); column++) {
            addSlotToContainer(new Slot(player.inventory, column, 8 + column * 18, 142));
        }
    }

    public static ContainerSubmitStation client(EntityPlayer player) {
        return new ContainerSubmitStation(player, null);
    }

    public static ContainerSubmitStation client(
        EntityPlayer player,
        int x,
        int y,
        int z,
        boolean bound,
        UUID questId,
        int taskId
    ) {
        ContainerSubmitStation container = new ContainerSubmitStation(player, null);
        container.stationX = x;
        container.stationY = y;
        container.stationZ = z;
        container.applyBinding(bound, questId, taskId);
        return container;
    }

    public TileSubmitStation station() {
        return station;
    }

    public int stationX() {
        return station != null ? station.xCoord : stationX;
    }

    public int stationY() {
        return station != null ? station.yCoord : stationY;
    }

    public int stationZ() {
        return station != null ? station.zCoord : stationZ;
    }

    public UUID questId() {
        return station != null ? station.boundQuestId() : questId;
    }

    public int taskId() {
        return station != null ? station.boundTaskId() : taskId;
    }

    public void applyBinding(boolean bound, UUID questId, int taskId) {
        this.bound = bound && questId != null && taskId >= 0;
        this.questId = this.bound ? questId : null;
        this.taskId = this.bound ? taskId : -1;
    }

    /** Repositions player inventory (slots 2..28) and hotbar (slots 29..37). */
    public void moveInventorySlots(int x, int y) {
        int idx = SLOT_COUNT;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                Slot slot = getSlot(idx++);
                slot.xDisplayPosition = x + col * 18;
                slot.yDisplayPosition = y + row * 18;
            }
        }
        for (int col = 0; col < InventoryPlayer.getHotbarSize(); col++) {
            Slot slot = getSlot(idx++);
            slot.xDisplayPosition = x + col * 18;
            slot.yDisplayPosition = y + 58;
        }
    }

    public void moveSubmitSlot(int x, int y) {
        Slot slot = getSlot(SLOT_INPUT);
        slot.xDisplayPosition = x;
        slot.yDisplayPosition = y;
    }

    public void moveReturnSlot(int x, int y) {
        Slot slot = getSlot(SLOT_OUTPUT);
        slot.xDisplayPosition = x;
        slot.yDisplayPosition = y;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return player == this.player && (station == null || station.isUseableByPlayer(player));
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= END || !canInteractWith(player)) return null;
        Slot slot = getSlot(index);
        if (!slot.getHasStack() || !slot.canTakeStack(player)) return null;
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        Slot input = getSlot(SLOT_INPUT);
        if (index < SLOT_COUNT) {
            if (!mergeItemStack(stack, SLOT_COUNT, END, true)) return null;
        } else if (input.isItemValid(stack)) {
            int count = Math.min(stack.stackSize, Math.min(input.getSlotStackLimit(), stack.getMaxStackSize()));
            if (count <= 0) return null;
            input.putStack(stack.splitStack(count));
        } else if (index < FIRST_HOTBAR_SLOT) {
            if (!mergeItemStack(stack, FIRST_HOTBAR_SLOT, END, false)) return null;
        } else if (!mergeItemStack(stack, SLOT_COUNT, FIRST_HOTBAR_SLOT, false)) {
            return null;
        }
        if (stack.stackSize == original.stackSize) return null;
        if (stack.stackSize == 0) slot.putStack(null);
        else slot.onSlotChanged();
        slot.onPickupFromSlot(player, stack);
        return original;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (station == null || !(player instanceof ServerPlayer server) || crafters.isEmpty()) return;
        if (server.playerInventoryBeingManipulated) {
            // MITE suppresses slot/cursor updates on accepted clicks, assuming identical prediction.
            // The task rule is server-only, so send the authoritative slots and cursor together.
            server.sendContainerToPlayer(this);
        }
        boolean current = station.isSetup();
        if (!sentBound || bound != current) {
            server.sendProgressBarUpdate(this, BOUND_PROPERTY, current ? 1 : 0);
            sentBound = true;
            bound = current;
        }
    }

    @Override
    public void updateProgressBar(int property, int value) {
        if (station == null && property == BOUND_PROPERTY) bound = value == 1;
    }

    public boolean isBound() {
        return bound;
    }

    /** The ordinary outside/drag sentinel is -999. Other presses address an actual slot. */
    public boolean acceptsClick(int slot, int button, int mode) {
        if (mode < 0 || mode > 6 || slot >= END) return false;
        if (slot < 0 && (slot != -999 || (mode != 0 && mode != 1 && mode != 5))) return false;
        return mode != 2 || (button >= 0 && button < InventoryPlayer.getHotbarSize());
    }
}
