package com.github.postyizhan.betterquesting.network.loot;

import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The complete read-only group list carried by a loot sync transfer. */
public final class LootSyncCodec {
    // QuestLoot.json is bounded at 8 MiB. The binary name uses at most two bytes per
    // source byte, and each group's JSON keys cover the fixed fields in its summary.
    static final int MAX_SNAPSHOT_BYTES = 16 * 1024 * 1024;
    // Even an empty group in the file needs its outer key and the required rewards list.
    private static final int MAX_GROUPS = 512 * 1024;
    private static final int GROUP_FIELDS_BYTES = 3 * Integer.BYTES;

    public record Group(int id, String name, int entryCount) {}

    private LootSyncCodec() {}

    static byte[] encode(LootRegistry registry) {
        var groups = registry.getEntries();
        if (groups.size() > MAX_GROUPS) {
            throw new IllegalArgumentException("Loot group count exceeds the transfer limit");
        }
        long size = Integer.BYTES;
        for (var entry : groups) {
            size += GROUP_FIELDS_BYTES + (long) Character.BYTES * entry.getValue().name.length();
            if (size > MAX_SNAPSHOT_BYTES) {
                throw new IllegalArgumentException("Loot group summary exceeds the transfer limit");
            }
        }

        ByteBuffer output = ByteBuffer.allocate((int) size).putInt(groups.size());
        for (var entry : groups) {
            var group = entry.getValue();
            output.putInt(entry.getID()).putInt(group.size()).putInt(group.name.length());
            for (int i = 0; i < group.name.length(); i++) {
                output.putChar(group.name.charAt(i));
            }
        }
        return output.array();
    }

    public static Optional<List<Group>> decode(byte[] snapshot) {
        if (snapshot == null || snapshot.length < Integer.BYTES || snapshot.length > MAX_SNAPSHOT_BYTES) {
            return Optional.empty();
        }
        ByteBuffer input = ByteBuffer.wrap(snapshot);
        int count = input.getInt();
        if (count < 0 || count > MAX_GROUPS || count > input.remaining() / GROUP_FIELDS_BYTES) {
            return Optional.empty();
        }
        List<Group> groups = new ArrayList<>();
        int previousId = -1;
        for (int i = 0; i < count; i++) {
            int id = input.getInt();
            int entries = input.getInt();
            int chars = input.getInt();
            int nameBudget = input.remaining() - (count - i - 1) * GROUP_FIELDS_BYTES;
            if (id <= previousId || entries < 0 || chars < 0 || chars > nameBudget / Character.BYTES) {
                return Optional.empty();
            }
            char[] name = new char[chars];
            for (int j = 0; j < chars; j++) {
                name[j] = input.getChar();
            }
            groups.add(new Group(id, new String(name), entries));
            previousId = id;
        }
        return input.hasRemaining() ? Optional.empty() : Optional.of(List.copyOf(groups));
    }
}
