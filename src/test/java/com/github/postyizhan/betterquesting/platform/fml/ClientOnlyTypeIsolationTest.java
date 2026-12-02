package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Locks plan.md stage 5 acceptance item 4 at the source level: a dedicated server must never
 * load any GUI, GL or Minecraft client class.
 *
 * <p>{@code ClientPackageIsolationTest} already forbids raw client/rendering types
 * ({@code net.minecraft.Minecraft}, {@code net.minecraft.GuiScreen}, {@code org.lwjgl.opengl}, ...)
 * in non-client sources, but it skips every file whose path contains {@code /client/} or
 * {@code /mixin/}. That exemption is correct for the files that live there, yet it leaves a
 * blind spot: the client-only classes under {@code platform/fml/client/}
 * ({@code MiteCanvasScreen}, {@code MiteCanvasDrawTarget}, {@code QuestListScreenOpener},
 * {@code QuestListHotkeys}, {@code BetterQuestingClientMod}) are themselves inside the skipped
 * path, so nothing fails when a common class such as {@code CommonBootstrap},
 * {@code BetterQuestingMod} or anything under {@code network/} references them. The mod still
 * compiles, the existing test still passes, and the dedicated server only fails at runtime with
 * {@code NoClassDefFoundError} when the common class is loaded. This test closes exactly that
 * gap: it uses the same exemption rule as {@code ClientPackageIsolationTest} and forbids the
 * client-only type names in every source that rule does not skip.</p>
 *
 * <p>FishModLoader only runs the {@code client} entrypoint on the client, so
 * {@code BetterQuestingClientMod} may be referenced from {@code fml.mod.json} and from other
 * client sources, but from nothing that a dedicated server loads. Moving a client class into
 * the {@code main} or {@code registry} entrypoint would reintroduce the same crash, which the
 * second test guards against. Entrypoints are written as dot-separated fully qualified class
 * names in {@code fml.mod.json}, so that test checks both the dotted {@code .client.} form and
 * the slashed {@code /client/} form.</p>
 *
 * <p>This is a source-level lock, not a runtime verification: it proves no non-client source
 * mentions the forbidden tokens, not that a dedicated server has actually been booted with the
 * built jar. Runtime confirmation on a real dedicated server remains a separate, manual check.</p>
 */
class ClientOnlyTypeIsolationTest {
    private static final String SOURCE_ROOT = "src/main/java";
    private static final String CLIENT_PACKAGE_DIR =
        "src/main/java/com/github/postyizhan/betterquesting/platform/fml/client";
    private static final String CLIENT_ENTRYPOINT =
        "com.github.postyizhan.betterquesting.platform.fml.client.BetterQuestingClientMod";
    private static final String CLIENT_ENTRYPOINT_FILE =
        CLIENT_PACKAGE_DIR + "/BetterQuestingClientMod.java";
    private static final String MOD_JSON = "src/main/resources/fml.mod.json";
    private static final String[] CLIENT_ONLY_TOKENS = {
        "MiteCanvas",
        "QuestListHotkeys",
        "BetterQuestingClientMod",
        "QuestListScreenOpener",
        "org.lwjgl",
        "net.minecraft.client"
    };

