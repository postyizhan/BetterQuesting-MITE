package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.Minecraft;

/**
 * Client-side handler for {@code /bq_client show <quest_id>}
 * (upstream {@code betterquesting.commands.BQ_CommandClient} / {@code QuestCommandShow}).
 */
public final class BqClientCommandHandler {
    private BqClientCommandHandler() {
    }

    /**
     * Parses a {@code /bq_client} command line. Returns the quest UUID when it is a valid
     * {@code show <uuid>} invocation, or {@code null} otherwise.
     */
    public static UUID parseShowQuestId(String rawMessage) {
        if (rawMessage == null) return null;
        String trimmed = rawMessage.trim();
        String[] parts = trimmed.split("\\s+");
        if (parts.length != 3 || !"/bq_client".equalsIgnoreCase(parts[0])
            || !"show".equalsIgnoreCase(parts[1])) {
            return null;
        }
        try {
            return UUID.fromString(parts[2]);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static boolean tryHandle(String rawMessage) {
        if (rawMessage == null) return false;
        String trimmed = rawMessage.trim();
        if (!trimmed.equalsIgnoreCase("/bq_client") && !trimmed.toLowerCase(Locale.ROOT).startsWith("/bq_client ")) {
            return false;
        }
        UUID questId = parseShowQuestId(trimmed);
        Minecraft mc = Minecraft.getMinecraft();
        if (questId == null) {
            if (mc != null && mc.thePlayer != null) {
                mc.thePlayer.receiveChatMessage(
                    QuestTranslation.translate("betterquesting.msg.share_quest_invalid", trimmed));
            }
            return true;
        }
        IQuest quest = QuestViewContext.live().questDatabase().get(questId);
        if (quest == null) {
            if (mc != null && mc.thePlayer != null) {
                mc.thePlayer.receiveChatMessage(
                    QuestTranslation.translate("betterquesting.msg.share_quest_invalid", questId.toString()));
            }
            return true;
        }
        GuiScreenCanvas.openScreen(new GuiQuest(mc == null ? null : mc.currentScreen, questId));
        return true;
    }
}
