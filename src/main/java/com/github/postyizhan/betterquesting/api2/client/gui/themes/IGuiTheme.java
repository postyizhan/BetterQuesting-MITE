package com.github.postyizhan.betterquesting.api2.client.gui.themes;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import java.util.function.Function;
import net.minecraft.GuiScreen;

public interface IGuiTheme extends Comparable<IGuiTheme> {
    String getName();

    ResourceKey getID();

    IGuiTexture getTexture(ResourceKey key);

    IGuiLine getLine(ResourceKey key);

    IGuiColor getColor(ResourceKey key);

    <T> Function<T, GuiScreen> getGui(GuiKey<T> key);

    @Override
    default int compareTo(IGuiTheme other) {
        return this.getName().compareTo(other.getName());
    }
}
