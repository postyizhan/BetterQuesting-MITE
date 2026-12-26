package com.github.postyizhan.betterquesting.client.themes;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.GuiKey;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IGuiTheme;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IThemeRegistry;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.GuiScreen;

public class ResourceTheme implements IGuiTheme {
    private final IThemeRegistry owner;
    private final ResourceKey id;
    private final String dispName;
    private final ResourceKey parentID;

    private IGuiTheme parentTheme;
    private boolean parentResolved;

    private final Map<ResourceKey, IGuiTexture> texMap = new HashMap<>();
    private final Map<ResourceKey, IGuiColor> colorMap = new HashMap<>();
    private final Map<ResourceKey, IGuiLine> lineMap = new HashMap<>();

    public ResourceTheme(ResourceKey parentID, ResourceKey id, String dispName) {
        this(ThemeRegistry.INSTANCE, parentID, id, dispName);
    }

    public ResourceTheme(IThemeRegistry owner, ResourceKey parentID, ResourceKey id, String dispName) {
        this.owner = owner;
        this.id = id;
        this.dispName = dispName;
        this.parentID = parentID;
    }

    public ResourceKey getParentID() {
        return parentID;
    }

    void invalidateParentCache() {
        this.parentTheme = null;
        this.parentResolved = false;
    }

    private IGuiTheme getParent() {
        if (parentResolved) return parentTheme;
        if (parentID == null) {
            parentResolved = true;
            return null;
        }
        IGuiTheme parent = owner.getTheme(parentID);
        // Walk the full ancestor chain with a visited set so arbitrary cycles (e.g. A->B->C->B) cannot loop.
        Set<IGuiTheme> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        visited.add(this);
        IGuiTheme cursor = parent;
        while (cursor != null) {
            if (!visited.add(cursor)) {
                BetterQuestingMod.LOGGER.error("Circular reference in resource theme {}", id);
                this.parentTheme = null;
                this.parentResolved = true;
                return null;
            }
            if (cursor instanceof ResourceTheme rt) {
                cursor = rt.parentID == null ? null : owner.getTheme(rt.parentID);
            } else {
                break;
            }
        }
        this.parentTheme = parent;
        this.parentResolved = true;
        return this.parentTheme;
    }

    public void setTexture(ResourceKey key, IGuiTexture texture) {
        if (key == null) return;
        texMap.put(key, texture);
    }

    public void setColor(ResourceKey key, IGuiColor color) {
        if (key == null) return;
        colorMap.put(key, color);
    }

    public void setLine(ResourceKey key, IGuiLine line) {
        if (key == null) return;
        lineMap.put(key, line);
    }

    @Override
    public String getName() {
        return dispName;
    }

    @Override
    public ResourceKey getID() {
        return id;
    }

    @Override
    public IGuiTexture getTexture(ResourceKey key) {
        IGuiTexture value = texMap.get(key);
        if (value != null) return value;
        IGuiTheme parent = getParent();
        return parent == null ? null : parent.getTexture(key);
    }

    @Override
    public IGuiLine getLine(ResourceKey key) {
        IGuiLine value = lineMap.get(key);
        if (value != null) return value;
        IGuiTheme parent = getParent();
        return parent == null ? null : parent.getLine(key);
    }

    @Override
    public IGuiColor getColor(ResourceKey key) {
        IGuiColor value = colorMap.get(key);
        if (value != null) return value;
        IGuiTheme parent = getParent();
        return parent == null ? null : parent.getColor(key);
    }

    @Override
    public <T> Function<T, GuiScreen> getGui(GuiKey<T> key) {
        return null;
    }
}
