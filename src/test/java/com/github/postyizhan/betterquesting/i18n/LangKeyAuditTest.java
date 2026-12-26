package com.github.postyizhan.betterquesting.i18n;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class LangKeyAuditTest {
    @Test
    @Timeout(10)
    void sourceKeysHaveEnglishAndChineseTranslations() throws IOException {
        var report = LangKeyAudit.scan(Path.of("."));
        assertTrue(report.missingEnglish().isEmpty()
            && report.missingChinese().isEmpty()
            && report.conflicts().isEmpty(), report::format);
    }
}
