package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskOptionalRetrieval;
import java.util.UUID;

/**
 * Optional retrieval task, the port of upstream {@code bq_standard.tasks.TaskOptionalRetrieval}
 * (TaskOptionalRetrieval.java:10-26).
 *
 * <p>Configuration ({@code requiredItems} and the six flags), per-player progress, the NBT save /
 * load format and the completion rule ({@link #isSatisfied}) are all inherited unchanged from
 * {@link TaskRetrieval}. Exactly as upstream, this subclass differs from its parent in only three
 * places: the unlocalised display name, the factory id, and {@link #ignored(UUID)}.
 */
public class TaskOptionalRetrieval extends TaskRetrieval {

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.optional_retrieval";
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskOptionalRetrieval.INSTANCE.getRegistryName();
    }

    /**
     * Always {@code true}, independent of {@code uuid}: upstream (TaskOptionalRetrieval.java:22-25)
     * marks an optional task as ignored. Upstream counts ignored tasks as complete in {@code done}
     * ({@code QuestInstance.java:127-131}) and also marks them complete when the quest completes
     * ({@code QuestInstance.java:359-367}), so such optional tasks never block the quest
     * completion check.
     */
    @Override
    public boolean ignored(UUID uuid) {
        return true;
    }
}
