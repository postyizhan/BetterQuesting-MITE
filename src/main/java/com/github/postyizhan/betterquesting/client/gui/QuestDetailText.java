package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget.TextStyle;
import java.text.BreakIterator;
import java.text.StringCharacterIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;

/** Text layout for the detail body and legacy formatting for its description field. */
final class QuestDetailText {
    private static final Pattern LINE_BREAK = Pattern.compile("\\R");
    private static final int MAX_DESCRIPTION_CODE_POINTS = 2048;
    private static final int DESCRIPTION_CACHE_SIZE = 64;
    private static final int DEFAULT_RGB = -1;
    private static final String COLOR_CODES = "0123456789abcdef";
    private static final int[] COLORS = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
    private static final int BOLD = 1;
    private static final int ITALIC = 2;
    private static final int UNDERLINE = 4;
    private static final int STRIKETHROUGH = 8;

    private QuestDetailText() {}

    static List<List<Run>> wrapPlain(String text, CanvasDrawTarget target, int width, int argb) {
        return wrap(text, width, (start, end) -> target.textWidth(text.substring(start, end))).stream()
            .map(line -> line.start() == line.end() ? List.<Run>of()
                : List.of(new Run(0, text.substring(line.start(), line.end()), argb, TextStyle.PLAIN)))
            .toList();
    }

    private static List<Line> wrap(String text, int width, IntBinaryOperator measure) {
        List<Line> lines = new ArrayList<>();
        var newlines = LINE_BREAK.matcher(text);
        BreakIterator breaks = BreakIterator.getLineInstance(Locale.ROOT);
        int start = 0;
        boolean hasNewline;
        do {
            hasNewline = newlines.find();
            int paragraphEnd = hasNewline ? newlines.start() : text.length();
            breaks.setText(new StringCharacterIterator(text, start, paragraphEnd, start));
            do {
                int end = start;
                while (end < paragraphEnd) {
                    int next = end + Character.charCount(text.codePointAt(end));
                    if (next - start > CanvasTextCommand.MAX_TEXT_LENGTH
                        || (end > start && measure.applyAsInt(start, next) > width)) break;
                    end = next;
                }
                if (end < paragraphEnd) {
                    int boundary = breaks.preceding(end + 1);
                    if (boundary > start) end = boundary;
                }

                int trimmed = end;
                while (trimmed > start) {
                    int codePoint = text.codePointBefore(trimmed);
                    if (!Character.isWhitespace(codePoint)) break;
                    trimmed -= Character.charCount(codePoint);
                }
                lines.add(new Line(start, trimmed));
                start = end;
                while (start < paragraphEnd && Character.isWhitespace(text.codePointAt(start))) {
                    start += Character.charCount(text.codePointAt(start));
                }
            } while (start < paragraphEnd);
            if (hasNewline) start = newlines.end();
        } while (hasNewline);
        return lines;
    }

