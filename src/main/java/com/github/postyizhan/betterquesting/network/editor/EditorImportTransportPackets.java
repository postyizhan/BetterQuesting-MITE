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
import net.minecraft.NBTTagList;
import net.minecraft.ResourceLocation;

/**
 * Fragmented C2S transport for importing quests and chapters ({@code betterquesting:imp},
 * 18 chars &lt;= 20).
 */
public final class EditorImportTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "imp", false);

    public static final String TAG_QUESTS = "quests";
    public static final String TAG_CHAPTERS = "chapters";

    private static final Packet REJECTED = new FragmentPacket(null, null);

    public record ImportRequest(NBTTagList quests, NBTTagList chapters) {
        public ImportRequest {
            Objects.requireNonNull(quests, "quests");
            Objects.requireNonNull(chapters, "chapters");
            quests = (NBTTagList) quests.copy();
            chapters = (NBTTagList) chapters.copy();
        }
    }

    private EditorImportTransportPackets() {
    }

    public static void registerServer(BiConsumer<EntityPlayer, QuestingFragment> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> EditorPayloadTransport.readFragment(buffer)
            .<Packet>map(fragment -> new FragmentPacket(null, player -> receiver.accept(player, fragment)))
            .orElse(REJECTED));
    }

    public static List<Packet> encodeC2S(NBTTagList quests, NBTTagList chapters) {
        Objects.requireNonNull(quests, "quests");
        Objects.requireNonNull(chapters, "chapters");
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(TAG_QUESTS, quests.copy());
        root.setTag(TAG_CHAPTERS, chapters.copy());
        return wrapFrames(EditorPayloadTransport.encodeFragments(root));
    }

    public static Optional<ImportRequest> decodeC2S(NBTTagCompound root) {
        if (root == null
            || NbtCompat.getTagId(root, TAG_QUESTS) != 9
            || NbtCompat.getTagId(root, TAG_CHAPTERS) != 9) {
            return Optional.empty();
        }
        return Optional.of(new ImportRequest(
            (NBTTagList) root.getTagList(TAG_QUESTS).copy(),
            (NBTTagList) root.getTagList(TAG_CHAPTERS).copy()));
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
                BetterQuestingMod.LOGGER.error("BetterQuesting imp packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
