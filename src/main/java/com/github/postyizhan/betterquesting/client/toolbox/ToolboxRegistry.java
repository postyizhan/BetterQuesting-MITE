package com.github.postyizhan.betterquesting.client.toolbox;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolRegistry;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.toolbox.IToolTab;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of designer toolbox tabs preserving registration order.
 */
public class ToolboxRegistry implements IToolRegistry {
    public static final ToolboxRegistry INSTANCE = new ToolboxRegistry();

    private final Map<ResourceKey, IToolTab> toolTabs = new LinkedHashMap<>();

    @Override
    public void registerToolTab(ResourceKey tabID, IToolTab tab) {
        if (tabID == null || tab == null) {
            throw new NullPointerException("Tried to register null tab or null ID");
        }
        if (toolTabs.containsKey(tabID)) {
            throw new IllegalArgumentException("Cannot register duplicate tab ID: " + tabID);
        }
        toolTabs.put(tabID, tab);
    }

    @Override
    public IToolTab getTabByID(ResourceKey tabID) {
        return tabID == null ? null : toolTabs.get(tabID);
    }

    @Override
    public Collection<IToolTab> getAllTabs() {
        return Collections.unmodifiableCollection(toolTabs.values());
    }
}
