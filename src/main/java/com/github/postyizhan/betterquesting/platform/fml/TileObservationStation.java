package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.WorldServer;
import net.minecraft.server.MinecraftServer;

public final class TileObservationStation extends TileEntity {
    public static final String ID = "observation_station";
    private static final String OWNER_TAG = "owner";
    private static final Map<MinecraftServer, ObservationStationScan.TickBudget> BUDGETS =
        Collections.synchronizedMap(new WeakHashMap<>());

    private UUID owner;
    private Pending pending;

    void recordPlacement(ServerPlayer player) {
        if (owner != null) return;
        owner = resolveIdentity(player);
        if (owner != null) onInventoryChanged();
    }

    void requestScan(ServerPlayer player) {
        if (!canView(player)) return;
        if (owner == null || !owner.equals(resolveIdentity(player))) {
            ObservationStationDisplay.sendStatus(player, ObservationStationScan.Status.FORBIDDEN);
        } else if (pending == null) {
            pending = new Pending(player, new ObservationStationScan(xCoord, yCoord, zCoord));
        }
    }

    @Override
    public void updateEntity() {
        if (pending == null || !(worldObj instanceof WorldServer world) || world.isRemote) return;
        ServerPlayer viewer = pending.viewer();
        if (!canView(viewer)) {
            pending = null;
            return;
        }

        MinecraftServer server = world.getMinecraftServer();
        var budget = BUDGETS.computeIfAbsent(server, key -> new ObservationStationScan.TickBudget());
        var result = pending.scan().advance(server.getTickCounter(), world.getTotalWorldTime(), owner != null,
            QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE), budget, new AdjacentBlocks(world, viewer));
        if (result == null) return;
        pending = null;

        if (result.canDispatchItems()) {
            var progress = CommonBootstrap.writableQuestProgress(server);
            if (progress != null) applyToTasks(owner, result.stacks(), QuestDatabase.INSTANCE, progress);
        }
        ObservationStationDisplay.send(viewer, result);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        Pending request = pending;
        pending = null;
        if (request != null && canView(request.viewer())) {
            ObservationStationDisplay.sendStatus(request.viewer(), ObservationStationScan.Status.TARGET_MISSING);
        }
    }

    private boolean canView(ServerPlayer viewer) {
        return worldObj != null && !worldObj.isRemote && viewer.worldObj == worldObj && viewer.isEntityAlive()
            && viewer.playerNetServerHandler != null && !viewer.playerNetServerHandler.isConnectionClosed()
            && viewer.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    private static UUID resolveIdentity(ServerPlayer player) {
        return ServerIdentityContext.current(player.mcServer)
            .flatMap(identities -> new MitePlayerIdentityAdapter(identities).resolve(player).identity())
            .map(identity -> identity.id()).orElse(null);
    }

    static void applyToTasks(UUID owner, List<ItemStack> stacks, QuestDatabase quests, DirtyPlayerSink dirtyPlayers) {
        Map<String, Optional<Item>> resolvedItems = new HashMap<>();
        var observed = stacks.stream().map(stack -> {
            Item item = stack.getItem();
            return new TaskRetrieval.ObservedItem(id -> resolvedItems.computeIfAbsent(id,
                key -> Optional.ofNullable(MiteItemLookup.findTaskItem(key))).orElse(null) == item,
                stack.getItemSubtype(), item.isDamageable(), stack.getTagCompound(), stack.stackSize);
        }).toList();

        for (var entry : quests.entrySet()) {
            if (!(entry.getValue() instanceof QuestInstance quest) || !quest.canSubmit(owner)
                || (!quest.getProperty(NativeProps.LOCKED_PROGRESS) && !quests.isUnlockedFor(quest, owner))) continue;
            for (var task : quest.getTasks().getEntries()) {
                if (task.getValue() instanceof TaskRetrieval retrieval && retrieval.retrieveItems(owner, observed)) {
                    dirtyPlayers.markDirty(owner);
                }
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        pending = null;
        owner = readOwner(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeOwner(tag);
    }

    void writeOwner(NBTTagCompound tag) {
        if (owner != null) tag.setString(OWNER_TAG, owner.toString());
    }

    private static UUID readOwner(NBTTagCompound tag) {
        if (NbtCompat.getTagId(tag, OWNER_TAG) != 8) return null;
        try {
            return UUID.fromString(tag.getString(OWNER_TAG));
        } catch (IllegalArgumentException invalidOwner) {
            return null;
        }
    }

    private record Pending(ServerPlayer viewer, ObservationStationScan scan) {}

    private final class AdjacentBlocks implements ObservationStationScan.Neighborhood {
        private final WorldServer world;
        private final ServerPlayer viewer;

        AdjacentBlocks(WorldServer world, ServerPlayer viewer) {
            this.world = world;
            this.viewer = viewer;
        }

        @Override
        public boolean targetExists(int x, int y, int z) {
            return BlockObservationStation.findStation(world, x, y, z) == TileObservationStation.this;
        }

        @Override
        public boolean inBounds(int x, int y, int z) {
            return world.isWithinBlockBounds(x, y, z);
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return world.blockExists(x, y, z);
        }

        @Override
        public IInventory accessibleInventoryAt(int x, int y, int z) {
            if (world.getBlockId(x, y, z) <= 0) return null;
            TileEntity tile = world.getBlockTileEntity(x, y, z);
            return tile instanceof IInventory inventory && !tile.isInvalid() && inventory.isUseableByPlayer(viewer)
                ? inventory : null;
        }
    }
}
