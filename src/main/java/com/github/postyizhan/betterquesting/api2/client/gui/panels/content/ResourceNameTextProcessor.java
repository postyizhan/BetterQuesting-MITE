package com.github.postyizhan.betterquesting.api2.client.gui.panels.content;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.Item;
import net.minecraft.ItemStack;

/**
 * Replaces {@code [item]modid:name[/item]} and {@code [item meta=3]modid:name[/item]} tags in
 * quest text with the item's display name. {@code [fluid]...[/fluid]} remains an opaque fallback
 * returning the raw identifier because fluid semantics are intentionally deferred on MITE.
 */
public class ResourceNameTextProcessor {
    public static final ResourceKey ID = new ResourceKey(BetterQuestingConstants.MOD_ID, "resource_names");

    private static final Pattern RESOURCE_TAG = Pattern
        .compile("\\[(item|fluid)(?: meta=(\\d+))?] *([^\\[\\] ]+) *\\[/(item|fluid)]");
    private static final String ITEM = "item";

    private ResourceNameTextProcessor() {
    }

    public static void register() {
        PanelTextBox.registerTextProcessor(ID, ResourceNameTextProcessor::process);
    }

    public static String process(String text) {
        if (text == null || text.indexOf('[') < 0) return text;

        Matcher matcher = RESOURCE_TAG.matcher(text);
        StringBuffer out = new StringBuffer(text.length());
        while (matcher.find()) {
            String tag = matcher.group(1);
            if (!tag.equals(matcher.group(4))) continue;

            String id = matcher.group(3);
            String meta = matcher.group(2);
            String name = ITEM.equals(tag) ? resolveItem(id, meta) : resolveFluid(id, meta);
            matcher.appendReplacement(out, Matcher.quoteReplacement(name));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String resolveItem(String id, String meta) {
        if (id.indexOf(':') < 0) {
            BetterQuestingMod.LOGGER.warn("Malformed item name tag in quest text: {}", id);
            return id;
        }

        Item item = MiteItemLookup.findTaskItem(id);
        if (item == null) {
            BetterQuestingMod.LOGGER.warn("Unknown item in quest text: {}", id);
            return id;
        }

        try {
            int parsedMeta = meta == null ? 0 : Integer.parseInt(meta);
            return new ItemStack(item, 1, parsedMeta).getDisplayName();
        } catch (Exception e) {
            BetterQuestingMod.LOGGER.warn("Unable to get the display name of {} in quest text", id, e);
            return id;
        }
    }

    private static String resolveFluid(String id, String meta) {
        if (meta != null) {
            BetterQuestingMod.LOGGER.warn("Fluid name tag in quest text has a meta value, ignoring it: {}", id);
        }
        BetterQuestingMod.LOGGER.warn("Fluid semantics are deferred on MITE; keeping raw id in quest text: {}", id);
        return id;
    }
}
