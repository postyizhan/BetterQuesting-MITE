package com.github.postyizhan.betterquesting.api2.client.gui.misc;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.GuiButton;
import net.minecraft.GuiConfirmOpenLink;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Port of upstream {@code betterquesting.api2.client.gui.misc.URIHandlers} adapted to MITE 1.6.4
 * where {@code GuiConfirmOpenLink} handles Escape directly by displaying {@code parentScreen}.
 */
public final class URIHandlers {
    private static final Map<String, Predicate<URI>> HANDLERS = new ConcurrentHashMap<>();
    private static final Map<String, Function<URI, List<String>>> TOOLTIP_HANDLERS = new ConcurrentHashMap<>();

    static {
        register("http", new HttpHandler());
        register("https", new HttpHandler());
    }

    private URIHandlers() {
    }

    public static synchronized void register(String scheme, Predicate<URI> handler) {
        if (HANDLERS.containsKey(scheme)) throw new IllegalArgumentException("duplicate handler: " + scheme);
        HANDLERS.put(scheme, handler);
    }

    public static Predicate<URI> get(String scheme) {
        return scheme == null ? null : HANDLERS.get(scheme);
    }

    public static synchronized void registerTooltip(String scheme, Function<URI, List<String>> tooltipHandler) {
        if (TOOLTIP_HANDLERS.containsKey(scheme)) {
            throw new IllegalArgumentException("duplicate tooltip handler: " + scheme);
        }
        TOOLTIP_HANDLERS.put(scheme, tooltipHandler);
    }

    public static List<String> getTooltip(URI uri) {
        if (uri == null || uri.getScheme() == null) return null;
        Function<URI, List<String>> handler = TOOLTIP_HANDLERS.get(uri.getScheme());
        return handler != null ? handler.apply(uri) : null;
    }

    private static final class HttpHandler implements Predicate<URI> {
        @Override
        public boolean test(URI uri) {
            final Minecraft client = Minecraft.getMinecraft();
            if (client.gameSettings.chatLinksPrompt) {
                final GuiScreen oldScreen = client.currentScreen;
                client.displayGuiScreen(new GuiConfirmOpenLink(oldScreen, uri.toString(), 0, false) {
                    @Override
                    protected void actionPerformed(GuiButton button) {
                        if (button == null) return;
                        if (button.id == 2) {
                            copyLinkToClipboard();
                        } else if (button.id == 0) {
                            openUrl(uri);
                        }
                        client.displayGuiScreen(oldScreen);
                    }
                });
            } else {
                openUrl(uri);
            }
            return true;
        }

        private static void openUrl(URI uri) {
            try {
                Class<?> desktopClass = Class.forName("java.awt.Desktop");
                Object desktop = desktopClass.getMethod("getDesktop").invoke(null);
                desktopClass.getMethod("browse", URI.class).invoke(desktop, uri);
            } catch (Throwable throwable) {
                BetterQuestingMod.LOGGER.error("Couldn't open link {}", uri, throwable);
            }
        }
    }
}
