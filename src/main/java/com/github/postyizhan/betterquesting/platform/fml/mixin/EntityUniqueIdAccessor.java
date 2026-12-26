package com.github.postyizhan.betterquesting.platform.fml.mixin;

import java.util.UUID;
import net.minecraft.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes {@code Entity.entityUniqueID} so client-side NBT serialization can temporarily assign a
 * dummy UUID while invoking {@code writeToNBTOptional} and restore {@code null} immediately
 * afterwards without tripping MITE's client UUID invariants.
 */
@Mixin(Entity.class)
public interface EntityUniqueIdAccessor {
    @Accessor("entityUniqueID")
    void bq$setEntityUniqueID(UUID id);
}
