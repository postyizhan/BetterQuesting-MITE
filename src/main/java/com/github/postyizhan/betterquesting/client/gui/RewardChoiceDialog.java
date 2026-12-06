package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession.State;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Selects one option per reward slot and displays the outcome of the quest's claim request. */
final class RewardChoiceDialog {
    private static final String LANG = "betterquesting.gui.quest_detail.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int BUTTON_HEIGHT = LINE_HEIGHT + 4;
    private static final int MAX_WIDTH = 264;
    private static final int BACKDROP = 0xA0000000;

    private final CanvasRect area;
    private final CanvasRect bounds;
    private final CanvasRect messageBounds;
    private final CanvasRect optionsBounds;
    private final CanvasRect confirmBounds;
    private final CanvasRect closeBounds;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final UUID quest;
    private final QuestClaimSession claims;
    private final Runnable dismiss;
    private final ItemSlotRenderer slots;
    private final List<Row> rows = new ArrayList<>();
    private final Map<Integer, Integer> selections = new HashMap<>();
    private final int groupCount;
    private final int optionHeight;
    private final int contentHeight;
    private final String configurationError;
    private int scroll;
    private Option pressedOption;
    private BqControls controls;

    RewardChoiceDialog(CanvasRect area, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate,
                       UUID quest, QuestClaimSession claims, List<QuestDetail.Reward> groups,
                       Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, Runnable dismiss) {
        this.area = area;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.quest = quest;
        this.claims = claims;
        this.dismiss = dismiss;
        groupCount = groups.size();
        optionHeight = Math.max(theme.slotSize(), target.textHeight());
        int top = 0;
        for (int group = 0; group < groupCount; group++) {
            if (groupCount > 1) {
                rows.add(new Row(top, translate.apply(LANG + "choice_group") + " " + (group + 1), null));
                top += LINE_HEIGHT;
            }
            var reward = groups.get(group);
            for (int index = 0; index < reward.items().size(); index++) {
                var option = new Option(reward.choiceSlot(), reward.optionIndices().get(index), reward.items().get(index));
                rows.add(new Row(top, "", option));
                top += optionHeight + theme.slotGap();
            }
        }
        contentHeight = top;
        configurationError = configurationError(groups);

        int padding = Math.max(2, theme.padding());
        int width = Math.min(MAX_WIDTH, area.width());
        int height = Math.min(area.height(), 2 * (LINE_HEIGHT + padding) + contentHeight + BUTTON_HEIGHT);
        bounds = new CanvasRect(area.x() + (area.width() - width) / 2, area.y() + (area.height() - height) / 2,
            width, height);
        int inset = Math.min(padding, Math.min(width, height) / 4);
        int insideWidth = width - 2 * inset;
        int insideHeight = height - 2 * inset;
        int x = bounds.x() + inset;
        int y = bounds.y() + inset;
        int messageHeight = Math.min(2 * LINE_HEIGHT, insideHeight);
        int buttonHeight = Math.min(BUTTON_HEIGHT, insideHeight - messageHeight);
        int buttonY = y + insideHeight - buttonHeight;
        messageBounds = new CanvasRect(x, y, insideWidth, messageHeight);
        optionsBounds = new CanvasRect(x, y + messageHeight, insideWidth, buttonY - y - messageHeight);
        int gap = Math.min(2, insideWidth / 4);
        int confirmWidth = (insideWidth - gap) * 2 / 3;
        confirmBounds = new CanvasRect(x, buttonY, confirmWidth, buttonHeight);
        closeBounds = new CanvasRect(x + confirmWidth + gap, buttonY, insideWidth - confirmWidth - gap, buttonHeight);
        slots = new ItemSlotRenderer(target, optionsBounds, theme, itemAppearance);
    }

    static String configurationError(List<QuestDetail.Reward> groups) {
        if (groups.isEmpty() || groups.stream().anyMatch(reward -> reward.items().isEmpty())) {
            return "choice_empty";
        }
        return groups.size() > RewardClaimRequest.MAX_SELECTIONS ? "choice_invalid" : null;
    }

