package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Resolved screen-space chrome and viewport for the quest-list panel. */
public record QuestListPanelLayout(
    CanvasRect panelBounds, CanvasModel chrome, CanvasRect titleBounds, CanvasModel title,
    CanvasRect tabsBounds, CanvasRect contentBounds, BQTheme theme
) {
    public static final String QUESTS_TAB = "quests";
    public static final String QUEST_LINES_TAB = "quest_lines";
    public static final String BOOKMARKS_TAB = "bookmarks";
    public static final String APPEARANCE_TAB = "appearance";
    private static final List<String> TAB_IDS = List.of(QUESTS_TAB, QUEST_LINES_TAB, BOOKMARKS_TAB);
    private static final List<String> ALL_TAB_IDS = List.of(QUESTS_TAB, QUEST_LINES_TAB, BOOKMARKS_TAB, APPEARANCE_TAB);
    private static final int TAB_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;

    public static QuestListPanelLayout of(CanvasRect panel, BQTheme theme) {
        return of(panel, theme, QuestListCanvasModel.DEFAULT_TITLE);
    }

    public static QuestListPanelLayout of(CanvasRect panel, BQTheme theme, String titleText) {
        return of(panel, theme, titleText, true);
    }

    public static QuestListPanelLayout withoutTabs(CanvasRect panel, BQTheme theme, String titleText) {
        return of(panel, theme, titleText, false);
    }

    private static QuestListPanelLayout of(CanvasRect panel, BQTheme theme, String titleText, boolean showTabs) {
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
        int tabsHeight = showTabs ? Math.min(TAB_HEIGHT, bottom - tabsTop) : 0;
        CanvasRect tabsBounds = new CanvasRect(x, tabsTop, width, tabsHeight);
        int contentTop = showTabs ? Math.min(tabsTop + tabsHeight + padding, bottom) : tabsTop;
        CanvasRect contentBounds = new CanvasRect(x, contentTop, width, bottom - contentTop);

        CanvasModel.Builder chrome = CanvasModel.builder()
            .addRectangle(panel, theme.panelBackground())
            .add(new CanvasNineSliceCommand(panel, theme.panelTexture(), border, theme.borderColor(),
                theme.tileNineSliceCenter(), theme.defaultPanelTexture()))
            .addRectangle(titleBounds, theme.titleBackground())
            .addRectangle(contentBounds, theme.contentBackground());

        CanvasModel title = title(titleBounds, theme, titleText);
        return new QuestListPanelLayout(panel, chrome.build(), titleBounds, title, tabsBounds, contentBounds, theme);
    }

    CanvasModel title(String text) {
        return title(titleBounds, theme, text);
    }

    static CanvasRect titleButtonBounds(CanvasRect titleBar, int rightInset, int maxWidth) {
        int width = Math.min(maxWidth, (titleBar.width() - rightInset) / 2);
        return new CanvasRect(titleBar.x() + titleBar.width() - rightInset - width,
            titleBar.y(), width, titleBar.height());
    }

    private static CanvasModel title(CanvasRect bounds, BQTheme theme, String text) {
        int padding = theme.padding();
        if (bounds.width() <= padding || bounds.height() == 0) return CanvasModel.empty();
        int fontSize = theme.titleFontSize();
        int textTop = bounds.y() + Math.max(0, (bounds.height() - (fontSize + 1)) / 2);
        return CanvasModel.of(List.of(new CanvasTextCommand(bounds.x() + padding, textTop,
            QuestListCanvasModel.line(text), theme.titleText(), fontSize)));
    }

    public CanvasModel contentMessage(String message) {
        int padding = theme.padding();
        if (contentBounds.width() <= padding || contentBounds.height() <= padding) {
            return CanvasModel.empty();
        }
        return CanvasModel.builder().addText(contentBounds.x() + padding, contentBounds.y() + padding,
            QuestListCanvasModel.line(message), theme.titleText()).build();
    }

    public record QuestLinePanes(CanvasRect graph, CanvasRect detail) {}

    /** Keeps the graph and the quest detail in separate hit and clip regions. */
    public QuestLinePanes questLinePanes() {
        return questLinePanes(0);
    }

    QuestLinePanes questLinePanes(int header) {
        CanvasRect content = new CanvasRect(contentBounds.x(), contentBounds.y() + header, contentBounds.width(),
            contentBounds.height() - header);
        boolean side = content.width() >= BQTheme.DETAIL_SIDE_MIN_WIDTH;
        int span = side ? content.width() : content.height();
        int gap = Math.min(theme.padding(), span / 8);
        int graphSize = (span - gap + 1) / 2;
        int detailSize = span - gap - graphSize;
        if (side) {
            return new QuestLinePanes(new CanvasRect(content.x(), content.y(), graphSize, content.height()),
                new CanvasRect(content.x() + graphSize + gap, content.y(), detailSize, content.height()));
        }
        return new QuestLinePanes(new CanvasRect(content.x(), content.y(), content.width(), graphSize),
            new CanvasRect(content.x(), content.y() + graphSize + gap, content.width(), detailSize));
    }

    /** Creates a screen-local tab row. */
    public BqControls createControls(String selectedTab) {
        return createControls(selectedTab, false);
    }

    public BqControls createControls(String selectedTab, boolean showAppearance) {
        int width = tabsBounds.width();
        int height = tabsBounds.height();
        if (width == 0 || height == 0) {
            return new BqControls(List.of());
        }
        List<String> ids = showAppearance ? ALL_TAB_IDS : TAB_IDS;
        int count = ids.size();
        int gap = Math.min(theme.padding(), Math.max(0, (width - count) / (count - 1)));
        int usableWidth = width - (count - 1) * gap;
        List<BqButton> controls = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            int start = usableWidth * index / count;
            int end = usableWidth * (index + 1) / count;
            if (end > start) {
                String id = ids.get(index);
                CanvasRect bounds = new CanvasRect(tabsBounds.x() + start + index * gap, tabsBounds.y(),
                    end - start, height);
                controls.add(new BqTab(id, bounds, "betterquesting.gui.tab." + id, true, id.equals(selectedTab)));
            }
        }
        return new BqControls(controls);
    }
}
