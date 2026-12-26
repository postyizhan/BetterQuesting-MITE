package com.github.postyizhan.betterquesting.api2.client.gui.panels.content;

import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.FloatSimpleIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.List;
import net.minecraft.BossStatus;
import net.minecraft.Entity;
import net.minecraft.MathHelper;
import org.lwjgl.opengl.GL11;

/**
 * 3D entity preview panel ported for MITE 1.6.4 (no Thaumcraft/TwilightForest hacks; resets
 * {@code BossStatus.statusBarLength} instead of 1.7.10 {@code statusBarTime}).
 */
public class PanelEntityPreview implements IGuiPanel {
    private final IGuiRect transform;
    private boolean enabled = true;
    public Entity entity;

    private final IValueIO<Float> basePitch;
    private final IValueIO<Float> baseYaw;
    private IValueIO<Float> pitchDriver;
    private IValueIO<Float> yawDriver;
    private float zDepth = 100F;

    public PanelEntityPreview(IGuiRect rect, Entity entity) {
        this.transform = rect;
        this.entity = entity;
        this.basePitch = new FloatSimpleIO(15F, -180F, 180F).setClamp(false);
        this.pitchDriver = basePitch;
        this.baseYaw = new FloatSimpleIO(-30F, -180F, 180F).setClamp(false);
        this.yawDriver = baseYaw;
    }

    public PanelEntityPreview setRotationFixed(float pitch, float yaw) {
        this.pitchDriver = basePitch;
        this.yawDriver = baseYaw;
        basePitch.writeValue(pitch);
        baseYaw.writeValue(yaw);
        return this;
    }

    public PanelEntityPreview setRotationDriven(IValueIO<Float> pitch, IValueIO<Float> yaw) {
        this.pitchDriver = pitch == null ? basePitch : pitch;
        this.yawDriver = yaw == null ? baseYaw : yaw;
        return this;
    }

    public PanelEntityPreview setDepth(float z) {
        this.zDepth = z;
        return this;
    }

    public void setEntity(Entity entity) {
        this.entity = entity;
    }

    @Override
    public void initPanel() {
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        if (entity == null) return;

        IGuiRect bounds = this.getTransform();
        String prevBossName = BossStatus.bossName;
        float prevHealthScale = BossStatus.healthScale;
        int prevStatusBarLength = BossStatus.statusBarLength;
        boolean prevBossFlag = BossStatus.field_82825_d;
        GL11.glPushMatrix();
        RenderUtils.startScissor(new GuiRectangle(bounds));
        try {
            GL11.glColor4f(1F, 1F, 1F, 1F);
            int sizeX = bounds.getWidth();
            int sizeY = bounds.getHeight();
            float eHeight = Math.max(0.1F, entity.height);
            float eWidth = Math.max(0.1F, entity.width);
            float scale = Math.min((sizeY / 2F) / eHeight, (sizeX / 2F) / eWidth);

            RenderUtils.renderEntity(
                bounds.getX() + sizeX / 2F,
                bounds.getY() + sizeY / 2F + MathHelper.ceiling_float_int(eHeight * scale / 2F),
                zDepth,
                (int) scale,
                yawDriver.readValue(),
                pitchDriver.readValue(),
                entity);
        } finally {
            BossStatus.bossName = prevBossName;
            BossStatus.healthScale = prevHealthScale;
            BossStatus.statusBarLength = prevStatusBarLength;
            BossStatus.field_82825_d = prevBossFlag;
            RenderUtils.endScissor();
            GL11.glPopMatrix();
            GL11.glColor4f(1F, 1F, 1F, 1F);
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        return false;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        return false;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        return false;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        return false;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return null;
    }
}
