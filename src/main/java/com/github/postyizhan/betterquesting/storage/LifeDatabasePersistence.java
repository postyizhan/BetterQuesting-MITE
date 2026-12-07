package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.core.storage.json.JsonSchemaFields;
import com.github.postyizhan.betterquesting.core.storage.json.MalformedJsonDocumentException;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.NBTTagCompound;

/** Persistence boundary for the upstream-compatible world life-database document. */
public final class LifeDatabasePersistence {
    public static final String PATH = "LifeDatabase.json";

    private final LifeDatabase lives;
    private final JsonDocumentStore store;
    private boolean writesDisabled;

    public LifeDatabasePersistence(LifeDatabase lives, JsonDocumentStore store) {
        this.lives = Objects.requireNonNull(lives, "lives");
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized JsonDocumentStore.Outcome load() throws IOException {
        writesDisabled = true;
        lives.reset();
        var result = store.loadRecovering(PATH, root -> NbtCompat.getTagId(root, "lifeDatabase") == 10
            ? JsonDocumentStore.countRecords(root.getCompoundTag("lifeDatabase"), "playerLives") : -1,
            LifeDatabasePersistence::readLives);
        if (result.value() != null) lives.replaceWith(result.value());
        writesDisabled = result.outcome() == JsonDocumentStore.Outcome.QUARANTINED;
        return result.outcome();
    }

    private static LifeDatabase readLives(NBTTagCompound root) throws MalformedJsonDocumentException {
        if (!JsonSchemaFields.isCompatibleMitePortFormat(root) || NbtCompat.getTagId(root, "lifeDatabase") != 10) {
            throw new MalformedJsonDocumentException("Invalid life database root or schema");
        }
        LifeDatabase loaded = new LifeDatabase();
        NBTTagCompound data = root.getCompoundTag("lifeDatabase");
        if (data.hasKey("playerLives") && NbtCompat.getTagId(data, "playerLives") != 9) {
            throw new MalformedJsonDocumentException("Expected a playerLives list");
        }
        try {
            loaded.readFromNBT(data, false);
        } catch (IllegalArgumentException malformed) {
            throw new MalformedJsonDocumentException("Invalid life database records", malformed);
        }
        return loaded;
    }

    public synchronized void save(String build) throws IOException {
        if (writesDisabled) return;
        save(lives, build);
    }

    /** Commits a detached change before publishing it to live readers. */
    public synchronized <T> T commit(String build, Function<LifeDatabase, T> change) throws IOException {
        if (writesDisabled) throw new IOException("LifeDatabase.json is write-disabled");
        synchronized (lives) {
            LifeDatabase next = lives.copy();
            T result = change.apply(next);
            save(next, build);
            lives.replaceWith(next);
            return result;
        }
    }

    private void save(LifeDatabase source, String build) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("lifeDatabase", source.writeToNBT(new NBTTagCompound(), null));
        JsonSchemaFields.stamp(root, build);
        store.save(PATH, root, true);
    }

    public synchronized boolean isWritesDisabled() {
        return writesDisabled;
    }
}
