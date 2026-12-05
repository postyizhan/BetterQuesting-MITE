package com.github.postyizhan.betterquesting.platform.fml;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;

/** Formats one bounded native S2C chat frame. The client needs only the precomputed counts and labels. */
final class ObservationStationDisplay {
    private static final String KEY_PREFIX = "betterquesting.observation_station.";
    private static final int MAX_ROWS = 24;
    private static final int MAX_LABEL_LENGTH = 80;

    private ObservationStationDisplay() {}

    static void sendStatus(ServerPlayer player, ObservationStationScan.Status status) {
        send(player, ObservationStationScan.Result.status(status));
    }

    static void send(ServerPlayer player, ObservationStationScan.Result result) {
        if (player.playerNetServerHandler != null && !player.playerNetServerHandler.isConnectionClosed()) {
            player.sendChatToPlayer(frame(result));
        }
    }

    static ChatMessageComponent frame(ObservationStationScan.Result result) {
        var message = ChatMessageComponent.createFromTranslationKey(KEY_PREFIX
            + result.status().name().toLowerCase(Locale.ROOT));
        Map<ItemLabel, Long> totals = new LinkedHashMap<>();
        for (ItemStack stack : result.stacks()) {
            var item = new ItemLabel(stack.itemID, stack.getItemSubtype(), label(stack));
            totals.merge(item, (long) stack.stackSize, Long::sum);
        }
        int shown = 0;
        for (var row : totals.entrySet()) {
            if (shown == MAX_ROWS) break;
            message.addText((shown == 0 ? " — " : ", ") + row.getValue() + " × " + row.getKey().name());
            shown++;
        }
        appendCount(message, "more", totals.size() - shown);
        appendCount(message, "out_of_bounds", result.outOfBounds());
        appendCount(message, "unloaded", result.unloaded());
        appendCount(message, "slot_limit", result.slotLimit());
        return message;
    }

    private static void appendCount(ChatMessageComponent message, String key, int count) {
        if (count > 0) message.addFormatted(KEY_PREFIX + key, count);
    }

    private static String label(ItemStack stack) {
        String name;
        try {
            name = stack.getDisplayName();
        } catch (RuntimeException invalidName) {
            name = null;
        }
        StringBuilder label = new StringBuilder();
        int limit = name == null ? 0 : Math.min(name.length(), MAX_LABEL_LENGTH);
        for (int offset = 0; offset < limit;) {
            int codePoint = name.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (offset > limit) break;
            if (codePoint == '§') {
                offset++; // Skip the Minecraft formatting code as well.
            } else if (!Character.isISOControl(codePoint) && Character.getType(codePoint) != Character.FORMAT
                && Character.getType(codePoint) != Character.SURROGATE) {
                label.appendCodePoint(codePoint);
            }
        }
        return label.isEmpty() ? "#" + stack.itemID + "/" + stack.getItemSubtype() : label.toString();
    }

    private record ItemLabel(int itemId, int subtype, String name) {}
}
