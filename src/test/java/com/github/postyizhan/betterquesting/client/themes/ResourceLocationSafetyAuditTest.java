package com.github.postyizhan.betterquesting.client.themes;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Ensures ported api2 GUI and theme classes obey MITE runtime rules:
 * no 1/2-arg {@code new ResourceLocation(...)}, no forbidden libraries/APIs,
 * and no Gson &gt; 2.2.2 methods.
 */
class ResourceLocationSafetyAuditTest {
    private static final List<Path> SCANNED_ROOTS = List.of(
        Path.of("src/main/java/com/github/postyizhan/betterquesting/api/client"),
        Path.of("src/main/java/com/github/postyizhan/betterquesting/api2"),
        Path.of("src/main/java/com/github/postyizhan/betterquesting/client/themes"),
        Path.of("src/main/java/com/github/postyizhan/betterquesting/client/util"),
        Path.of("src/main/java/com/github/postyizhan/betterquesting/api/util/BigItemStack.java"),
        Path.of("src/main/java/com/github/postyizhan/betterquesting/api/util/GuiJsonHelper.java"),
        Path.of("src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MiteResourceLocations.java"));

    private static final Pattern RESOURCE_LOCATION_CTOR = Pattern.compile("new\\s+ResourceLocation\\s*\\(");
    private static final List<String> FORBIDDEN_TOKENS = List.of(
        "net.minecraftforge",
        "cpw.mods.fml",
        "com.gtnewhorizon",
        "com.caedis.duradisplay",
        "org.apache.commons.codec",
        "org.apache.commons.lang3",
        "it.unimi.dsi.fastutil",
        "gnu.trove",
        "JsonParser.parseString",
        "JsonParser.parseReader",
        ".deepCopy()",
        "Stopwatch.createStarted",
        "PositionedSoundRecord",
        "getSoundHandler(",
        "fontRendererObj",
        "keyBindInventory.getKeyCode(",
        "net.minecraft.client.shader.Framebuffer",
        "com.mojang.authlib",
        "Item.itemRegistry",
        "BossStatus.statusBarTime",
        "StringUtils.isNullOrEmpty",
        ".renderEngine");

    @Test
    void portedGuiCoreObeysRuntimeAndResourceLocationRules() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path root : SCANNED_ROOTS) {
            if (Files.isRegularFile(root)) {
                checkFile(root, violations);
            } else if (Files.isDirectory(root)) {
                try (Stream<Path> walk = Files.walk(root)) {
                    for (Path file : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                        checkFile(file, violations);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), () -> "Violations found:\n" + String.join("\n", violations));
    }

    private static void checkFile(Path file, List<String> violations) throws IOException {
        String source = stripComments(Files.readString(file, StandardCharsets.UTF_8));
        for (String token : FORBIDDEN_TOKENS) {
            if (source.contains(token)) {
                violations.add(file + ": forbidden token `" + token + "`");
            }
        }
        var matcher = RESOURCE_LOCATION_CTOR.matcher(source);
        while (matcher.find()) {
            int openIdx = matcher.end() - 1;
            int depth = 0;
            int topLevelCommas = 0;
            int closeIdx = -1;
            for (int i = openIdx; i < source.length(); i++) {
                char ch = source.charAt(i);
                if (ch == '(') {
                    depth++;
                } else if (ch == ')') {
                    depth--;
                    if (depth == 0) {
                        closeIdx = i;
                        break;
                    }
                } else if (ch == ',' && depth == 1) {
                    topLevelCommas++;
                }
            }
            if (closeIdx < 0 || topLevelCommas != 2) {
                String snippet = closeIdx > matcher.start()
                    ? source.substring(matcher.start(), closeIdx + 1)
                    : matcher.group(0);
                violations.add(file + ": ResourceLocation constructor must use 3-arg verify=false form: " + snippet);
            }
        }
    }

    private static String stripComments(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\r\\n]*", "");
    }
}
