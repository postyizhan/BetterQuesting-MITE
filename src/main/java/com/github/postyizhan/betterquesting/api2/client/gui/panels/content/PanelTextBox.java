package com.github.postyizhan.betterquesting.api2.client.gui.panels.content;

import static com.github.postyizhan.betterquesting.api.storage.BQ_Settings.textWidthCorrection;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestHoverRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestTooltipRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.URIHandlers;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import com.github.postyizhan.betterquesting.client.util.GuiTextToggles;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Scanner;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.MathHelper;
import net.minecraft.Minecraft;
import org.lwjgl.opengl.GL11;

/**
 * Rich text box with BBCode-style formatting, URLs, quest links, and custom text interactions.
 * Ported from upstream {@code PanelTextBox} using {@link ResourceKey} instead of
 * {@code ResourceLocation} and a decoupled {@link Consumer}&lt;{@link UUID}&gt; quest navigator.
 */
public class PanelTextBox implements IGuiPanel {
    private static final Pattern TOKEN_DELIMITER = Pattern.compile("(?=\\[)|(?=§.)|(?<=])|(?<=§.)");
    private static final Pattern COLOUR_FORMATTING_CODE_PATTERN = Pattern.compile("§[0-9a-fxgq]");
    private static final Pattern IMAGE_TAG_PATTERN = Pattern.compile("\\[img height=[1-9]\\d*] *.*?:.*? *\\[/img]");
    private static final String FORMATTING_CODE_RESET = "§r";

    private static final String DEFAULT_URL_PROTOCOL = "https";
    private static final String INTERACTION_SCHEME = "bqinteraction";
    private static final int QUEST_DESCRIPTION_TOOLTIP_WIDTH = 180;
    private static final int QUEST_DESCRIPTION_TOOLTIP_LINES = 2;
    private static final Map<ResourceKey, Function<String, String>> textProcessors = new LinkedHashMap<>();
    private static final Map<ResourceKey, TextInteraction> textInteractions = new LinkedHashMap<>();
    private static volatile Supplier<IQuestDatabase> questDatabaseProvider = () -> QuestDatabase.INSTANCE;

    static {
        QuestTooltipRegistry.register((target, tooltip) -> {
            if (!(target instanceof UUID questId)) return;

            IQuest quest = resolveQuest(questId);
            if (quest == null) return;

            tooltip.add(formatTooltipText(QuestTranslation.translateQuestName(questId, quest)));
            String description = formatTooltipText(QuestTranslation.translateQuestDescription(questId, quest));
            if (description != null && !description.isBlank()) {
                FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
                List<String> descriptionLines = RenderUtils
                    .splitString(description, QUEST_DESCRIPTION_TOOLTIP_WIDTH, fontRenderer);
                int lineCount = Math.min(QUEST_DESCRIPTION_TOOLTIP_LINES, descriptionLines.size());
                for (int i = 0; i < lineCount; i++) {
                    tooltip.add(EnumChatFormatting.GRAY + descriptionLines.get(i));
                }
                if (descriptionLines.size() > QUEST_DESCRIPTION_TOOLTIP_LINES) {
                    tooltip.add(EnumChatFormatting.GRAY + "...");
                }
            }
            tooltip
                .add(EnumChatFormatting.GRAY + QuestTranslation.translate("betterquesting.tooltip.quest_link.click"));
        });
    }

    private final GuiRectText transform;
    private final List<LinkRange> linkRanges = new ArrayList<>();
    private final List<HotZone> hotZones = new ArrayList<>();
    private boolean enabled = true;

    private Consumer<UUID> questNavigator;
    private String text = "";
    private boolean shadow = false;
    private IGuiColor color = new GuiColorStatic(255, 255, 255, 255);
    private final boolean autoFit;
    private int align = 0;
    private int fontScale = 12;

    private int lines = 1;
    private boolean hyperlinkAware;

    public PanelTextBox(IGuiRect rect, String text) {
        this(rect, text, false);
    }

    public PanelTextBox(IGuiRect rect, String text, boolean autoFit) {
        this(rect, text, autoFit, false);
    }

