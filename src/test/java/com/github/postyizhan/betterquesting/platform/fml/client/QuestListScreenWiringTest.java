package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Locks the production wiring of {@link QuestListScreenOpener#openQuestList()} at the source level.
 *
 * <p>The existing behaviour tests inject fake factories and sinks, so they stay green even if
 * somebody removes the real {@code MiteCanvasScreen} or {@code client::displayGuiScreen}
 * argument from the production entry point. This test closes that gap by scanning sources, the
 * same approach as {@code ClientPackageIsolationTest}.</p>
 *
 * <p>This is deliberately not a behaviour test: a real {@code Minecraft} instance cannot be created
 * in a headless JVM (LWJGL native libraries fail to load on aarch64), so the actual
 * {@code displayGuiScreen} transition can only be observed in a graphical x86_64 client session.
 * This test does not claim that transition has been verified; it only pins the text of the
 * production wiring so a regression fails before a client session is needed to notice it.</p>
 *
 * <p>The wiring lock is intentional: when the production wiring is changed on purpose (renaming
 * the sink variable, rewriting an argument as a lambda, adding a second screen entry point), this
 * test must be updated in the same change. That is the design, not an accident of fragility.</p>
 */
class QuestListScreenWiringTest {
    private static final String OPENER_PATH =
        "src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestListScreenOpener.java";
    private static final String OPENER_SUFFIX =
        "/platform/fml/client/QuestListScreenOpener.java";
    private static final String STATION_SUFFIX =
        "/platform/fml/client/GuiSubmitStation.java";
    private static final String PARTY_SUFFIX =
        "/platform/fml/client/MitePartyScreen.java";
    private static final String URI_SUFFIX =
        "/api2/client/gui/misc/URIHandlers.java";
    private static final String SCREEN_CANVAS_SUFFIX =
        "/api2/client/gui/GuiScreenCanvas.java";
    private static final String CONTAINER_CANVAS_SUFFIX =
        "/api2/client/gui/GuiContainerCanvas.java";
    private static final String TRANSITION_MIXIN_SUFFIX =
        "/platform/fml/mixin/client/GuiScreenTransitionMixin.java";

    @Test
    void displayGuiScreenIsOnlyCalledFromTheScreenOpeners() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String normalized = file.toString().replace('\\', '/');
                if (normalized.endsWith(OPENER_SUFFIX) || normalized.endsWith(STATION_SUFFIX)
                    || normalized.endsWith(PARTY_SUFFIX) || normalized.endsWith(URI_SUFFIX)
                    || normalized.endsWith(SCREEN_CANVAS_SUFFIX) || normalized.endsWith(CONTAINER_CANVAS_SUFFIX)
                    || normalized.endsWith(TRANSITION_MIXIN_SUFFIX)) {
                    continue;
                }
                if (Files.readString(file).contains("displayGuiScreen")) {
                    offenders.add(normalized);
                }
            }
        }
        assertTrue(offenders.isEmpty(),
            "displayGuiScreen must only be referenced from the registered screen openers, found in: " + offenders);

        String opener = Files.readString(Path.of(OPENER_PATH));
        assertTrue(containsExactLine(opener, "client::displayGuiScreen"),
            "QuestListScreenOpener.java must pass client::displayGuiScreen as the display sink");

        String party = Files.readString(Path.of("src/main/java/com/github/postyizhan/betterquesting" + PARTY_SUFFIX));
        assertTrue(containsExactLine(party, "client.displayGuiScreen(new MitePartyScreen(connection));"),
            "MitePartyScreen.java must open a screen for the active connection");
        assertEquals(1, countOccurrences(party, "displayGuiScreen("));
    }

    @Test
    void openerWiresTheLiveQuestBookThroughTheCanvasScreenFactories() throws IOException {
        String opener = Files.readString(Path.of(OPENER_PATH));
        assertTrue(opener.contains("MiteCanvasScreen.forQuestLine(panelBounds, line, theme, target, translate, action,")
            && opener.contains("claims, itemAppearance, edits, bookmarks, lineId, questId, search)"),
            "The quest line tab must use the data-backed canvas factory");
        assertTrue(opener.contains(").open(QuestListPanelLayout.QUEST_LINES_TAB);"),
            "The hotkey must open the quest line tab");
        assertTrue(opener.contains("QuestLineSource.forConnection(integratedHost, snapshot, database)"),
            "The production opener must select the source for the current connection");
        assertTrue(opener.contains("client.theWorld != null && handler != null"));
        assertTrue(opener.contains("client.isIntegratedServerRunning()"));
        assertTrue(opener.contains("QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE, viewer"));
        assertTrue(opener.contains("ClientChapterState.INSTANCE::current"));
        assertTrue(opener.contains("QuestSyncClientWiring.currentCompletion(handler, viewer)"));
        assertTrue(opener.contains("QuestSyncClientWiring.currentDetail(handler, id)"));
        assertTrue(opener.contains("RewardClaimClientWiring.current(handler)"));
        assertTrue(opener.contains("QuestEditClientWiring.current(handler)"));
        assertTrue(opener.contains("edits.requestAccess()"));
        assertTrue(opener.contains("MiteCanvasScreen.forQuestSearch(layout, target, translate, action, search,"),
            "The tasks tab must open the themed search page with the book's search state");
        assertTrue(opener.contains("QuestSyncClientWiring.currentSearchDefinitions(handler)"),
            "The remote search must receive updated quest definitions from the active connection");
        assertTrue(opener.contains("MiteCanvasResources.open(client.getResourceManager(), key)"),
            "The production opener must read themes through Minecraft's active resource manager");
        assertTrue(opener.contains("return openQuestList(null);"),
            "The production hotkey and quest book item must use the saved theme");
        assertTrue(opener.contains("themes.availableThemes(MiteCanvasResources.themes(client))"),
            "The quest book must list themes discovered in the installed mod and active resource packs");
        assertTrue(opener.contains("client.mcDataDir.toPath().resolve(\"config\").resolve(QuestThemePreferences.FILE_NAME)"),
            "The appearance preference belongs to the client installation");
        assertTrue(opener.contains("client.mcDataDir.toPath().resolve(\"config\").resolve(QuestBookmarks.FILE_NAME)"),
            "Bookmarks must be opened from the client's configuration directory");
        assertTrue(opener.contains("ClientQuestState.INSTANCE::current"),
            "QuestListScreenOpener.java must source the snapshot from"
                + " ClientQuestState.INSTANCE::current");
        assertTrue(opener.contains("() -> scaledBounds(client)"),
            "QuestListScreenOpener.java must derive the viewport from scaledBounds(client),"
                + " which is built from ScaledResolution, not from a constant or null");
        assertEquals(1, countOccurrences(opener, "client::displayGuiScreen"),
            "QuestListScreenOpener.java must wire the display sink exactly once");
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        for (int index = haystack.indexOf(needle); index >= 0;
            index = haystack.indexOf(needle, index + needle.length())) {
            count++;
        }
        return count;
    }

    private static boolean containsExactLine(String source, String expected) {
        for (String line : source.split("\\R")) {
            if (line.strip().equals(expected)) {
                return true;
            }
        }
        return false;
    }
}
