package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.core.storage.json.JsonSchemaFields;
import com.github.postyizhan.betterquesting.core.storage.json.MalformedJsonDocumentException;
import java.io.IOException;
import java.util.Objects;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Persistence boundary for the upstream-compatible world name-cache document. */
public final class NameCachePersistence {
    public static final String PATH = "NameCache.json";

    private final NameCache names;
    private final JsonDocumentStore store;
    private boolean writesDisabled;

    public NameCachePersistence(NameCache names, JsonDocumentStore store) {
        this.names = Objects.requireNonNull(names, "names");
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized JsonDocumentStore.Outcome load() throws IOException {
        writesDisabled = true;
        names.reset();
        var result = store.loadRecovering(PATH, root -> JsonDocumentStore.countRecords(root, "nameCache"),
            NameCachePersistence::readNames);
        if (result.value() != null) names.readFromNBT(result.value().writeToNBT(new NBTTagList(), null), false);
        writesDisabled = result.outcome() == JsonDocumentStore.Outcome.QUARANTINED;
        return result.outcome();
    }

    private static NameCache readNames(NBTTagCompound root) throws MalformedJsonDocumentException {
        if (!JsonSchemaFields.isCompatibleMitePortFormat(root) || NbtCompat.getTagId(root, "nameCache") != 9) {
            throw new MalformedJsonDocumentException("Invalid name cache root or schema");
        }
        NameCache loaded = new NameCache();
        NBTTagList records = root.getTagList("nameCache");
        loaded.readFromNBT(records, false);
        return loaded;
    }

    public synchronized void save(String build) throws IOException {
        if (writesDisabled) return;
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nameCache", names.writeToNBT(new NBTTagList(), null));
        JsonSchemaFields.stamp(root, build);
        store.save(PATH, root, true);
    }

    public synchronized boolean isWritesDisabled() {
        return writesDisabled;
    }
}
