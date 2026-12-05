package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.apache.logging.log4j.LogManager;

/** Scrollable quest text and reward preview with a fixed title and claim button. */
final class QuestDetailPanel {
    private static final String LANG = "betterquesting.gui.quest_detail.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int BUTTON_HEIGHT = LINE_HEIGHT + 4;

    private final BQTheme theme;
    private final QuestLineSource source;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestClaimSession claims;
    private final CanvasRect titleBounds;
    private final CanvasRect bodyBounds;
    private final CanvasRect buttonBounds;
    private final List<Row> rows = new ArrayList<>();
    private final Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance;

    private UUID selected;
    private QuestDetail detail;
    private boolean detailFailed;
    private ItemSlotRenderer slots;
    private int contentHeight;
    private int scroll;
    private BqButton button;
    private BqControls controls;

    QuestDetailPanel(CanvasRect bounds, BQTheme theme, QuestLineSource source, CanvasDrawTarget target,
                     UnaryOperator<String> translate, QuestClaimSession claims,
                     Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance) {
        this.theme = theme;
        this.source = source;
        this.target = target;
        this.translate = translate;
        this.claims = claims;
        this.itemAppearance = itemAppearance;
        int inset = Math.min(theme.padding(), bounds.width() / 4);
        int width = bounds.width() - 2 * inset;
        int x = bounds.x() + inset;
        int buttonHeight = Math.min(BUTTON_HEIGHT, bounds.height());
        int aboveButton = bounds.height() - buttonHeight;
        int titleHeight = Math.min(LINE_HEIGHT, Math.max(0, aboveButton - 1));
        titleBounds = new CanvasRect(x, bounds.y(), width, titleHeight);
        bodyBounds = new CanvasRect(x, bounds.y() + titleHeight, width, aboveButton - titleHeight);
        buttonBounds = new CanvasRect(x, bounds.y() + aboveButton, width, buttonHeight);
    }

    void select(UUID id) {
        selected = id;
        detail = null;
        detailFailed = false;
        slots = null;
        rows.clear();
        contentHeight = 0;
        scroll = 0;
        resetPointer();
        button = null;
        update();
    }

