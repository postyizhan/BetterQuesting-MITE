package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;

/** Resolves theme IDs through the active resource manager when a screen opens. */
public final class ThemeRegistry {
    public static final String DEFAULT_ID = "default";
    public static final String DIRECTORY = "themes/";
    private static final String DOMAIN = BetterQuestingConstants.RESOURCE_DOMAIN;
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{8}");
    private static final Pattern PATH_SEGMENT = Pattern.compile("[a-z0-9_-][a-z0-9_.-]*");

    @FunctionalInterface
    public interface Resources {
        /** Opens a resource stream for the caller to close. */
        InputStream open(ResourceKey key) throws IOException;
    }

    private final Resources resources;
    private final Consumer<String> warn;

    public ThemeRegistry(Resources resources) {
        this(resources, LogManager.getLogger(ThemeRegistry.class)::warn);
    }

    ThemeRegistry(Resources resources, Consumer<String> warn) {
        this.resources = Objects.requireNonNull(resources, "resources");
        this.warn = Objects.requireNonNull(warn, "warn");
    }

    public static boolean isThemeId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    /** A catalog of readable themes, in display order, from filenames found in the active packs. */
    public Map<String, BQTheme> availableThemes(Collection<String> ids) {
        Map<String, BQTheme> themes = new LinkedHashMap<>();
        BQTheme fallback = resolve(DEFAULT_ID);
        themes.put(DEFAULT_ID, fallback);
        ids.stream().filter(ThemeRegistry::isThemeId).filter(id -> !DEFAULT_ID.equals(id)).distinct().sorted()
            .forEach(id -> {
                try {
                    themes.put(id, fromFields(loadFields(id), fallback));
                } catch (IOException | RuntimeException failure) {
                    warn.accept(("Theme '" + id + "' could not be listed (" + failure.getMessage() + ")")
                        .replaceAll("\\R", " "));
                }
            });
        return Collections.unmodifiableMap(themes);
    }

    /** Blank IDs select the packaged default. A failed lookup emits one warning per resolution. */
    public BQTheme resolve(String id) {
        String requested = id == null || id.isBlank() ? DEFAULT_ID : id;
        try {
            return load(requested);
        } catch (IOException | RuntimeException failure) {
            String problem = "Theme '" + requested + "' could not be loaded (" + failure.getMessage() + ")";
            BQTheme fallback = BQTheme.DEFAULT;
            String fallbackName = "built-in default";
            if (!DEFAULT_ID.equals(requested)) {
                try {
                    fallback = load(DEFAULT_ID);
                    fallbackName = "default";
                } catch (IOException | RuntimeException defaultFailure) {
                    problem += ". Resource default failed (" + defaultFailure.getMessage() + ")";
                }
            }
            warn.accept((problem + ", using " + fallbackName).replaceAll("\\R", " "));
            return fallback;
        }
    }

    private BQTheme load(String id) throws IOException {
        Map<String, String> fields = loadFields(id);
        if (DEFAULT_ID.equals(id)) {
            return fromFields(fields, BQTheme.DEFAULT);
        }
        BQTheme fallback;
        try {
            fallback = load(DEFAULT_ID);
        } catch (IOException | RuntimeException missingDefault) {
            fallback = BQTheme.DEFAULT;
        }
        return fromFields(fields, fallback);
    }

    private Map<String, String> loadFields(String id) throws IOException {
        if (!isThemeId(id)) {
            throw new IllegalArgumentException("invalid theme ID");
        }
        ResourceKey key = new ResourceKey(DOMAIN, DIRECTORY + id + ".json");
        InputStream input = resources.open(key);
        if (input == null) {
            throw new FileNotFoundException(key.toString());
        }
        try (JsonReader json = new JsonReader(new InputStreamReader(
            input, StandardCharsets.UTF_8.newDecoder()))) {
            return readFields(json);
        }
    }

