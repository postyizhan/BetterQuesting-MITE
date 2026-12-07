package com.github.postyizhan.betterquesting.compat.questbook;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocuments;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import huix.glacier.api.registry.sync.compat.SimpleRegistryCompat;
import huix.glacier.util.Identifier;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.Item;

record QuestBookRecipeConfig(boolean ordered, List<Item> ingredients) {
    static final String FILE_NAME = "betterquesting-recipes.json";
    private static final int MAX_SLOTS = 9;
    private static final QuestBookRecipeConfig DEFAULT = new QuestBookRecipeConfig(false, List.of(Item.book, Item.paper));
    private static final QuestBookRecipeConfig DISABLED = new QuestBookRecipeConfig(false, List.of());

    static QuestBookRecipeConfig load(Path file, SimpleRegistryCompat<?, Item> items) {
        try {
            String contents = Files.readString(file, StandardCharsets.UTF_8);
            // The shared document reader accepts legacy JSON extensions. Require a complete JSON object here.
            try (var json = new JsonReader(new StringReader(contents))) {
                var fields = new HashSet<String>();
                json.beginObject();
                while (json.hasNext()) {
                    String field = json.nextName();
                    if (!fields.add(field)) throw new IOException("duplicate field " + field);
                    json.skipValue();
                }
                json.endObject();
                if (json.peek() != JsonToken.END_DOCUMENT) throw new IOException("unexpected trailing data");
            }
            JsonObject config = JsonDocuments.parseBoundedObject(contents, 16);
            return switch (requiredString(config.get("questBookRecipe"), "questBookRecipe")) {
                case "enabled" -> DEFAULT;
                case "disabled" -> DISABLED;
                case "custom" -> readCustom(config, items);
                default -> throw new IllegalArgumentException("questBookRecipe must be enabled, disabled or custom");
            };
        } catch (NoSuchFileException missing) {
            return DEFAULT;
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException invalid) {
            BetterQuestingMod.LOGGER.warn("Could not use quest book recipe config {} ({}), using the default recipe",
                file, invalid.getMessage());
            return DEFAULT;
        }
    }

    private static QuestBookRecipeConfig readCustom(JsonObject config, SimpleRegistryCompat<?, Item> items) {
        JsonElement ordered = config.get("ordered");
        if (ordered != null && (!ordered.isJsonPrimitive() || !ordered.getAsJsonPrimitive().isBoolean())) {
            throw new IllegalArgumentException("ordered must be a boolean");
        }
        JsonElement ingredients = config.get("ingredients");
        if (ingredients == null || !ingredients.isJsonArray() || ingredients.getAsJsonArray().size() == 0) {
            throw new IllegalArgumentException("ingredients must be a nonempty array");
        }
        var slots = new ArrayList<Item>();
        for (JsonElement entry : ingredients.getAsJsonArray()) {
            if (!entry.isJsonObject()) throw new IllegalArgumentException("each ingredient must be an object");
            JsonObject ingredient = entry.getAsJsonObject();
            int count = readCount(ingredient.get("count"));
            if (count > MAX_SLOTS - slots.size()) {
                throw new IllegalArgumentException("ingredients must fit in the nine crafting slots");
            }
            String id = requiredString(ingredient.get("id"), "ingredient id");
            Item item = findItem(id, items);
            if (item == null) throw new IllegalArgumentException("unknown ingredient item ID: " + id);
            for (int i = 0; i < count; i++) slots.add(item);
        }
        return new QuestBookRecipeConfig(ordered != null && ordered.getAsBoolean(), List.copyOf(slots));
    }

    private static int readCount(JsonElement value) {
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                int count = Integer.parseInt(value.getAsString());
                if (count > 0 && count <= MAX_SLOTS) return count;
            } catch (NumberFormatException invalid) {
                // Reject fractional and out-of-range values.
            }
        }
        throw new IllegalArgumentException("ingredient count must be an integer from 1 to " + MAX_SLOTS);
    }

    private static String requiredString(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
            || value.getAsString().isBlank()) {
            throw new IllegalArgumentException(field + " must be a nonempty string");
        }
        return value.getAsString();
    }

    private static Item findItem(String id, SimpleRegistryCompat<?, Item> items) {
        int separator = id.indexOf(':');
        if (separator > 0 && separator == id.lastIndexOf(':') && separator < id.length() - 1) {
            var key = new Identifier(id.substring(0, separator), id.substring(separator + 1));
            Item item = items.getValue(items.toKeyType(key));
            if (item != null) return item;
        }
        return MiteItemLookup.findLegacyItem(id);
    }
}
