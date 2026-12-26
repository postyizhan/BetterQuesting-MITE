package com.github.postyizhan.betterquesting.client.gui2.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import java.awt.Color;
import net.minecraft.EnumChatFormatting;
import net.minecraft.Minecraft;
import org.lwjgl.opengl.GL11;

/**
 * Location task panel with bearing compass ported from upstream
 * {@code bq_standard.client.gui.tasks.PanelTaskLocation} (lines 26-132).
 */
public class PanelTaskLocation extends CanvasMinimum {
    private static final IGuiColor COMPASS_BG = new GuiColorStatic(0xFF000000);

    private final TaskLocation task;
    private final IGuiRect initialRect;
    private final QuestViewContext viewContext;

    public PanelTaskLocation(IGuiRect rect, TaskLocation task, QuestViewContext viewContext) {
        super(rect);
        this.task = task;
        this.initialRect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        int width = initialRect.getWidth();
        Minecraft mc = null;
        try {
            mc = Minecraft.getMinecraft();
        } catch (RuntimeException | LinkageError ignored) {
        }

        String desc = QuestTranslation.translate(task.name == null ? "" : task.name);
        if (!task.hideInfo) {
            desc += " (" + dimensionName(task.dim) + ")";
            if (task.range >= 0) {
                desc += "\n" + QuestTranslation.translate("bq_standard.gui.location",
                    "(" + task.x + ", " + task.y + ", " + task.z + ")");
                int dist = (mc != null && mc.thePlayer != null)
                    ? (int) mc.thePlayer.getDistance(task.x, task.y, task.z)
                    : 0;
                desc += "\n" + QuestTranslation.translate("bq_standard.gui.distance", dist + "m");
            }
        }

        if (task.isComplete(viewContext.viewerId())) {
            desc += "\n" + EnumChatFormatting.BOLD + EnumChatFormatting.GREEN
                + QuestTranslation.translate("bq_standard.gui.found");
        } else {
            desc += "\n" + EnumChatFormatting.BOLD + EnumChatFormatting.RED
                + QuestTranslation.translate("bq_standard.gui.undiscovered");
        }

        int lines = 1;
        for (int i = 0; i < desc.length(); i++) {
            if (desc.charAt(i) == '\n') lines++;
        }
        int textHeight = lines * 12;
        this.addPanel(new PanelTextBox(new GuiTransform(GuiAlign.TOP_LEFT, 0, 0, width, textHeight, 0), desc)
            .setColor(PresetColor.TEXT_MAIN.getColor()));

        IGuiTexture texCompass = new IGuiTexture() {
            @Override
            public void drawTexture(int x, int y, int w, int h, float zDepth, float partialTick) {
                drawTexture(x, y, w, h, zDepth, partialTick, null);
            }

            @Override
            public void drawTexture(int x, int y, int w, int h, float zDepth, float partialTick, IGuiColor color) {
                Minecraft client = Minecraft.getMinecraft();
                if (client == null || client.thePlayer == null || client.fontRenderer == null) return;

                double angle = Math.atan2(task.z - client.thePlayer.posZ, task.x - client.thePlayer.posX);
                int radius = Math.max(8, w / 2 - 12);
                int cx = x + w / 2;
                int cy = y + h / 2;
                int dx = (int) (Math.cos(angle) * radius);
                int dy = (int) (Math.sin(angle) * -radius);
                int txtClr = color == null ? 0xFFFFFFFF : color.getRGB();

                float prevLineWidth = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
                RenderUtils.drawColoredRect(new GuiRectangle(cx - radius, cy - radius, radius * 2, radius * 2), COMPASS_BG);
                try {
                    RenderUtils.drawLine(cx - radius, cy - radius, cx + radius, cy - radius, 4F, Color.WHITE.getRGB());
                    RenderUtils.drawLine(cx - radius, cy - radius, cx - radius, cy + radius, 4F, Color.WHITE.getRGB());
                    RenderUtils.drawLine(cx + radius, cy + radius, cx + radius, cy - radius, 4F, Color.WHITE.getRGB());
                    RenderUtils.drawLine(cx + radius, cy + radius, cx - radius, cy + radius, 4F, Color.WHITE.getRGB());
                    client.fontRenderer.drawString(EnumChatFormatting.BOLD + "N", cx - 4, cy - radius - 9, txtClr);
                    client.fontRenderer.drawString(EnumChatFormatting.BOLD + "S", cx - 4, cy + radius + 2, txtClr);
                    client.fontRenderer.drawString(EnumChatFormatting.BOLD + "E", cx + radius + 2, cy - 4, txtClr);
                    client.fontRenderer.drawString(EnumChatFormatting.BOLD + "W", cx - radius - 8, cy - 4, txtClr);

                    if (task.hideInfo || task.range < 0 || client.thePlayer.dimension != task.dim) {
                        GL11.glPushMatrix();
                        GL11.glScalef(2F, 2F, 2F);
                        client.fontRenderer.drawString(EnumChatFormatting.BOLD + "?", cx / 2 - 4, cy / 2 - 4, Color.RED.getRGB());
                        GL11.glPopMatrix();
                    } else {
                        RenderUtils.drawLine(cx, cy, cx + dx, cy - dy, 4F, Color.RED.getRGB());
                    }
                } finally {
                    GL11.glLineWidth(prevLineWidth > 0F ? prevLineWidth : 1F);
                }
            }

            @Override
            public ResourceKey getTexture() {
                return null;
            }

            @Override
            public IGuiRect getBounds() {
                return null;
            }
        };

        int innerSize = Math.max(48, Math.min(Math.min(width, 128), Math.max(48, initialRect.getHeight() - textHeight)));
        this.addPanel(new PanelGeneric(
            new GuiTransform(GuiAlign.TOP_LEFT, Math.max(0, (width - innerSize) / 2), textHeight, innerSize, innerSize, 0),
            texCompass,
            PresetColor.TEXT_MAIN.getColor()));
        recalcSizes();
    }

    static String dimensionName(int dim) {
        return switch (dim) {
            case 0 -> "Overworld";
            case -1 -> "Nether";
            case 1 -> "The End";
            case -2 -> "Underworld";
            default -> "Dim " + dim;
        };
    }
}
