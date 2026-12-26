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
 * Locks the production wiring of {@link QuestListScreenOpener#openQuestList()} and ensures
 * {@code displayGuiScreen} stays centralized in the registered openers and canvas screens.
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
        assertTrue(opener.contains("client.displayGuiScreen(target);"),
            "QuestListScreenOpener.java must display the selected api2/gui2 screen");
        assertEquals(1, countOccurrences(opener, "displayGuiScreen("));

        String party = Files.readString(Path.of("src/main/java/com/github/postyizhan/betterquesting" + PARTY_SUFFIX));
        assertTrue(containsExactLine(party, "client.displayGuiScreen(new MitePartyScreen(connection));"),
            "MitePartyScreen.java must open a screen for the active connection");
        assertEquals(1, countOccurrences(party, "displayGuiScreen("));
    }

    @Test
    void openerWiresTheLiveQuestBookThroughGuiHomeAndGuiQuestLines() throws IOException {
        String opener = Files.readString(Path.of(OPENER_PATH));
        assertTrue(opener.contains("client == null || client.theWorld == null || client.getNetHandler() == null"));
        assertTrue(opener.contains("edits.requestAccess();"));
        assertTrue(opener.contains("StandardChannelClientWiring.requestScores();"));
        assertTrue(opener.contains("BQ_Settings.useBookmark && GuiHome.bookmark != null"));
        assertTrue(opener.contains("canvas.setPreviousScreen(null);"));
        assertTrue(opener.contains("BQ_Settings.useBookmark && BQ_Settings.skipHome"));
        assertTrue(opener.contains("return new GuiQuestLines(home);"));
        assertTrue(opener.contains("ThemeRegistry.INSTANCE.getGui(PresetGUIs.HOME, GArgsNone.NONE)"));
        assertTrue(opener.contains("new GuiHome(null)"));
        assertTrue(opener.contains("QuestBookmarks.FILE_NAME"));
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
