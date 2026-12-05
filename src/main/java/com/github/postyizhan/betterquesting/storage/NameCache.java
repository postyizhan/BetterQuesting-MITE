package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.storage.INameCache;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

public final class NameCache implements INameCache {
    public static final NameCache INSTANCE = new NameCache();

    private final Map<UUID, Entry> cache = new LinkedHashMap<>();
    private List<String> allNames;
    /** 规范化名称 → UUID 的惰性索引；值为 null 表示该名称对应多个 UUID（歧义）。 */
    private Map<String, UUID> nameIndex;

    @Override
    public synchronized boolean updateName(UUID uuid, String name, boolean operator) {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(name, "name");
        Entry previous = cache.get(uuid);
        if (previous != null && previous.name.equals(name) && previous.operator == operator) {
            return false;
        }
        cache.put(uuid, new Entry(name, operator));
        allNames = null;
        nameIndex = null;
        return true;
    }

    @Override
    public synchronized String getName(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        Entry entry = cache.get(uuid);
        return entry == null ? uuid.toString() : entry.name;
    }

    @Override
    public synchronized UUID getUUID(String name) {
        Objects.requireNonNull(name, "name");
        if (nameIndex == null) nameIndex = buildNameIndex();
        return nameIndex.get(name.toLowerCase(Locale.ROOT));
    }

    private Map<String, UUID> buildNameIndex() {
        Map<String, UUID> index = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (Map.Entry<UUID, Entry> entry : cache.entrySet()) {
            String key = entry.getValue().name.toLowerCase(Locale.ROOT);
            if (ambiguous.contains(key)) continue;
            UUID previous = index.put(key, entry.getKey());
            if (previous != null && !previous.equals(entry.getKey())) {
                // 大小写不敏感地重名：与逐个遍历时的「歧义返回 null」保持一致
                index.remove(key);
                ambiguous.add(key);
            }
        }
        return index;
    }

    @Override
    public synchronized List<String> getAllNames() {
        if (allNames == null) {
            List<String> names = new ArrayList<>(cache.size());
            for (Entry entry : cache.values()) names.add(entry.name);
            allNames = Collections.unmodifiableList(names);
        }
        return allNames;
    }

    @Override
    public synchronized boolean isOP(UUID uuid) {
        Entry entry = cache.get(Objects.requireNonNull(uuid, "uuid"));
        return entry != null && entry.operator;
    }

    @Override
    public synchronized int size() {
        return cache.size();
    }

    @Override
    public synchronized NBTTagList writeToNBT(NBTTagList nbt, List<UUID> users) {
        List<Map.Entry<UUID, Entry>> entries = new ArrayList<>(cache.entrySet());
        entries.sort(Map.Entry.comparingByKey(Comparator.comparing(UUID::toString)));
        // 筛选集合建一次哈希表：逐项 contains 在长列表上会退化成 O(n*m)
        Set<UUID> selected = users == null ? null : new HashSet<>(users);
        for (Map.Entry<UUID, Entry> entry : entries) {
            if (selected != null && !selected.contains(entry.getKey())) continue;
            NBTTagCompound serialized = new NBTTagCompound();
            serialized.setString("uuid", entry.getKey().toString());
            serialized.setString("name", entry.getValue().name);
            serialized.setBoolean("isOP", entry.getValue().operator);
            nbt.appendTag(serialized);
        }
        return nbt;
    }

    @Override
    public synchronized void readFromNBT(NBTTagList nbt, boolean merge) {
        if (!merge) cache.clear();
        for (int index = 0; index < nbt.tagCount(); index++) {
            NBTTagCompound serialized = NbtCompat.getCompoundAt(nbt, index);
            if (serialized == null) continue;
            try {
                UUID uuid = UUID.fromString(serialized.getString("uuid"));
                cache.put(uuid, new Entry(serialized.getString("name"), serialized.getBoolean("isOP")));
            } catch (RuntimeException ignored) {
            }
        }
        allNames = null;
        nameIndex = null;
    }

    @Override
    public synchronized void reset() {
        cache.clear();
        allNames = null;
        nameIndex = null;
    }

    private static final class Entry {
        private final String name;
        private final boolean operator;

        private Entry(String name, boolean operator) {
            this.name = name;
            this.operator = operator;
        }
    }
}
