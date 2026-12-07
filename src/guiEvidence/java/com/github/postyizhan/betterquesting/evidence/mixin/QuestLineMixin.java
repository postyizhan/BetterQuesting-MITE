package com.github.postyizhan.betterquesting.evidence.mixin;

import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.QuestLineCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestLinePage;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.evidence.GuiEvidence;
import com.github.postyizhan.betterquesting.evidence.QuestClickEvidence;
import java.util.Map;
import java.util.UUID;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = QuestLinePage.class, remap = false)
abstract class QuestLineMixin implements GuiEvidence.FrameSource {
    @Shadow @Final private QuestListPanelLayout layout;
    @Shadow @Final private CanvasRect graphBounds;
    @Shadow private QuestLineSource.Line line;
    @Shadow private QuestLineCanvasModel graph;
    @Shadow private Map<UUID, QuestLineLayout.ScreenRect> nodes;
    @Shadow private UUID selected;

    @Unique
    @Override
    public GuiEvidence.Frame bqEvidence$frame() {
        if (GuiEvidence.clicks()) {
            QuestClickEvidence.observeGraph(graphBounds, nodes.get(QuestClickEvidence.QUEST), selected);
        }
        return new GuiEvidence.Frame(line.name(), line.requirements().size(), graph.commands().size(),
            layout.titleBounds(), graphBounds);
    }

    @Redirect(method = "draw", at = @At(value = "INVOKE", target =
        "Lcom/github/postyizhan/betterquesting/client/gui/CanvasRenderAdapter;drawQuestLine("
            + "Lcom/github/postyizhan/betterquesting/client/gui/QuestLineCanvasModel;)I"))
    private int bqEvidence$drawGraph(CanvasRenderAdapter renderer, QuestLineCanvasModel model) {
        return GuiEvidence.mutates("no-nodes") ? 0 : renderer.drawQuestLine(model);
    }
}
