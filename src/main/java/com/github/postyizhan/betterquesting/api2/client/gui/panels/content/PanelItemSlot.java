package com.github.postyizhan.betterquesting.api2.client.gui.panels.content;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.IScene;
import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ColorTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.LayeredTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlideShowTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.compat.emi.EmiCompat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.CreativeTabs;
import net.minecraft.EnumChatFormatting;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import org.lwjgl.input.Keyboard;

/**
 * Item slot button panel ported from upstream {@code PanelItemSlot} for MITE 1.6.4 (no Forge
 * {@code OreDictionary}/{@code OreDictTexture}; cycles wildcard subitems via
 * {@code Item.getSubItems(itemID, ...)} and {@link SlideShowTexture}).
 */
public class PanelItemSlot extends PanelButtonStorage<BigItemStack> {
    private final boolean showCount;
    public final boolean oreDict;
    private static final long HOVER_STALE_NANOS = 150_000_000L;

    private final float interval;
    protected final List<BigItemStack> oreVariants = new ArrayList<>();
    private boolean hovered;
    private long lastDrawNanos;

    public PanelItemSlot(IGuiRect rect, int id, BigItemStack value) {
        this(rect, id, value, false, false);
    }

    public PanelItemSlot(IGuiRect rect, int id, BigItemStack value, boolean showCount) {
        this(rect, id, value, showCount, false);
    }

    public PanelItemSlot(IGuiRect rect, int id, BigItemStack value, boolean showCount, boolean oreDict) {
        this(rect, id, value, showCount, oreDict, 1F);
    }

    public PanelItemSlot(IGuiRect rect, int id, BigItemStack value, boolean showCount, boolean oreDict,
        float interval) {
        super(rect, id, "", value);
        this.showCount = showCount;
        this.oreDict = oreDict;
        this.interval = Math.max(0.05F, interval);
        this.setTextures(
            PresetTexture.ITEM_FRAME.getTexture(),
            PresetTexture.ITEM_FRAME.getTexture(),
            new LayeredTexture(
                PresetTexture.ITEM_FRAME.getTexture(),
                new ColorTexture(PresetColor.ITEM_HIGHLIGHT.getColor(), new GuiPadding(1, 1, 1, 1))));
        this.setStoredValue(value);
    }

    @Override
    public BigItemStack getStoredValue() {
        if (!oreVariants.isEmpty()) {
            int idx = (int) Math.floor((System.currentTimeMillis() / 1000D) % (oreVariants.size() * interval) / interval);
            return oreVariants.get(Math.min(Math.max(0, idx), oreVariants.size() - 1));
        }
        return super.getStoredValue();
    }

    @Override
    @SuppressWarnings("unchecked")
    public PanelItemSlot setStoredValue(BigItemStack value) {
        super.setStoredValue(value);
        updateOreStacks(value);

        if (value != null) {
            if (oreVariants.size() > 1) {
                IGuiTexture[] textures = new IGuiTexture[oreVariants.size()];
                for (int i = 0; i < oreVariants.size(); i++) {
                    textures[i] = new ItemTexture(oreVariants.get(i), showCount, true);
                }
                this.setIcon(new SlideShowTexture(interval, textures), 1);
            } else {
                this.setIcon(new ItemTexture(value, showCount, true), 1);
            }

            try {
                Minecraft mc = Minecraft.getMinecraft();
                this.setTooltip(value.getBaseStack().getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips, null));
            } catch (NullPointerException ignored) {
                this.setTooltip(Collections.singletonList(
                    "" + EnumChatFormatting.RED + EnumChatFormatting.BOLD + EnumChatFormatting.ITALIC
                        + "Broken tooltip. Please REPORT TO DEV."));
            }
        } else {
            this.setIcon(null);
            this.setTooltip(null);
        }

        return this;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        IGuiRect bounds = this.getTransform();
        this.hovered = bounds != null && bounds.contains(mx, my);
        this.lastDrawNanos = System.nanoTime();
        super.drawPanel(mx, my, partialTick);
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        if (!isEnabled() || !isHoverFresh() || !EmiCompat.isAvailable()) {
            return false;
        }
        IScene scene = SceneController.getActiveScene();
        if (scene instanceof IVolatileScreen) {
            return false;
        }
        if (scene instanceof GuiScreenCanvas canvas
            && (canvas.isVolatileScreen() || canvas.hasFocusedTextField())) {
            return false;
        }
        BigItemStack current = getStoredValue();
        if (current == null || current.getBaseStack() == null) {
            return false;
        }
        try {
            if (isModifierKeyDown()) {
                return false;
            }
            if (keycode == Keyboard.KEY_R) {
                return EmiCompat.displayRecipes(current.getBaseStack());
            }
            if (keycode == Keyboard.KEY_U) {
                return EmiCompat.displayUses(current.getBaseStack());
            }
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
        return false;
    }

    public boolean isHoverFresh() {
        return hovered && (System.nanoTime() - lastDrawNanos) <= HOVER_STALE_NANOS;
    }

    private static boolean isModifierKeyDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_LMENU)
            || Keyboard.isKeyDown(Keyboard.KEY_RMENU)
            || Keyboard.isKeyDown(Keyboard.KEY_LMETA)
            || Keyboard.isKeyDown(Keyboard.KEY_RMETA);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> getTooltip(int mx, int my) {
        BigItemStack ttStack = getStoredValue();
        if (ttStack == null || !getTransform().contains(mx, my)) return null;

        ItemStack base = ttStack.getBaseStack();
        if (base == null) return null;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.gameSettings == null) return null;

        try {
            return base.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips, null);
        } catch (NullPointerException ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private void updateOreStacks(BigItemStack stack) {
        if (oreVariants == null) return;
        oreVariants.clear();
        if (stack == null) return;

        ItemStack base = stack.getBaseStack();
        if (stack.isWildcardMetadata() && base != null && base.getItem() != null) {
            List<ItemStack> subItems = new ArrayList<>();
            base.getItem().getSubItems(base.itemID, CreativeTabs.tabAllSearch, subItems);
            for (ItemStack sStack : subItems) {
                BigItemStack bStack = new BigItemStack(sStack);
                bStack.stackSize = stack.stackSize;
                oreVariants.add(bStack);
            }
            if (!oreVariants.isEmpty()) {
                return;
            }
        }
        oreVariants.add(stack);
    }
}
