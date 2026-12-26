package com.github.postyizhan.betterquesting.api.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Null-safe JSON property helpers strictly constrained to the Gson 2.2.2 API surface
 * (only {@code has}, {@code get}, {@code entrySet}, {@code JsonArray.size/get}, and instance
 * {@code JsonParser#parse}).
 */
public final class GuiJsonHelper {
    private GuiJsonHelper() {
    }

    public static JsonArray getArray(JsonObject json, String id) {
        if (json != null && json.has(id)) {
            JsonElement element = json.get(id);
            if (element != null && element.isJsonArray()) {
                return element.getAsJsonArray();
            }
        }
        return new JsonArray();
    }

    public static JsonObject getObject(JsonObject json, String id) {
        if (json != null && json.has(id)) {
            JsonElement element = json.get(id);
            if (element != null && element.isJsonObject()) {
                return element.getAsJsonObject();
            }
        }
        return new JsonObject();
    }

    public static String getString(JsonObject json, String id, String def) {
        if (json != null && json.has(id)) {
            JsonElement element = json.get(id);
            if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                return element.getAsString();
            }
        }
        return def;
    }

    public static Number getNumber(JsonObject json, String id, Number def) {
        if (json != null && json.has(id)) {
            JsonElement element = json.get(id);
            if (element != null && element.isJsonPrimitive()) {
                try {
                    Number value = element.getAsNumber();
                    // Eagerly parse Gson 2.2.2 LazilyParsedNumber so invalid strings fall back here.
                    if (!Double.isNaN(value.doubleValue())) {
                        return value;
                    }
                } catch (Exception ignored) {
                    return def;
                }
            }
        }
        return def;
    }

    public static boolean getBoolean(JsonObject json, String id, boolean def) {
        if (json != null && json.has(id)) {
            JsonElement element = json.get(id);
            if (element != null && element.isJsonPrimitive()) {
                try {
                    return element.getAsBoolean();
                } catch (Exception ignored) {
                    return def;
                }
            }
        }
        return def;
    }
}
