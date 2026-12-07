package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.storage.StorageRecoveryReport;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.lives.ExtraLifeRules;
import com.github.postyizhan.betterquesting.questing.lives.HardcoreLifeService;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.LifeDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/** Server lifecycle for the independently stored world life database. */
public final class LifeDatabaseLifecycle {
    private final WorldStorage storage;
    private final LifeDatabase lives;
    private final LifeDatabasePersistence persistence;
    private final String build;
    private boolean retryOnWorldSave;

    public LifeDatabaseLifecycle(WorldStorage storage, LifeDatabase lives, String build) {
        this(storage, lives, build, new StorageRecoveryReport());
    }

    LifeDatabaseLifecycle(WorldStorage storage, LifeDatabase lives, String build,
        StorageRecoveryReport recovery) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.lives = Objects.requireNonNull(lives, "lives");
        this.persistence = new LifeDatabasePersistence(lives, new JsonDocumentStore(storage, recovery));
        this.build = build;
    }

    public JsonDocumentStore.Outcome onServerStarted() throws IOException {
        return persistence.load();
    }

    boolean isWritable() {
        return !persistence.isWritesDisabled() && !retryOnWorldSave;
    }

    LifeDatabase lives() {
        return lives;
    }

    <T> T commit(Function<LifeDatabase, T> change) throws IOException {
        if (!isWritable()) throw new IOException("LifeDatabase.json is write-disabled");
        return persistence.commit(build, change);
    }

    int recordDeath(UUID playerId) throws IOException {
        return commit(next -> {
            HardcoreLifeService.applyDeath(next, playerId, true);
            return next.peekLives(playerId);
        });
    }

    ExtraLifeRules.Outcome redeemHeart(UUID playerId, UUID heartId, int meta, boolean creative)
        throws IOException {
        int current = lives.peekLives(playerId);
        if (lives.hasRedeemedHeart(heartId)) {
            return new ExtraLifeRules.Outcome(ExtraLifeRules.Action.ALREADY_USED, current, true);
        }
        int maximum = QuestSettings.INSTANCE.getProperty(NativeProps.LIVES_MAX);
        var outcome = ExtraLifeRules.use(meta, true, creative, current, maximum);
        if (outcome.action() != ExtraLifeRules.Action.ADDED && !outcome.consumeItem()) return outcome;
        return commit(next -> {
            next.rememberRedeemedHeart(heartId);
            if (outcome.action() == ExtraLifeRules.Action.ADDED) {
                next.setLives(playerId, outcome.livesAfter());
            }
            return outcome;
        });
    }

    public void onWorldSave() throws IOException {
        onWorldSave(false);
    }

    public void onWorldSave(boolean worldBeingDeleted) throws IOException {
        if (worldBeingDeleted) {
            retryOnWorldSave = false;
            lives.reset();
            return;
        }
        if (!retryOnWorldSave) {
            persistence.save(build);
            return;
        }
        try {
            persistence.save(build);
        } finally {
            retryOnWorldSave = false;
            lives.reset();
        }
    }

    public void onServerStopping() throws IOException {
        onServerStopping(false);
    }

    public void onServerStopping(boolean worldBeingDeleted) throws IOException {
        if (worldBeingDeleted || persistence.isWritesDisabled()) {
            retryOnWorldSave = false;
            lives.reset();
            return;
        }
        try {
            persistence.save(build);
        } catch (IOException | RuntimeException failure) {
            retryOnWorldSave = true;
            throw failure;
        }
        try {
            storage.flush();
        } finally {
            retryOnWorldSave = false;
            lives.reset();
        }
    }

    public boolean isRetryOnWorldSave() {
        return retryOnWorldSave;
    }
}
