package com.github.postyizhan.betterquesting.api2.client.gui.panels.content;

import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.FloatSimpleIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.EntityPlayerPreview;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.List;
import java.util.UUID;
import net.minecraft.AbstractClientPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * 3D player portrait panel ported for MITE 1.6.4 (uses {@code String username} instead of
 * absent {@code GameProfile}).
 */
public class PanelPlayerPortrait implements IGuiPanel {
    private final IGuiRect transform;
    private boolean enabled = true;
    private final AbstractClientPlayer player;

    private final IValueIO<Float> basePitch;
    private final IValueIO<Float> baseYaw;
    private IValueIO<Float> pitchDriver;
    private IValueIO<Float> yawDriver;
    private float zDepth = 100F;

    public PanelPlayerPortrait(IGuiRect rect, UUID playerID, String username) {
        this(rect, new EntityPlayerPreview(Minecraft.getMinecraft().theWorld, username));
    }

    public PanelPlayerPortrait(IGuiRect rect, AbstractClientPlayer player) {
        this.transform = rect;
        String safeName = player.getEntityName();
        this.player = new EntityPlayerPreview(player.worldObj, safeName);
        this.player.limbSwing = 0F;
        this.player.limbSwingAmount = 0F;
        this.player.rotationYawHead = 0F;

        ResourceLocation resource = this.player.getLocationSkin();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.getTextureManager().getTexture(resource) == null) {
            AbstractClientPlayer.getDownloadImageSkin(resource, this.player.getEntityName());
        }

        this.basePitch = new FloatSimpleIO(15F, -180F, 180F).setClamp(false);
        this.pitchDriver = basePitch;
        this.baseYaw = new FloatSimpleIO(-30F, -180F, 180F).setClamp(false);
        this.yawDriver = baseYaw;
    }

    public PanelPlayerPortrait setRotationFixed(float pitch, float yaw) {
        this.pitchDriver = basePitch;
        this.yawDriver = baseYaw;
        basePitch.writeValue(pitch);
        baseYaw.writeValue(yaw);
        return this;
    }

    public PanelPlayerPortrait setRotationDriven(IValueIO<Float> pitch, IValueIO<Float> yaw) {
        this.pitchDriver = pitch == null ? basePitch : pitch;
        this.yawDriver = yaw == null ? baseYaw : yaw;
        return this;
    }

    public PanelPlayerPortrait setDepth(float z) {
        this.zDepth = z;
        return this;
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
        IGuiRect bounds = this.getTransform();
        GL11.glPushMatrix();
        RenderUtils.startScissor(new GuiRectangle(bounds));
        try {
            GL11.glColor4f(1F, 1F, 1F, 1F);
            int scale = Math.min(bounds.getWidth(), bounds.getHeight());
            RenderUtils.renderEntity(
                bounds.getX() + bounds.getWidth() / 2F,
                bounds.getY() + bounds.getHeight() / 2F + (int) (scale * 1.5F),
                zDepth,
                scale,
                yawDriver.readValue(),
                pitchDriver.readValue(),
                player);
        } finally {
            RenderUtils.endScissor();
            GL11.glPopMatrix();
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