    public PanelTextBox(IGuiRect rect, String text, boolean autoFit, boolean hyperlinkAware) {
        this.transform = new GuiRectText(rect, autoFit);
        this.autoFit = autoFit;
        this.hyperlinkAware = hyperlinkAware;
        this.setText(text);
    }

    public boolean isHyperlinkAware() {
        return hyperlinkAware;
    }

    public PanelTextBox setHyperlinkAware(boolean hyperlinkAware) {
        this.hyperlinkAware = hyperlinkAware;
        bakeHotZones(null);
        return this;
    }

    public PanelTextBox setText(String text) {
        text = processText(text == null ? "" : text);
        if (hyperlinkAware) {
            StringBuilder textBuilder = new StringBuilder();
            linkRanges.clear();

            int currLinkStart = -1;
            Deque<FormattingTag.TagInstance> tags = new ArrayDeque<>();
            try (Scanner scanner = new Scanner(text).useDelimiter(TOKEN_DELIMITER)) {
                while (scanner.hasNext()) {
                    String token = scanner.next();
                    if (token.equals(FORMATTING_CODE_RESET)) {
                        textBuilder.append(FORMATTING_CODE_RESET);
                        tags.descendingIterator()
                            .forEachRemaining(t -> textBuilder.append(t.getTag().getColourFormattingString()));
                        tags.descendingIterator()
                            .forEachRemaining(t -> textBuilder.append(t.getTag().getTextFormattingString()));
                        continue;
                    } else if (COLOUR_FORMATTING_CODE_PATTERN.matcher(token).matches()) {
                        textBuilder.append(token);
                        tags.descendingIterator()
                            .forEachRemaining(t -> textBuilder.append(t.getTag().getTextFormattingString()));
                        continue;
                    }

                    Optional<FormattingTag.TagInstance> openingTagOptional = FormattingTag.parseOpeningTag(token);
                    if (openingTagOptional.isPresent()) {
                        FormattingTag.TagInstance openingTag = openingTagOptional.get();
                        tags.push(openingTag);
                        textBuilder.append(openingTag.getTag().getColourFormattingString());
                        tags.descendingIterator()
                            .forEachRemaining(t -> textBuilder.append(t.getTag().getTextFormattingString()));

                        if (openingTag.getTag() == FormattingTag.URL
                            || openingTag.getTag() == FormattingTag.QUESTLINK) {
                            currLinkStart = textBuilder.length();
                        }
                        continue;
                    }

                    Optional<FormattingTag> closingTagOptional = FormattingTag.parseClosingTag(token);
                    if (closingTagOptional.isPresent()) {
                        FormattingTag closingTag = closingTagOptional.get();
                        if (!tags.isEmpty() && closingTag == tags.peek().getTag()) {
                            FormattingTag.TagInstance openingTag = tags.pop();
                            if (closingTag == FormattingTag.URL && currLinkStart >= 0) {
                                String url = openingTag.getParams()
                                    .getOrDefault("link", textBuilder.substring(currLinkStart));
                                linkRanges.add(new LinkRange(currLinkStart, textBuilder.length(), url));
                                currLinkStart = -1;
                            } else if (closingTag == FormattingTag.QUESTLINK && currLinkStart >= 0) {
                                String linkText = textBuilder.substring(currLinkStart);
                                String[] questNameID = linkText.split(" ", 2);

                                String displayText;
                                UUID questUUID = null;
                                try {
                                    questUUID = UuidConverter.decodeUuid(questNameID[0]);
                                    IQuest linkedQuest = resolveQuest(questUUID);
                                    if (linkedQuest == null) throw new IllegalArgumentException("quest not found");
                                    displayText = linkText.contains(" ") ? questNameID[1]
                                        : QuestTranslation.translateQuestName(questUUID, linkedQuest);
                                } catch (Exception e) {
                                    questUUID = null;
                                    displayText = "§4§lQuest Not Found§4§l";
                                }

                                String formattedDisplayText = applyQuestLinkUnderline(displayText);
                                if (questUUID != null) {
                                    linkRanges.add(new LinkRange(
                                        currLinkStart,
                                        currLinkStart + formattedDisplayText.length(),
                                        questUUID));
                                }
                                textBuilder.replace(currLinkStart, textBuilder.length(), formattedDisplayText);
                                currLinkStart = -1;
                            }

                            textBuilder.append(FORMATTING_CODE_RESET);
                            tags.descendingIterator()
                                .forEachRemaining(t -> textBuilder.append(t.getTag().getColourFormattingString()));
                            tags.descendingIterator()
                                .forEachRemaining(t -> textBuilder.append(t.getTag().getTextFormattingString()));
                        }
                        continue;
                    }

                    textBuilder.append(token);
                }
            }

            this.text = textBuilder.toString();
        } else {
            this.text = text;
        }

        FontRenderer fr = currentFontRenderer();
        if (fr == null) {
            return this;
        }
        IGuiRect bounds = this.getTransform();

        float scale = fontScale / 12F;
        int wrapWidth = (int) Math.floor(bounds.getWidth() / scale / textWidthCorrection);
        List<String> sl = wrapWidth > 0 ? RenderUtils.splitStringWithoutFormat(this.text, wrapWidth, fr) : List.of();
        if (autoFit) {
            lines = sl.size() - 1;
            this.transform.h = (int) Math.floor(fr.FONT_HEIGHT * sl.size() * scale);
        } else {
            lines = (int) Math.floor(bounds.getHeight() / (fr.FONT_HEIGHT * scale)) - 1;
        }
        bakeHotZones(sl);

        return this;
    }

