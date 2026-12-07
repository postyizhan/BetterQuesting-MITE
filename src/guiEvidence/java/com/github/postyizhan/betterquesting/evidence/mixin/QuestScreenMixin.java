package com.github.postyizhan.betterquesting.evidence.mixin;

import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.QuestLinePage;
import com.github.postyizhan.betterquesting.evidence.GuiEvidence;
import com.github.postyizhan.betterquesting.evidence.QuestClickEvidence;
import com.github.postyizhan.betterquesting.platform.fml.client.MiteCanvasScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = MiteCanvasScreen.class, remap = false)
abstract class QuestScreenMixin implements GuiEvidence.FrameSource {
    @Shadow @Final private QuestLinePage questLine;

    @Unique
    @Override
    public GuiEvidence.Frame bqEvidence$frame() {
        return questLine == null ? null : ((GuiEvidence.FrameSource) (Object) questLine).bqEvidence$frame();
    }

    @ModifyVariable(method = {"mouseClicked(III)V", "mouseMovedOrUp(III)V"}, at = @At("HEAD"),
        argsOnly = true, ordinal = 0)
    private int bqEvidence$clickX(int x) {
        return QuestClickEvidence.deliver(x);
    }

    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", ordinal = 0, target =
        "Lcom/github/postyizhan/betterquesting/client/gui/CanvasRenderAdapter;draw("
            + "Lcom/github/postyizhan/betterquesting/client/gui/CanvasModel;"
            + "Lcom/github/postyizhan/betterquesting/client/gui/CanvasRect;)I"))
    private int bqEvidence$drawTitle(CanvasRenderAdapter renderer, CanvasModel model, CanvasRect bounds) {
        return GuiEvidence.mutates("no-title") ? 0 : renderer.draw(model, bounds);
    }
}
