package com.github.postyizhan.betterquesting.platform.fml;

import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.Item;

/** Shared registry and legacy ID lookup for tasks, previews and rewards. */
public final class MiteItemLookup {
    private static final Pattern CAMEL_CASE = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Map<String, String> LEGACY_ALIASES = Map.of(
        "iron_ingot", "ingot_iron",
        "gold_ingot", "ingot_gold",
        "golden_apple", "apple_gold",
        "gunpowder", "sulphur",
        "planks", "wood");

    private MiteItemLookup() {}

    public static Item findTaskItem(String id) {
        if (id == null || id.isEmpty()) return null;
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
        String alias = LEGACY_ALIASES.get(path);
        Item found = findByLegacyPath(path);
        return found != null || alias == null ? found : findByLegacyPath(alias);
    }

    private static Item findByLegacyPath(String path) {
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