    private static BQTheme fromFields(Map<String, String> fields, BQTheme fallback) {
        int border = dimensionOrDefault(fields, "borderWidth", fallback.borderWidth());
        CanvasNineSliceCommand.Texture panel = fallback.panelTexture();
        if (fields.containsKey("nineSliceTexture")) {
            ResourceKey key = texture(fields.get("nineSliceTexture"));
            panel = key == null ? null : new CanvasNineSliceCommand.Texture(key, border);
        }
        CanvasNineSliceCommand.Texture defaultPanel = panel != null && !panel.equals(fallback.panelTexture())
            ? fallback.panelTexture() : null;
        return new BQTheme(
            colorOrDefault(fields, "panelBackground", fallback.panelBackground()),
            colorOrDefault(fields, "borderColor", fallback.borderColor()),
            colorOrDefault(fields, "titleBackground", fallback.titleBackground()),
            colorOrDefault(fields, "titleText", fallback.titleText()),
            colorOrDefault(fields, "contentBackground", fallback.contentBackground()),
            colorOrDefault(fields, "accentColor", fallback.accentColor()),
            colorOrDefault(fields, "disabledColor", fallback.disabledColor()),
            dimensionOrDefault(fields, "padding", fallback.padding()),
            border,
            dimensionOrDefault(fields, "titleHeight", fallback.titleHeight()),
            dimensionOrDefault(fields, "nodeWidth", fallback.nodeWidth()),
            dimensionOrDefault(fields, "nodeHeight", fallback.nodeHeight()),
            dimensionOrDefault(fields, "columnGap", fallback.columnGap()),
            dimensionOrDefault(fields, "rowGap", fallback.rowGap()),
            colorOrDefault(fields, "controlNormal", fallback.controlNormal()),
            colorOrDefault(fields, "controlHover", fallback.controlHover()),
            colorOrDefault(fields, "controlPressed", fallback.controlPressed()),
            dimensionOrDefault(fields, "slotSize", fallback.slotSize()),
            dimensionOrDefault(fields, "slotGap", fallback.slotGap()),
            colorOrDefault(fields, "selectionColor", fallback.selectionColor()), panel,
            Boolean.parseBoolean(fields.getOrDefault("tileNineSliceCenter", Boolean.toString(fallback.tileNineSliceCenter()))),
            dimensionOrDefault(fields, "titleFontSize", fallback.titleFontSize()), defaultPanel);
    }

    private static Map<String, String> readFields(JsonReader json) throws IOException {
        Map<String, String> fields = new HashMap<>();
        json.beginObject();
        while (json.hasNext()) {
            String name = json.nextName();
            JsonToken expected;
            switch (name) {
                case "padding", "borderWidth", "titleHeight", "titleFontSize", "nodeWidth", "nodeHeight",
                    "columnGap", "rowGap", "slotSize", "slotGap" -> expected = JsonToken.NUMBER;
                case "panelBackground", "borderColor", "titleBackground", "titleText",
                    "contentBackground", "accentColor", "disabledColor", "controlNormal", "controlHover",
                    "controlPressed", "selectionColor", "nineSliceTexture" -> expected = JsonToken.STRING;
                case "tileNineSliceCenter" -> expected = JsonToken.BOOLEAN;
                default -> {
                    json.skipValue();
                    continue;
                }
            }
            if (fields.containsKey(name)) {
                throw new IllegalArgumentException("duplicate field " + name);
            }
            if (name.equals("nineSliceTexture") && json.peek() == JsonToken.NULL) {
                json.nextNull();
                fields.put(name, null);
            } else {
                if (json.peek() != expected) {
                    throw new IllegalArgumentException("invalid type for " + name);
                }
                fields.put(name, expected == JsonToken.BOOLEAN ? Boolean.toString(json.nextBoolean()) : json.nextString());
            }
        }
        json.endObject();
        if (json.peek() != JsonToken.END_DOCUMENT) {
            throw new IllegalArgumentException("trailing theme data");
        }
        return fields;
    }

    private static int color(Map<String, String> fields, String field) {
        String value = fields.get(field);
        if (value == null || !COLOR.matcher(value).matches()) {
            throw new IllegalArgumentException(field + " must be a #AARRGGBB colour");
        }
        return Integer.parseUnsignedInt(value.substring(1), 16);
    }

    private static int colorOrDefault(Map<String, String> fields, String field, int fallback) {
        return fields.containsKey(field) ? color(fields, field) : fallback;
    }

    private static int dimension(Map<String, String> fields, String field) {
        try {
            return Integer.parseInt(fields.get(field));
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
    }

    private static int dimensionOrDefault(Map<String, String> fields, String field, int fallback) {
        return fields.containsKey(field) ? dimension(fields, field) : fallback;
    }

    private static ResourceKey texture(String value) {
        if (value == null) {
            return null;
        }
        int separator = value.indexOf(':');
        String domain = separator < 0 ? DOMAIN : value.substring(0, separator);
        String path = value.substring(separator + 1);
        if (!path.endsWith(".png") || !PATH_SEGMENT.matcher(domain).matches()) {
            throw new IllegalArgumentException("invalid nineSliceTexture resource path");
        }
        for (String segment : path.split("/", -1)) {
            if (!PATH_SEGMENT.matcher(segment).matches()) {
                throw new IllegalArgumentException("invalid nineSliceTexture resource path");
            }
        }
        return new ResourceKey(domain, path);
    }
}
