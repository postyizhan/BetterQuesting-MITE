package com.github.postyizhan.betterquesting.client.themes;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.SimpleLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlicedTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.GuiKey;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IGuiTheme;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IThemeRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.platform.fml.client.MiteResourceLocations;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.ResourceManagerReloadListener;

/**
 * Upstream {@code betterquesting.client.themes.ThemeRegistry} ported to MITE 1.6.4:
 * uses {@link ResourceKey} for all logical IDs, JDK SHA-256 for theme deduplication (no
 * {@code commons-codec}), injectable persistence hooks, and decoupled screen registration.
 */
public class ThemeRegistry implements IThemeRegistry, ResourceManagerReloadListener {
    public static final ThemeRegistry INSTANCE = new ThemeRegistry();

    private static final IGuiTexture NULL_TEXTURE = new SlicedTexture(
        PresetTexture.TX_NULL, new GuiRectangle(0, 0, 32, 32), new GuiPadding(8, 8, 8, 8));
    private static final IGuiLine NULL_LINE = new SimpleLine();
    private static final IGuiColor NULL_COLOR = new GuiColorStatic(0xFF000000);
    private static final JsonParser JSON_PARSER = new JsonParser();

    private final Map<ResourceKey, IGuiTexture> defTextures = new HashMap<>();
    private final Map<ResourceKey, IGuiLine> defLines = new HashMap<>();
    private final Map<ResourceKey, IGuiColor> defColors = new HashMap<>();
    private final Map<GuiKey<?>, Function<?, GuiScreen>> defGuis = new HashMap<>();

    private final Map<ResourceKey, IGuiTheme> themes = new HashMap<>();
    private final List<ResourceKey> loadedThemes = new ArrayList<>();
    private final Set<String> encounteredJsons = new HashSet<>();

    private Supplier<ResourceKey> savedThemeSupplier = () -> null;
    private Consumer<ResourceKey> onThemeChanged = ignored -> {
    };
    private IGuiTheme activeTheme = null;
    private boolean setup = false;

    public ThemeRegistry() {
        PresetTexture.registerTextures(this);
        PresetIcon.registerIcons(this);
        PresetLine.registerLines(this);
        PresetColor.registerColors(this);
    }

    public void setThemePersistence(Supplier<ResourceKey> savedSupplier, Consumer<ResourceKey> onChanged) {
        this.savedThemeSupplier = savedSupplier == null ? () -> null : savedSupplier;
        this.onThemeChanged = onChanged == null ? ignored -> { } : onChanged;
        this.setup = false;
    }

    @Override
    public void registerTheme(IGuiTheme theme) {
        if (theme == null || theme.getID() == null) {
            throw new NullPointerException("Cannot register null theme");
        }
        if (themes.containsKey(theme.getID())) {
            throw new IllegalArgumentException("Cannot register duplicate theme: " + theme.getID());
        }
        themes.put(theme.getID(), theme);
        invalidateParentCaches();
        if (activeTheme == null) setup = false;
    }

    @Override
    public void setDefaultTexture(ResourceKey key, IGuiTexture tex) {
        if (key == null || tex == null) {
            throw new NullPointerException("Tried to register a default theme texture with null arguments");
        }
        defTextures.put(key, tex);
    }

    @Override
    public void setDefaultLine(ResourceKey key, IGuiLine line) {
        if (key == null || line == null) {
            throw new NullPointerException("Tried to register a default theme line with null arguments");
        }
        defLines.put(key, line);
    }

    @Override
    public void setDefaultColor(ResourceKey key, IGuiColor color) {
        if (key == null || color == null) {
            throw new NullPointerException("Tried to register a default theme color with null arguments");
        }
        defColors.put(key, color);
    }

    @Override
    public <T> void setDefaultGui(GuiKey<T> key, Function<T, GuiScreen> func) {
        if (key == null || func == null) {
            throw new NullPointerException("Tried to register a default gui with null arguments");
        }
        defGuis.put(key, func);
    }

    public <T> void registerGui(GuiKey<T> key, Function<T, GuiScreen> func) {
        setDefaultGui(key, func);
    }

    @Override
    public void setTheme(ResourceKey id) {
        this.activeTheme = id == null ? null : themes.get(id);
        this.setup = true;
        onThemeChanged.accept(id);
    }

    @Override
    public IGuiTheme getTheme(ResourceKey key) {
        return key == null ? null : themes.get(key);
    }

    @Override
    public IGuiTheme getCurrentTheme() {
        if (!setup && this.activeTheme == null) {
            ResourceKey saved = savedThemeSupplier.get();
            this.activeTheme = saved == null ? null : this.getTheme(saved);
            setup = true;
        }
        return this.activeTheme;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        loadResourceThemes(manager);
    }

