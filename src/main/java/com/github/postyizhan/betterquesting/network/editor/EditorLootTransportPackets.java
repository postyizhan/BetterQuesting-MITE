package com.github.postyizhan.betterquesting.network.editor;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ResourceLocation;

/**
 * Fragmented transport for loot group editor sync and imports ({@code betterquesting:edl},
 * 18 chars &lt;= 20).
 *
 * <p>Direction separation is strictly enforced: C2S packets require {@code action} (byte) and
 * reject {@code kind}; S2C packets require {@code kind} ({@code "sync"}) and reject
 * {@code action}.</p>
 */
public final class EditorLootTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "edl", false);

    public static final byte ACTION_REQUEST_SYNC = 0;
    public static final byte ACTION_IMPORT = 1;

    public static final String TAG_ACTION = "action";
    public static final String TAG_DATA = "data";
    public static final String TAG_KIND = "kind";
    public static final String KIND_SYNC = "sync";

    private static final Packet REJECTED = new FragmentPacket(null, null);

    public sealed interface C2SRequest permits RequestSync, ImportLoot {}

    public record RequestSync() implements C2SRequest {}

    public record ImportLoot(NBTTagCompound data) implements C2SRequest {
        public ImportLoot {
            Objects.requireNonNull(data, "data");
            data = (NBTTagCompound) data.copy();
        }
    }

    public record SyncUpdate(NBTTagCompound data) {
        public SyncUpdate {
            Objects.requireNonNull(data, "data");
            data = (NBTTagCompound) data.copy();
        }
    }

    private EditorLootTransportPackets() {
    }

    public static void registerServer(BiConsumer<EntityPlayer, QuestingFragment> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> EditorPayloadTransport.readFragment(buffer)
            .<Packet>map(fragment -> new FragmentPacket(null, player -> receiver.accept(player, fragment)))
            .orElse(REJECTED));
    }

    public static void registerClient(BiConsumer<EntityPlayer, QuestingFragment> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> EditorPayloadTransport.readFragment(buffer)
            .<Packet>map(fragment -> new FragmentPacket(null, player -> receiver.accept(player, fragment)))
            .orElse(REJECTED));
    }

    public static List<Packet> encodeC2S(C2SRequest request) {
        Objects.requireNonNull(request, "request");
        NBTTagCompound root = new NBTTagCompound();
        if (request instanceof RequestSync) {
            root.setByte(TAG_ACTION, ACTION_REQUEST_SYNC);
        } else if (request instanceof ImportLoot imp) {
            root.setByte(TAG_ACTION, ACTION_IMPORT);
            root.setTag(TAG_DATA, imp.data().copy());
        }
        return wrapFrames(EditorPayloadTransport.encodeFragments(root));
    }

    public static List<Packet> encodeC2SRequestSync() {
        return encodeC2S(new RequestSync());
    }

    public static List<Packet> encodeC2SImport(NBTTagCompound data) {
        return encodeC2S(new ImportLoot(data));
    }

    public static List<Packet> encodeS2CSync(NBTTagCompound data) {
        Objects.requireNonNull(data, "data");
        NBTTagCompound root = new NBTTagCompound();
        root.setString(TAG_KIND, KIND_SYNC);
        root.setTag(TAG_DATA, data.copy());
        return wrapFrames(EditorPayloadTransport.encodeFragments(root));
    }

    public static Optional<C2SRequest> decodeC2S(NBTTagCompound root) {
        if (root == null || root.hasKey(TAG_KIND) || NbtCompat.getTagId(root, TAG_ACTION) != 1) {
            return Optional.empty();
        }
        byte action = root.getByte(TAG_ACTION);
        return switch (action) {
            case ACTION_REQUEST_SYNC -> root.hasKey(TAG_DATA)
                ? Optional.empty()
                : Optional.of(new RequestSync());
            case ACTION_IMPORT -> NbtCompat.getTagId(root, TAG_DATA) == 10
                ? Optional.of(new ImportLoot((NBTTagCompound) root.getCompoundTag(TAG_DATA).copy()))
                : Optional.empty();
            default -> Optional.empty();
        };
    }

    public static Optional<SyncUpdate> decodeS2CSync(NBTTagCompound root) {
        if (root == null || root.hasKey(TAG_ACTION)
            || NbtCompat.getTagId(root, TAG_KIND) != 8
            || !KIND_SYNC.equals(root.getString(TAG_KIND))
            || NbtCompat.getTagId(root, TAG_DATA) != 10) {
            return Optional.empty();
        }
        return Optional.of(new SyncUpdate((NBTTagCompound) root.getCompoundTag(TAG_DATA).copy()));
    }

    private static List<Packet> wrapFrames(List<byte[]> frames) {
        List<Packet> packets = new ArrayList<>(frames.size());
        for (byte[] frame : frames) {
            packets.add(new FragmentPacket(frame, null));
        }
        return packets;
    }

    private record FragmentPacket(byte[] frame, Consumer<EntityPlayer> handler) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (buffer != null && frame != null && frame.length > 0) {
                buffer.write(frame, 0, frame.length);
            }
        }

        @Override
        public void apply(EntityPlayer player) {
            if (handler == null) {
                return;
            }
            try {
                handler.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting edl packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
