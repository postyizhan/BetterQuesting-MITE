package com.github.postyizhan.betterquesting.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.core.storage.AtomicFileStorage;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Persists client-side {@link BQ_Settings} flags to {@code config/betterquesting-client.json}
 * using {@link AtomicFileStorage} and Gson 2.2.2-compatible APIs only.
 */
public final class ClientSettingsStorage {
    public static final String FILE_NAME = "betterquesting-client.json";
    private static final JsonParser JSON_PARSER = new JsonParser();
    private static final AtomicFileStorage STORAGE = new AtomicFileStorage();
    private static Path configuredPath;
    private static Runnable syncListener;

    private ClientSettingsStorage() {
    }

    public static void setSyncListener(Runnable listener) {
        syncListener = listener;
    }

    public static void setPath(Path path) {
        configuredPath = path;
    }

    public static Path getPath() {
        return configuredPath;
    }

    public static void load(Path path) {
        configuredPath = path;
        loadFrom(path);
    }

    public static void save() {
        if (configuredPath != null) {
            saveTo(configuredPath);
        }
    }

    public static void loadFrom(Path path) {
        if (path == null) {
            return;
        }
        String raw;
        try {
            raw = Files.readString(path, StandardCharsets.UTF_8);
        } catch (NoSuchFileException ignored) {
            return;
        } catch (IOException ex) {
            BetterQuestingMod.LOGGER.warn("Failed to read client settings from {}; using defaults", path, ex);
            return;
        }
        JsonElement parsed;
        try {
            parsed = JSON_PARSER.parse(raw);
        } catch (RuntimeException ex) {
            BetterQuestingMod.LOGGER.warn("Corrupt client settings JSON in {}; using defaults", path, ex);
            return;
        }
        if (parsed == null || !parsed.isJsonObject()) {
            BetterQuestingMod.LOGGER.warn("Client settings root is not a JSON object in {}; using defaults", path);
            return;
        }
        JsonObject obj = parsed.getAsJsonObject();
        BQ_Settings.curTheme = readString(obj, "curTheme", BQ_Settings.curTheme);
        BQ_Settings.useBookmark = readBool(obj, "useBookmark", BQ_Settings.useBookmark);
        BQ_Settings.mouseBackButton = readBool(obj, "mouseBackButton", BQ_Settings.mouseBackButton);
        BQ_Settings.skipHome = readBool(obj, "skipHome", BQ_Settings.skipHome);
        BQ_Settings.lockTray = readBool(obj, "lockTray", BQ_Settings.lockTray);
        BQ_Settings.hideLockedQuestLines = readBool(obj, "hideLockedQuestLines", BQ_Settings.hideLockedQuestLines);
        BQ_Settings.viewMode = readBool(obj, "viewMode", BQ_Settings.viewMode);
        BQ_Settings.viewModeBtn = readBool(obj, "viewModeBtn", BQ_Settings.viewModeBtn);
        BQ_Settings.alwaysDrawImplicit = readBool(obj, "alwaysDrawImplicit", BQ_Settings.alwaysDrawImplicit);
        BQ_Settings.showDependencyArrows = readBool(obj, "showDependencyArrows", BQ_Settings.showDependencyArrows);
        BQ_Settings.animateDependencyArrows = readBool(obj, "animateDependencyArrows", BQ_Settings.animateDependencyArrows);
        BQ_Settings.forceMonochromeText = readBool(obj, "forceMonochromeText", BQ_Settings.forceMonochromeText);
        BQ_Settings.claimAllConfirmation = readBool(obj, "claimAllConfirmation", BQ_Settings.claimAllConfirmation);
        BQ_Settings.claimAllRandomChoice = readBool(obj, "claimAllRandomChoice", BQ_Settings.claimAllRandomChoice);
        BQ_Settings.zoomSpeed = clampFloat(readFloat(obj, "zoomSpeed", BQ_Settings.zoomSpeed), 0.1F, 5.0F);
        BQ_Settings.scrollMultiplier = clampFloat(readFloat(obj, "scrollMultiplier", BQ_Settings.scrollMultiplier), 0.1F, 10.0F);
        BQ_Settings.zoomInToCursor = readBool(obj, "zoomInToCursor", BQ_Settings.zoomInToCursor);
        BQ_Settings.zoomOutToCursor = readBool(obj, "zoomOutToCursor", BQ_Settings.zoomOutToCursor);
        BQ_Settings.questNotices = readBool(obj, "questNotices", BQ_Settings.questNotices);
        BQ_Settings.notificationStyle = readString(obj, "notificationStyle", BQ_Settings.notificationStyle);
        BQ_Settings.showNotificationIcon = readBool(obj, "showNotificationIcon", BQ_Settings.showNotificationIcon);
        BQ_Settings.notificationDuration = clampFloat(readFloat(obj, "notificationDuration", BQ_Settings.notificationDuration), 1.0F, 15.0F);
        BQ_Settings.notificationFadeIn = clampFloat(readFloat(obj, "notificationFadeIn", BQ_Settings.notificationFadeIn), 0.0F, 5.0F);
        BQ_Settings.notificationFadeOut = clampFloat(readFloat(obj, "notificationFadeOut", BQ_Settings.notificationFadeOut), 0.0F, 5.0F);
        BQ_Settings.notificationIconScale = clampFloat(readFloat(obj, "notificationIconScale", BQ_Settings.notificationIconScale), 0.5F, 8.0F);
        BQ_Settings.notificationIconOffsetY = clampInt(readInt(obj, "notificationIconOffsetY", BQ_Settings.notificationIconOffsetY), -100, 100);
        BQ_Settings.notificationTitleScale = clampFloat(readFloat(obj, "notificationTitleScale", BQ_Settings.notificationTitleScale), 0.0F, 8.0F);
        BQ_Settings.notificationSubtitleScale = clampFloat(readFloat(obj, "notificationSubtitleScale", BQ_Settings.notificationSubtitleScale), 0.0F, 8.0F);
        BQ_Settings.notificationIconAnimation = readString(obj, "notificationIconAnimation", BQ_Settings.notificationIconAnimation);
        BQ_Settings.notificationParticle = readString(obj, "notificationParticle", BQ_Settings.notificationParticle);
        BQ_Settings.notificationTitleOffsetX = clampInt(readInt(obj, "notificationTitleOffsetX", BQ_Settings.notificationTitleOffsetX), -1000, 1000);
        BQ_Settings.notificationTitleOffsetY = clampInt(readInt(obj, "notificationTitleOffsetY", BQ_Settings.notificationTitleOffsetY), -1000, 1000);
        BQ_Settings.notificationEffectTier = clampInt(readInt(obj, "notificationEffectTier", BQ_Settings.notificationEffectTier), 0, 6);
        BQ_Settings.notificationHintSeen = readBool(obj, "notificationHintSeen", BQ_Settings.notificationHintSeen);
        BQ_Settings.guiWidth = clampInt(readInt(obj, "guiWidth", BQ_Settings.guiWidth), -1, 4096);
        BQ_Settings.guiHeight = clampInt(readInt(obj, "guiHeight", BQ_Settings.guiHeight), -1, 4096);
        BQ_Settings.textWidthCorrection = clampFloat(readFloat(obj, "textWidthCorrection", BQ_Settings.textWidthCorrection), 0.01F, 10.0F);
        BQ_Settings.viewModeAllQuestLine = readBool(obj, "viewModeAllQuestLine", BQ_Settings.viewModeAllQuestLine);
        notifySyncListener();
    }

