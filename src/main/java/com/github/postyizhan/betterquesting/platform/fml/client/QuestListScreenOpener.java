package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNone;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.client.gui.QuestBookmarks;
import com.github.postyizhan.betterquesting.client.gui2.GuiHome;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuestLines;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.net.InetSocketAddress;
import java.util.Locale;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/**
 * Opens the upstream-aligned {@code api2}/{@code gui2} quest book on the client main thread
 * (matching upstream {@code EventHandler.java:108-122}).
 */
public final class QuestListScreenOpener {
    private static QuestBookmarks questBookmarks;

    private QuestListScreenOpener() {
    }

    /**
     * Production entry point bound to the quest-book hotkey and item.
     *
     * @return {@code true} when a screen was handed to the client for display
     */
    public static boolean openQuestList() {
        Minecraft client = Minecraft.getMinecraft();
        if (client == null || client.theWorld == null || client.getNetHandler() == null) {
            return false;
        }
        NetClientHandler handler = client.getNetHandler();
        QuestEditClientWiring edits = QuestEditClientWiring.current(handler);
        if (edits != null) {
            edits.requestAccess();
        }
        StandardChannelClientWiring.requestScores();

        GuiScreen target = selectTargetScreen();
        if (target == null) {
            return false;
        }
        client.displayGuiScreen(target);
        return true;
    }

    static GuiScreen selectTargetScreen() {
        if (BQ_Settings.useBookmark && GuiHome.bookmark != null) {
            if (GuiHome.bookmark instanceof GuiScreenCanvas canvas) {
                canvas.setPreviousScreen(null);
            }
            return GuiHome.bookmark;
        }
        GuiScreen home = ThemeRegistry.INSTANCE.getGui(PresetGUIs.HOME, GArgsNone.NONE);
        if (home == null) {
            home = new GuiHome(null);
        }
        if (BQ_Settings.useBookmark && BQ_Settings.skipHome) {
            return new GuiQuestLines(home);
        }
        return home;
    }

    static QuestBookmarks.Profile bookmarks(Minecraft client, NetClientHandler handler, boolean integratedHost) {
        String player = client.getSession().getUsername();
        if (player == null || player.isBlank()) return null;
        String location;
        if (integratedHost) {
            var server = client.getIntegratedServer();
            if (server == null || server.getFolderName() == null) return null;
            location = "world:" + server.getFolderName();
        } else {
            var network = handler.getNetManager();
            if (network == null || !(network.getSocketAddress() instanceof InetSocketAddress address)) return null;
            location = "server:" + address.getHostString().toLowerCase(Locale.ROOT) + ":" + address.getPort();
        }
        if (questBookmarks == null) {
            questBookmarks = new QuestBookmarks(
                client.mcDataDir.toPath().resolve("config").resolve(QuestBookmarks.FILE_NAME));
        }
        return questBookmarks.profile(player, location);
    }
}
