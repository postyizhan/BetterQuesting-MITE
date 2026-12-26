package com.github.postyizhan.betterquesting.network.editor;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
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
 * Fragmented transport for upstream-parity chapter edits and full chapter sync
 * ({@code betterquesting:edc}, 18 chars &lt;= 20).
 */
public final class EditorChapterTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "edc", false);

    public static final byte ACTION_EDIT = 0;
    public static final byte ACTION_DELETE = 1;
    public static final byte ACTION_REORDER = 2;
    public static final byte ACTION_CREATE = 3;

    private static final String TAG_ACTION = "action";
    private static final String TAG_DATA = "data";
    private static final String TAG_CONFIG = "config";
    private static final String TAG_LINE_IDS = "questLineIDs";
    private static final String TAG_KIND = "kind";
    private static final String KIND_SYNC = "sync";
    private static final String TAG_LINES = "questLines";

    private static final Packet REJECTED = new FragmentPacket(null, null);

    public sealed interface C2SRequest permits EditChapters, DeleteChapters, ReorderChapters, CreateChapters {}

    public record EditChapters(Map<UUID, NBTTagCompound> entries) implements C2SRequest {
        public EditChapters {
            Objects.requireNonNull(entries, "entries");
            Map<UUID, NBTTagCompound> copy = new LinkedHashMap<>();
            for (Map.Entry<UUID, NBTTagCompound> e : entries.entrySet()) {
                copy.put(Objects.requireNonNull(e.getKey(), "lineId"),
                    (NBTTagCompound) Objects.requireNonNull(e.getValue(), "config").copy());
            }
            entries = Map.copyOf(copy);
        }
    }

    public record DeleteChapters(List<UUID> lineIds) implements C2SRequest {
        public DeleteChapters {
            lineIds = List.copyOf(Objects.requireNonNull(lineIds, "lineIds"));
        }
    }

    public record ReorderChapters(List<UUID> orderedLineIds) implements C2SRequest {
        public ReorderChapters {
            orderedLineIds = List.copyOf(Objects.requireNonNull(orderedLineIds, "orderedLineIds"));
        }
    }

    public record CreateChapters(List<CreateEntry> entries) implements C2SRequest {
        public CreateChapters {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        }
    }

    public record CreateEntry(UUID requestedId, NBTTagCompound config) {
        public CreateEntry {
            config = config == null ? null : (NBTTagCompound) config.copy();
        }
    }

    public record SyncUpdate(NBTTagList questLines) {}

    private EditorChapterTransportPackets() {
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
        if (request instanceof EditChapters edit) {
            root.setByte(TAG_ACTION, ACTION_EDIT);
            NBTTagList list = new NBTTagList();
            for (Map.Entry<UUID, NBTTagCompound> e : edit.entries().entrySet()) {
                NBTTagCompound item = new NBTTagCompound();
                UuidValueType.QUEST_LINE.writeId(e.getKey(), item);
                item.setTag(TAG_CONFIG, e.getValue().copy());
                list.appendTag(item);
            }
            root.setTag(TAG_DATA, list);
        } else if (request instanceof DeleteChapters del) {
            root.setByte(TAG_ACTION, ACTION_DELETE);
            root.setTag(TAG_LINE_IDS, encodeUuidList(del.lineIds()));
        } else if (request instanceof ReorderChapters reorder) {
            root.setByte(TAG_ACTION, ACTION_REORDER);
            root.setTag(TAG_LINE_IDS, encodeUuidList(reorder.orderedLineIds()));
        } else if (request instanceof CreateChapters create) {
            root.setByte(TAG_ACTION, ACTION_CREATE);
            NBTTagList list = new NBTTagList();
            for (CreateEntry entry : create.entries()) {
                NBTTagCompound item = new NBTTagCompound();
                if (entry.requestedId() != null) {
                    UuidValueType.QUEST_LINE.writeId(entry.requestedId(), item);
                }
                if (entry.config() != null) {
                    item.setTag(TAG_CONFIG, entry.config().copy());
                }
                list.appendTag(item);
            }
            root.setTag(TAG_DATA, list);
        }
        return wrapFrames(EditorPayloadTransport.encodeFragments(root));
    }

    public static List<Packet> encodeS2CSync(NBTTagList questLines) {
        Objects.requireNonNull(questLines, "questLines");
        NBTTagCompound root = new NBTTagCompound();
        root.setString(TAG_KIND, KIND_SYNC);
        root.setTag(TAG_LINES, questLines.copy());
        return wrapFrames(EditorPayloadTransport.encodeFragments(root));
    }

    public static Optional<C2SRequest> decodeC2S(NBTTagCompound root) {
        if (root == null || root.hasKey(TAG_KIND) || NbtCompat.getTagId(root, TAG_ACTION) != 1) {
            return Optional.empty();
        }
        byte action = root.getByte(TAG_ACTION);
        return switch (action) {
            case ACTION_EDIT -> {
                if (NbtCompat.getTagId(root, TAG_DATA) != 9) yield Optional.empty();
                NBTTagList list = root.getTagList(TAG_DATA);
                Map<UUID, NBTTagCompound> map = new LinkedHashMap<>();
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound item = NbtCompat.getCompoundAt(list, i);
                    if (item == null || NbtCompat.getTagId(item, TAG_CONFIG) != 10) yield Optional.empty();
                    Optional<UUID> id = UuidValueType.QUEST_LINE.tryReadId(item);
                    if (id.isEmpty()) yield Optional.empty();
                    map.put(id.get(), (NBTTagCompound) item.getCompoundTag(TAG_CONFIG).copy());
                }
                yield map.isEmpty() ? Optional.empty() : Optional.of(new EditChapters(map));
            }
            case ACTION_DELETE -> decodeUuidList(root, TAG_LINE_IDS)
                .filter(l -> !l.isEmpty()).map(DeleteChapters::new);
            case ACTION_REORDER -> decodeUuidList(root, TAG_LINE_IDS)
                .map(ReorderChapters::new);
            case ACTION_CREATE -> {
                if (NbtCompat.getTagId(root, TAG_DATA) != 9) yield Optional.empty();
                NBTTagList list = root.getTagList(TAG_DATA);
                List<CreateEntry> entries = new ArrayList<>(list.tagCount());
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound item = NbtCompat.getCompoundAt(list, i);
                    if (item == null) yield Optional.empty();
                    UUID reqId = UuidValueType.QUEST_LINE.tryReadId(item).orElse(null);
                    NBTTagCompound cfg = null;
                    if (item.hasKey(TAG_CONFIG)) {
                        if (NbtCompat.getTagId(item, TAG_CONFIG) != 10) yield Optional.empty();
                        cfg = (NBTTagCompound) item.getCompoundTag(TAG_CONFIG).copy();
                    }
                    entries.add(new CreateEntry(reqId, cfg));
                }
                yield entries.isEmpty() ? Optional.empty() : Optional.of(new CreateChapters(entries));
            }
            default -> Optional.empty();
        };
    }

    public static Optional<SyncUpdate> decodeS2CSync(NBTTagCompound root) {
        if (root == null || root.hasKey(TAG_ACTION)
            || NbtCompat.getTagId(root, TAG_KIND) != 8
            || !KIND_SYNC.equals(root.getString(TAG_KIND))
            || NbtCompat.getTagId(root, TAG_LINES) != 9) {
            return Optional.empty();
        }
        return Optional.of(new SyncUpdate((NBTTagList) root.getTagList(TAG_LINES).copy()));
    }

    private static NBTTagList encodeUuidList(Collection<UUID> ids) {
        NBTTagList list = new NBTTagList();
        for (UUID id : ids) {
            NBTTagCompound item = new NBTTagCompound();
            UuidValueType.QUEST_LINE.writeId(Objects.requireNonNull(id, "lineId"), item);
            list.appendTag(item);
        }
        return list;
    }

    private static Optional<List<UUID>> decodeUuidList(NBTTagCompound root, String key) {
        if (NbtCompat.getTagId(root, key) != 9) {
            return Optional.empty();
        }
        NBTTagList list = root.getTagList(key);
        List<UUID> ids = new ArrayList<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound item = NbtCompat.getCompoundAt(list, i);
            if (item == null) return Optional.empty();
            Optional<UUID> id = UuidValueType.QUEST_LINE.tryReadId(item);
            if (id.isEmpty()) return Optional.empty();
            ids.add(id.get());
        }
        return Optional.of(ids);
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
            if (frame != null && frame.length > 0) {
                buffer.write(frame, 0, frame.length);
            }
        }

        @Override
        public void apply(EntityPlayer player) {
            if (handler == null) return;
            try {
                handler.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting edc packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
