package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.questing.station.ObservationStationPump;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;

/** A pending right-click request. All six faces are sampled together on one server tick. */
final class ObservationStationScan {
    static final int MAX_SLOTS_PER_INVENTORY = 128;
    private static final int[][] FACES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private final int x;
    private final int y;
    private final int z;
    private boolean ready;

    ObservationStationScan(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** Returns null while waiting for the pump cadence or the server's next scan slot. */
    Result advance(int serverTick, long worldTime, boolean ownerPresent, boolean editMode,
                   TickBudget budget, Neighborhood neighborhood) {
        if (!ownerPresent) return Result.status(Status.FORBIDDEN);
        if (editMode) return Result.status(Status.EDIT_MODE);
        ready |= ObservationStationPump.shouldScan(ownerPresent, editMode, true, false, worldTime);
        if (!ready || !budget.tryAcquire(serverTick)) return null;
        if (!neighborhood.targetExists(x, y, z)) return Result.status(Status.TARGET_MISSING);

        List<ItemStack> stacks = new ArrayList<>();
        int containers = 0;
        int outOfBounds = 0;
        int unloaded = 0;
        int slotLimit = 0;
        for (int[] face : FACES) {
            int adjacentX = x + face[0];
            int adjacentY = y + face[1];
            int adjacentZ = z + face[2];
            if (!neighborhood.inBounds(adjacentX, adjacentY, adjacentZ)) {
                outOfBounds++;
                continue;
            }
            if (!neighborhood.isLoaded(adjacentX, adjacentY, adjacentZ)) {
                unloaded++;
                continue;
            }
            IInventory inventory = neighborhood.accessibleInventoryAt(adjacentX, adjacentY, adjacentZ);
            if (inventory == null) continue;
            containers++;
            int slots = inventory.getSizeInventory();
            if (slots < 0 || slots > MAX_SLOTS_PER_INVENTORY) {
                slotLimit++;
                continue;
            }
            for (int slot = 0; slot < slots; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack != null && stack.stackSize > 0 && stack.itemID >= 0
                    && stack.itemID < Item.itemsList.length && stack.getItem() != null) {
                    stacks.add(stack);
                }
            }
        }
        Status status = !stacks.isEmpty() ? Status.CONTENTS
            : unloaded > 0 || slotLimit > 0 ? Status.INCOMPLETE
            : containers == 0 ? Status.NO_CONTAINERS : Status.EMPTY;
        return new Result(status, List.copyOf(stacks), outOfBounds, unloaded, slotLimit);
    }

    interface Neighborhood {
        boolean targetExists(int x, int y, int z);

        boolean inBounds(int x, int y, int z);

        boolean isLoaded(int x, int y, int z);

        IInventory accessibleInventoryAt(int x, int y, int z);
    }

    static final class TickBudget {
        private long consumedTick = Long.MIN_VALUE;

        boolean tryAcquire(int serverTick) {
            if (consumedTick == serverTick) return false;
            consumedTick = serverTick;
            return true;
        }
    }

    enum Status {
        CONTENTS, EMPTY, NO_CONTAINERS, INCOMPLETE, TARGET_MISSING, FORBIDDEN, EDIT_MODE
    }

    /** The stacks are live, main-thread reads used only during the tick that produced this result. */
    record Result(Status status, List<ItemStack> stacks, int outOfBounds, int unloaded, int slotLimit) {
        static Result status(Status status) {
            return new Result(status, List.of(), 0, 0, 0);
        }

        boolean canDispatchItems() {
            return unloaded == 0 && slotLimit == 0 && ObservationStationPump.shouldDispatch(!stacks.isEmpty(), false);
        }
    }
}
