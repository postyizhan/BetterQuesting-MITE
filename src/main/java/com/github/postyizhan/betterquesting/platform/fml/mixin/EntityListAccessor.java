package com.github.postyizhan.betterquesting.platform.fml.mixin;

import java.util.Map;
import net.minecraft.EntityList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityList.class)
public interface EntityListAccessor {
    @Accessor("stringToClassMapping")
    static Map<String, Class<?>> bq$getStringToClassMapping() {
        throw new AssertionError();
    }
}
