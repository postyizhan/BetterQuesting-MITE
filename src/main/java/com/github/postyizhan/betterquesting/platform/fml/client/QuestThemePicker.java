package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.BqButton;
import com.github.postyizhan.betterquesting.client.gui.BqControls;
import com.github.postyizhan.betterquesting.client.gui.BqTab;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The quest book's local theme preview. Its selection is saved only on Apply. */
final class QuestThemePicker {
    private static final String TAB = QuestListPanelLayout.APPEARANCE_TAB;
    private static final String TAB_LABEL = "betterquesting.gui.tab." + TAB;
    private static final String LABEL = "betterquesting.gui.appearance.";
    private static final String THEME_NAME = "betterquesting.gui.theme.";
    private static final String CHOICE = "theme/";
    private static final int ROW_HEIGHT = 16;

    record Options(QuestThemePreferences preferences, Map<String, BQTheme> themes) {
        String selectedTheme() {
            return preferences.selectedTheme(themes.keySet());
        }
    }

    private final QuestListScreenOpener.QuestBook book;
    private final String previousTab;
    private final String activeTheme;
    private final List<String> choices;

    QuestThemePicker(QuestListScreenOpener.QuestBook book, String previousTab, String activeTheme) {
        this.book = book;
        this.previousTab = previousTab;
        this.activeTheme = activeTheme;
        choices = List.copyOf(book.appearance().themes().keySet());
    }

    void open() {
        show(choices.contains(activeTheme) ? activeTheme : ThemeRegistry.DEFAULT_ID, -1, false);
    }

    private void show(String preview, int offset, boolean saveFailed) {
        CanvasRect bounds = book.bounds().current();
        if (bounds == null) return;
        BQTheme theme = book.appearance().themes().get(preview);
        QuestListPanelLayout layout = QuestListPanelLayout.of(bounds, theme, label(TAB_LABEL));
        CanvasRect content = layout.contentBounds();
        int footerHeight = Math.min(ROW_HEIGHT, content.height());
        int messageHeight = saveFailed ? Math.min(ROW_HEIGHT, content.height() - footerHeight) : 0;
        int listHeight = content.height() - footerHeight - messageHeight;
        int rowHeight = Math.min(ROW_HEIGHT, listHeight);
        int rows = rowHeight == 0 ? 0 : listHeight / rowHeight;
        int first = rows == 0 ? 0 : offset < 0 ? choices.indexOf(preview) / rows * rows
            : Math.min(offset, choices.size() - 1);
        List<BqButton> controls = new ArrayList<>(layout.createControls(TAB, true).inPaintOrder());
        for (int index = first; index < Math.min(first + rows, choices.size()); index++) {
            String id = choices.get(index);
            CanvasRect row = new CanvasRect(content.x(), content.y() + (index - first) * rowHeight,
                content.width(), rowHeight);
            controls.add(new BqTab(CHOICE + id, row, THEME_NAME + id, true, id.equals(preview)));
        }

        if (footerHeight > 0) {
            CanvasRect footer = new CanvasRect(content.x(), content.y() + content.height() - footerHeight,
                content.width(), footerHeight);
            boolean pages = rows > 0 && choices.size() > rows;
            List<String> actions = pages ? List.of("previous", "next", "cancel", "apply") : List.of("cancel", "apply");
            for (int index = 0; index < actions.size(); index++) {
                String id = actions.get(index);
                int left = footer.width() * index / actions.size();
                int right = footer.width() * (index + 1) / actions.size();
                CanvasRect button = new CanvasRect(footer.x() + left, footer.y(), right - left, footer.height());
                boolean enabled = switch (id) {
                    case "previous" -> first > 0;
                    case "next" -> first + rows < choices.size();
                    default -> true;
                };
                controls.add(new BqButton(id, button, LABEL + id, enabled));
            }
        }

        CanvasModel message = messageHeight == 0 ? CanvasModel.empty() : CanvasModel.builder()
            .addText(content.x(), content.y() + listHeight, label(LABEL + "save_failed"), theme.titleText()).build();
        book.sink().open(MiteCanvasScreen.forAppearance(layout, new BqControls(controls), book.target(), this::label,
            id -> action(id, preview, first, rows, saveFailed), message));
    }

    private void action(String id, String preview, int first, int rows, boolean saveFailed) {
        if (id.startsWith(CHOICE)) {
            show(id.substring(CHOICE.length()), -1, false);
            return;
        }
        switch (id) {
            case "apply" -> {
                if (book.appearance().preferences().save(preview)) {
                    book.open(previousTab, preview);
                } else {
                    show(preview, -1, true);
                }
            }
            case "cancel" -> book.open(previousTab, activeTheme);
            case "previous" -> show(preview, Math.max(0, first - rows), saveFailed);
            case "next" -> show(preview, first + rows, saveFailed);
            case TAB -> show(preview, first, saveFailed);
            default -> book.open(id, activeTheme);
        }
    }

    private String label(String key) {
        String translated = book.translate().apply(key);
        return translated.equals(key) && key.startsWith(THEME_NAME) ? key.substring(THEME_NAME.length()) : translated;
    }
}
