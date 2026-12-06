package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ThemeRegistryTest {
    private static final ResourceKey DEFAULT = new ResourceKey("betterquesting", "themes/default.json");
    private static final ResourceKey MISSING = new ResourceKey("betterquesting", "themes/missing.json");

    @Test
    void blankIdLoadsThePackagedDefaultWithoutWarning() throws IOException {
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(key -> {
            assertEquals(DEFAULT, key);
            return bytes(packagedDefault());
        }, warnings::add);

        BQTheme theme = registry.resolve(null);
        assertEquals(new ResourceKey("betterquesting", "textures/gui/panel_default.png"), theme.nineSliceTexture());
        assertFalse(theme.tileNineSliceCenter());
        assertEquals(theme, registry.resolve("  "));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void sparseThemeInheritsOnlyMissingFieldsFromTheResourceDefault() throws IOException {
        String defaults = packagedDefault().replace("#FF3C3C3C", "#FF58325C")
            .replace("\"padding\": 6", "\"padding\": 9")
            .replace("\"titleFontSize\": 9", "\"titleFontSize\": 11")
            .replace("\"tileNineSliceCenter\": false", "\"tileNineSliceCenter\": true");
        String sparse = """
            {"titleBackground":"#FF123456", "borderWidth":3, "controlNormal":"#FF414C67"}
            """;
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(key -> bytes(DEFAULT.equals(key) ? defaults : sparse), warnings::add);

        BQTheme theme = registry.resolve("sparse");

        assertEquals(0xFF123456, theme.titleBackground());
        assertEquals(3, theme.borderWidth());
        assertEquals(0xFF414C67, theme.controlNormal());
        assertEquals(0xFF58325C, theme.borderColor());
        assertEquals(9, theme.padding());
        assertEquals(11, theme.titleFontSize());
        assertTrue(theme.tileNineSliceCenter());
        var defaultTexture = new ResourceKey("betterquesting", "textures/gui/panel_default.png");
        assertEquals(defaultTexture, theme.nineSliceTexture());
        assertEquals(new CanvasNineSliceCommand.Texture(defaultTexture, 1), theme.panelTexture());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void declaringTheDefaultTextureUsesTheDeclaredBorderBeforeFallingBack() throws IOException {
        String defaults = packagedDefault();
        String custom = """
            {"nineSliceTexture":"betterquesting:textures/gui/panel_default.png","borderWidth":3}
            """;
        BQTheme theme = new ThemeRegistry(key -> bytes(DEFAULT.equals(key) ? defaults : custom)).resolve("custom");

        var path = new ResourceKey("betterquesting", "textures/gui/panel_default.png");
        assertEquals(new CanvasNineSliceCommand.Texture(path, 3), theme.panelTexture());
        assertEquals(new CanvasNineSliceCommand.Texture(path, 1), theme.defaultPanelTexture());
    }

    @Test
    void explicitNullKeepsTheThemeSolidEvenWhenTheDefaultHasATexture() throws IOException {
        String defaults = packagedDefault();
        ThemeRegistry registry = new ThemeRegistry(
            key -> bytes(DEFAULT.equals(key) ? defaults : "{\"nineSliceTexture\":null}"));

        BQTheme theme = registry.resolve("solid");

        assertNull(theme.nineSliceTexture());
        assertNull(theme.defaultPanelTexture());
        assertEquals(0xFF3C3C3C, theme.borderColor());
    }

    @Test
    void catalogOmitsUnavailableDefinitionsAndKeepsDefaultFirst() throws IOException {
        String defaults = packagedDefault();
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(key -> switch (key.getPath()) {
            case "themes/default.json" -> bytes(defaults);
            case "themes/zeta.json" -> bytes("{\"titleFontSize\":13}");
            case "themes/alpha.json" -> bytes("{\"titleFontSize\":11}");
            case "themes/broken.json" -> bytes("{");
            default -> null;
        }, warnings::add);

        var listed = registry.availableThemes(List.of("zeta", "alpha", "broken", "unknown", "../invalid", "zeta", "default"));

        assertEquals(List.of("default", "alpha", "zeta"), List.copyOf(listed.keySet()));
        assertEquals(11, listed.get("alpha").titleFontSize());
        assertEquals(13, listed.get("zeta").titleFontSize());
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).contains("'broken'"));
        assertTrue(warnings.get(1).contains("'unknown'"));
    }

    @Test
    void readsOptionalQuestLineDimensionsIndividually() throws IOException {
        String custom = packagedDefault()
            .replace("\"nodeWidth\": 24", "\"nodeWidth\": 30")
            .replace("  \"nodeHeight\": 12,\n", "")
            .replace("\"columnGap\": 16", "\"columnGap\": 7")
            .replace("\"rowGap\": 8", "\"rowGap\": 3");
        List<String> warnings = new ArrayList<>();
        BQTheme theme = new ThemeRegistry(key -> bytes(custom), warnings::add).resolve("custom");

        assertEquals(30, theme.nodeWidth());
        assertEquals(12, theme.nodeHeight());
        assertEquals(7, theme.columnGap());
        assertEquals(3, theme.rowGap());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void readsOptionalControlColorsWithIndividualDefaults() throws IOException {
        String custom = packagedDefault()
            .replace("\"controlNormal\": \"#FF404040\"", "\"controlNormal\": \"#FF303846\"")
            .replace("  \"controlHover\": \"#FF536982\",\n", "")
            .replace("\"controlPressed\": \"#FF354D6B\"", "\"controlPressed\": \"#80553211\"");
        List<String> warnings = new ArrayList<>();
        BQTheme theme = new ThemeRegistry(key -> bytes(custom), warnings::add).resolve("custom");

        assertEquals(0xFF303846, theme.controlNormal());
        assertEquals(0xFF536982, theme.controlHover());
        assertEquals(0x80553211, theme.controlPressed());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void readsSlotDimensionsAndLaysOutFullRows() throws IOException {
        String custom = packagedDefault()
            .replace("\"slotSize\": 20", "\"slotSize\": 12")
            .replace("\"slotGap\": 4", "\"slotGap\": 3");
        List<String> warnings = new ArrayList<>();
        BQTheme theme = new ThemeRegistry(key -> bytes(custom), warnings::add).resolve("custom");
        List<ItemSlotView.Entry> entries = List.of(
            new ItemSlotView.Entry("a", null, true), new ItemSlotView.Entry("b", null, true),
            new ItemSlotView.Entry("c", null, false), new ItemSlotView.Entry("d", null, true),
            new ItemSlotView.Entry("e", null, true));

        List<ItemSlotView> slots = ItemSlotView.grid(new CanvasRect(4, 6, 27, 27), theme, entries);

        assertEquals(List.of(
            new ItemSlotView("a", new CanvasRect(4, 6, 12, 12), null, true),
            new ItemSlotView("b", new CanvasRect(19, 6, 12, 12), null, true),
            new ItemSlotView("c", new CanvasRect(4, 21, 12, 12), null, false),
            new ItemSlotView("d", new CanvasRect(19, 21, 12, 12), null, true)
        ), slots);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void oldThemesUseTheDefaultSlotDimensions() throws IOException {
        String custom = solidDefault().replace("  \"slotSize\": 20,\n", "").replace("  \"slotGap\": 4,\n", "");
        List<String> warnings = new ArrayList<>();

        assertEquals(BQTheme.DEFAULT, new ThemeRegistry(key -> bytes(custom), warnings::add).resolve("legacy"));
        assertTrue(warnings.isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"slotSize,20,4", "slotGap,4,-1"})
    void invalidSlotDimensionsUseTheDefaultTheme(String field, int from, int to) throws IOException {
        String valid = solidDefault();
        String invalid = valid.replace("\"" + field + "\": " + from, "\"" + field + "\": " + to);
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(
            key -> bytes(DEFAULT.equals(key) ? valid : invalid), warnings::add);

        assertEquals(BQTheme.DEFAULT, registry.resolve("invalid"));
        assertEquals(1, warnings.size());
    }

    @Test
    void missingThemeLoadsPackDefaultAndWarnsOnce() throws IOException {
        List<ResourceKey> paths = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        String packDefault = packagedDefault().replace("#FF3C3C3C", "#FF58325C");
        ThemeRegistry registry = new ThemeRegistry(key -> {
            paths.add(key);
            return DEFAULT.equals(key) ? bytes(packDefault) : null;
        }, warnings::add);

        BQTheme theme = assertDoesNotThrow(() -> registry.resolve("missing"));

        assertEquals(0xFF58325C, theme.borderColor());
        assertEquals(List.of(MISSING, DEFAULT), paths);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("Theme 'missing'"));
        assertTrue(warnings.get(0).endsWith("using default"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{",
        "[]",
        "{borderWidth:1}",
        "\"borderWidth\": 1.5",
        "\"borderWidth\": 0",
        "\"borderWidth\": \"1\"",
        "\"borderWidth\": 1, \"borderWidth\": 2",
        "\"borderWidth\": 1, \"nodeHeight\": 12",
        "\"borderWidth\": 1, \"controlHover\": \"#FF536982\"",
        "\"borderWidth\": 1, \"nineSliceTexture\": \"../panel.png\"",
        "\"borderWidth\": 1, \"tileNineSliceCenter\": \"true\""
    })
    void malformedThemeFallsBackWithOneWarning(String invalid) throws IOException {
        String valid = solidDefault();
        String document = invalid.startsWith("\"")
            ? valid.replace("\"nineSliceTexture\": null", "\"extra\": null")
                .replace("\"borderWidth\": 1", invalid)
            : invalid;
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(
            key -> bytes(DEFAULT.equals(key) ? valid : document), warnings::add);

        assertEquals(BQTheme.DEFAULT, registry.resolve("broken"));
        assertEquals(1, warnings.size());
    }

    @Test
    void invalidIdIsNeverPassedToTheResourceManager() throws IOException {
        String valid = solidDefault();
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(key -> {
            assertEquals(DEFAULT, key);
            return bytes(valid);
        }, warnings::add);

        assertEquals(BQTheme.DEFAULT, registry.resolve("../bad\nid"));
        assertEquals(1, warnings.size());
        assertEquals(1L, warnings.get(0).lines().count());
    }

    @Test
    void missingDefaultAndUnreadableSelectionUseBuiltInDefaultWithOneWarning() {
        List<String> warnings = new ArrayList<>();
        ThemeRegistry registry = new ThemeRegistry(key -> {
            if (DEFAULT.equals(key)) {
                return null;
            }
            throw new IOException("unreadable resource\nsecond line");
        }, warnings::add);

        assertEquals(BQTheme.DEFAULT, registry.resolve("unreadable"));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).endsWith("using built-in default"));
        assertEquals(1L, warnings.get(0).lines().count());
    }

    @Test
    void damagedDefaultItselfUsesBuiltInDefault() {
        List<String> warnings = new ArrayList<>();
        assertEquals(BQTheme.DEFAULT, new ThemeRegistry(key -> {
            assertEquals(DEFAULT, key);
            return bytes("{");
        }, warnings::add).resolve("default"));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("using built-in default"));
    }

    private static String solidDefault() throws IOException {
        return packagedDefault().replace("\"betterquesting:textures/gui/panel_default.png\"", "null");
    }

    private static String packagedDefault() throws IOException {
        try (InputStream asset = ThemeRegistryTest.class.getResourceAsStream(
            "/assets/betterquesting/themes/default.json")) {
            assertNotNull(asset);
            return new String(asset.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static InputStream bytes(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
}