    void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        State state = claims.state(quest);
        renderer.draw(CanvasModel.builder()
            .addRectangle(area, BACKDROP)
            .addRectangle(bounds, theme.titleBackground()).build(), area);
        drawMessage(renderer, state);
        drawOptions(mouseX, mouseY, state);
        updateButtons(state);
        controls.move(mouseX, mouseY);
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
    }

    void press(int x, int y) {
        State state = claims.state(quest);
        updateButtons(state);
        pressedOption = !controls.press(x, y) && canSelect(state) ? optionAt(x, y) : null;
    }

    void release(int x, int y) {
        State state = claims.state(quest);
        updateButtons(state);
        if (pressedOption != null && canSelect(state) && pressedOption.equals(optionAt(x, y))) {
            selections.put(pressedOption.slot(), pressedOption.index());
        }
        pressedOption = null;
        controls.release(x, y).ifPresent(action -> {
            if (action.equals("close")) dismiss.run();
            else confirm(state);
        });
    }

    void keyTyped(QuestEditInput input) {
        if (input.key() == QuestEditInput.Key.ESCAPE) dismiss.run();
    }

    void resetPointer() {
        pressedOption = null;
        if (controls != null) controls.resetPointer();
    }

    void scroll(int x, int y, int delta) {
        if (optionsBounds.contains(x, y)) {
            scroll = (int) Math.max(0, Math.min((long) scroll + delta, contentHeight - optionsBounds.height()));
            pressedOption = null;
        }
    }

    private void confirm(State state) {
        if (state.canCheck()) claims.refresh(quest);
        else if (state == State.READY) claims.claim(quest);
        else claims.choose(quest, selections);
    }

    private boolean canSelect(State state) {
        return configurationError == null && state == State.CHOICE_REQUIRED;
    }

    private void updateButtons(State state) {
        boolean enabled = configurationError == null && (state.canCheck()
            || selections.size() == groupCount && (state.canChoose() || state == State.READY));
        String key = LANG + (configurationError == null && state.canCheck() ? "choice_check" : "confirm_choices");
        if (controls != null) {
            BqButton confirm = controls.inPaintOrder().get(0);
            if (confirm.enabled() == enabled && confirm.labelKey().equals(key)) return;
        }
        controls = new BqControls(List.of(new BqButton("confirm", confirmBounds, key, enabled),
            new BqButton("close", closeBounds, LANG + "choice_close", true)));
    }

    private void drawMessage(CanvasRenderAdapter renderer, State state) {
        if (messageBounds.width() == 0 || messageBounds.height() == 0) return;
        String key = configurationError != null ? configurationError
            : state == State.READY ? "choice_resume" : state.name().toLowerCase(Locale.ROOT);
        var lines = QuestEditText.wrap(translate.apply(LANG + key), target, messageBounds.width());
        var message = CanvasModel.builder();
        for (int i = 0; i < lines.size() && i * LINE_HEIGHT < messageBounds.height(); i++) {
            message.addText(messageBounds.x(), messageBounds.y() + i * LINE_HEIGHT,
                lines.get(i).text(), theme.titleText());
        }
        renderer.draw(message.build(), messageBounds);
    }

    private Option optionAt(int x, int y) {
        if (!optionsBounds.contains(x, y)) return null;
        int contentY = y - optionsBounds.y() + scroll;
        for (Row row : rows) {
            if (row.top() > contentY) break;
            if (row.option() != null && contentY < row.top() + optionHeight) return row.option();
        }
        return null;
    }

    private void drawOptions(int mouseX, int mouseY, State state) {
        if (optionsBounds.width() == 0 || optionsBounds.height() == 0) return;
        Option hovered = canSelect(state) ? optionAt(mouseX, mouseY) : null;
        target.beginClip(optionsBounds.x(), optionsBounds.y(), optionsBounds.width(), optionsBounds.height());
        try {
            for (Row row : rows) {
                int offset = row.top() - scroll;
                if (offset >= optionsBounds.height()) break;
                int available = row.option() == null ? LINE_HEIGHT : optionHeight;
                if (offset + available <= 0) continue;
                int y = optionsBounds.y() + offset;
                if (row.option() == null) {
                    target.drawText(optionsBounds.x(), y, row.heading(), theme.titleText());
                } else {
                    drawOption(row.option(), row.option().equals(hovered), y);
                }
            }
        } finally {
            target.endClip();
        }
    }

    private void drawOption(Option option, boolean hovered, int y) {
        int left = optionsBounds.x();
        int right = left + optionsBounds.width();
        int size = theme.slotSize();
        int gap = theme.slotGap();
        boolean selected = selections.getOrDefault(option.slot(), -1) == option.index();
        int color = selected ? theme.accentColor() : hovered ? theme.controlHover() : theme.controlNormal();
        target.fillRectangle(left, y, optionsBounds.width(), optionHeight, color);
        int iconY = y + (optionHeight - size) / 2;
        if (size <= optionsBounds.width() && iconY >= -CanvasRect.MAX_COORDINATE
            && iconY <= CanvasRect.MAX_COORDINATE - size) {
            slots.drawIcon(new CanvasRect(left, iconY, size, size), option.stack());
        }

        int textY = y + (optionHeight - target.textHeight()) / 2;
        String count = "×" + option.stack().count();
        int countX = Math.max(left, right - gap - target.textWidth(count));
        target.drawText(countX, textY, count, theme.titleText());
        int nameX = left + size + gap;
        int nameWidth = countX - gap - nameX;
        if (nameWidth > 0) {
            target.beginClip(nameX, optionsBounds.y(), nameWidth, optionsBounds.height());
            try {
                target.drawText(nameX, textY, slots.name(option.stack()), theme.titleText());
            } finally {
                target.endClip();
            }
        }
    }

    private record Row(int top, String heading, Option option) {}
    private record Option(int slot, int index, ItemSlotView.Stack stack) {}
}
