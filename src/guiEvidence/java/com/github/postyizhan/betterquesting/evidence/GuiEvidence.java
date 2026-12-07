package com.github.postyizhan.betterquesting.evidence;

import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.state.ClientChapterState;
import com.github.postyizhan.betterquesting.client.state.ClientQuestState;
import fi.dy.masa.malilib.event.InputEventHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import net.minecraft.GuiConnecting;
import net.minecraft.GuiMainMenu;
import net.minecraft.Minecraft;
import net.minecraft.ScaledResolution;
import net.minecraft.ScreenShotHelper;
import org.lwjgl.input.Keyboard;

/** Drives the installed client on its render thread and records one completed frame. */
public final class GuiEvidence {
    private static final boolean ENABLED = "1".equals(System.getProperty("bq.evidence.autoWorld"))
        && "1".equals(System.getProperty("bq.evidence.pressB"));
    private static final boolean CLICK_CAPTURE = "click".equals(System.getProperty("bq.evidence.capture"));
    private static final List<String> CAPTURES = "second".equals(System.getProperty("bq.evidence.capture"))
        ? List.of("second", "no-nodes", "no-title") : List.of("first");
    private static int captureIndex;
    private static boolean connecting;
    private static boolean opened;
    private static boolean finished;
    private static String waiting;

    private GuiEvidence() {
    }

    public interface FrameSource {
        Frame bqEvidence$frame();
    }

    public record Frame(String line, int nodes, int commands, CanvasRect title, CanvasRect graph) {}

    public static boolean mutates(String variant) {
        return ENABLED && !finished && CAPTURES.get(captureIndex).equals(variant);
    }

    public static boolean clicks() {
        return ENABLED && CLICK_CAPTURE && !finished;
    }

    public static void afterFrame(Minecraft client) {
        if (!ENABLED || finished) return;
        if (!connecting && client.currentScreen instanceof GuiMainMenu menu) {
            connecting = true;
            int port = Integer.getInteger("bq.evidence.port", 25576);
            log("connecting address=127.0.0.1:" + port);
            client.displayGuiScreen(new GuiConnecting(menu, client, "127.0.0.1", port));
            return;
        }
        if (!connecting || client.theWorld == null || client.thePlayer == null
            || client.getNetHandler() == null || client.isIntegratedServerRunning()) return;
        if (!opened) {
            boolean quests = ClientQuestState.INSTANCE.current().isPresent();
            boolean chapters = ClientChapterState.INSTANCE.current().isPresent();
            if (client.currentScreen != null || !quests || !chapters) {
                String state = "waiting world=remote questSync=" + quests + " chapterSync=" + chapters
                    + " screen=" + screenName(client);
                if (!state.equals(waiting)) {
                    log(state);
                    waiting = state;
                }
                return;
            }
            var input = (InputEventHandler) InputEventHandler.getKeybindManager();
            boolean handled = input.onKeyInput(Keyboard.KEY_B, 0, 1, -1);
            input.onKeyInput(Keyboard.KEY_B, 0, 0, 0);
            opened = true;
            log("world=remote questSync=published chapterSync=published pressB=" + handled
                + " screen=" + screenName(client));
            if (!handled || !(client.currentScreen instanceof FrameSource)) stop(client);
            return; // The next frame is the first one rendered with the quest book open.
        }
        try {
            Frame frame = client.currentScreen instanceof FrameSource screen ? screen.bqEvidence$frame() : null;
            if (frame == null) throw new IOException("Quest-line page is missing");
            if (clicks()) {
                if (QuestClickEvidence.afterFrame(client, frame)) stop(client);
                return;
            }
            capture(client, frame, CAPTURES.get(captureIndex), new Properties());
            captureIndex++; // The next frame applies only its own mutation.
            if (captureIndex == CAPTURES.size()) stop(client);
        } catch (IOException failure) {
            log("ERROR " + failure);
            stop(client);
        }
    }

    static void capture(Minecraft client, Frame frame, String capture, Properties result) throws IOException {
        String name = "quest-book-" + capture + ".png";
        Path path = client.mcDataDir.toPath().resolve("screenshots").resolve(name).toAbsolutePath().normalize();
        if (Files.exists(path)) throw new IOException("Refusing to reuse " + path);
        ScreenShotHelper.func_74292_a(client.mcDataDir, name, client.displayWidth, client.displayHeight);
        if (!Files.isRegularFile(path) || Files.size(path) == 0) throw new IOException("Screenshot missing: " + path);

        ScaledResolution resolution = new ScaledResolution(client.gameSettings, client.displayWidth, client.displayHeight);
        result.setProperty("screen", screenName(client));
        result.setProperty("line", frame.line());
        result.setProperty("nodes", Integer.toString(frame.nodes()));
        result.setProperty("commands", Integer.toString(frame.commands()));
        result.setProperty("width", Integer.toString(client.displayWidth));
        result.setProperty("height", Integer.toString(client.displayHeight));
        result.setProperty("scale", Integer.toString(resolution.getScaleFactor()));
        result.setProperty("title", rect(frame.title()));
        result.setProperty("graph", rect(frame.graph()));
        try (var out = Files.newOutputStream(client.mcDataDir.toPath().resolve("gui-evidence-" + capture + ".properties"))) {
            result.store(out, null);
        }
        log("frame case=" + capture + " screen=" + screenName(client) + " commands=" + frame.commands()
            + " nodes=" + frame.nodes() + " line=\"" + frame.line() + "\"");
        log("screenshot path=" + path + " width=" + client.displayWidth + " height=" + client.displayHeight);
    }

    static String rect(CanvasRect rect) {
        return rect.x() + "," + rect.y() + "," + rect.width() + "," + rect.height();
    }

    private static String screenName(Minecraft client) {
        return client.currentScreen == null ? "(none)" : client.currentScreen.getClass().getName();
    }

    private static void stop(Minecraft client) {
        finished = true;
        client.shutdown();
    }

    static void log(String message) {
        System.out.println("[bq-evidence] " + message);
    }
}
