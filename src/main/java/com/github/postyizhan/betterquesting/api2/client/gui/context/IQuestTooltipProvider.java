package com.github.postyizhan.betterquesting.api2.client.gui.context;

import java.util.List;

/** Appends client-side tooltip lines for an interactive quest UI target. */
public interface IQuestTooltipProvider {
    void appendTooltip(Object target, List<String> tooltip);
}
