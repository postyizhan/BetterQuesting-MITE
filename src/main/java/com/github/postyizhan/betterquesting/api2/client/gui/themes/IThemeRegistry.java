package com.github.postyizhan.betterquesting.api2.client.gui.themes;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import java.util.List;
import java.util.function.Function;
import net.minecraft.GuiScreen;

public interface IThemeRegistry {
    void registerTheme(IGuiTheme theme);

    IGuiTheme getCurrentTheme();

    IGuiTheme getTheme(ResourceKey key);

    void setTheme(ResourceKey key);

    void loadResourceThemes();

    IGuiTexture getTexture(ResourceKey key);

    IGuiColor getColor(ResourceKey key);

    IGuiLine getLine(ResourceKey key);

    <T> GuiScreen getGui(GuiKey<T> key, T args);

    void setDefaultTexture(ResourceKey key, IGuiTexture tex);

    void setDefaultColor(ResourceKey key, IGuiColor color);

    void setDefaultLine(ResourceKey key, IGuiLine line);

    <T> void setDefaultGui(GuiKey<T> key, Function<T, GuiScreen> func);

    List<IGuiTheme> getAllThemes();

    ResourceKey[] getKnownTextures();

    ResourceKey[] getKnownColors();

    ResourceKey[] getKnownLines();

    GuiKey<?>[] getKnownGuis();
}
