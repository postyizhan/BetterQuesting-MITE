package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasNineSliceCommand;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.minecraft.FallbackResourceManager;
import net.minecraft.GuiScreen;
import net.minecraft.MetadataSection;
import net.minecraft.MetadataSerializer;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestListPanelRasterTest {
    private static final int WIDTH = 112;
    private static final int HEIGHT = 96;
    private static final LoginQuestSnapshot EMPTY = new LoginQuestSnapshot(List.of());

    @TempDir
    Path temp;

    @Test
    void defaultThemePaintsCornersHeaderAndContentAtExpectedPixels() throws Exception {
        SoftwareCanvasDrawTarget raster = render(null, EMPTY);

        assertCorners(raster, 0xFF3C3C3C);
        assertPixel(raster, 42, 13, 0xE0101010);
        assertPixel(raster, 11, 12, 0);
        assertPixel(raster, 100, 83, 0);
        assertRun(raster, 42, 19, 16, 0xFF282828, 0xE0101010);
        assertPixel(raster, 25, 22, 0xFFFFFFFF); // Title ink.

        assertPixel(raster, 19, 41, 0xFF779AC5);
        assertPixel(raster, 45, 41, 0xFF404040);
        assertPixel(raster, 72, 41, 0xFF686868);
        assertPixel(raster, 30, 41, 0xFFFFFFFF); // Last pixel of the six-code-point English tab label.
        assertPixel(raster, 31, 41, 0xFF779AC5);
        assertPixel(raster, 39, 41, 0xE0101010);
        assertPixel(raster, 66, 41, 0xE0101010);
        assertPixel(raster, 19, 51, 0xE0101010);

        assertPixel(raster, 19, 57, 0xFF1A1A1A);
        assertPixel(raster, 92, 76, 0xFF1A1A1A);
        assertPixel(raster, 18, 57, 0xE0101010);
        assertPixel(raster, 19, 56, 0xE0101010);
        assertPixel(raster, 93, 76, 0xE0101010);
        assertPixel(raster, 92, 77, 0xE0101010);
        assertPixel(raster, 25, 63, 0xFF808080); // Empty-list ink inside the content viewport.
        assertTrue(raster.attemptedTextures().isEmpty());
    }

    @Test
    void customThemePaintsThickerBorderAndReflowsContent() throws Exception {
        SoftwareCanvasDrawTarget raster = render("fixture", EMPTY);

        assertCorners(raster, 0xFF6350AE);
        assertPixel(raster, 42, 14, 0xFF6350AE);
        assertPixel(raster, 42, 15, 0xFF201A34);
        assertPixel(raster, 14, 55, 0xFF6350AE);
        assertPixel(raster, 97, 55, 0xFF6350AE);
        assertPixel(raster, 42, 81, 0xFF6350AE);
        assertRun(raster, 42, 18, 24, 0xFF293F61, 0xFF201A34);
        assertPixel(raster, 21, 25, 0xFFFFF0E5);

        assertPixel(raster, 18, 58, 0xFF283041);
        assertPixel(raster, 93, 77, 0xFF283041);
        assertPixel(raster, 18, 57, 0xFF201A34);
        assertPixel(raster, 17, 58, 0xFF201A34);
        assertPixel(raster, 93, 78, 0xFF201A34);
        assertPixel(raster, 94, 77, 0xFF201A34);
        assertPixel(raster, 21, 61, 0xFF808080);
        assertNotEquals(render(null, EMPTY).pixel(42, 20), raster.pixel(42, 20));
        assertEquals(List.of(new ResourceKey("betterquesting", "textures/gui/panel-test.png")),
            raster.attemptedTextures());
    }

    @Test
    void tabLabelUsesTheChineseLanguageAsset() throws Exception {
        SoftwareCanvasDrawTarget raster = render(null, EMPTY, WIDTH, HEIGHT, "zh_CN");

        assertPixel(raster, 25, 41, 0xFFFFFFFF);
        assertPixel(raster, 26, 41, 0xFFFFFFFF);
        assertPixel(raster, 27, 41, 0xFF779AC5);
    }

    @Test
    void missingThemeInTheZipUsesTheDefaultColors() throws Exception {
        SoftwareCanvasDrawTarget raster = render("unlisted", EMPTY);

        assertCorners(raster, 0xFF3C3C3C);
        assertPixel(raster, 42, 19, 0xFF282828);
        assertPixel(raster, 42, 57, 0xFF1A1A1A);
    }

    @Test
    void smallPanelRetainsItsFrameWhenThereIsNoRoomForContent() throws Exception {
        SoftwareCanvasDrawTarget raster = render(null, EMPTY, 14, 14);

        assertPixel(raster, 6, 6, 0xFF3C3C3C);
        assertPixel(raster, 7, 7, 0xFF3C3C3C);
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

        assertPixel(raster, 92, 63, 0xFFFFFFFF);
        assertPixel(raster, 93, 63, 0xE0101010);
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
        assertArrayEquals(new double[] {0.0, 0.1875, 0.8125, 1.0},
            CanvasDrawGeometry.nineSliceTextureCuts(16, 3));
        assertArrayEquals(new double[] {0.0, 0.375, 0.625, 1.0},
            CanvasDrawGeometry.nineSliceTextureCuts(8, 3));
        assertNull(CanvasDrawGeometry.nineSliceTextureCuts(6, 3));
        assertNull(CanvasDrawGeometry.nineSliceTextureCuts(0, 3));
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
        SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(width, height);
        AtomicReference<GuiScreen> opened = new AtomicReference<>();
        Properties translations = new Properties();
        try (var asset = getClass().getResourceAsStream("/assets/betterquesting/lang/" + lang + ".lang")) {
            assertNotNull(asset);
            translations.load(new InputStreamReader(asset, StandardCharsets.UTF_8));
        }
        try (ZipFile pack = new ZipFile(createThemePack().toFile())) {
            FallbackResourceManager resources = new FallbackResourceManager(new MetadataSerializer());
            resources.addResourcePack(new HeadlessZipPack(pack));
            ThemeRegistry registry = new ThemeRegistry(key -> MiteCanvasResources.open(resources, key));
            assertTrue(new QuestListScreenOpener.QuestBook(
                () -> QuestListScreenOpener.panelBounds(width, height), registry, id, raster, key -> {
                    String label = translations.getProperty(key);
                    assertNotNull(label, lang + " missing " + key);
                    return label;
                }, Optional::empty, () -> Optional.of(snapshot), opened::set).open(QuestListPanelLayout.QUESTS_TAB));
        }
        MiteCanvasScreen screen = assertInstanceOf(MiteCanvasScreen.class, opened.get());
        screen.width = width;
        screen.height = height;
        var buttonList = GuiScreen.class.getDeclaredField("buttonList");
        buttonList.setAccessible(true);
        buttonList.set(screen, new ArrayList<>());
        screen.initGui();
        screen.drawScreen(0, 0, 0);
        return raster;
    }

    private Path createThemePack() throws IOException {
        Path zip = temp.resolve("themes.zip");
        try (ZipOutputStream entries = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (String id : List.of("default", "fixture")) {
                String path = "assets/betterquesting/themes/" + id + ".json";
                entries.putNextEntry(new ZipEntry(path));
                try (var asset = getClass().getResourceAsStream("/" + path)) {
                    assertNotNull(asset, path);
                    asset.transferTo(entries);
                }
                entries.closeEntry();
            }
        }
        return zip;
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

    private static void assertCorners(SoftwareCanvasDrawTarget raster, int argb) {
        assertPixel(raster, 12, 12, argb);
        assertPixel(raster, 99, 12, argb);
        assertPixel(raster, 12, 83, argb);
        assertPixel(raster, 99, 83, argb);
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
