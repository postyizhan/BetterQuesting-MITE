package com.github.postyizhan.betterquesting.client.themes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors.FactoryColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors.FactoryColorSequence;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors.FactoryColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.lines.FactoryDirectionalLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.lines.FactorySimpleLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactoryColorTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactoryLayeredTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactorySimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactorySlicedTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactorySlideShowTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ColorTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlicedTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IGuiTheme;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class UpstreamThemeRegistryTest {
    private static final Path ASSETS_ROOT = Path.of("src/main/resources/assets");
    private static final Path BQ_THEMES_JSON = ASSETS_ROOT.resolve("betterquesting/bq_themes.json");

    @Test
    void loadsAllEightUpstreamThemesAndResolvesEveryPresetAndAsset() throws IOException {
        String json = Files.readString(BQ_THEMES_JSON, StandardCharsets.UTF_8);
        ThemeRegistry registry = new ThemeRegistry();
        AtomicReference<ResourceKey> saved = new AtomicReference<>();
        registry.setThemePersistence(saved::get, saved::set);

        int count = registry.loadThemesFromJson(json, "betterquesting");
        assertEquals(8, count);

        Set<String> expectedIds = Set.of(
            "betterquesting:light",
            "betterquesting:dark",
            "betterquesting:overworld",
            "betterquesting:nether",
            "betterquesting:stronghold",
            "betterquesting:ender",
            "betterquesting:vanilla",
            "betterquesting:new_test");
        List<IGuiTheme> all = registry.getAllThemes();
        assertEquals(8, all.size());
        for (String id : expectedIds) {
            assertNotNull(registry.getTheme(ResourceKey.parse(id)), "Missing theme: " + id);
        }

        // Duplicate identical JSON payload must be deduplicated by SHA-256.
        assertEquals(0, registry.loadThemesFromJson(json, "betterquesting"));

        // Verify parent inheritance for dark/light child themes.
        ResourceTheme dark = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:dark"));
        ResourceTheme overworld = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:overworld"));
        ResourceTheme nether = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:nether"));
        ResourceTheme stronghold = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:stronghold"));
        ResourceTheme ender = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:ender"));
        ResourceTheme light = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:light"));
        ResourceTheme vanilla = (ResourceTheme) registry.getTheme(ResourceKey.parse("betterquesting:vanilla"));
        assertNull(dark.getParentID());
        assertNull(light.getParentID());
        assertEquals(dark.getID(), overworld.getParentID());
        assertEquals(dark.getID(), nether.getParentID());
        assertEquals(dark.getID(), stronghold.getParentID());
        assertEquals(dark.getID(), ender.getParentID());
        assertEquals(light.getID(), vanilla.getParentID());
        assertEquals(dark.getColor(PresetColor.TEXT_HEADER.getKey()).getRGB(),
            overworld.getColor(PresetColor.TEXT_HEADER.getKey()).getRGB());

        // Verify every preset resolves and every referenced PNG exists on disk.
        for (String id : expectedIds) {
            ResourceKey key = ResourceKey.parse(id);
            registry.setTheme(key);
            assertEquals(key, saved.get());

            for (PresetTexture preset : PresetTexture.values()) {
                IGuiTexture tex = registry.getTexture(preset.getKey());
                assertNotNull(tex, "Null texture for " + preset + " in " + id);
                assertAssetExists(tex.getTexture(), id + "/" + preset);
            }
            for (PresetIcon preset : PresetIcon.values()) {
                IGuiTexture tex = registry.getTexture(preset.getKey());
                assertNotNull(tex, "Null icon for " + preset + " in " + id);
                assertAssetExists(tex.getTexture(), id + "/" + preset);
            }
            for (PresetColor preset : PresetColor.values()) {
                IGuiColor color = registry.getColor(preset.getKey());
                assertNotNull(color, "Null color for " + preset + " in " + id);
            }
            for (PresetLine preset : PresetLine.values()) {
                assertNotNull(registry.getLine(preset.getKey()), "Null line for " + preset + " in " + id);
            }
        }
    }

    @Test
    void circularParentChainTerminatesSafely() {
        ThemeRegistry registry = new ThemeRegistry();
        ResourceKey idA = ResourceKey.parse("test:a");
        ResourceKey idB = ResourceKey.parse("test:b");
        ResourceKey idC = ResourceKey.parse("test:c");
        // Cycle: A -> B -> C -> B (does not return to A; upstream check missed this).
        ResourceTheme a = new ResourceTheme(registry, idB, idA, "A");
        ResourceTheme b = new ResourceTheme(registry, idC, idB, "B");
        ResourceTheme c = new ResourceTheme(registry, idB, idC, "C");
        registry.registerTheme(a);
        registry.registerTheme(b);
        registry.registerTheme(c);

        assertNull(a.getTexture(PresetTexture.PANEL_MAIN.getKey()));
        assertNull(b.getColor(PresetColor.TEXT_MAIN.getKey()));
        assertNull(c.getLine(PresetLine.GUI_DIVIDER.getKey()));
    }

    @Test
    void allTenFactoriesWorkWithGson222AndFixesApplied() {
        JsonParser parser = new JsonParser();

        // FactorySlicedTexture: padding array shorter/different from bounds + out-of-range sliceMode + invalid number.
        SlicedTexture sliced = FactorySlicedTexture.INSTANCE.loadFromData(parser.parse(
            "{\"atlas\":\"betterquesting:textures/gui/simple_frames.png\",\"sliceMode\":\"invalid\","
                + "\"bounds\":[0,0,12,12],\"padding\":[2,3]}").getAsJsonObject());
        assertEquals(SlicedTexture.SliceMode.STRETCH, sliced.getSliceMode());
        assertEquals(2, sliced.getBorder().getLeft());
        assertEquals(3, sliced.getBorder().getTop());
        assertEquals(16, sliced.getBorder().getRight());
        assertEquals(16, sliced.getBorder().getBottom());

        SlicedTexture clamped = FactorySlicedTexture.INSTANCE.loadFromData(parser.parse(
            "{\"atlas\":\"betterquesting:textures/gui/simple_frames.png\",\"sliceMode\":99,"
                + "\"bounds\":[0,0,12,12],\"padding\":[2,3]}").getAsJsonObject());
        assertEquals(SlicedTexture.SliceMode.SLICED_STRETCH, clamped.getSliceMode());

        assertNotNull(FactorySimpleTexture.INSTANCE.loadFromData(parser.parse(
            "{\"atlas\":\"betterquesting:textures/gui/editor_icons.png\",\"bounds\":[0,0,16,16],\"stretch\":true}")
            .getAsJsonObject()));
        assertNotNull(FactoryLayeredTexture.INSTANCE.loadFromData(parser.parse(
            "{\"layers\":[{\"textureType\":\"betterquesting:texture_simple\",\"bounds\":[0,0,16,16]}]}")
            .getAsJsonObject()));
        assertNotNull(FactorySlideShowTexture.INSTANCE.loadFromData(parser.parse(
            "{\"interval\":1.5,\"slides\":[{\"textureType\":\"betterquesting:texture_simple\",\"bounds\":[0,0,16,16]}]}")
            .getAsJsonObject()));
        ColorTexture colorTex = FactoryColorTexture.INSTANCE.loadFromData(parser.parse(
            "{\"padding\":[1,2,3,4],\"color\":{\"colorType\":\"betterquesting:color_static\",\"color\":\"FF112233\"}}")
            .getAsJsonObject());
        assertEquals(0xFF112233, colorTex.getBaseColor().getRGB());
        assertEquals(4, colorTex.getPadding().getBottom());

        GuiColorStatic staticCol = FactoryColorStatic.INSTANCE.loadFromData(parser.parse(
            "{\"color\":\"80AABBCC\"}").getAsJsonObject());
        assertEquals(0x80AABBCC, staticCol.getRGB());
        assertNotNull(FactoryColorPulse.INSTANCE.loadFromData(parser.parse(
            "{\"period\":2.0,\"phase\":0.5,"
                + "\"color1\":{\"colorType\":\"betterquesting:color_static\",\"color\":\"FF000000\"},"
                + "\"color2\":{\"colorType\":\"betterquesting:color_static\",\"color\":\"FFFFFFFF\"}}")
            .getAsJsonObject()));
        assertNotNull(FactoryColorSequence.INSTANCE.loadFromData(parser.parse(
            "{\"interval\":1.0,\"colors\":[{\"colorType\":\"betterquesting:color_static\",\"color\":\"FFFF0000\"}]}")
            .getAsJsonObject()));
        assertNotNull(FactorySimpleLine.INSTANCE.loadFromData(parser.parse(
            "{\"stippleScale\":2,\"stippleMask\":\"1010101010101010\"}").getAsJsonObject()));
        assertNotNull(FactoryDirectionalLine.INSTANCE.loadFromData(parser.parse(
            "{\"arrowWidth\":0.6,\"arrowSize\":0.8,\"arrowOpacity\":0.3,\"widthScale\":1.2}").getAsJsonObject()));
    }

    private static void assertAssetExists(ResourceKey key, String context) {
        assertNotNull(key, "Null texture ResourceKey for " + context);
        Path asset = ASSETS_ROOT.resolve(key.getDomain()).resolve(key.getPath());
        assertTrue(Files.isRegularFile(asset), "Missing asset " + asset + " referenced by " + context);
    }
}
