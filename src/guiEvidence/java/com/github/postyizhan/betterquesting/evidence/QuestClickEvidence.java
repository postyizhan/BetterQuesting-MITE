package com.github.postyizhan.betterquesting.evidence;

import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession.State;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout.ScreenRect;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.Minecraft;
import org.lwjgl.input.Mouse;

/** Runs on the client thread. The normal GUI input loop consumes every queued event. */
public final class QuestClickEvidence {
    public static final UUID QUEST = new UUID(0, 101);
    private static final long WAIT_NANOS = TimeUnit.SECONDS.toNanos(12);
    private static final int EVENT_BYTES = 2 * Byte.BYTES + 3 * Integer.BYTES + Long.BYTES;

    private enum Step { BOOK, NODE_OFFSET, DETAIL, CLAIM_OFFSET, CLAIMED }

    private record Click(int x, int rawY, int offset, long time) {}

    private static Step step = Step.BOOK;
    private static Click click;
    private static int delivered;
    private static int nodeX;
    private static int nodeY;
    private static UUID selected;
    private static CanvasRect title;
    private static CanvasRect claim;
    private static State state;
    private static int requests;
    private static int replies;
    private static RewardClaimResult reply;

    private QuestClickEvidence() {}

    public static void observeGraph(CanvasRect bounds, ScreenRect node, UUID selection) {
        if (node == null) throw new IllegalStateException("Fixture node is missing");
        nodeX = (int) Math.round(Math.max(bounds.x(), node.x()));
        nodeY = (int) Math.round(node.y() + node.height() / 2);
        if (!bounds.contains(nodeX, nodeY)) throw new IllegalStateException("Fixture node is outside the graph");
        selected = selection;
    }

    public static void observeDetail(CanvasRect titleBounds, CanvasRect claimBounds, State claimState) {
        title = titleBounds;
        claim = claimBounds;
        state = claimState;
    }

    public static void sent(RewardClaimRequest request) {
        if (GuiEvidence.clicks()) {
            requests++;
            GuiEvidence.log("claim request step=" + step + " quest=" + request.questId());
        }
    }

    public static void received(RewardClaimResult result) {
        if (GuiEvidence.clicks()) {
            replies++;
            reply = result;
            GuiEvidence.log("claim reply step=" + step + " quest=" + result.questId() + " status=" + result.status());
        }
    }

    public static int deliver(int x) {
        if (!GuiEvidence.clicks() || click == null || Mouse.getEventNanoseconds() != click.time()) return x;
        boolean press = Mouse.getEventButtonState();
        if (Mouse.getEventButton() != 0 || x != click.x() || Mouse.getEventY() != click.rawY()
            || delivered != (press ? 0 : 1)) {
            throw new IllegalStateException("Unexpected LWJGL click dispatch at step " + step);
        }
        delivered++;
        GuiEvidence.log("dispatch step=" + step + " action=" + (press ? "press" : "release")
            + " x=" + x + " deliveredX=" + (x + click.offset()));
        return x + click.offset();
    }

    static boolean afterFrame(Minecraft client, GuiEvidence.Frame frame) throws IOException {
        if (title == null) throw new IOException("Quest detail pane did not render");
        if (click != null) {
            if (System.nanoTime() - click.time() >= WAIT_NANOS) {
                throw new IOException("Timed out at " + step + " dispatch=" + delivered + " selected=" + selected
                    + " state=" + state + " requests=" + requests + " replies=" + replies);
            }
            if (delivered < 2) return false;
        }
        switch (step) {
            case BOOK -> {
                capture(client, frame, "click-before");
                queue(client, Step.NODE_OFFSET, nodeX, nodeY, -1);
            }
            case NODE_OFFSET -> {
                capture(client, frame, "node-offset");
                queue(client, Step.DETAIL, nodeX, nodeY, 0);
            }
            case DETAIL -> {
                if (state != State.READY) return false;
                capture(client, frame, "detail");
                queue(client, Step.CLAIM_OFFSET, claim.x(), claim.y() + claim.height() / 2, -1);
            }
            case CLAIM_OFFSET -> {
                capture(client, frame, "claim-offset");
                queue(client, Step.CLAIMED, claim.x(), claim.y() + claim.height() / 2, 0);
            }
            case CLAIMED -> {
                if (reply == null) return false;
                capture(client, frame, "claimed");
                return true;
            }
        }
        return false;
    }

    private static void queue(Minecraft client, Step next, int x, int y, int offset) throws IOException {
        if (!Mouse.isCreated() || Mouse.isGrabbed() || Mouse.EVENT_SIZE != EVENT_BYTES) {
            throw new IOException("Expected ungrabbed LWJGL 2 mouse input");
        }
        var screen = client.currentScreen;
        if (x < 0 || x >= screen.width || y < 0 || y >= screen.height) {
            throw new IOException("Click outside GUI: " + x + "," + y);
        }
        // Invert GuiScreen.handleMouseInput's integer scaling and bottom-origin LWJGL Y coordinate.
        int rawX = (x * client.displayWidth + screen.width - 1) / screen.width;
        int fromBottom = screen.height - y - 1;
        int rawY = (fromBottom * client.displayHeight + screen.height - 1) / screen.height;
        var events = mouseReadBuffer();
        if (events.capacity() - events.remaining() < 2 * EVENT_BYTES) {
            throw new IOException("No room for a click pair in the LWJGL mouse buffer");
        }
        long time = System.nanoTime();
        events.compact();
        for (byte down : new byte[] {1, 0}) {
            events.put((byte) 0).put(down).putInt(rawX).putInt(rawY).putInt(0).putLong(time);
        }
        events.flip();
        click = new Click(x, rawY, offset, time);
        delivered = 0;
        step = next;
        GuiEvidence.log("queue step=" + next + " gui=" + x + "," + y + " raw=" + rawX + "," + rawY
            + " offsetX=" + offset + " lwjgl=" + org.lwjgl.Sys.getVersion());
    }

    private static ByteBuffer mouseReadBuffer() throws IOException {
        try {
            var field = Mouse.class.getDeclaredField("readBuffer");
            field.setAccessible(true);
            return (ByteBuffer) field.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new IOException("LWJGL Mouse.readBuffer is unavailable", failure);
        }
    }

    private static void capture(Minecraft client, GuiEvidence.Frame frame, String name) throws IOException {
        var metadata = new Properties();
        metadata.setProperty("clickCase", name);
        metadata.setProperty("detailTitle", GuiEvidence.rect(title));
        metadata.setProperty("claimButton", GuiEvidence.rect(claim));
        metadata.setProperty("selected", selected == null ? "" : selected.toString());
        metadata.setProperty("claimState", state.name());
        metadata.setProperty("requests", Integer.toString(requests));
        metadata.setProperty("replies", Integer.toString(replies));
        metadata.setProperty("replyQuest", reply == null ? "" : reply.questId().toString());
        metadata.setProperty("replyStatus", reply == null ? "" : reply.status().name());
        GuiEvidence.capture(client, frame, name, metadata);
    }
}
