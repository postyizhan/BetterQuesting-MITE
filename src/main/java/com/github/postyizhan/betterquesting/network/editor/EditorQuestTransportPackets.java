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
 * Fragmented transport for upstream-parity quest edits ({@code betterquesting:edq}, 18 chars &lt;= 20).
 *
 * <p>C2S payloads require {@code action} (byte): {@link #ACTION_EDIT}, {@link #ACTION_DELETE},
 * {@link #ACTION_COMPLETE} (also requires {@code state} byte 0/1), or {@link #ACTION_CREATE}.
 * S2C payloads require {@code kind} (string): {@code "delete"} or {@code "refresh"}.</p>
 */
public final class EditorQuestTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "edq", false);

    public static final byte ACTION_EDIT = 0;
    public static final byte ACTION_DELETE = 1;
    public static final byte ACTION_COMPLETE = 2;
    public static final byte ACTION_CREATE = 3;

    private static final String TAG_ACTION = "action";
    private static final String TAG_DATA = "data";
    private static final String TAG_CONFIG = "config";
    private static final String TAG_QUEST_IDS = "questIDs";
    private static final String TAG_STATE = "state";
    private static final String TAG_KIND = "kind";
    private static final String KIND_DELETE = "delete";
    private static final String KIND_REFRESH = "refresh";

    private static final Packet REJECTED = new FragmentPacket(null, null);

    public sealed interface C2SRequest permits EditQuests, DeleteQuests, CompleteQuests, CreateQuests {}

    public record EditQuests(Map<UUID, NBTTagCompound> entries) implements C2SRequest {
        public EditQuests {
            Objects.requireNonNull(entries, "entries");
            Map<UUID, NBTTagCompound> copy = new LinkedHashMap<>();
            for (Map.Entry<UUID, NBTTagCompound> e : entries.entrySet()) {
                copy.put(Objects.requireNonNull(e.getKey(), "questId"),
                    (NBTTagCompound) Objects.requireNonNull(e.getValue(), "config").copy());
            }
            entries = Map.copyOf(copy);
        }
    }

    public record DeleteQuests(List<UUID> questIds) implements C2SRequest {
        public DeleteQuests {
            questIds = List.copyOf(Objects.requireNonNull(questIds, "questIds"));
        }
    }

    public record CompleteQuests(List<UUID> questIds, boolean complete) implements C2SRequest {
        public CompleteQuests {
            questIds = List.copyOf(Objects.requireNonNull(questIds, "questIds"));
        }
    }

    public record CreateQuests(List<CreateEntry> entries) implements C2SRequest {
        public CreateQuests {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        }
    }

    public record CreateEntry(UUID requestedId, NBTTagCompound config) {
        public CreateEntry {
            config = config == null ? null : (NBTTagCompound) config.copy();
        }
    }

    public sealed interface S2CUpdate permits DeletedQuests, RefreshSignal {}

    public record DeletedQuests(List<UUID> questIds) implements S2CUpdate {
        public DeletedQuests {
            questIds = List.copyOf(Objects.requireNonNull(questIds, "questIds"));
        }
    }

    public record RefreshSignal() implements S2CUpdate {}

    private EditorQuestTransportPackets() {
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
        if (request instanceof EditQuests edit) {
            root.setByte(TAG_ACTION, ACTION_EDIT);
            NBTTagList list = new NBTTagList();
            for (Map.Entry<UUID, NBTTagCompound> e : edit.entries().entrySet()) {
                NBTTagCompound item = new NBTTagCompound();
                UuidValueType.QUEST.writeId(e.getKey(), item);
                item.setTag(TAG_CONFIG, e.getValue().copy());
                list.appendTag(item);
            }
            root.setTag(TAG_DATA, list);
        } else if (request instanceof DeleteQuests del) {
            if (del.questIds().isEmpty()) {
                throw new IllegalArgumentException("DeleteQuests requires at least one quest ID");
            }
            root.setByte(TAG_ACTION, ACTION_DELETE);
            root.setTag(TAG_QUEST_IDS, encodeUuidList(del.questIds()));
        } else if (request instanceof CompleteQuests comp) {
            if (comp.questIds().isEmpty()) {
                throw new IllegalArgumentException("CompleteQuests requires at least one quest ID");
            }
            root.setByte(TAG_ACTION, ACTION_COMPLETE);
            root.setTag(TAG_QUEST_IDS, encodeUuidList(comp.questIds()));
            root.setByte(TAG_STATE, (byte) (comp.complete() ? 1 : 0));
        } else if (request instanceof CreateQuests create) {
            root.setByte(TAG_ACTION, ACTION_CREATE);
            NBTTagList list = new NBTTagList();
            for (CreateEntry entry : create.entries()) {
                NBTTagCompound item = new NBTTagCompound();
                if (entry.requestedId() != null) {
                    UuidValueType.QUEST.writeId(entry.requestedId(), item);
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

    public static List<Packet> encodeS2CDelete(Collection<UUID> questIds) {
        NBTTagCompound root = new NBTTagCompound();
        root.setString(TAG_KIND, KIND_DELETE);
        root.setTag(TAG_QUEST_IDS, encodeUuidList(questIds));
        return wrapFrames(EditorPayloadTransport.encodeFragments(root));
    }

    public static List<Packet> encodeS2CRefresh() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString(TAG_KIND, KIND_REFRESH);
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
                    Optional<UUID> id = UuidValueType.QUEST.tryReadId(item);
                    if (id.isEmpty()) yield Optional.empty();
                    map.put(id.get(), (NBTTagCompound) item.getCompoundTag(TAG_CONFIG).copy());
                }
                yield map.isEmpty() ? Optional.empty() : Optional.of(new EditQuests(map));
            }
            case ACTION_DELETE -> {
                Optional<List<UUID>> ids = decodeUuidList(root, TAG_QUEST_IDS);
                yield ids.filter(l -> !l.isEmpty()).map(DeleteQuests::new);
            }
            case ACTION_COMPLETE -> {
                if (NbtCompat.getTagId(root, TAG_STATE) != 1) yield Optional.empty();
                byte state = root.getByte(TAG_STATE);
                if (state != 0 && state != 1) yield Optional.empty();
                Optional<List<UUID>> ids = decodeUuidList(root, TAG_QUEST_IDS);
                yield ids.filter(l -> !l.isEmpty()).map(l -> new CompleteQuests(l, state == 1));
            }
            case ACTION_CREATE -> {
                if (NbtCompat.getTagId(root, TAG_DATA) != 9) yield Optional.empty();
                NBTTagList list = root.getTagList(TAG_DATA);
                List<CreateEntry> entries = new ArrayList<>(list.tagCount());
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound item = NbtCompat.getCompoundAt(list, i);
                    if (item == null) yield Optional.empty();
                    UUID reqId = UuidValueType.QUEST.tryReadId(item).orElse(null);
                    NBTTagCompound cfg = null;
                    if (item.hasKey(TAG_CONFIG)) {
                        if (NbtCompat.getTagId(item, TAG_CONFIG) != 10) yield Optional.empty();
                        cfg = (NBTTagCompound) item.getCompoundTag(TAG_CONFIG).copy();
                    }
                    entries.add(new CreateEntry(reqId, cfg));
                }
                yield entries.isEmpty() ? Optional.empty() : Optional.of(new CreateQuests(entries));
            }
            default -> Optional.empty();
        };
    }

    public static Optional<S2CUpdate> decodeS2C(NBTTagCompound root) {
        if (root == null || root.hasKey(TAG_ACTION) || NbtCompat.getTagId(root, TAG_KIND) != 8) {
            return Optional.empty();
        }
        String kind = root.getString(TAG_KIND);
        if (KIND_REFRESH.equals(kind)) {
            return Optional.of(new RefreshSignal());
        }
        if (KIND_DELETE.equals(kind)) {
            return decodeUuidList(root, TAG_QUEST_IDS).map(DeletedQuests::new);
        }
        return Optional.empty();
    }

    private static NBTTagList encodeUuidList(Collection<UUID> ids) {
        NBTTagList list = new NBTTagList();
        for (UUID id : ids) {
            NBTTagCompound item = new NBTTagCompound();
            UuidValueType.QUEST.writeId(Objects.requireNonNull(id, "questId"), item);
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
            Optional<UUID> id = UuidValueType.QUEST.tryReadId(item);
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
                BetterQuestingMod.LOGGER.error("BetterQuesting edq packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
