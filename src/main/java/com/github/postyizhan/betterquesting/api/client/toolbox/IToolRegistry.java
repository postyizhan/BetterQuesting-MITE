package com.github.postyizhan.betterquesting.api.client.toolbox;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.toolbox.IToolTab;
import java.util.Collection;

/**
 * Ported from upstream {@code betterquesting.api.client.toolbox.IToolRegistry} using
 * {@link ResourceKey} instead of Minecraft's {@code ResourceLocation}.
 */
public interface IToolRegistry {
    void registerToolTab(ResourceKey tabID, IToolTab tab);

    IToolTab getTabByID(ResourceKey tabID);

    Collection<IToolTab> getAllTabs();
}
