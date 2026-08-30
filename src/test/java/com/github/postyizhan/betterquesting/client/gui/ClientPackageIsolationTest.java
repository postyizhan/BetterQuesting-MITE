package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ClientPackageIsolationTest {
    @Test
    void nonClientSourcesDoNotReferenceCanvasOrClientRenderingTypes() throws IOException {
        Path sourceRoot = Path.of("src/main/java");
        try (Stream<Path> files = Files.walk(sourceRoot)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String normalized = file.toString().replace('\\', '/');
                if (normalized.contains("/client/") || normalized.contains("/mixin/")) {
                    continue;
                }
                String source = Files.readString(file);
                assertFalse(source.contains("GuiScreenCanvasAdapter"), file::toString);
                assertFalse(source.contains("com.github.postyizhan.betterquesting.client.gui"),
                    file::toString);
                assertFalse(source.contains("import net.minecraft.Minecraft;"), file::toString);
                assertFalse(source.contains("import net.minecraft.FontRenderer;"), file::toString);
                assertFalse(source.contains("import net.minecraft.Gui;"), file::toString);
                assertFalse(source.contains("net.minecraft.GuiScreen"), file::toString);
                assertFalse(source.contains("org.lwjgl.opengl"), file::toString);
            }
        }
    }
}
