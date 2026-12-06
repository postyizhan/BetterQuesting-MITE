package com.github.postyizhan.betterquesting.platform.fml.mixin.client;

import com.github.postyizhan.betterquesting.platform.fml.client.MiteQuestTooltips;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = QuestDatabase.class, remap = false)
abstract class QuestTooltipDefinitionsMixin {
    // Loads and committed edits publish definitions through replaceDefinitions.
    @Inject(method = {"replaceDefinitions", "clear"}, at = @At("RETURN"))
    private void betterquesting$questDefinitionsChanged(CallbackInfo ci) {
        MiteQuestTooltips.hostDefinitionsChanged((QuestDatabase) (Object) this);
    }
}
