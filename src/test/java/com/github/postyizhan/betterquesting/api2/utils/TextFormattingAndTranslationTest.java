package com.github.postyizhan.betterquesting.api2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TextFormattingAndTranslationTest {
    @Test
    void stripFormattingRemovesLegacyHexAndGradientCodesAndUnescapesAmp() {
        assertEquals("Hello", TextFormattingUtils.stripFormatting("§a§lHello§r"));
        assertEquals("Hex", TextFormattingUtils.stripFormatting("&#FF00AAHex"));
        assertEquals("Grad", TextFormattingUtils.stripFormatting("&g&#FF0000&#00FF00Grad"));
        assertEquals("a & b", TextFormattingUtils.stripFormatting("a \\& b"));
        assertEquals("RGB", TextFormattingUtils.stripFormatting("§x§1§2§3§4§5§6RGB"));
    }

    @Test
    void getFormatFromStringTracksActiveStylesAndResets() {
        assertEquals("§a§l", TextFormattingUtils.getFormatFromString("§aHello §lWorld"));
        assertEquals("§c", TextFormattingUtils.getFormatFromString("§a§lHello §cWorld"));
        assertEquals("", TextFormattingUtils.getFormatFromString("§a§lHello§r"));
    }

    @Test
    void expandAmpGradientsProducesPerCharacterHexTokens() {
        String expanded = TextFormattingUtils.expandAmpGradients("&g&#000000&#FFFFFFAB");
        assertEquals("&#000000A&#FFFFFFB", expanded);
    }

    @Test
    void renderUtilsMathWidthWrappingAndCursorHelpersWorkHeadlessly() {
        assertEquals(5.0F, RenderUtils.lerpFloat(0F, 10F, 0.5F), 0.001F);
        assertEquals(25.0D, RenderUtils.lerpDouble(0D, 50D, 0.5D), 0.001D);
        assertEquals(0xFF7F7F7F, RenderUtils.lerpRGB(0xFF000000, 0xFFFFFFFF, 0.5F));

        RenderUtils.CharWidthProvider mono = ch -> ch == '§' ? -1 : 6;
        assertEquals(18, RenderUtils.getStringWidth("§aabc", mono));
        assertEquals(21, RenderUtils.getStringWidth("§labc", mono));
        assertEquals(20, RenderUtils.getStringWidth("§lab§ac", mono));

        List<String> lines = RenderUtils.splitString("alpha beta gamma", 40, true, mono);
        assertTrue(lines.size() >= 2, "Expected text to wrap across multiple lines: " + lines);
        assertEquals("alpha ", lines.get(0));

        // Oversized word after non-empty line must flush existing line first instead of overflowing width.
        List<String> overflow = RenderUtils.splitString("a bbbbb", 24, true, mono);
        assertEquals("a ", overflow.get(0));
        for (String line : overflow) {
            assertTrue(RenderUtils.getStringWidth(line.trim(), mono) <= 24,
                "Wrapped line exceeded max width 24: '" + line + "' in " + overflow);
        }

        assertEquals(0, RenderUtils.getCursorPos("", 10, mono));
        assertEquals(2, RenderUtils.getCursorPos("abcdef", 15, mono));
    }

    @Test
    void questTranslationKeyBuildersMatchUpstreamFormat() {
        UUID id = new UUID(0x0102030405060708L, 0x1112131415161718L);
        String encoded = UuidConverter.encodeUuidStripPadding(id);
        assertEquals("betterquesting.quest." + encoded + ".name", QuestTranslation.buildQuestNameKey(id));
        assertEquals("betterquesting.quest." + encoded + ".desc", QuestTranslation.buildQuestDescriptionKey(id));
        assertEquals("betterquesting.questline." + encoded + ".name", QuestTranslation.buildQuestLineNameKey(id));
        assertEquals("betterquesting.questline." + encoded + ".desc", QuestTranslation.buildQuestLineDescriptionKey(id));
    }

    @Test
    void questTranslationDecodesLegacyPercentNLineBreaksOnly() {
        assertEquals("line1\nline2", QuestTranslation.decodeLegacyLineBreaks("line1%nline2"));
        assertEquals("a\n\nb\nc", QuestTranslation.decodeLegacyLineBreaks("a%n%nb%nc"));
        assertEquals("plain %s", QuestTranslation.decodeLegacyLineBreaks("plain %s"));
        assertEquals("%n", QuestTranslation.decodeLegacyLineBreaks("%%n"));
        assertEquals("", QuestTranslation.decodeLegacyLineBreaks(""));
        assertEquals("a\n\nb", QuestTranslation.translate("a%n%nb"));
        assertEquals("a\n\nb", QuestTranslation.translateTrimmed("a%n%nb"));
    }
}
