package com.github.postyizhan.betterquesting.platform.fml;

import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.Item;

/** Shared registry and legacy ID lookup for tasks, previews and rewards. */
public final class MiteItemLookup {
    private static final Pattern CAMEL_CASE = Pattern.compile("([a-z0-9])([A-Z])");

    private MiteItemLookup() {}

    public static Item findTaskItem(String id) {
        if (id.isEmpty()) return null;
        if (id.indexOf(':') < 0) return findNumberedItem(id);
        if (id.startsWith("mite:")) return findLegacyItem(id);
        var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
        Item item = registry.getValue(registry.toKeyType(new Identifier(id)));
        return item != null ? item : findLegacyItem(id);
    }

    public static Item findLegacyItem(String itemId) {
        if (itemId == null) return null;
        if (!itemId.isEmpty() && itemId.chars().allMatch(Character::isDigit)) return findNumberedItem(itemId);
        if (itemId.startsWith("mite:")) return findNumberedItem(itemId.substring("mite:".length()));
        if (!itemId.startsWith("minecraft:")) return null;
        String path = itemId.substring("minecraft:".length());
        Item found = null;
        for (Item item : Item.itemsList) {
            if (item == null) continue;
            if (path.equals(legacyPath(item.getUnlocalizedName()))) {
                if (found != null) return null;
                found = item;
            }
        }
        return found;
    }

    static String legacyPath(String name) {
        if (name == null || !(name.startsWith("item.") || name.startsWith("tile."))) return null;
        return CAMEL_CASE.matcher(name.substring(5)).replaceAll("$1_$2").toLowerCase(Locale.ROOT);
    }

    private static Item findNumberedItem(String value) {
        try {
            int id = Integer.parseInt(value);
            return id >= 0 && id < Item.itemsList.length ? Item.itemsList[id] : null;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }
}