    public String getText() {
        return text;
    }

    public void setQuestNavigator(Consumer<UUID> questNavigator) {
        this.questNavigator = questNavigator;
    }

    public static void setQuestDatabaseProvider(Supplier<IQuestDatabase> provider) {
        questDatabaseProvider = Objects.requireNonNull(provider, "provider");
    }

    private static IQuest resolveQuest(UUID questId) {
        IQuestDatabase db = questDatabaseProvider.get();
        return db == null ? null : db.get(questId);
    }

    public static synchronized void registerTextProcessor(ResourceKey id, Function<String, String> textProcessor) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(textProcessor, "textProcessor");
        if (textProcessors.containsKey(id)) throw new IllegalArgumentException("duplicate text processor: " + id);
        textProcessors.put(id, textProcessor);
    }

    public static synchronized void registerTextInteraction(ResourceKey id, TextInteraction textInteraction) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(textInteraction, "textInteraction");
        if (textInteractions.containsKey(id)) throw new IllegalArgumentException("duplicate text interaction: " + id);
        textInteractions.put(id, textInteraction);
    }

    public static String createInteractiveText(ResourceKey interactionId, String target, String text) {
        Objects.requireNonNull(interactionId, "interactionId");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(text, "text");
        String payload = interactionId + "\u0000" + target;
        String encodedPayload = Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return "[url link=" + INTERACTION_SCHEME + ":" + encodedPayload + "]" + text + "[/url]";
    }

    private static synchronized String processText(String text) {
        String processedText = text;
        for (Function<String, String> textProcessor : textProcessors.values()) {
            processedText = Objects.requireNonNull(textProcessor.apply(processedText), "text processor result");
        }
        return processedText;
    }

    private static String applyQuestLinkUnderline(String text) {
        String underline = FormattingTag.QUESTLINK.getTextFormattingString();
        StringBuilder formattedText = new StringBuilder(text.length() + underline.length());
        formattedText.append(underline);

        for (int i = 0; i < text.length();) {
            int tokenLength = TextFormattingUtils.getFormattingTokenLength(text, i);
            if (tokenLength <= 0) {
                formattedText.append(text.charAt(i++));
                continue;
            }
            formattedText.append(text, i, i + tokenLength);
            if (TextFormattingUtils.resetsTextFormatting(text, i)) formattedText.append(underline);
            i += tokenLength;
        }
        return formattedText.toString();
    }

    private static String formatTooltipText(String text) {
        String displayedText = GuiTextToggles.applyMonochromeIfEnabled(
            IMAGE_TAG_PATTERN.matcher(text).replaceAll(""));
        return new PanelTextBox(new GuiRectangle(0, 0, 0, 0), displayedText, false, true).text;
    }

    public static String getPlainText(String text) {
        Objects.requireNonNull(text, "text");
        String escapedText = text.replace("\\&", "\uE000");
        String displayedText = GuiTextToggles.applyMonochromeIfEnabled(
            IMAGE_TAG_PATTERN.matcher(escapedText).replaceAll(""));
        PanelTextBox renderedText = new PanelTextBox(new GuiRectangle(0, 0, 0, 0), displayedText, false, true);
        StringBuilder plainText = new StringBuilder(renderedText.text.length());
        for (int i = 0; i < renderedText.text.length();) {
            int tokenLength = TextFormattingUtils.getFormattingTokenLength(renderedText.text, i);
            if (tokenLength <= 0) {
                plainText.append(renderedText.text.charAt(i++));
            } else {
                i += tokenLength;
            }
        }
        return plainText.toString().replace('\uE000', '&');
    }

    private static FontRenderer currentFontRenderer() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            return mc == null ? null : mc.fontRenderer;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private void bakeHotZones(List<String> lines) {
        hotZones.clear();
        if (!isHyperlinkAware()) return;
        if (text == null || text.isBlank()) return;
        FontRenderer fr = currentFontRenderer();
        if (fr == null) return;
        IGuiRect fullbox = getTransform();
        float scale = fontScale / 12F;
        int bw = (int) Math.floor(fullbox.getWidth() / scale / textWidthCorrection);
        if (bw <= 0) return;
        if (lines == null) {
            lines = RenderUtils.splitStringWithoutFormat(this.text, bw, fr);
        }
        int visibleLines = Math.min(lines.size(), Math.max(0, this.lines + 1));
        int textW = (int) Math.ceil(RenderUtils.getStringWidth(this.text, fr) * scale);
        int originX = 0;
        if (align == 2 && bw >= textW) {
            originX = bw - textW;
        } else if (align == 1 && bw >= textW) {
            originX = bw / 2 - textW / 2;
        }

        for (LinkRange urlRange : linkRanges) {
            Object url = urlRange.link;
            int start = urlRange.start;
            int end = urlRange.end;

            int currentPos = 0;
            boolean foundUrlStart = false;
            for (int lineIndex = 0; lineIndex < visibleLines; currentPos += lines.get(lineIndex++).length()) {
                String line = lines.get(lineIndex);
                int scaledY = Math.round((fr.FONT_HEIGHT * lineIndex) * scale);
                int scaledH = Math.max(1, Math.round(fr.FONT_HEIGHT * scale));
                if (!foundUrlStart) {
                    if (start < currentPos + line.length()) {
                        int left = Math.round((originX + RenderUtils.getStringWidth(line.substring(0, start - currentPos), fr)) * scale);
                        if (end <= currentPos + line.length()) {
                            int right = Math.round((originX + RenderUtils.getStringWidth(line.substring(0, end - currentPos), fr)) * scale);
                            GuiTransform location = new GuiTransform(
                                GuiAlign.FULL_BOX, left, scaledY, Math.max(1, right - left), scaledH, 0);
                            location.setParent(fullbox);
                            hotZones.add(new HotZone(location, url));
                            break;
                        }
                        foundUrlStart = true;
                        int right = Math.round((originX + RenderUtils.getStringWidth(line, fr)) * scale);
                        GuiTransform location = new GuiTransform(
                            GuiAlign.FULL_BOX, left, scaledY, Math.max(1, right - left), scaledH, 0);
                        location.setParent(fullbox);
                        hotZones.add(new HotZone(location, url));
                    }
                } else {
                    if (end <= currentPos + line.length()) {
                        int left = Math.round(originX * scale);
                        int right = Math.round((originX + RenderUtils.getStringWidth(line.substring(0, end - currentPos), fr)) * scale);
                        GuiTransform location = new GuiTransform(
                            GuiAlign.FULL_BOX, left, scaledY, Math.max(1, right - left), scaledH, 0);
                        location.setParent(fullbox);
                        hotZones.add(new HotZone(location, url));
                        break;
                    } else {
                        int left = Math.round(originX * scale);
                        int right = Math.round((originX + RenderUtils.getStringWidth(line, fr)) * scale);
                        GuiTransform location = new GuiTransform(
                            GuiAlign.FULL_BOX, left, scaledY, Math.max(1, right - left), scaledH, 0);
                        location.setParent(fullbox);
                        hotZones.add(new HotZone(location, url));
                    }
                }
            }
        }
    }

    public PanelTextBox setColor(IGuiColor color) {
        this.color = color;
        return this;
    }

    public PanelTextBox setAlignment(int align) {
        this.align = MathHelper.clamp_int(align, 0, 2);
        bakeHotZones(null);
        return this;
    }

    public PanelTextBox setFontSize(int size) {
        this.fontScale = size;
        bakeHotZones(null);
        return this;
    }

    public PanelTextBox enableShadow(boolean enable) {
        this.shadow = enable;
        return this;
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Override
    public void initPanel() {
        IGuiRect bounds = this.getTransform();
        FontRenderer fr = currentFontRenderer();
        if (fr == null) return;
        float scale = fontScale / 12F;
        int bw = (int) Math.floor(bounds.getWidth() / scale / textWidthCorrection);
        List<String> sl = bw > 0 ? RenderUtils.splitStringWithoutFormat(text, bw, fr) : List.of();
        if (!autoFit) {
            lines = (int) Math.floor(bounds.getHeight() / (fr.FONT_HEIGHT * scale)) - 1;
            bakeHotZones(sl);
            return;
        }

        lines = sl.size() - 1;
        bakeHotZones(sl);
        this.transform.h = (int) Math.floor(fr.FONT_HEIGHT * sl.size() * scale);
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        IGuiRect bounds = this.getTransform();
        FontRenderer fr = currentFontRenderer();
        if (fr == null) return;

        float s = fontScale / 12F;
        int w = (int) Math.ceil(RenderUtils.getStringWidth(text, fr) * s);
        int bw = (int) Math.floor(bounds.getWidth() / s / textWidthCorrection);
        if (bw <= 0) return;

        GL11.glPushMatrix();
        GL11.glTranslatef(bounds.getX(), bounds.getY(), 1);
        GL11.glScalef(s, s, 1F);

        if (align == 2 && bw >= w) {
            RenderUtils.drawSplitString(fr, text, bw - w, 0, bw, color.getRGB(), shadow, 0, lines);
        } else if (align == 1 && bw >= w) {
            RenderUtils.drawSplitString(fr, text, bw / 2 - w / 2, 0, bw, color.getRGB(), shadow, 0, lines);
        } else {
            RenderUtils.drawSplitString(fr, text, 0, 0, bw, color.getRGB(), shadow, 0, lines);
        }

        if (BQ_Settings.urlDebug) {
            for (int i = 0; i < hotZones.size(); i++) {
                RenderUtils.drawHighlightBox(
                    hotZones.get(i).location,
                    new GuiColorStatic(i % 3 == 0 ? 255 : 0, i % 3 == 1 ? 255 : 0, i % 3 == 2 ? 255 : 0, 255));
            }
        }

        GL11.glPopMatrix();
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        for (HotZone hotZone : hotZones) {
            if (hotZone.location.contains(mx, my)) {
                if (hotZone.link instanceof String link) {
                    URI uri = parseUri(link);
                    if (uri == null) return false;
                    TextInteractionInvocation interaction = getTextInteraction(uri);
                    if (interaction != null) return interaction.textInteraction.onClick(interaction.target);
                    Predicate<URI> handler = URIHandlers.get(uri.getScheme());
                    if (handler == null) return false;
                    return handler.test(uri);
                } else if (hotZone.link instanceof UUID questId && questNavigator != null) {
                    questNavigator.accept(questId);
                    return true;
                }
            }
        }
        return false;
    }

    public static void openURL(URI uri) {
        try {
            Class<?> desktopClass = Class.forName("java.awt.Desktop");
            Object desktop = desktopClass.getMethod("getDesktop").invoke(null);
            desktopClass.getMethod("browse", URI.class).invoke(desktop, uri);
        } catch (Throwable throwable) {
            BetterQuestingMod.LOGGER.error("Couldn't open link", throwable);
        }
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        return false;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        return false;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        return false;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        for (HotZone hotZone : hotZones) {
            if (hotZone.location.contains(mx, my)) {
                QuestHoverRegistry.offerCurrentTarget(hotZone.link);
                List<String> tooltip = new ArrayList<>();
                if (hotZone.link instanceof String link) {
                    URI uri = parseUri(link);
                    if (uri != null) {
                        TextInteractionInvocation interaction = getTextInteraction(uri);
                        if (interaction != null) {
                            List<String> nativeTooltip = interaction.textInteraction.getTooltip(interaction.target);
                            if (nativeTooltip != null) tooltip.addAll(nativeTooltip);
                        } else {
                            List<String> nativeTooltip = URIHandlers.getTooltip(uri);
                            if (nativeTooltip != null) tooltip.addAll(nativeTooltip);
                        }
                    }
                }
                QuestTooltipRegistry.appendTooltip(hotZone.link, tooltip);
                if (!tooltip.isEmpty()) return tooltip;
            }
        }
        return null;
    }

    public static URI parseUri(String url) {
        try {
            URI uri = new URI(url);
            return uri.getScheme() != null ? uri : new URI(DEFAULT_URL_PROTOCOL + "://" + url);
        } catch (URISyntaxException ex) {
            return null;
        }
    }

    public static synchronized TextInteractionInvocation getTextInteraction(URI uri) {
        if (!INTERACTION_SCHEME.equals(uri.getScheme())) return null;
        String payload = uri.getRawSchemeSpecificPart();
        if (payload == null || payload.isEmpty()) return null;
        try {
            String decodedPayload = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
            int separatorIndex = decodedPayload.indexOf('\u0000');
            if (separatorIndex <= 0) return null;
            ResourceKey id = ResourceKey.parse(decodedPayload.substring(0, separatorIndex));
            TextInteraction textInteraction = textInteractions.get(id);
            return textInteraction != null
                ? new TextInteractionInvocation(textInteraction, decodedPayload.substring(separatorIndex + 1))
                : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public interface TextInteraction {
        boolean onClick(String target);

        List<String> getTooltip(String target);
    }

    public static class TextInteractionInvocation {
        public final TextInteraction textInteraction;
        public final String target;

        public TextInteractionInvocation(TextInteraction textInteraction, String target) {
            this.textInteraction = textInteraction;
            this.target = target;
        }
    }

    public static class GuiRectText implements IGuiRect {
        private final IGuiRect proxy;
        private final boolean useH;
        private int h;

        public GuiRectText(IGuiRect proxy, boolean useH) {
            this.proxy = proxy;
            this.useH = useH;
        }

        @Override
        public int getX() {
            return proxy.getX();
        }

        @Override
        public int getY() {
            return proxy.getY();
        }

        @Override
        public int getWidth() {
            return proxy.getWidth();
        }

        @Override
        public int getHeight() {
            return useH ? h : proxy.getHeight();
        }

        @Override
        public int getDepth() {
            return proxy.getDepth();
        }

        @Override
        public IGuiRect getParent() {
            return proxy.getParent();
        }

        @Override
        public void setParent(IGuiRect rect) {
            proxy.setParent(rect);
        }

        @Override
        public boolean contains(int x, int y) {
            int x1 = this.getX();
            int x2 = x1 + this.getWidth();
            int y1 = this.getY();
            int y2 = y1 + this.getHeight();
            return x >= x1 && x < x2 && y >= y1 && y < y2;
        }

        @Override
        public int compareTo(IGuiRect o) {
            return proxy.compareTo(o);
        }
    }

    public static class LinkRange {
        public final int start;
        public final int end;
        public final Object link;

        public LinkRange(int start, int end, String link) {
            this.start = start;
            this.end = end;
            this.link = link;
        }

        public LinkRange(int start, int end, UUID link) {
            this.start = start;
            this.end = end;
            this.link = link;
        }
    }

    public static class HotZone {
        public final IGuiRect location;
        public final Object link;

        public HotZone(IGuiRect location, Object link) {
            this.location = location;
            this.link = link;
        }
    }
}