    void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        QuestClaimSession.State state = claimState();
        updateButton(state);
        controls.move(mouseX, mouseY);
        if (selected != null) {
            String title = detail == null ? translate.apply(LANG + "unavailable")
                : QuestListCanvasModel.line(localized(detail.title()), CanvasTextCommand.MAX_TEXT_LENGTH);
            renderer.draw(CanvasModel.builder()
                .addRectangle(titleBounds, theme.titleBackground())
                .addText(titleBounds.x(), titleBounds.y(), title, theme.titleText()).build(), titleBounds);
            drawBody(mouseX, mouseY, state.claimed());
        }
        renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), buttonBounds);
    }

    boolean press(int x, int y) {
        updateButton(claimState());
        return controls.press(x, y);
    }

    boolean release(int x, int y) {
        QuestClaimSession.State state = claimState();
        updateButton(state);
        if (controls.release(x, y).isEmpty()) {
            return false;
        }
        if (state.canCheck()) {
            claims.refresh(selected);
        } else {
            claims.claim(selected);
        }
        return true;
    }

    void move(int x, int y) {
        if (controls != null) {
            controls.move(x, y);
        }
    }

    void resetPointer() {
        if (controls != null) {
            controls.resetPointer();
        }
    }

    boolean scroll(int x, int y, int delta) {
        if (!bodyBounds.contains(x, y) || contentHeight <= bodyBounds.height()) {
            return false;
        }
        scroll = Math.max(0, Math.min(contentHeight - bodyBounds.height(), scroll + delta));
        return true;
    }

    private QuestClaimSession.State claimState() {
        return detail == null || detail.rewards().isEmpty() ? QuestClaimSession.State.UNKNOWN
            : claims == null ? QuestClaimSession.State.DISCONNECTED : claims.state(selected);
    }

    private void updateButton(QuestClaimSession.State state) {
        String label = switch (state) {
            case UNKNOWN -> detail != null ? "no_rewards" : "claim";
            case READY -> "claim";
            default -> state.name().toLowerCase(Locale.ROOT);
        };
        String key = LANG + label;
        boolean enabled = state.canClaim() || state.canCheck();
        if (button == null || !button.labelKey().equals(key) || button.enabled() != enabled) {
            int color = state.claimed() ? theme.accentColor()
                : selected == null ? theme.borderColor() : theme.disabledColor();
            button = new BqButton("claim", buttonBounds, key, enabled, color);
            controls = new BqControls(List.of(button));
        }
    }

    void update() {
        if (selected == null || detail != null || detailFailed) {
            return;
        }
        try {
            detail = source.detail(selected).orElse(null);
        } catch (RuntimeException failure) {
            detailFailed = true;
            LogManager.getLogger(QuestDetailPanel.class).warn("Could not load quest detail {}", selected, failure);
        }
        if (detail != null) {
            buildRows();
            slots = new ItemSlotRenderer(target, bodyBounds, theme, itemAppearance);
            if (!detail.rewards().isEmpty() && claims != null) {
                claims.refresh(selected);
            }
        }
    }

    private void buildRows() {
        if (bodyBounds.width() == 0 || bodyBounds.height() == 0) {
            return;
        }
        String description = localized(detail.description());
        if (!description.isBlank()) {
            addText(description);
        }
        if (!detail.objectives().isEmpty()) {
            addText(translate.apply(LANG + "objectives"));
            detail.objectives().forEach(name -> addText(translate.apply(name)));
        }
        if (!detail.rewards().isEmpty()) {
            addText(translate.apply(LANG + "rewards"));
            for (QuestDetail.Reward reward : detail.rewards()) {
                addText(translate.apply(reward.name()));
                addSlots(reward.items());
            }
        }
    }

    private String localized(String value) {
        return value == null || value.isEmpty() ? "" : translate.apply(value);
    }

    private void addText(String text) {
        BreakIterator breaks = BreakIterator.getLineInstance(Locale.ROOT);
        for (String paragraph : text.split("\\R", -1)) {
            breaks.setText(paragraph);
            int start = 0;
            do {
                int end = fittingEnd(paragraph, start);
                if (end < paragraph.length()) {
                    int boundary = breaks.preceding(end + 1);
                    if (boundary > start) {
                        end = boundary;
                    }
                }
                addRow(LINE_HEIGHT, paragraph.substring(start, end).stripTrailing(), List.of());
                start = end;
                while (start < paragraph.length() && Character.isWhitespace(paragraph.codePointAt(start))) {
                    start += Character.charCount(paragraph.codePointAt(start));
                }
            } while (start < paragraph.length());
        }
    }

    private int fittingEnd(String text, int start) {
        int end = start;
        while (end < text.length()) {
            int next = end + Character.charCount(text.codePointAt(end));
            if (next - start > CanvasTextCommand.MAX_TEXT_LENGTH) {
                break;
            }
            if (target.textWidth(text.substring(start, next)) > bodyBounds.width()) {
                return end == start ? next : end;
            }
            end = next;
        }
        return end;
    }

    private void addSlots(List<ItemSlotView.Stack> items) {
        int step = theme.slotSize() + theme.slotGap();
        int columns = (bodyBounds.width() + theme.slotGap()) / step;
        if (columns == 0) {
            return;
        }
        for (int start = 0; start < items.size(); start += columns) {
            List<ItemSlotView.Entry> row = new ArrayList<>();
            for (int index = start; index < Math.min(start + columns, items.size()); index++) {
                row.add(new ItemSlotView.Entry(Integer.toString(index), items.get(index), false));
            }
            addRow(step, "", row);
        }
    }

    private void addRow(int height, String text, List<ItemSlotView.Entry> items) {
        rows.add(new Row(contentHeight, height, text, items));
        contentHeight += height;
    }

    private void drawBody(int mouseX, int mouseY, boolean claimed) {
        if (rows.isEmpty()) {
            return;
        }
        target.beginClip(bodyBounds.x(), bodyBounds.y(), bodyBounds.width(), bodyBounds.height());
        try {
            List<ItemSlotView> visibleSlots = new ArrayList<>();
            for (Row row : rows) {
                int top = row.start() - scroll;
                if (top >= bodyBounds.height()) {
                    break;
                }
                if (top + row.height() <= 0) {
                    continue;
                }
                int y = bodyBounds.y() + top;
                if (y < -CanvasRect.MAX_COORDINATE) {
                    continue;
                }
                if (!row.text().isEmpty()) {
                    target.drawText(bodyBounds.x(), y, row.text(), theme.titleText());
                }
                if (!row.items().isEmpty() && y <= CanvasRect.MAX_COORDINATE - theme.slotSize()) {
                    CanvasRect area = new CanvasRect(bodyBounds.x(), y, bodyBounds.width(), theme.slotSize());
                    visibleSlots.addAll(ItemSlotView.grid(area, theme, row.items()));
                }
            }
            slots.draw(visibleSlots, null, mouseX, mouseY, claimed);
        } finally {
            target.endClip();
        }
    }

    private record Row(int start, int height, String text, List<ItemSlotView.Entry> items) {}
}