    static final class DescriptionCache {
        private final Map<LimitedText, Description> entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<LimitedText, Description> eldest) {
                return size() > DESCRIPTION_CACHE_SIZE;
            }
        };
        private boolean warnedObfuscation;

        synchronized Description get(String text) {
            return entries.computeIfAbsent(LimitedText.of(text), this::parse);
        }

        private Description parse(LimitedText input) {
            String text = input.text();
            StringBuilder visible = new StringBuilder(text.length());
            List<Span> spans = new ArrayList<>();
            int invalidCodes = 0;
            int rgb = DEFAULT_RGB;
            int flags = 0;
            int spanStart = 0;
            int spanRgb = rgb;
            int spanFlags = flags;
            for (int offset = 0; offset < text.length();) {
                int codePoint = text.codePointAt(offset);
                offset += Character.charCount(codePoint);
                if (codePoint == '§') {
                    if (offset == text.length()) {
                        if (!input.truncated()) invalidCodes++;
                        break;
                    }
                    int code = text.codePointAt(offset);
                    if (isLineBreak(code)) {
                        invalidCodes++;
                        continue;
                    }
                    offset += Character.charCount(code);
                    if (code >= 'A' && code <= 'Z') code += 'a' - 'A';
                    int colorIndex = COLOR_CODES.indexOf(code);
                    if (colorIndex >= 0) {
                        rgb = COLORS[colorIndex];
                        flags = 0;
                    } else {
                        switch (code) {
                            case 'k' -> warnObfuscation();
                            case 'l' -> flags |= BOLD;
                            case 'm' -> flags |= STRIKETHROUGH;
                            case 'n' -> flags |= UNDERLINE;
                            case 'o' -> flags |= ITALIC;
                            case 'r' -> {
                                rgb = DEFAULT_RGB;
                                flags = 0;
                            }
                            default -> invalidCodes++;
                        }
                    }
                    continue;
                }

                if (rgb != spanRgb || flags != spanFlags) {
                    addSpan(spans, spanStart, visible.length(), spanRgb, spanFlags);
                    spanStart = visible.length();
                    spanRgb = rgb;
                    spanFlags = flags;
                }
                // Keep malformed UTF-16 from forming a surrogate pair across a removed code.
                if (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE) {
                    codePoint = '\uFFFD';
                }
                visible.appendCodePoint(codePoint);
            }
            if (input.truncated()) visible.append('…');
            addSpan(spans, spanStart, visible.length(), spanRgb, spanFlags);
            return new Description(visible.toString(), List.copyOf(spans), invalidCodes);
        }

        private void warnObfuscation() {
            if (!warnedObfuscation) {
                warnedObfuscation = true;
                LogManager.getLogger(QuestDetailText.class).warn("Ignoring obfuscated formatting (§k) in quest descriptions");
            }
        }
    }

    private static boolean isLineBreak(int codePoint) {
        return (codePoint >= '\n' && codePoint <= '\r') || codePoint == 0x85
            || codePoint == 0x2028 || codePoint == 0x2029;
    }

    private static void addSpan(List<Span> spans, int start, int end, int rgb, int flags) {
        if (start == end) return;
        var style = new TextStyle((flags & BOLD) != 0, (flags & ITALIC) != 0,
            (flags & UNDERLINE) != 0, (flags & STRIKETHROUGH) != 0);
        spans.add(new Span(start, end, rgb, style));
    }

    private record LimitedText(String text, boolean truncated) {
        private static LimitedText of(String text) {
            if (text.length() <= MAX_DESCRIPTION_CODE_POINTS) return new LimitedText(text, false);
            int end = 0;
            int beforeLast = 0;
            for (int count = 0; count < MAX_DESCRIPTION_CODE_POINTS && end < text.length(); count++) {
                beforeLast = end;
                end += Character.charCount(text.codePointAt(end));
            }
            if (end == text.length()) return new LimitedText(text, false);
            // Reserve one code point for the ellipsis and keep only the displayable prefix in the cache key.
            return new LimitedText(text.substring(0, beforeLast), true);
        }
    }

    record Description(String text, List<Span> spans, int invalidCodes) {
        List<List<Run>> wrap(CanvasDrawTarget target, int width, int defaultArgb) {
            int[] advances = new int[text.length() + 1];
            for (Span span : spans) {
                for (int offset = span.start(); offset < span.end();) {
                    int next = offset + Character.charCount(text.codePointAt(offset));
                    advances[next] = advances[offset] + target.textWidth(text.substring(offset, next), span.style());
                    offset = next;
                }
            }
            var lines = QuestDetailText.wrap(text, width, (start, end) -> advances[end] - advances[start]);
            List<List<Run>> rows = new ArrayList<>(lines.size());
            int firstSpan = 0;
            for (Line line : lines) {
                while (firstSpan < spans.size() && spans.get(firstSpan).end() <= line.start()) firstSpan++;
                List<Run> runs = new ArrayList<>();
                for (int i = firstSpan; i < spans.size() && spans.get(i).start() < line.end(); i++) {
                    Span span = spans.get(i);
                    int start = Math.max(line.start(), span.start());
                    int end = Math.min(line.end(), span.end());
                    if (start >= end) continue;
                    int argb = span.rgb() == DEFAULT_RGB ? defaultArgb : (defaultArgb & 0xFF000000) | span.rgb();
                    runs.add(new Run(advances[start] - advances[line.start()], text.substring(start, end), argb, span.style()));
                }
                rows.add(runs);
            }
            return rows;
        }
    }

    private record Span(int start, int end, int rgb, TextStyle style) {}
    private record Line(int start, int end) {}
    record Run(int offset, String text, int argb, TextStyle style) {}
}