    @Override
    public void loadResourceThemes() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getResourceManager() == null) return;
        loadResourceThemes(mc.getResourceManager());
    }

    @SuppressWarnings("unchecked")
    public void loadResourceThemes(ResourceManager resManager) {
        clearLoadedThemes();

        for (Object rawDomain : resManager.getResourceDomains()) {
            String domain = String.valueOf(rawDomain);
            if ("bq_standard".equals(domain) || "questbook".equals(domain) || "cb4bq".equalsIgnoreCase(domain)) {
                continue;
            }
            ResourceLocation res = MiteResourceLocations.unverified(domain, "bq_themes.json");
            List<Resource> list;
            try {
                list = (List<Resource>) resManager.getAllResources(res);
            } catch (Exception ignored) {
                continue;
            }
            if (list == null) continue;
            for (Resource resource : list) {
                try (InputStream is = resource.getInputStream()) {
                    String jsonStr = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                    loadThemesFromJson(jsonStr, domain);
                } catch (IOException | RuntimeException e) {
                    BetterQuestingMod.LOGGER.error("Error reading bq_themes.json from {}", domain, e);
                }
            }
        }
        invalidateParentCaches();
    }

    /** Headless entry point for loading one {@code bq_themes.json} document. Returns loaded theme count. */
    public int loadThemesFromJson(String jsonStr, String domain) {
        if (jsonStr == null || jsonStr.isEmpty()) return 0;
        String safeDomain = (domain == null || domain.isBlank()) ? BetterQuestingConstants.RESOURCE_DOMAIN : domain;
        String signature = sha256Hex(jsonStr);
        if (!encounteredJsons.add(signature)) {
            return 0;
        }
        JsonElement parsed = JSON_PARSER.parse(jsonStr);
        if (parsed == null || !parsed.isJsonArray()) return 0;
        JsonArray jAry = parsed.getAsJsonArray();

        int added = 0;
        for (int i = 0; i < jAry.size(); i++) {
            JsonElement je = jAry.get(i);
            if (!je.isJsonObject()) {
                BetterQuestingMod.LOGGER.warn("Invalid theme entry at index {} in {}", i, safeDomain);
                continue;
            }
            JsonObject jThm = je.getAsJsonObject();
            if (jThm.has("themeType")) {
                BetterQuestingMod.LOGGER.warn("Ignoring obsolete theme entry {} in {}", i, safeDomain);
                continue;
            }

            ResourceKey parentID = parseParentId(jThm);
            String themeName = GuiJsonHelper.getString(jThm, "themeName", "Unnamed Theme");
            String idRaw = GuiJsonHelper.getString(jThm, "themeID", themeName)
                .toLowerCase(Locale.ROOT)
                .trim()
                .replace(' ', '_');
            if (!idRaw.contains(":")) idRaw = safeDomain + ":" + idRaw;
            ResourceKey themeId = ResourceKey.parse(idRaw);

            int suffix = 0;
            while (themes.containsKey(themeId)) {
                themeId = ResourceKey.parse(idRaw + suffix++);
            }

            ResourceTheme resTheme = new ResourceTheme(this, parentID, themeId, themeName);
            loadTextures(resTheme, GuiJsonHelper.getObject(jThm, "textures"), themeName, safeDomain);
            loadColors(resTheme, GuiJsonHelper.getObject(jThm, "colors"), themeName, safeDomain);
            loadLines(resTheme, GuiJsonHelper.getObject(jThm, "lines"), themeName, safeDomain);

            themes.put(resTheme.getID(), resTheme);
            loadedThemes.add(resTheme.getID());
            added++;
        }
        invalidateParentCaches();
        return added;
    }

    public void clearLoadedThemes() {
        for (ResourceKey id : loadedThemes) {
            themes.remove(id);
        }
        loadedThemes.clear();
        encounteredJsons.clear();
        activeTheme = null;
        setup = false;
    }

    private static ResourceKey parseParentId(JsonObject themeObj) {
        if (!themeObj.has("themeParent")) return null;
        String raw = GuiJsonHelper.getString(themeObj, "themeParent", "").trim();
        if (raw.isEmpty() || "none".equalsIgnoreCase(raw) || "minecraft:null".equalsIgnoreCase(raw)) {
            return null;
        }
        return ResourceKey.parse(raw);
    }

    private static void loadTextures(ResourceTheme resTheme, JsonObject root, String themeName, String domain) {
        for (Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject jo = entry.getValue().getAsJsonObject();
            ResourceKey typeID = ResourceKey.parse(GuiJsonHelper.getString(jo, "textureType", ""));
            IFactoryData<IGuiTexture, JsonObject> factory = ResourceRegistry.INSTANCE.getTexReg().getFactory(typeID);
            if (factory == null) {
                BetterQuestingMod.LOGGER.error("Unknown texture type {} for theme {} in {}", typeID, themeName, domain);
                continue;
            }
            IGuiTexture loaded = factory.loadFromData(jo);
            if (loaded == null) {
                BetterQuestingMod.LOGGER.error("Failed to load texture type {} for theme {} in {}", typeID, themeName, domain);
                continue;
            }
            resTheme.setTexture(ResourceKey.parse(entry.getKey()), loaded);
        }
    }

    private static void loadColors(ResourceTheme resTheme, JsonObject root, String themeName, String domain) {
        for (Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject jo = entry.getValue().getAsJsonObject();
            ResourceKey typeID = ResourceKey.parse(GuiJsonHelper.getString(jo, "colorType", ""));
            IFactoryData<IGuiColor, JsonObject> factory = ResourceRegistry.INSTANCE.getColorReg().getFactory(typeID);
            if (factory == null) {
                BetterQuestingMod.LOGGER.error("Unknown color type {} for theme {} in {}", typeID, themeName, domain);
                continue;
            }
            IGuiColor loaded = factory.loadFromData(jo);
            if (loaded == null) {
                BetterQuestingMod.LOGGER.error("Failed to load color type {} for theme {} in {}", typeID, themeName, domain);
                continue;
            }
            resTheme.setColor(ResourceKey.parse(entry.getKey()), loaded);
        }
    }

    private static void loadLines(ResourceTheme resTheme, JsonObject root, String themeName, String domain) {
        for (Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject jo = entry.getValue().getAsJsonObject();
            ResourceKey typeID = ResourceKey.parse(GuiJsonHelper.getString(jo, "lineType", ""));
            IFactoryData<IGuiLine, JsonObject> factory = ResourceRegistry.INSTANCE.getLineReg().getFactory(typeID);
            if (factory == null) {
                BetterQuestingMod.LOGGER.error("Unknown line type {} for theme {} in {}", typeID, themeName, domain);
                continue;
            }
            IGuiLine loaded = factory.loadFromData(jo);
            if (loaded == null) {
                BetterQuestingMod.LOGGER.error("Failed to load line type {} for theme {} in {}", typeID, themeName, domain);
                continue;
            }
            resTheme.setLine(ResourceKey.parse(entry.getKey()), loaded);
        }
    }

    private void invalidateParentCaches() {
        for (IGuiTheme theme : themes.values()) {
            if (theme instanceof ResourceTheme rt) {
                rt.invalidateParentCache();
            }
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException unreachable) {
            throw new IllegalStateException("SHA-256 unavailable", unreachable);
        }
    }

    @Override
    public IGuiTexture getTexture(ResourceKey key) {
        if (key == null) return NULL_TEXTURE;
        IGuiTexture tex = null;
        IGuiTheme current = getCurrentTheme();
        if (current != null) tex = current.getTexture(key);
        if (tex == null) tex = defTextures.get(key);
        return tex == null ? NULL_TEXTURE : tex;
    }

    @Override
    public IGuiLine getLine(ResourceKey key) {
        if (key == null) return NULL_LINE;
        IGuiLine line = null;
        IGuiTheme current = getCurrentTheme();
        if (current != null) line = current.getLine(key);
        if (line == null) line = defLines.get(key);
        return line == null ? NULL_LINE : line;
    }

    @Override
    public IGuiColor getColor(ResourceKey key) {
        if (key == null) return NULL_COLOR;
        IGuiColor color = null;
        IGuiTheme current = getCurrentTheme();
        if (current != null) color = current.getColor(key);
        if (color == null) color = defColors.get(key);
        return color == null ? NULL_COLOR : color;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> GuiScreen getGui(GuiKey<T> key, T args) {
        if (key == null) return null;
        Function<T, GuiScreen> func = null;
        IGuiTheme current = getCurrentTheme();
        if (current != null) func = current.getGui(key);
        if (func == null) func = (Function<T, GuiScreen>) defGuis.get(key);
        return func == null ? null : func.apply(args);
    }

    @Override
    public List<IGuiTheme> getAllThemes() {
        List<IGuiTheme> sorted = new ArrayList<>(themes.values());
        sorted.sort(Comparator.naturalOrder());
        return sorted;
    }

    @Override
    public ResourceKey[] getKnownTextures() {
        return defTextures.keySet().toArray(new ResourceKey[0]);
    }

    @Override
    public ResourceKey[] getKnownColors() {
        return defColors.keySet().toArray(new ResourceKey[0]);
    }

    @Override
    public ResourceKey[] getKnownLines() {
        return defLines.keySet().toArray(new ResourceKey[0]);
    }

    @Override
    public GuiKey<?>[] getKnownGuis() {
        return defGuis.keySet().toArray(new GuiKey[0]);
    }
}
