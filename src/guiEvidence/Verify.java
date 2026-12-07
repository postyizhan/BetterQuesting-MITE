import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import javax.imageio.ImageIO;

/** Checks the default-theme screenshot of the Field Guide fixture using just the JDK. */
class Verify {
    private static final String SCREEN = "com.github.postyizhan.betterquesting.platform.fml.client.MiteCanvasScreen";
    private static final int TITLE_BACKGROUND = 0x282828;
    private static final int TITLE_TEXT = 0xffffff;
    private static final int GRAPH_BACKGROUND = 0x1a1a1a;
    private static final int NODE = 0x686868;
    private static final int COMPLETED_NODE = 0x779ac5;
    private static final String QUEST = "00000000-0000-0000-0000-000000000065";

    public static void main(String[] args) throws IOException {
        Properties frame = new Properties();
        try (var input = Files.newInputStream(Path.of(args[0]))) {
            frame.load(input);
        }
        int nodes = number(frame, "nodes");
        int commands = number(frame, "commands");
        if (!SCREEN.equals(frame.getProperty("screen")) || !"Field Guide".equals(frame.getProperty("line"))
            || nodes != 3 || commands < nodes) {
            throw new IllegalArgumentException("Unexpected quest-line frame: " + frame);
        }

        BufferedImage image = ImageIO.read(Path.of(args[1]).toFile());
        if (image == null || image.getWidth() != number(frame, "width") || image.getHeight() != number(frame, "height")) {
            throw new IllegalArgumentException("PNG dimensions do not match the recorded frame");
        }
        int scale = number(frame, "scale");
        Rectangle title = region(frame, "title", scale, image);
        // The right-hand half may contain controls. Sample the title label and its background.
        title.width = Math.min(title.width / 2, 100 * scale);
        Rectangle graph = region(frame, "graph", scale, image);
        int titleText = count(image, title, TITLE_TEXT, TITLE_TEXT);
        int titleBackground = count(image, title, TITLE_BACKGROUND, TITLE_BACKGROUND);
        int graphBackground = count(image, graph, GRAPH_BACKGROUND, GRAPH_BACKGROUND);
        int nodePixels = count(image, graph, NODE, COMPLETED_NODE);
        boolean titlePass = titleBackground >= area(title) / 2 && titleText >= 12 * scale * scale;
        boolean nodePass = graphBackground >= area(graph) / 2 && nodePixels >= nodes * 18 * 8 * scale * scale;

        System.out.printf("title=%s region=%s bg=%d/%d text=%d%n",
            verdict(titlePass), coordinates(title), titleBackground, area(title), titleText);
        System.out.printf("nodes=%s region=%s bg=%d/%d nodePixels=%d%n",
            verdict(nodePass), coordinates(graph), graphBackground, area(graph), nodePixels);
        // An input/metadata error is exit 1. Mutations must fail only their intended pixel assertion.
        if (!titlePass || !nodePass) System.exit(10 + (titlePass ? 0 : 1) + (nodePass ? 0 : 2));
        if (args.length == 3) verifyClick(frame, image, scale, args[2]);
    }

    private static void verifyClick(Properties frame, BufferedImage image, int scale, String capture) {
        require(capture.equals(frame.getProperty("clickCase")), "Unexpected capture: " + frame.getProperty("clickCase"));
        var title = region(frame, "detailTitle", scale, image);
        var button = region(frame, "claimButton", scale, image);
        int text = count(image, title, TITLE_TEXT, TITLE_TEXT);
        int background = count(image, title, TITLE_BACKGROUND, TITLE_BACKGROUND);
        int claimedPixels = count(image, button, COMPLETED_NODE, COMPLETED_NODE);
        int readyPixels = count(image, button, 0x404040, 0x536982);
        int requests = number(frame, "requests");
        int replies = number(frame, "replies");
        String selected = frame.getProperty("selected");
        String state = frame.getProperty("claimState");
        boolean detail = QUEST.equals(selected) && text >= 12 * scale * scale && background >= area(title) / 2;
        boolean claimed = requests == 1 && replies == 1 && "CLAIMED".equals(state)
            && QUEST.equals(frame.getProperty("replyQuest")) && "CLAIMED".equals(frame.getProperty("replyStatus"))
            && claimedPixels >= area(button) / 2;
        System.out.printf("detail=%s region=%s selected=%s bg=%d/%d text=%d%n",
            verdict(detail), coordinates(title), selected, background, area(title), text);
        System.out.printf("claim=%s region=%s state=%s requests=%d replies=%d readyPixels=%d claimedPixels=%d%n",
            verdict(claimed), coordinates(button), state, requests, replies, readyPixels, claimedPixels);

        if (capture.equals("click-before") || capture.equals("node-offset")) {
            require(selected.isEmpty() && text == 0 && "UNKNOWN".equals(state), "Unexpected detail before a node hit");
        } else if (capture.equals("detail") || capture.equals("claim-offset")) {
            require("READY".equals(state) && readyPixels >= area(button) / 2 && claimedPixels == 0,
                "Expected the enabled claim button");
        }
        if (!capture.equals("claimed")) require(requests == 0 && replies == 0, "Unexpected claim traffic");
        if (!capture.equals("click-before") && !detail) System.exit(14);
        if ((capture.equals("claim-offset") || capture.equals("claimed")) && !claimed) System.exit(15);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    private static int number(Properties frame, String key) {
        return Integer.parseInt(frame.getProperty(key));
    }

    private static Rectangle region(Properties frame, String key, int scale, BufferedImage image) {
        String[] values = frame.getProperty(key).split(",");
        Rectangle rect = new Rectangle(Integer.parseInt(values[0]) * scale, Integer.parseInt(values[1]) * scale,
            Integer.parseInt(values[2]) * scale, Integer.parseInt(values[3]) * scale);
        if (rect.width < 2 || rect.height < 1 || !new Rectangle(image.getWidth(), image.getHeight()).contains(rect)) {
            throw new IllegalArgumentException("Invalid screenshot region: " + key + "=" + rect);
        }
        return rect;
    }

    private static int count(BufferedImage image, Rectangle rect, int color, int alternate) {
        int pixels = 0;
        for (int y = rect.y; y < rect.y + rect.height; y++) {
            for (int x = rect.x; x < rect.x + rect.width; x++) {
                int rgb = image.getRGB(x, y);
                if (near(rgb, color) || near(rgb, alternate)) pixels++;
            }
        }
        return pixels;
    }

    private static boolean near(int rgb, int expected) {
        return Math.abs((rgb >> 16 & 255) - (expected >> 16 & 255)) <= 2
            && Math.abs((rgb >> 8 & 255) - (expected >> 8 & 255)) <= 2
            && Math.abs((rgb & 255) - (expected & 255)) <= 2;
    }

    private static int area(Rectangle rect) {
        return rect.width * rect.height;
    }

    private static String coordinates(Rectangle rect) {
        return rect.x + "," + rect.y + "," + rect.width + "," + rect.height;
    }

    private static String verdict(boolean pass) {
        return pass ? "PASS" : "FAIL";
    }
}
