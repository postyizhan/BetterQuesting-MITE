package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasNineSliceCommand;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.client.gui.QuestEditAccess;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.minecraft.FallbackResourceManager;
import net.minecraft.GuiScreen;
import net.minecraft.MetadataSection;
import net.minecraft.MetadataSerializer;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePack;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class QuestListPanelRasterTest {
    private static final int WIDTH = 112;
    private static final int HEIGHT = 96;
    private static final LoginQuestSnapshot EMPTY = new LoginQuestSnapshot(List.of());
    private static final String ASSETS = "assets/betterquesting/";
    private static final ResourceKey DEFAULT_PANEL = new ResourceKey("betterquesting", "textures/gui/panel_default.png");
    private static final ResourceKey DARK_PANEL = new ResourceKey("betterquesting", "textures/gui/panel_dark_blue.png");
    private static final ResourceKey FIXTURE_PANEL = new ResourceKey("betterquesting", "textures/gui/panel-test.png");
    private static final ResourceKey BOOK_ICON = new ResourceKey("betterquesting", "textures/items/quest_book.png");
    private static final ResourceKey CUSTOM_ICON = new ResourceKey("betterquesting", "textures/gui/chapter_test.png");

    @TempDir
    Path temp;

    @Test
    void defaultThemePaintsCornersHeaderAndContentAtExpectedPixels() throws Exception {
        SoftwareCanvasDrawTarget raster = render(null, EMPTY);

        assertPixel(raster, 12, 12, 0xFF515151);
        assertPixel(raster, 99, 12, 0xFF484848);
        assertPixel(raster, 12, 83, 0xFF424242);
        assertPixel(raster, 99, 83, 0xFF3B3B3B);
        assertPixel(raster, 42, 13, 0xFF161616);
        assertPixel(raster, 42, 48, 0xFF161616);
        assertPixel(raster, 11, 12, 0);
        assertPixel(raster, 100, 83, 0);
        assertRun(raster, 42, 19, 16, 0xFF282828, 0xFF161616);
        assertPixel(raster, 25, 22, 0xFFFFFFFF); // Title ink.

        assertPixel(raster, 19, 41, 0xFF779AC5);
        assertPixel(raster, 45, 41, 0xFF404040);
        assertPixel(raster, 72, 41, 0xFF404040);
        assertPixel(raster, 30, 41, 0xFFFFFFFF); // Last pixel of the six-code-point English tab label.
        assertPixel(raster, 31, 41, 0xFF779AC5);
        assertPixel(raster, 39, 41, 0xFF161616);
        assertPixel(raster, 66, 41, 0xFF161616);
        assertPixel(raster, 19, 51, 0xFF161616);

        assertPixel(raster, 19, 57, 0xFF282828);
        assertPixel(raster, 92, 76, 0xFF1A1A1A);
        assertPixel(raster, 18, 57, 0xFF161616);
        assertPixel(raster, 19, 56, 0xFF161616);
        assertPixel(raster, 93, 76, 0xFF161616);
        assertPixel(raster, 92, 77, 0xFF161616);
        assertPixel(raster, 25, 69, 0xFFFFFFFF); // Empty-list ink below the search field.
        assertEquals(List.of(DEFAULT_PANEL), raster.attemptedTextures());
    }

    @Test
    void darkBlueAndDefaultDecodeTheirOwnCornersTitleBarsAndFontSizes() throws Exception {
        SoftwareCanvasDrawTarget defaults = render("default", EMPTY);
        SoftwareCanvasDrawTarget dark = render("dark_blue", EMPTY);

        assertPixel(defaults, 12, 12, 0xFF515151);
        assertPixel(defaults, 99, 12, 0xFF484848);
        assertPixel(defaults, 12, 83, 0xFF424242);
        assertPixel(defaults, 99, 83, 0xFF3B3B3B);
        assertPixel(dark, 12, 12, 0xFF62C4F4);
        assertPixel(dark, 99, 12, 0xFF59B8ED);
        assertPixel(dark, 12, 83, 0xFF337DC4);
        assertPixel(dark, 99, 83, 0xFF2B66AB);
        assertPixel(defaults, 55, 25, 0xFF282828);
        assertPixel(dark, 55, 25, 0xFF153E67);
        assertPixel(defaults, 25, 22, 0xFFFFFFFF);
        assertPixel(defaults, 25, 23, 0xFF282828);
        assertPixel(dark, 27, 24, 0xFFE6F5FF);
        assertPixel(dark, 27, 25, 0xFFE6F5FF);
        assertPixel(dark, 27, 26, 0xFF153E67);
        assertEquals(List.of(DEFAULT_PANEL), defaults.attemptedTextures());
        assertEquals(List.of(DARK_PANEL), dark.attemptedTextures());
    }

    @Test
    void pickerPreviewsCancelsAndAppliesAcrossBookAndClientReopens() throws Exception {
        int width = 320;
        int height = 240;
        Path config = temp.resolve("config").resolve(QuestThemePreferences.FILE_NAME);
        Path zipped = createThemePack(Map.of());
        try (ZipFile pack = new ZipFile(zipped.toFile())) {
            FallbackResourceManager resources = resources(pack);
            var raster = new SoftwareCanvasDrawTarget(width, height, resources);
            var opened = new AtomicReference<GuiScreen>();
            var defaults = new QuestThemePreferences(config);
            var book = themedBook(zipped, resources, raster, opened, defaults, width, height, "zh_CN");
            String lines = QuestListPanelLayout.QUEST_LINES_TAB;

            assertTrue(book.open(lines));
            var view = drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF515151);
            clickLabel(view, raster, "外观");
            view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "深蓝");
            view = drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF62C4F4);
            assertPixel(raster, 120, 42, 0xFF153E67);
            assertFalse(Files.exists(config));

            clickLabel(view, raster, "取消");
            view = drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF515151);
            assertFalse(Files.exists(config));
            clickLabel(view, raster, "外观");
            view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "深蓝");
            view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "应用");
            drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF62C4F4);

            assertTrue(book.open(QuestListPanelLayout.QUESTS_TAB));
            drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF62C4F4);
            var restarted = themedBook(zipped, resources, raster, opened, new QuestThemePreferences(config),
                width, height, "zh_CN");
            assertTrue(restarted.open(lines));
            drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF62C4F4);
            assertEquals("{\"theme\":\"dark_blue\"}\n", Files.readString(config));
        }
    }

    @Test
    void pickerKeepsThePreviewAndReportsAnApplyFailure() throws Exception {
        int width = 320;
        int height = 240;
        Path config = temp.resolve(QuestThemePreferences.FILE_NAME);
        var preferences = new QuestThemePreferences(config);
        Files.createDirectory(config);
        Files.writeString(config.resolve("existing"), "keep");
        Path zipped = createThemePack(Map.of());
        try (ZipFile pack = new ZipFile(zipped.toFile())) {
            FallbackResourceManager resources = resources(pack);
            var raster = new SoftwareCanvasDrawTarget(width, height, resources);
            var opened = new AtomicReference<GuiScreen>();
            var book = themedBook(zipped, resources, raster, opened, preferences, width, height, "en_US");

            assertTrue(book.open(QuestListPanelLayout.BOOKMARKS_TAB));
            var view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "Appearance");
            view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "Dark Blue");
            view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "Apply");
            view = drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF62C4F4);
            assertTrue(raster.textCommands().stream().anyMatch(text -> text.text().equals("Could not save the theme.")));
            assertEquals("keep", Files.readString(config.resolve("existing")));
            assertEquals("default", preferences.selectedTheme(Set.of("default", "dark_blue")));
            clickLabel(view, raster, "Cancel");
            drawOpened(opened, raster, width, height);
            assertPixel(raster, 30, 30, 0xFF515151);
        }
    }

    @Test
    void pickerListsDiscoveredThemeIdsAcrossPages() throws Exception {
        int width = 240;
        int height = 160;
        Path zipped = createThemePack(Map.of("themes/extra.json", "{\"titleBackground\":\"#FF005500\"}"
            .getBytes(StandardCharsets.UTF_8), "themes/amber.json", "{}".getBytes(StandardCharsets.UTF_8)));
        try (ZipFile pack = new ZipFile(zipped.toFile())) {
            FallbackResourceManager resources = resources(pack);
            var raster = new SoftwareCanvasDrawTarget(width, height, resources);
            var opened = new AtomicReference<GuiScreen>();
            var book = themedBook(zipped, resources, raster, opened, new QuestThemePreferences(temp.resolve("config.json")),
                width, height, "en_US");

            assertTrue(book.open(QuestListPanelLayout.BOOKMARKS_TAB));
            var view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "Appearance");
            view = drawOpened(opened, raster, width, height);
            assertFalse(raster.textCommands().stream().anyMatch(text -> text.text().equals("extra")));
            clickLabel(view, raster, "Next");
            view = drawOpened(opened, raster, width, height);
            clickLabel(view, raster, "extra");
            drawOpened(opened, raster, width, height);
            assertPixel(raster, 120, 32, 0xFF005500);
        }
    }

    @Test
    void discoveryFindsThemeFilesInExplodedAndZipPacks() throws Exception {
        Path exploded = temp.resolve("exploded");
        Path directory = Files.createDirectories(exploded.resolve(ASSETS).resolve("themes"));
        Files.writeString(directory.resolve("amber.json"), "{}");
        Files.writeString(directory.resolve("dark_blue.json"), "{}");
        Files.writeString(directory.resolve("BAD.json"), "{}");
        Files.writeString(directory.resolve("note.txt"), "{}");
        Files.createDirectory(directory.resolve("empty.json"));
        Path zipped = createThemePack(Map.of("themes/stacked.json", "{}".getBytes(StandardCharsets.UTF_8),
            "themes/sub/ignored.json", "{}".getBytes(StandardCharsets.UTF_8)));

        assertEquals(List.of("amber", "dark_blue", "default", "fixture", "stacked", "tiled"),
            MiteCanvasResources.scanThemes(List.of(exploded, zipped)));
    }

    @Test
    void customThemePaintsThickerBorderAndReflowsContent() throws Exception {
        SoftwareCanvasDrawTarget raster = render("fixture", EMPTY);

        assertPixel(raster, 12, 12, 0xFF515151);
        assertPixel(raster, 42, 14, 0xFF494949);
        assertPixel(raster, 42, 15, 0xFF161616);
        assertPixel(raster, 14, 55, 0xFF464646);
        assertPixel(raster, 97, 55, 0xFF3D3D3D);
        assertPixel(raster, 42, 81, 0xFF3C3C3C);
        assertRun(raster, 42, 18, 24, 0xFF293F61, 0xFF161616);
        assertPixel(raster, 21, 25, 0xFFFFF0E5);

        assertPixel(raster, 18, 58, 0xFF293F61);
        assertPixel(raster, 93, 77, 0xFF283041);
        assertPixel(raster, 18, 57, 0xFF161616);
        assertPixel(raster, 17, 58, 0xFF161616);
        assertPixel(raster, 93, 78, 0xFF161616);
        assertPixel(raster, 94, 77, 0xFF161616);
        assertPixel(raster, 21, 70, 0xFFFFF0E5);
        assertNotEquals(render(null, EMPTY).pixel(42, 20), raster.pixel(42, 20));
        assertEquals(List.of(FIXTURE_PANEL, DEFAULT_PANEL), raster.attemptedTextures());
    }

    @Test
    void tabLabelUsesTheChineseLanguageAsset() throws Exception {
        SoftwareCanvasDrawTarget raster = render(null, EMPTY, WIDTH, HEIGHT, "zh_CN");

        assertPixel(raster, 25, 41, 0xFFFFFFFF);
        assertPixel(raster, 26, 41, 0xFFFFFFFF);
        assertPixel(raster, 27, 41, 0xFF779AC5);
    }

    @Test
    void missingThemeInTheZipUsesThePackagedDefault() throws Exception {
        SoftwareCanvasDrawTarget raster = render("unlisted", EMPTY);

        assertPixel(raster, 12, 12, 0xFF515151);
        assertEquals(List.of(DEFAULT_PANEL), raster.attemptedTextures());
        assertPixel(raster, 42, 19, 0xFF282828);
        assertPixel(raster, 42, 57, 0xFF282828);
    }

    @Test
    void smallPanelRetainsItsFrameWhenThereIsNoRoomForContent() throws Exception {
        SoftwareCanvasDrawTarget raster = render(null, EMPTY, 14, 14);

        assertPixel(raster, 6, 6, 0xFF515151);
        assertPixel(raster, 7, 7, 0xFF3B3B3B);
        assertPixel(raster, 5, 6, 0);
        assertPixel(raster, 8, 7, 0);
    }

    @Test
    void listInkIsClippedToTheContentViewport() throws Exception {
        LoginQuestSnapshot.Quest quest = new LoginQuestSnapshot.Quest(
            new UUID(0, 1), "N".repeat(96), "D".repeat(96), EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
        SoftwareCanvasDrawTarget raster = render(null, new LoginQuestSnapshot(List.of(quest)));

        assertPixel(raster, 92, 68, 0xFFFFFFFF);
        assertPixel(raster, 93, 68, 0xFF161616);
        assertPixel(raster, 33, 83, 0xFF3C3C3C);
    }

    @Test
    void clippedFallbackDoesNotMoveTheBorderToTheClipEdge() {
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(16, 16);
        CanvasModel model = CanvasModel.builder().add(new CanvasNineSliceCommand(
            new CanvasRect(4, 4, 10, 10), null, 2, 0x802468AC)).build();

        new CanvasRenderAdapter(raster).draw(model, new CanvasRect(7, 3, 7, 10));

        assertPixel(raster, 6, 5, 0);
        assertPixel(raster, 7, 5, 0x802468AC);
        assertPixel(raster, 7, 6, 0);
        assertPixel(raster, 12, 6, 0x802468AC);
        assertPixel(raster, 13, 5, 0x802468AC); // Corner receives one translucent fill.
        assertPixel(raster, 12, 12, 0x802468AC);
        assertPixel(raster, 12, 13, 0);
    }

    @Test
    void sliceCutsPreserveCornerWidthAcrossDifferentTextureAndPanelSizes() {
        assertArrayEquals(new int[] {12, 15, 97, 100},
            CanvasNineSliceCommand.destinationCuts(12, 88, 3));
        assertArrayEquals(new int[] {12, 14, 14, 15},
            CanvasNineSliceCommand.destinationCuts(12, 3, 3));
        var slices = CanvasDrawGeometry.nineSlices(new CanvasRect(12, 12, 3, 3), 9, 9, 3, true);
        assertEquals(List.of(new CanvasRect(0, 0, 2, 2), new CanvasRect(8, 0, 1, 2),
            new CanvasRect(0, 8, 2, 1), new CanvasRect(8, 8, 1, 1)),
            slices.stream().map(CanvasDrawGeometry.TextureSlice::source).toList());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void realTextureKeepsCornersAndEdgesAndUsesTheConfiguredCenter(boolean tiled) throws Exception {
        var image = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 9; y++) {
            for (int x = 0; x < 9; x++) image.setRGB(x, y, 0xFF0000A0 | (x << 16) | (y << 8));
        }
        try (ZipFile pack = new ZipFile(createThemePack(Map.of(FIXTURE_PANEL.getPath(), png(image))).toFile())) {
            FallbackResourceManager resources = resources(pack);
            var raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT, resources);
            BQTheme theme = registry(resources).resolve(tiled ? "tiled" : "fixture");
            var panel = QuestListPanelLayout.of(new CanvasRect(4, 4, 18, 16), theme);
            var command = assertInstanceOf(CanvasNineSliceCommand.class, panel.chrome().commands().get(1));
            new CanvasRenderAdapter(raster).draw(CanvasModel.builder().add(command).build());

            assertPixel(raster, 4, 4, 0xFF0000A0);
            assertPixel(raster, 21, 4, 0xFF0800A0);
            assertPixel(raster, 4, 19, 0xFF0008A0);
            assertPixel(raster, 21, 19, 0xFF0808A0);
            assertPixel(raster, 6, 6, 0xFF0202A0);
            assertPixel(raster, 19, 6, 0xFF0602A0);
            assertPixel(raster, 6, 17, 0xFF0206A0);
            assertPixel(raster, 19, 17, 0xFF0606A0);
            assertPixel(raster, 12, 6, 0xFF0402A0);
            assertPixel(raster, 13, 18, 0xFF0407A0);
            assertPixel(raster, 6, 12, 0xFF0204A0);
            assertPixel(raster, 20, 11, 0xFF0704A0);
            assertPixel(raster, 8, 8, tiled ? 0xFF0404A0 : 0xFF0303A0);
            assertPixel(raster, 10, 10, tiled ? 0xFF0303A0 : 0xFF0304A0);
            assertPixel(raster, 13, 12, tiled ? 0xFF0305A0 : 0xFF0404A0);
            assertPixel(raster, 18, 16, tiled ? 0xFF0503A0 : 0xFF0505A0);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "corrupt", "undersized"})
    void unavailablePanelTextureWarnsOnceAndKeepsTheCustomLayoutWithDefaultArt(String problem) throws Exception {
        Map<String, byte[]> assets = switch (problem) {
            case "corrupt" -> Map.of(FIXTURE_PANEL.getPath(), new byte[] {1, 2, 3});
            case "undersized" -> Map.of(FIXTURE_PANEL.getPath(), png(new BufferedImage(6, 9, BufferedImage.TYPE_INT_ARGB)));
            default -> Map.of();
        };
        var warnings = new ArrayList<String>();
        var logger = (Logger) LogManager.getLogger(MitePanelTexture.class);
        var appender = new AbstractAppender("panel warnings", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                if (event.getLevel() == Level.WARN) warnings.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.addAppender(appender);
        try (ZipFile pack = new ZipFile(createThemePack(assets).toFile())) {
            FallbackResourceManager resources = resources(pack);
            var raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT, resources);
            BQTheme theme = registry(resources).resolve("fixture");
            var panel = QuestListPanelLayout.of(new CanvasRect(12, 12, 88, 72), theme);
            var renderer = new CanvasRenderAdapter(raster);
            renderer.draw(panel.chrome());
            renderer.draw(panel.chrome());
            assertPixel(raster, 12, 12, 0xFF515151);
            assertPixel(raster, 99, 12, 0xFF484848);
            assertPixel(raster, 12, 83, 0xFF424242);
            assertPixel(raster, 99, 83, 0xFF3B3B3B);
            assertPixel(raster, 42, 18, 0xFF293F61);
            assertPixel(raster, 42, 15, 0xFF161616);
            assertEquals(List.of(FIXTURE_PANEL, DEFAULT_PANEL, FIXTURE_PANEL, DEFAULT_PANEL), raster.attemptedTextures());
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).contains(FIXTURE_PANEL.toString()));

            warnings.clear();
            var managed = new MitePanelTexture(FIXTURE_PANEL, theme.borderWidth(), false);
            managed.loadTexture(resources);
            managed.loadTexture(resources);
            assertEquals(0, managed.width());
            assertEquals(1, warnings.size());
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"bad format", "minecraft:absent", "minecraft:missing_sprite", "minecraft:broken", "betterquesting:custom"})
    void chapterTabRendersTheItemIconOrFallsBackToTheQuestBook(String iconId) throws Exception {
        var custom = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        custom.setRGB(0, 0, 0xFFBC7234);
        try (ZipFile pack = new ZipFile(createThemePack(Map.of(CUSTOM_ICON.getPath(), png(custom))).toFile())) {
            var raster = new SoftwareCanvasDrawTarget(432, 270, resources(pack));
            var chapters = new QuestLineDatabase();
            var chapter = chapters.createNew(new UUID(0, 1));
            chapter.setProperty(NativeProps.NAME, "Chapter");
            if (iconId != null) chapter.setProperty(QuestLine.ICON_ID, iconId);
            var source = new DatabaseQuestLineSource(new QuestDatabase(), chapters, null);
            var screen = MiteCanvasScreen.forQuestLine(new CanvasRect(12, 12, 400, 240), source, BQTheme.DEFAULT,
                raster, UnaryOperator.identity(), ignored -> {}, null, spec -> switch (spec.itemId) {
                    case "betterquesting:custom" -> new ItemSlotRenderer.Appearance("Custom", CUSTOM_ICON);
                    case "minecraft:missing_sprite" -> new ItemSlotRenderer.Appearance("Unavailable", FIXTURE_PANEL);
                    case "minecraft:broken" -> throw new IllegalStateException("sprite resolution failed");
                    case "minecraft:absent" -> null;
                    default -> fail("Invalid or omitted icon IDs must fall back before item lookup");
                });
            init(screen, 432, 270).drawScreen(0, 0, 0);

            boolean hasCustomIcon = "betterquesting:custom".equals(iconId);
            assertPixel(raster, 31, 64, hasCustomIcon ? 0xFFBC7234 : 0xFF161005);
            List<ResourceKey> attempted = "minecraft:missing_sprite".equals(iconId) ? List.of(FIXTURE_PANEL, BOOK_ICON)
                : List.of(hasCustomIcon ? CUSTOM_ICON : BOOK_ICON);
            assertEquals(attempted, raster.attemptedItemIcons());
            assertTrue(raster.textCommands().contains(new CanvasTextCommand(40, 59, "Chapter (0)", 0xFFFFFFFF)));
            assertPixel(raster, 40, 59, 0xFFFFFFFF);
        }
    }

    @Test
    void bookmarksSwitchLocallyAndRenderTheChineseEmptyState() throws Exception {
        try (ZipFile pack = new ZipFile(createThemePack(Map.of()).toFile())) {
            var resources = resources(pack);
            var raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT, resources);
            AtomicReference<GuiScreen> opened = new AtomicReference<>();
            AtomicInteger listLoads = new AtomicInteger();
            var claims = new QuestClaimSession(() -> 0, request -> fail("Unexpected claim query"),
                request -> fail("Unexpected claim request"));
            var edits = (QuestEditAccess) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {QuestEditAccess.class}, (proxy, method, args) -> fail("Unexpected edit call " + method.getName()));
            QuestLineSource source = new QuestLineSource() {
                @Override
                public Optional<Line> load() {
                    return fail("Bookmarks should not load the quest line");
                }

                @Override
                public SearchData searchData() {
                    listLoads.incrementAndGet();
                    return QuestLineSource.super.searchData();
                }
            };
            var book = new QuestListScreenOpener.QuestBook(() -> QuestListScreenOpener.panelBounds(WIDTH, HEIGHT),
                registry(resources), null, raster, language("zh_CN"), source, claims,
                item -> fail("Bookmarks should not load an item"), edits, null, null, opened::set);
            assertTrue(book.open(QuestListPanelLayout.QUESTS_TAB));
            var quests = init(opened.get(), WIDTH, HEIGHT);

            quests.mouseClicked(82, 46, 0);
            quests.mouseMovedOrUp(82, 46, 0);
            var bookmarks = init(opened.get(), WIDTH, HEIGHT);
            assertNotSame(quests, bookmarks);
            bookmarks.updateScreen();
            bookmarks.drawScreen(0, 0, 0);
            assertEquals(1, listLoads.get());
            assertTrue(raster.textCommands().contains(new CanvasTextCommand(25, 63, "暂无书签", 0xFFFFFFFF)));
            assertPixel(raster, 25, 63, 0xFFFFFFFF);
            assertPixel(raster, 28, 63, 0xFFFFFFFF);
            assertPixel(raster, 29, 63, 0xFF1A1A1A);
            assertPixel(raster, 82, 46, 0xFF779AC5);

            bookmarks.mouseClicked(82, 46, 0);
            bookmarks.mouseMovedOrUp(82, 46, 0);
            assertSame(bookmarks, opened.get());
            bookmarks.mouseClicked(29, 46, 0);
            bookmarks.mouseMovedOrUp(29, 46, 0);
            assertNotSame(bookmarks, opened.get());
            assertEquals(2, listLoads.get());
        }
    }

    private SoftwareCanvasDrawTarget render(String id, LoginQuestSnapshot snapshot) throws Exception {
        return render(id, snapshot, WIDTH, HEIGHT);
    }

    private SoftwareCanvasDrawTarget render(String id, LoginQuestSnapshot snapshot, int width, int height)
        throws Exception {
        return render(id, snapshot, width, height, "en_US");
    }

    private SoftwareCanvasDrawTarget render(String id, LoginQuestSnapshot snapshot, int width, int height, String lang)
        throws Exception {
        AtomicReference<GuiScreen> opened = new AtomicReference<>();
        try (ZipFile pack = new ZipFile(createThemePack(Map.of()).toFile())) {
            FallbackResourceManager resources = resources(pack);
            SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(width, height, resources);
            assertTrue(new QuestListScreenOpener.QuestBook(
                () -> QuestListScreenOpener.panelBounds(width, height), registry(resources), id, raster, language(lang),
                new SnapshotQuestLineSource(() -> Optional.of(snapshot), Optional::empty, Set::of),
                opened::set).open(QuestListPanelLayout.QUESTS_TAB));
            init(opened.get(), width, height).drawScreen(0, 0, 0);
            return raster;
        }
    }

    private QuestListScreenOpener.QuestBook themedBook(
        Path zipped, FallbackResourceManager resources, SoftwareCanvasDrawTarget raster, AtomicReference<GuiScreen> opened,
        QuestThemePreferences preferences, int width, int height, String lang
    ) throws IOException {
        ThemeRegistry registry = registry(resources);
        var appearance = new QuestThemePicker.Options(preferences,
            registry.availableThemes(MiteCanvasResources.scanThemes(List.of(zipped))));
        return new QuestListScreenOpener.QuestBook(() -> QuestListScreenOpener.panelBounds(width, height), registry,
            null, raster, language(lang), Optional::empty, null, spec -> null, null, appearance, null, opened::set);
    }

    private static MiteCanvasScreen drawOpened(
        AtomicReference<GuiScreen> opened, SoftwareCanvasDrawTarget raster, int width, int height
    ) throws Exception {
        raster.clear();
        MiteCanvasScreen screen = init(opened.get(), width, height);
        screen.drawScreen(-1, -1, 0);
        return screen;
    }

    private static void clickLabel(MiteCanvasScreen screen, SoftwareCanvasDrawTarget raster, String label) {
        CanvasTextCommand anchor = raster.textCommands().stream().filter(text -> text.text().equals(label))
            .findFirst().orElseThrow(() -> new AssertionError("Missing button label " + label));
        screen.mouseClicked(anchor.x(), anchor.y(), 0);
        screen.mouseMovedOrUp(anchor.x(), anchor.y(), 0);
    }

    private UnaryOperator<String> language(String lang) throws IOException {
        Properties translations = new Properties();
        try (var asset = getClass().getResourceAsStream("/assets/betterquesting/lang/" + lang + ".lang")) {
            assertNotNull(asset);
            translations.load(new InputStreamReader(asset, StandardCharsets.UTF_8));
        }
        return key -> {
            String label = translations.getProperty(key);
            if (label == null && key.startsWith("betterquesting.gui.theme.")) return key;
            if (!key.startsWith("betterquesting.gui.")) return translations.getProperty(key, key);
            assertNotNull(label, lang + " missing " + key);
            return label;
        };
    }

    private static MiteCanvasScreen init(GuiScreen opened, int width, int height) throws Exception {
        MiteCanvasScreen screen = assertInstanceOf(MiteCanvasScreen.class, opened);
        screen.width = width;
        screen.height = height;
        var buttonList = GuiScreen.class.getDeclaredField("buttonList");
        buttonList.setAccessible(true);
        buttonList.set(screen, new ArrayList<>());
        screen.initGui();
        return screen;
    }

    private static FallbackResourceManager resources(ZipFile pack) {
        FallbackResourceManager manager = new FallbackResourceManager(new MetadataSerializer());
        manager.addResourcePack(new HeadlessZipPack(pack));
        return manager;
    }

    private static ThemeRegistry registry(FallbackResourceManager manager) {
        return new ThemeRegistry(key -> MiteCanvasResources.open(manager, key));
    }

    private Path createThemePack(Map<String, byte[]> extras) throws IOException {
        Path zip = temp.resolve("themes.zip");
        try (ZipOutputStream entries = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (String path : List.of("themes/default.json", "themes/dark_blue.json", "themes/fixture.json",
                DEFAULT_PANEL.getPath(), DARK_PANEL.getPath(), BOOK_ICON.getPath())) {
                addEntry(entries, path, asset(path));
            }
            String fixture = new String(asset("themes/fixture.json"), StandardCharsets.UTF_8);
            addEntry(entries, "themes/tiled.json", fixture.replace("{", "{\n  \"tileNineSliceCenter\": true,")
                .getBytes(StandardCharsets.UTF_8));
            for (var extra : extras.entrySet()) addEntry(entries, extra.getKey(), extra.getValue());
        }
        return zip;
    }

    private byte[] asset(String path) throws IOException {
        try (var input = getClass().getResourceAsStream("/" + ASSETS + path)) {
            assertNotNull(input, path);
            return input.readAllBytes();
        }
    }

    private static void addEntry(ZipOutputStream entries, String path, byte[] bytes) throws IOException {
        entries.putNextEntry(new ZipEntry(ASSETS + path));
        entries.write(bytes);
        entries.closeEntry();
    }

    private static byte[] png(BufferedImage image) throws IOException {
        var bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", bytes));
        return bytes.toByteArray();
    }

    /** MITE's FileResourcePack initializes a client logger before serving any ZIP entries. */
    private record HeadlessZipPack(ZipFile zip) implements ResourcePack {
        @Override
        public InputStream getInputStream(ResourceLocation location) {
            try {
                return zip.getInputStream(zip.getEntry(path(location)));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        @Override
        public boolean resourceExists(ResourceLocation location) {
            return zip.getEntry(path(location)) != null;
        }

        @Override
        public Set<String> getResourceDomains() {
            return Set.of("betterquesting");
        }

        @Override
        public MetadataSection getPackMetadata(MetadataSerializer serializer, String section) {
            return null;
        }

        @Override
        public BufferedImage getPackImage() {
            return null;
        }

        @Override
        public String getPackName() {
            return zip.getName();
        }

        private static String path(ResourceLocation location) {
            return "assets/" + location.getResourceDomain() + "/" + location.getResourcePath();
        }
    }

    private static void assertRun(
        SoftwareCanvasDrawTarget raster, int x, int top, int height, int color, int surround
    ) {
        assertPixel(raster, x, top - 1, surround);
        for (int y = top; y < top + height; y++) {
            assertPixel(raster, x, y, color);
        }
        assertPixel(raster, x, top + height, surround);
    }

    private static void assertPixel(SoftwareCanvasDrawTarget raster, int x, int y, int argb) {
        assertEquals("%08X".formatted(argb), "%08X".formatted(raster.pixel(x, y)),
            "pixel (" + x + ", " + y + ")");
    }
}
