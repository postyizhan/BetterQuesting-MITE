package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine.ShouldDrawPredicate;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Tessellator;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * Scrolling quest-line canvas ported from upstream {@code CanvasQuestLine} for MITE 1.6.4
 * (no {@code Framebuffer} icon cache; retains {@link PanelLine} Tessellator batching).
 */
public class CanvasQuestLine extends CanvasScrolling {
    private final List<PanelButtonQuest> btnList = new ArrayList<>();
    private final int buttonId;
    private final QuestViewContext viewContext;
    private IQuestLine lastQL;
    private UUID questLineId;
    private int zoomToFitMargin = 24;
    private boolean suppressLineRendering;
    private boolean suppressButtonRendering;

    public CanvasQuestLine(IGuiRect rect, int buttonId) {
        this(rect, buttonId, QuestViewContext.live());
    }

    public CanvasQuestLine(IGuiRect rect, int buttonId, QuestViewContext viewContext) {
        super(rect);
        this.setupAdvanceScroll(true, true, 3000);
        this.buttonId = buttonId;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    public Collection<PanelButtonQuest> getQuestButtons() {
        return Collections.unmodifiableCollection(this.btnList);
    }

    public PanelButtonQuest getButtonAt(int mx, int my) {
        float zs = zoomScale.readValue();
        int tx = getTransform().getX();
        int ty = getTransform().getY();
        int smx = (int) ((mx - tx) / zs) + lsx;
        int smy = (int) ((my - ty) / zs) + lsy;

        for (PanelButtonQuest btn : btnList) {
            if (btn.rect.contains(smx, smy)) return btn;
        }
        return null;
    }

    public IQuestLine getQuestLine() {
        return lastQL;
    }

    public CanvasQuestLine setQuestLineId(@Nullable UUID lineId) {
        this.questLineId = lineId;
        return this;
    }

    @Nullable
    public UUID getQuestLineId() {
        if (questLineId != null) {
            return questLineId;
        }
        if (lastQL != null) {
            for (Map.Entry<UUID, IQuestLine> entry : viewContext.questLines()) {
                if (entry.getValue() == lastQL) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    public QuestViewContext getViewContext() {
        return viewContext;
    }

    @Override
    public CanvasQuestLine enableBlocking(boolean state) {
        super.enableBlocking(state);
        return this;
    }

    @Override
    public boolean isBlockingEnabled() {
        return super.isBlockingEnabled();
    }

    public void refreshQuestLine() {
        setQuestLine(lastQL);
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        boolean batchLines = isBlockingEnabled() && areLinesBatchable();
        suppressLineRendering = batchLines;
        suppressButtonRendering = batchLines;
        try {
            super.drawPanel(mx, my, partialTick);
        } finally {
            suppressLineRendering = false;
            suppressButtonRendering = false;
        }
        if (batchLines) {
            drawQuestLines(mx, my, partialTick, lsz);
            drawQuestButtons(mx, my, partialTick, lsz);
        }
    }

    @Override
    protected boolean shouldDrawPanel(IGuiPanel panel) {
        return (!suppressLineRendering || !(panel instanceof PanelLine))
            && (!suppressButtonRendering || !(panel instanceof PanelButtonQuest));
    }

    private void drawQuestButtons(int mx, int my, float partialTick, float zs) {
        IGuiRect bounds = getTransform();
        int tx = bounds.getX();
        int ty = bounds.getY();
        int smx = (int) ((mx - tx) / zs) + lsx;
        int smy = (int) ((my - ty) / zs) + lsy;

        GL11.glPushMatrix();
        RenderUtils.startScissor(bounds);
        try {
            GL11.glTranslatef(tx - lsx * zs, ty - lsy * zs, 0F);
            GL11.glScalef(zs, zs, 1F);
            for (IGuiPanel panel : getVisiblePanels()) {
                if (panel instanceof PanelButtonQuest && panel.isEnabled()) {
                    panel.drawPanel(smx, smy, partialTick);
                }
            }
        } finally {
            RenderUtils.endScissor();
            GL11.glPopMatrix();
        }
    }

    private boolean areLinesBatchable() {
        boolean foundLine = false;
        boolean foundButton = false;
        for (IGuiPanel panel : getChildren()) {
            if (!panel.isEnabled()) continue;
            if (panel instanceof PanelLine line) {
                if (panel.getClass() != PanelLine.class || foundButton || !line.isBatchable()) {
                    return false;
                }
                foundLine = true;
            } else if (panel instanceof PanelButtonQuest) {
                foundButton = true;
            } else if (foundLine) {
                return false;
            }
        }
        return foundLine;
    }

    private void drawQuestLines(int mx, int my, float partialTick, float zs) {
        IGuiRect bounds = getTransform();
        int tx = bounds.getX();
        int ty = bounds.getY();
        int smx = (int) ((mx - tx) / zs) + lsx;
        int smy = (int) ((my - ty) / zs) + lsy;

        GL11.glPushMatrix();
        RenderUtils.startScissor(bounds);
        try {
            GL11.glTranslatef(tx - lsx * zs, ty - lsy * zs, 0F);
            GL11.glScalef(zs, zs, 1F);
            GL11.glDisable(GL11.GL_TEXTURE_2D);

            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            RuntimeException failure = null;
            try {
                int batchQuads = 0;
                for (IGuiPanel panel : getVisiblePanels()) {
                    if (panel instanceof PanelLine line && panel.isEnabled()) {
                        batchQuads = line.addToBatch(tessellator, smx, smy, partialTick, batchQuads);
                    }
                }
            } catch (RuntimeException e) {
                failure = e;
                throw e;
            } finally {
                try {
                    tessellator.draw();
                } catch (RuntimeException e) {
                    if (failure == null) throw e;
                    failure.addSuppressed(e);
                }
            }
        } finally {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1F, 1F, 1F, 1F);
            RenderUtils.endScissor();
            GL11.glPopMatrix();
        }
    }

    public void setQuestLine(IQuestLine line) {
        this.resetCanvas();
        this.btnList.clear();
        if (line == null || line != lastQL) {
            this.questLineId = null;
        }
        lastQL = line;
        if (line == null) {
            return;
        }

        UUID pid = viewContext.viewerId();
        String bgString = line.getProperty(NativeProps.BG_IMAGE);
        if (bgString != null && !bgString.isEmpty()) {
            int bgSize = line.getProperty(NativeProps.BG_SIZE);
            this.addCulledPanel(
                new PanelGeneric(
                    new GuiRectangle(0, 0, bgSize, bgSize, 1),
                    new SimpleTexture(ResourceKey.parse(bgString), new GuiRectangle(0, 0, 256, 256))),
                false);
        }

        HashMap<UUID, PanelButtonQuest> questBtns = new HashMap<>();
        for (Map.Entry<UUID, IQuestLineEntry> qle : line.entrySet()) {
            IQuest quest = viewContext.questDatabase().get(qle.getKey());
            if (!viewContext.isQuestShown(qle.getKey(), quest, pid)) continue;

            GuiRectangle rect = new GuiRectangle(
                qle.getValue().getPosX(),
                qle.getValue().getPosY(),
                qle.getValue().getSizeX(),
                qle.getValue().getSizeY());
            PanelButtonQuest paBtn = new PanelButtonQuest(
                rect,
                buttonId,
                "",
                new AbstractMap.SimpleImmutableEntry<>(qle.getKey(), quest),
                viewContext);

            this.btnList.add(paBtn);
            questBtns.put(qle.getKey(), paBtn);
        }

        List<IGuiPanel> linePanels = new ArrayList<>();
        for (Map.Entry<UUID, PanelButtonQuest> entry : questBtns.entrySet()) {
            Map.Entry<UUID, IQuest> questEntry = entry.getValue().getStoredValue();
            IQuest quest = questEntry.getValue();
            if (quest.getRequirements().isEmpty()) {
                continue;
            }

            boolean main = Boolean.TRUE.equals(quest.getProperty(NativeProps.MAIN));
            EnumQuestState qState = viewContext.resolveState(questEntry.getKey(), quest, pid);
            IGuiLine lineRender;
            IGuiColor defaultTxLineCol;
            switch (qState) {
                case LOCKED -> {
                    lineRender = PresetLine.QUEST_LOCKED.getLine();
                    defaultTxLineCol = PresetColor.QUEST_LINE_LOCKED.getColor();
                }
                case UNLOCKED -> {
                    lineRender = PresetLine.QUEST_UNLOCKED.getLine();
                    defaultTxLineCol = PresetColor.QUEST_LINE_UNLOCKED.getColor();
                }
                case UNCLAIMED -> {
                    lineRender = PresetLine.QUEST_PENDING.getLine();
                    defaultTxLineCol = PresetColor.QUEST_LINE_PENDING.getColor();
                }
                case COMPLETED -> {
                    lineRender = PresetLine.QUEST_COMPLETE.getLine();
                    defaultTxLineCol = PresetColor.QUEST_LINE_COMPLETE.getColor();
                }
                case REPEATABLE -> {
                    lineRender = PresetLine.QUEST_REPEATABLE.getLine();
                    defaultTxLineCol = PresetColor.QUEST_LINE_REPEATABLE.getColor();
                }
                default -> {
                    continue;
                }
            }

            for (UUID reqId : quest.getRequirements()) {
                PanelButtonQuest parBtn = questBtns.get(reqId);
                if (parBtn == null) continue;

                RequirementType type = quest.getRequirementType(reqId);
                ShouldDrawPredicate predicate = null;
                ShouldDrawPredicate animatePredicate = null;
                IGuiColor txLineCol = defaultTxLineCol;

                PanelButtonQuest depQuestButton = entry.getValue();
                if (BQ_Settings.animateDependencyArrows) {
                    animatePredicate = (mx, my, partialTicks) -> parBtn.rect.contains(mx, my)
                        || depQuestButton.rect.contains(mx, my);
                }

                switch (type) {
                    case NORMAL -> {
                    }
                    case IMPLICIT -> {
                        if (!BQ_Settings.alwaysDrawImplicit) {
                            predicate = (mx, my, partialTicks) -> parBtn.rect.contains(mx, my)
                                || depQuestButton.rect.contains(mx, my)
                                || Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)
                                || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
                            txLineCol = new GuiColorPulse(
                                txLineCol,
                                PresetColor.QUEST_LINE_IMPLICIT_MIXIN.getColor(),
                                2F,
                                0F);
                        }
                    }
                    default -> {
                        continue;
                    }
                }

                linePanels.add(
                    new PanelLine(
                        parBtn.getTransform(),
                        depQuestButton.getTransform(),
                        lineRender,
                        main ? 8 : 4,
                        txLineCol,
                        1,
                        predicate,
                        animatePredicate));
            }
        }

        if (!linePanels.isEmpty()) {
            this.addCulledPanels(linePanels, false);
        }
        if (!btnList.isEmpty()) {
            this.addCulledPanels(new ArrayList<>(btnList), true);
        }

        fitToWindow();
    }

    public void fitToWindow() {
        boolean flag = false;
        int minX = 0;
        int minY = 0;
        int maxX = 0;
        int maxY = 0;

        for (PanelButtonQuest btn : btnList) {
            GuiRectangle rect = btn.rect;
            if (!flag) {
                minX = rect.getX();
                minY = rect.getY();
                maxX = minX + rect.getWidth();
                maxY = minY + rect.getHeight();
                flag = true;
            } else {
                minX = Math.min(minX, rect.getX());
                minY = Math.min(minY, rect.getY());
                maxX = Math.max(maxX, rect.getX() + rect.getWidth());
                maxY = Math.max(maxY, rect.getY() + rect.getHeight());
            }
        }

        minX -= zoomToFitMargin;
        minY -= zoomToFitMargin;
        maxX += zoomToFitMargin;
        maxY += zoomToFitMargin;

        int spanW = Math.max(1, maxX - minX);
        int spanH = Math.max(1, maxY - minY);
        this.setZoom(Math.min(getTransform().getWidth() / (float) spanW, getTransform().getHeight() / (float) spanH));
        this.refreshScrollBounds();

        IGuiRect bounds = getScrollBounds();
        this.setScrollX(bounds.getX() + bounds.getWidth() / 2);
        this.setScrollY(bounds.getY() + bounds.getHeight() / 2);
        this.updatePanelScroll();
    }

    public void centerOn(PanelButtonQuest btn) {
        int btnCenterX = btn.rect.x + btn.rect.w / 2;
        int btnCenterY = btn.rect.y + btn.rect.h / 2;
        this.setScrollX(btnCenterX - scrollWindow.w / 2);
        this.setScrollY(btnCenterY - scrollWindow.h / 2);
    }
}
