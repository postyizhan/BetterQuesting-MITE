package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.core.storage.json.JsonSchemaFields;
import com.github.postyizhan.betterquesting.core.storage.json.MalformedJsonDocumentException;
import java.io.IOException;
import java.util.Objects;
import net.minecraft.NBTTagCompound;

/**
 * The production JSON boundary for the world-scoped QuestSettings document.
 *
 * <p>This class deliberately owns no platform or lifecycle state. The server lifecycle supplies a
 * world-bound {@link JsonDocumentStore}; pure-JVM tests can therefore exercise missing-file,
 * quarantine, atomic-write, and readback behaviour without constructing a Minecraft server.
 */
public final class QuestSettingsPersistence {
    public static final String PATH = "QuestSettings.json";

    private final QuestSettings settings;
    private final JsonDocumentStore store;
    private boolean writesDisabled;

    public QuestSettingsPersistence(QuestSettings settings, JsonDocumentStore store) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.store = Objects.requireNonNull(store, "store");
    }

    /** Loads settings, restoring the existing upstream defaults when the file is absent or bad. */
    public JsonDocumentStore.Outcome load() throws IOException {
        writesDisabled = true;
        settings.reset();
        var result = store.loadRecovering(PATH, root -> NbtCompat.getTagId(root, "betterquesting") == 10
            ? NbtCompat.sortedKeys(root.getCompoundTag("betterquesting")).size() : -1,
            root -> {
                if (!JsonSchemaFields.isCompatibleMitePortFormat(root)
                    || (root.hasKey("betterquesting") && NbtCompat.getTagId(root, "betterquesting") != 10)) {
                    throw new MalformedJsonDocumentException("Invalid quest settings root or schema");
                }
                return root;
            });
        if (result.value() != null) settings.readFromNBT(result.value());
        writesDisabled = result.outcome() == JsonDocumentStore.Outcome.QUARANTINED;
        return result.outcome();
    }

    /** Atomically saves the current settings and validates the temporary JSON by reading it back. */
    public void save(String build) throws IOException {
        if (writesDisabled) {
            return;
        }
        NBTTagCompound root = settings.writeToNBT(new NBTTagCompound());
        JsonSchemaFields.stamp(root, build);
        store.save(PATH, root, true);
    }

    /** True after any quarantined document so later lifecycle callbacks preserve its bytes. */
    public boolean isWritesDisabled() {
        return writesDisabled;
    }
}
