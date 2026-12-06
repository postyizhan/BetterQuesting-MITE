package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget.TextStyle;
import com.github.postyizhan.betterquesting.client.gui.QuestDetailText.DescriptionCache;
import com.github.postyizhan.betterquesting.client.gui.QuestDetailText.Run;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;

class QuestDetailTextTest {
    private static final TextStyle PLAIN = TextStyle.PLAIN;
    private static final TextStyle BOLD = new TextStyle(true, false, false, false);
    private static final TextStyle ALL_STYLES = new TextStyle(true, true, true, true);
    private static final int DEFAULT = 0xC0123456;
    private static final int RED = 0xC0FF5555;
    private static final int GREEN = 0xC055FF55;
    private static final CanvasDrawTarget TARGET = new CanvasDrawTarget() {
        @Override public void beginClip(int x, int y, int width, int height) {}
        @Override public void endClip() {}
        @Override public void fillRectangle(int x, int y, int width, int height, int argb) {}
        @Override public void drawText(int x, int y, String text, int argb) {}

        @Override
        public int textWidth(String text, TextStyle style) {
            return textWidth(text) * (style.bold() ? 2 : 1);
        }
    };

    private final DescriptionCache cache = new DescriptionCache();

    @Test
    void colorsClearStylesAndResetUsesTheThemeColor() {
        var text = cache.get("§C红§l§o§n§m粗线§a绿§l体§r素");

        assertEquals(List.of(List.of(new Run(0, "红", RED, PLAIN), new Run(1, "粗线", RED, ALL_STYLES),
            new Run(5, "绿", GREEN, PLAIN), new Run(6, "体", GREEN, BOLD), new Run(8, "素", DEFAULT, PLAIN))),
            text.wrap(TARGET, 50, DEFAULT));
        assertEquals(0, text.invalidCodes());
    }

    @Test
    void wrappingKeepsWordBoundariesFormatsAndEmptyLines() {
        var text = cache.get("one §c§ltwo three\n\nfour\r\n§rFive\n");

        assertEquals(List.of(List.of(new Run(0, "one", DEFAULT, PLAIN)), List.of(new Run(0, "two", RED, BOLD)),
            List.of(new Run(0, "three", RED, BOLD)), List.of(), List.of(new Run(0, "four", RED, BOLD)),
            List.of(new Run(0, "Five", DEFAULT, PLAIN)), List.of()), text.wrap(TARGET, 10, DEFAULT));
    }

    @Test
    void malformedCodesAreCountedAndPreserveSurroundingTextAndNewlines() {
        var text = cache.get("§a绿§z仍§😀绿§\n§q行§");

        assertEquals(5, text.invalidCodes());
        assertEquals("绿仍绿\n行", text.text());
        assertEquals(List.of(List.of(new Run(0, "绿仍绿", GREEN, PLAIN)), List.of(new Run(0, "行", GREEN, PLAIN))),
            text.wrap(TARGET, 50, DEFAULT));
    }

    @Test
    void malformedSurrogatesStaySeparateWhenAFormatCodeIsRemoved() {
        var text = cache.get("\uD83D§c\uDE00");

        assertEquals(List.of(List.of(new Run(0, "\uFFFD", DEFAULT, PLAIN), new Run(1, "\uFFFD", RED, PLAIN))),
            text.wrap(TARGET, 20, DEFAULT));
    }

    @Test
    void obfuscationKeepsGlyphsStableAndWarnsOnceAcrossDescriptions() {
        List<String> warnings = new ArrayList<>();
        var logger = (Logger) LogManager.getLogger(QuestDetailText.class);
        var appender = new AbstractAppender("description warnings", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                if (event.getLevel() == Level.WARN) warnings.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.addAppender(appender);
        try {
            var text = cache.get("§l粗§k体§K字");
            assertEquals(List.of(List.of(new Run(0, "粗体字", DEFAULT, BOLD))), text.wrap(TARGET, 20, DEFAULT));
            assertEquals(0, text.invalidCodes());
            assertEquals("下一任务", cache.get("§k下一任务").text());
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).contains("§k"));
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }
    }

    @Test
    void truncatesByCodePointAndCapsEachDrawRunAtTheCanvasLimit() {
        String longest = "😀".repeat(2048);
        assertEquals(longest, cache.get(longest).text());
        var truncated = cache.get(longest + "Z");
        String expected = "😀".repeat(2047) + "…";
        assertEquals(expected, truncated.text());
        var runs = truncated.wrap(TARGET, 3000, DEFAULT).stream().flatMap(List::stream).toList();
        assertTrue(runs.stream().allMatch(run -> run.text().length() <= CanvasTextCommand.MAX_TEXT_LENGTH));
        assertEquals(expected, String.join("", runs.stream().map(Run::text).toList()));
        assertTrue(runs.stream().allMatch(run -> !Character.isHighSurrogate(run.text().charAt(run.text().length() - 1))));
    }

    @Test
    void truncationAtAFormatCodeKeepsTheEllipsisAndCurrentColor() {
        var text = cache.get("§c" + "字".repeat(2044) + "§a后");

        assertEquals("字".repeat(2044) + "…", text.text());
        assertEquals(0, text.invalidCodes());
        assertEquals(RED, text.wrap(TARGET, 3000, DEFAULT).get(1).get(0).argb());
    }

    @Test
    void secondLayoutReusesTheParseAndHashCollisionsKeepDistinctText() {
        String first = "§aAa";
        String collision = "§aBB";
        assertEquals(first.hashCode(), collision.hashCode());

        var initial = cache.get(first);
        assertEquals(List.of(List.of(new Run(0, "Aa", GREEN, PLAIN))), initial.wrap(TARGET, 50, DEFAULT));
        var other = cache.get(collision);
        assertEquals("BB", other.text());
        var repeated = cache.get(new String(first));
        assertSame(initial, repeated);
        assertEquals(List.of(List.of(new Run(0, "A", GREEN, PLAIN)), List.of(new Run(0, "a", GREEN, PLAIN))),
            repeated.wrap(TARGET, 1, DEFAULT));
    }

    @Test
    void repeatedUseKeepsAParseCachedAsOlderEntriesAreEvicted() {
        var oldest = cache.get("oldest");
        var used = cache.get("used again");
        for (int i = 0; i < 62; i++) cache.get("quest " + i);

        assertSame(used, cache.get("used again"));
        cache.get("another quest");
        assertSame(used, cache.get("used again"));
        assertNotSame(oldest, cache.get("oldest"));
    }
}
