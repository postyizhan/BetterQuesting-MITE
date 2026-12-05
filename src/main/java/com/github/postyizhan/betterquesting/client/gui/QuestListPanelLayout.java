package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

/** Resolved screen-space chrome and viewport for the quest-list panel. */
public record QuestListPanelLayout(
    CanvasRect panelBounds, CanvasModel chrome, CanvasRect titleBounds, CanvasModel title,
    CanvasRect contentBounds
) {
    private static final int TAB_COUNT = 3;
    private static final int TAB_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;

    public static QuestListPanelLayout of(CanvasRect panel, BQTheme theme) {
        Objects.requireNonNull(panel, "panel");
        Objects.requireNonNull(theme, "theme");

        int padding = theme.padding();
        int border = theme.borderWidth();
        int inset = border + padding;
        int x = panel.x() + Math.min(inset, panel.width());
        int y = panel.y() + Math.min(inset, panel.height());
        int width = Math.max(0, panel.width() - 2 * inset);
        int bottom = Math.max(y, panel.y() + panel.height() - inset);
        int titleHeight = Math.min(theme.titleHeight(), bottom - y);
        CanvasRect titleBounds = new CanvasRect(x, y, width, titleHeight);
        int tabsTop = Math.min(y + titleHeight + padding, bottom);
        int tabsHeight = Math.min(TAB_HEIGHT, bottom - tabsTop);
        int contentTop = Math.min(tabsTop + tabsHeight + padding, bottom);
        CanvasRect contentBounds = new CanvasRect(x, contentTop, width, bottom - contentTop);

        CanvasModel.Builder chrome = CanvasModel.builder()
            .addRectangle(panel, theme.panelBackground())
            .add(new CanvasNineSliceCommand(panel, theme.nineSliceTexture(), border, theme.borderColor()))
            .addRectangle(titleBounds, theme.titleBackground());
        addTabs(chrome, x, tabsTop, width, tabsHeight, theme);
        chrome.addRectangle(contentBounds, theme.contentBackground());

        CanvasModel title = CanvasModel.empty();
        if (width > padding && titleHeight > 0) {
            int textTop = y + Math.max(0, (titleHeight - QuestListCanvasModel.LINE_HEIGHT) / 2);
            title = CanvasModel.builder().addText(x + padding, textTop,
                QuestListCanvasModel.DEFAULT_TITLE, theme.titleText()).build();
        }
        return new QuestListPanelLayout(panel, chrome.build(), titleBounds, title, contentBounds);
    }

    private static void addTabs(
        CanvasModel.Builder chrome, int x, int y, int width, int height, BQTheme theme
    ) {
        int gap = Math.min(theme.padding(), Math.max(0, (width - TAB_COUNT) / (TAB_COUNT - 1)));
        int usableWidth = width - (TAB_COUNT - 1) * gap;
        for (int index = 0; index < TAB_COUNT; index++) {
            int start = usableWidth * index / TAB_COUNT;
            int end = usableWidth * (index + 1) / TAB_COUNT;
            chrome.addRectangle(new CanvasRect(x + start + index * gap, y, end - start, height),
                index == 0 ? theme.accentColor() : theme.disabledColor());
        }
    }
}
