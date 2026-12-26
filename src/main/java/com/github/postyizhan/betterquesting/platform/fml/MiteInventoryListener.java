package com.github.postyizhan.betterquesting.platform.fml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.Container;
import net.minecraft.ICrafting;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;

/**
 * Passive player inventory listener matching upstream
 * {@code bq_standard.handlers.PlayerContainerListener} (lines 16-62).
 *
 * <p>Attaches once per {@link Container} instance (never re-adding every tick), re-attaches when
 * a player's {@code inventoryContainer} changes on respawn/dimension change, and schedules
 * deduplicated inventory checks for the next server tick whenever the container contents are sent
 * or a main-inventory slot ({@code 9..44}) changes.
 */
final class MiteInventoryListener {
    static final int MAIN_INV_SLOT_MIN = 9;
    static final int MAIN_INV_SLOT_MAX = 44;

    private final Map<UUID, ListenerEntry> listeners = new HashMap<>();
    private final Set<UUID> pendingChecks = new LinkedHashSet<>();

    static boolean isMainInventorySlot(int slot) {
        return slot >= MAIN_INV_SLOT_MIN && slot <= MAIN_INV_SLOT_MAX;
    }

    void ensureAttached(UUID playerId, ServerPlayer player) {
        if (playerId == null || player == null || player.inventoryContainer == null) return;
        Container container = player.inventoryContainer;
        ListenerEntry entry = listeners.get(playerId);
        if (entry != null) {
            if (entry.container == container) {
                entry.player = player;
                return;
            }
            detachQuietly(entry);
            entry.container = container;
            entry.player = player;
        } else {
            entry = new ListenerEntry(playerId, player, container);
            listeners.put(playerId, entry);
        }
        try {
            container.addCraftingToCrafters(entry.crafting);
        } catch (IllegalArgumentException ignored) {
            // Already attached to this container.
        }
    }

    void schedule(UUID playerId) {
        if (playerId != null) {
            pendingChecks.add(playerId);
        }
    }

    List<UUID> drainScheduled() {
        if (pendingChecks.isEmpty()) {
            return List.of();
        }
        List<UUID> drained = new ArrayList<>(pendingChecks);
        pendingChecks.clear();
        return drained;
    }

    void remove(UUID playerId) {
        if (playerId == null) return;
        pendingChecks.remove(playerId);
        ListenerEntry entry = listeners.remove(playerId);
        if (entry != null) {
            detachQuietly(entry);
        }
    }

    void removePlayer(ServerPlayer player) {
        if (player == null) return;
        Iterator<Map.Entry<UUID, ListenerEntry>> it = listeners.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ListenerEntry> mapEntry = it.next();
            ListenerEntry entry = mapEntry.getValue();
            if (entry.player == player) {
                detachQuietly(entry);
                pendingChecks.remove(mapEntry.getKey());
                it.remove();
            }
        }
    }

    void cleanup() {
        for (ListenerEntry entry : listeners.values()) {
            detachQuietly(entry);
        }
        listeners.clear();
        pendingChecks.clear();
    }

    boolean isPending(UUID playerId) {
        return playerId != null && pendingChecks.contains(playerId);
    }

    int listenerCount() {
        return listeners.size();
    }

    private static void detachQuietly(ListenerEntry entry) {
        if (entry.container != null) {
            try {
                entry.container.removeCraftingFromCrafters(entry.crafting);
            } catch (RuntimeException ignored) {
            }
        }
    }

    final ICrafting createListenerForTest(UUID playerId) {
        return new PlayerCraftingListener(playerId);
    }

    private final class ListenerEntry {
        ServerPlayer player;
        Container container;
        final ICrafting crafting;

        ListenerEntry(UUID playerId, ServerPlayer player, Container container) {
            this.player = player;
            this.container = container;
            this.crafting = new PlayerCraftingListener(playerId);
        }
    }

    private final class PlayerCraftingListener implements ICrafting {
        private final UUID playerId;

        private PlayerCraftingListener(UUID playerId) {
            this.playerId = playerId;
        }

        @Override
        public void sendContainerAndContentsToPlayer(Container container, List contents) {
            schedule(playerId);
        }

        @Override
        public void sendSlotContents(Container container, int slot, ItemStack stack) {
            // Ignore changes outside main inventory (e.g. crafting grid and armor).
            if (isMainInventorySlot(slot)) {
                schedule(playerId);
            }
        }

        @Override
        public void sendProgressBarUpdate(Container container, int id, int value) {
        }
    }
}
