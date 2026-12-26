package com.github.postyizhan.betterquesting.api2.client.gui.context;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** Dispatches interactive quest UI tooltip extension points to registered providers. */
public class QuestTooltipRegistry {
    private static final CopyOnWriteArrayList<IQuestTooltipProvider> providers = new CopyOnWriteArrayList<>();

    private QuestTooltipRegistry() {
    }

    public static void register(IQuestTooltipProvider provider) {
        providers.addIfAbsent(Objects.requireNonNull(provider, "provider"));
    }

    public static boolean unregister(IQuestTooltipProvider provider) {
        return providers.remove(Objects.requireNonNull(provider, "provider"));
    }

    public static void appendTooltip(Object target, List<String> tooltip) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(tooltip, "tooltip");
        for (IQuestTooltipProvider provider : providers) {
            provider.appendTooltip(target, tooltip);
        }
    }
}