    private static void notifySyncListener() {
        Runnable listener = syncListener;
        if (listener != null) {
            listener.run();
        }
    }

    public static void saveTo(Path path) {
        if (path == null) {
            return;
        }
        try {
            STORAGE.write(path, out -> {
                JsonWriter w = new JsonWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
                w.setIndent("  ");
                w.beginObject();
                w.name("curTheme").value(nonNull(BQ_Settings.curTheme, "betterquesting:light"));
                w.name("useBookmark").value(BQ_Settings.useBookmark);
                w.name("mouseBackButton").value(BQ_Settings.mouseBackButton);
                w.name("skipHome").value(BQ_Settings.skipHome);
                w.name("lockTray").value(BQ_Settings.lockTray);
                w.name("hideLockedQuestLines").value(BQ_Settings.hideLockedQuestLines);
                w.name("viewMode").value(BQ_Settings.viewMode);
                w.name("viewModeBtn").value(BQ_Settings.viewModeBtn);
                w.name("alwaysDrawImplicit").value(BQ_Settings.alwaysDrawImplicit);
                w.name("showDependencyArrows").value(BQ_Settings.showDependencyArrows);
                w.name("animateDependencyArrows").value(BQ_Settings.animateDependencyArrows);
                w.name("forceMonochromeText").value(BQ_Settings.forceMonochromeText);
                w.name("claimAllConfirmation").value(BQ_Settings.claimAllConfirmation);
                w.name("claimAllRandomChoice").value(BQ_Settings.claimAllRandomChoice);
                w.name("zoomSpeed").value(finiteFloat(BQ_Settings.zoomSpeed, 1.25F));
                w.name("scrollMultiplier").value(finiteFloat(BQ_Settings.scrollMultiplier, 1.0F));
                w.name("zoomInToCursor").value(BQ_Settings.zoomInToCursor);
                w.name("zoomOutToCursor").value(BQ_Settings.zoomOutToCursor);
                w.name("questNotices").value(BQ_Settings.questNotices);
                w.name("notificationStyle").value(nonNull(BQ_Settings.notificationStyle, "title"));
                w.name("showNotificationIcon").value(BQ_Settings.showNotificationIcon);
                w.name("notificationDuration").value(finiteFloat(BQ_Settings.notificationDuration, 4.5F));
                w.name("notificationFadeIn").value(finiteFloat(BQ_Settings.notificationFadeIn, 0.5F));
                w.name("notificationFadeOut").value(finiteFloat(BQ_Settings.notificationFadeOut, 1.0F));
                w.name("notificationIconScale").value(finiteFloat(BQ_Settings.notificationIconScale, 4.0F));
                w.name("notificationIconOffsetY").value(BQ_Settings.notificationIconOffsetY);
                w.name("notificationTitleScale").value(finiteFloat(BQ_Settings.notificationTitleScale, 0.0F));
                w.name("notificationSubtitleScale").value(finiteFloat(BQ_Settings.notificationSubtitleScale, 0.0F));
                w.name("notificationIconAnimation").value(nonNull(BQ_Settings.notificationIconAnimation, "none"));
                w.name("notificationParticle").value(nonNull(BQ_Settings.notificationParticle, "none"));
                w.name("notificationTitleOffsetX").value(BQ_Settings.notificationTitleOffsetX);
                w.name("notificationTitleOffsetY").value(BQ_Settings.notificationTitleOffsetY);
                w.name("notificationEffectTier").value(BQ_Settings.notificationEffectTier);
                w.name("notificationHintSeen").value(BQ_Settings.notificationHintSeen);
                w.name("guiWidth").value(BQ_Settings.guiWidth);
                w.name("guiHeight").value(BQ_Settings.guiHeight);
                w.name("textWidthCorrection").value(finiteFloat(BQ_Settings.textWidthCorrection, 1.0F));
                w.name("viewModeAllQuestLine").value(BQ_Settings.viewModeAllQuestLine);
                w.endObject();
                w.flush();
            });
            notifySyncListener();
        } catch (IOException ex) {
            BetterQuestingMod.LOGGER.warn("Failed to save client settings to {}", path, ex);
        }
    }

    private static String nonNull(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static String readString(JsonObject obj, String key, String fallback) {
        if (!obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        JsonPrimitive p = el.getAsJsonPrimitive();
        return p.isString() ? p.getAsString() : fallback;
    }

    private static boolean readBool(JsonObject obj, String key, boolean fallback) {
        if (!obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        JsonPrimitive p = el.getAsJsonPrimitive();
        return p.isBoolean() ? p.getAsBoolean() : fallback;
    }

    private static float readFloat(JsonObject obj, String key, float fallback) {
        if (!obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        JsonPrimitive p = el.getAsJsonPrimitive();
        if (!p.isNumber()) return fallback;
        float v = p.getAsFloat();
        return Float.isFinite(v) ? v : fallback;
    }

    private static float finiteFloat(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static int readInt(JsonObject obj, String key, int fallback) {
        if (!obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        JsonPrimitive p = el.getAsJsonPrimitive();
        if (!p.isNumber()) return fallback;
        try {
            return p.getAsInt();
        } catch (NumberFormatException | ArithmeticException ex) {
            return fallback;
        }
    }

    private static float clampFloat(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