    @Test
    void nonClientSourcesDoNotReferenceClientOnlyTypes() throws IOException {
        List<Path> javaFiles = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of(SOURCE_ROOT))) {
            javaFiles.addAll(files.filter(path -> path.toString().endsWith(".java")).toList());
        }
        assertTrue(javaFiles.size() >= 200,
            "expected the source root to contain at least 200 java files, found " + javaFiles.size()
                + "; the scan root '" + SOURCE_ROOT + "' is probably wrong");

        List<Path> clientPackageFiles = new ArrayList<>();
        try (Stream<Path> files = Files.list(Path.of(CLIENT_PACKAGE_DIR))) {
            clientPackageFiles.addAll(files.filter(path -> path.toString().endsWith(".java")).toList());
        }
        assertTrue(clientPackageFiles.size() >= 1,
            "expected at least one java file under " + CLIENT_PACKAGE_DIR
                + "; the exemption rule would otherwise skip nothing and prove nothing");
        boolean clientPackageMentionsCanvas = false;
        for (Path file : clientPackageFiles) {
            if (Files.readString(file).contains("MiteCanvas")) {
                clientPackageMentionsCanvas = true;
                break;
            }
        }
        assertTrue(clientPackageMentionsCanvas,
            "expected at least one file under " + CLIENT_PACKAGE_DIR
                + " to mention MiteCanvas; this positive control proves the scan sees the"
                + " client-only types before the exemption skips them");

        List<String> offenders = new ArrayList<>();
        int scanned = 0;
        for (Path file : javaFiles) {
            String normalized = file.toString().replace('\\', '/');
            if (normalized.contains("/client/") || normalized.contains("/mixin/")) {
                continue;
            }
            scanned++;
            String source = Files.readString(file);
            for (String token : CLIENT_ONLY_TOKENS) {
                if (source.contains(token)) {
                    offenders.add(normalized + " -> " + token);
                }
            }
        }
        assertTrue(scanned >= 100,
            "expected at least 100 non-client java files to be scanned, found " + scanned
                + "; the exemption rule is skipping too much");
        assertTrue(offenders.isEmpty(),
            "non-client sources must not reference client-only types (dedicated server would"
                + " fail with NoClassDefFoundError), found: " + offenders);
    }

    @Test
    void clientEntrypointLivesUnderTheClientPackage() throws IOException {
        String modJson = Files.readString(Path.of(MOD_JSON));

        int entrypointsStart = modJson.indexOf("\"entrypoints\"");
        assertTrue(entrypointsStart >= 0, MOD_JSON + " must declare an \"entrypoints\" section");
        String entrypoints = modJson.substring(entrypointsStart);

        int clientStart = entrypoints.indexOf("\"client\": [");
        assertTrue(clientStart >= 0, MOD_JSON + " must declare a \"client\": [ entrypoint");
        int clientEnd = entrypoints.indexOf(']', clientStart);
        assertTrue(clientEnd > clientStart, MOD_JSON + " client entrypoint array is unterminated");
        String clientSection = entrypoints.substring(clientStart, clientEnd);
        assertTrue(clientSection.contains(CLIENT_ENTRYPOINT),
            MOD_JSON + " client entrypoint must reference " + CLIENT_ENTRYPOINT);

        assertTrue(Files.isRegularFile(Path.of(CLIENT_ENTRYPOINT_FILE)),
            CLIENT_ENTRYPOINT_FILE + " must exist; the client entrypoint class must live under"
                + " platform/fml/client so non-client sources never load it");

        for (String section : new String[] {"\"main\": [", "\"registry\": ["}) {
            int start = entrypoints.indexOf(section);
            assertTrue(start >= 0, MOD_JSON + " must declare a " + section + " entrypoint");
            int end = entrypoints.indexOf(']', start);
            assertTrue(end > start, MOD_JSON + " " + section + " array is unterminated");
            String body = entrypoints.substring(start, end);
            assertTrue(!body.contains(".client."),
                MOD_JSON + " " + section + " entrypoint must not point at a client package class"
                    + " (dotted form \".client.\"): dedicated server would load it and fail with"
                    + " NoClassDefFoundError, body: " + body);
            assertTrue(!body.contains("/client/"),
                MOD_JSON + " " + section + " entrypoint must not point at a client package class"
                    + " (slashed form \"/client/\"): dedicated server would load it and fail with"
                    + " NoClassDefFoundError, body: " + body);
            assertTrue(!body.contains(CLIENT_ENTRYPOINT),
                MOD_JSON + " " + section + " entrypoint must not reference " + CLIENT_ENTRYPOINT
                    + " (dedicated server would load it and fail with NoClassDefFoundError): "
                    + body);
        }
    }
}
