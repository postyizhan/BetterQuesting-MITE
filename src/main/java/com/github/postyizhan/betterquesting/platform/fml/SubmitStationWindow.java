package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.function.BiConsumer;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.WorldServer;

/**
 * Opens and synchronizes the Submit Station window on {@code betterquesting:oss}.
 *
 * <p>Wire frames (version {@value #VERSION}):</p>
 * <ul>
 *   <li>{@code KIND_OPEN = 1}: windowId, x, y, z, bound, [questMost, questLeast, taskId]</li>
 *   <li>{@code KIND_SYNC = 2}: windowId, bound, [questMost, questLeast, taskId]</li>
 * </ul>
 */
public final class SubmitStationWindow {
    private static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "oss", false);
    private static final int VERSION = 1;
    private static final int KIND_OPEN = 1;
    private static final int KIND_SYNC = 2;

    public sealed interface Message permits OpenData, SyncData {}

    public record OpenData(int windowId, int x, int y, int z, boolean bound, UUID questId, int taskId)
        implements Message {
        public OpenData {
            if (windowId < 1 || windowId > 100) {
                throw new IllegalArgumentException("windowId out of range: " + windowId);
            }
            if (bound && (questId == null || taskId < 0)) {
                throw new IllegalArgumentException("Bound OpenData requires questId and non-negative taskId");
            }
        }
    }

    public record SyncData(int windowId, boolean bound, UUID questId, int taskId)
        implements Message {
        public SyncData {
            if (windowId < 1 || windowId > 100) {
                throw new IllegalArgumentException("windowId out of range: " + windowId);
            }
            if (bound && (questId == null || taskId < 0)) {
                throw new IllegalArgumentException("Bound SyncData requires questId and non-negative taskId");
            }
        }
    }

    private SubmitStationWindow() {}

    static void open(ServerPlayer player, TileSubmitStation station) {
        if (player.openContainer != player.inventoryContainer) player.closeScreen();
        player.incrementWindowID();
        ContainerSubmitStation container = new ContainerSubmitStation(player, station);
        container.windowId = player.currentWindowId;
        player.openContainer = container;
        boolean bound = station.isSetup() && station.boundQuestId() != null && station.boundTaskId() >= 0;
        OpenData open = new OpenData(
            container.windowId,
            station.xCoord,
            station.yCoord,
            station.zCoord,
            bound,
            bound ? station.boundQuestId() : null,
            bound ? station.boundTaskId() : -1);
        Network.sendToClient(player, new WindowPacket(open, null));
        container.addCraftingToCrafters(player);
    }

    static void syncOpenViewers(WorldServer world, TileSubmitStation station) {
        if (world == null || station == null) return;
        var server = world.getMinecraftServer();
        var config = server == null ? null : server.getConfigurationManager();
        if (config == null || config.playerEntityList == null) return;
        boolean bound = station.isSetup() && station.boundQuestId() != null && station.boundTaskId() >= 0;
        UUID questId = bound ? station.boundQuestId() : null;
        int taskId = bound ? station.boundTaskId() : -1;
        for (Object entry : config.playerEntityList) {
            if (entry instanceof ServerPlayer viewer
                && viewer.openContainer instanceof ContainerSubmitStation container
                && container.station() == station) {
                Network.sendToClient(viewer, new WindowPacket(
                    new SyncData(container.windowId, bound, questId, taskId), null));
            }
        }
    }

    public static void registerClient(BiConsumer<EntityPlayer, Message> handler) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            DataInputStream input = buffer == null ? null : buffer.getInputStream();
            Message message = readMessage(input);
            return new WindowPacket(message, handler);
        });
    }

    static Message readMessage(DataInputStream input) {
        if (input == null) return null;
        try {
            if (input.read() != VERSION) return null;
            int kind = input.read();
            int windowId = input.read();
            if (windowId < 1 || windowId > 100) return null;
            if (kind == KIND_OPEN) {
                int x = input.readInt();
                int y = input.readInt();
                int z = input.readInt();
                int boundByte = input.read();
                if (boundByte != 0 && boundByte != 1) return null;
                boolean bound = boundByte == 1;
                UUID questId = null;
                int taskId = -1;
                if (bound) {
                    questId = new UUID(input.readLong(), input.readLong());
                    taskId = input.readInt();
                    if (taskId < 0) return null;
                }
                return input.read() == -1 ? new OpenData(windowId, x, y, z, bound, questId, taskId) : null;
            }
            if (kind == KIND_SYNC) {
                int boundByte = input.read();
                if (boundByte != 0 && boundByte != 1) return null;
                boolean bound = boundByte == 1;
                UUID questId = null;
                int taskId = -1;
                if (bound) {
                    questId = new UUID(input.readLong(), input.readLong());
                    taskId = input.readInt();
                    if (taskId < 0) return null;
                }
                return input.read() == -1 ? new SyncData(windowId, bound, questId, taskId) : null;
            }
            return null;
        } catch (IOException invalid) {
            return null;
        }
    }

    static Packet packetForTest(Message message) {
        return new WindowPacket(message, null);
    }

    private record WindowPacket(Message message, BiConsumer<EntityPlayer, Message> handler) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (message == null) return;
            buffer.writeByte(VERSION);
            if (message instanceof OpenData open) {
                buffer.writeByte(KIND_OPEN);
                buffer.writeByte(open.windowId());
                buffer.writeInt(open.x());
                buffer.writeInt(open.y());
                buffer.writeInt(open.z());
                buffer.writeByte(open.bound() ? 1 : 0);
                if (open.bound()) {
                    buffer.writeLong(open.questId().getMostSignificantBits());
                    buffer.writeLong(open.questId().getLeastSignificantBits());
                    buffer.writeInt(open.taskId());
                }
            } else if (message instanceof SyncData sync) {
                buffer.writeByte(KIND_SYNC);
                buffer.writeByte(sync.windowId());
                buffer.writeByte(sync.bound() ? 1 : 0);
                if (sync.bound()) {
                    buffer.writeLong(sync.questId().getMostSignificantBits());
                    buffer.writeLong(sync.questId().getLeastSignificantBits());
                    buffer.writeInt(sync.taskId());
                }
            }
        }

        @Override
        public void apply(EntityPlayer player) {
            if (message != null && handler != null) {
                handler.accept(player, message);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
