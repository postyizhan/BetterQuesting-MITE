package com.github.postyizhan.betterquesting.evidence.mixin;

import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.evidence.GuiEvidence;
import com.github.postyizhan.betterquesting.evidence.QuestClickEvidence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.github.postyizhan.betterquesting.client.gui.QuestDetailPanel", remap = false)
abstract class QuestDetailMixin {
    @Shadow @Final private CanvasRect titleBounds;
    @Shadow @Final private CanvasRect primaryBounds;
    @Shadow @Final private QuestClaimSession claims;

    @Inject(method = "draw", at = @At("TAIL"))
    private void bqEvidence$detailFrame(CanvasRenderAdapter renderer, int x, int y, CallbackInfo ci) {
        if (GuiEvidence.clicks()) {
            QuestClickEvidence.observeDetail(titleBounds, primaryBounds, claims.state(QuestClickEvidence.QUEST));
        }
    }
}
