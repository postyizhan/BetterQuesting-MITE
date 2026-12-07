package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** Party roster and invite notification drawn in scaled GUI coordinates. */
public final class PartyPanel {
    private static final String KEY = "betterquesting.gui.party.";
    private static final BQTheme THEME = BQTheme.DEFAULT;
    private static final String UNKNOWN = "—";
    private static final int ROW_HEIGHT = 18;
    private static final int COMPACT_ROW_HEIGHT = 26;
    private static final int COMPACT_WIDTH = 350;
    private static final int COMPLETION_WIDTH = 90;
    private static final int ROLE_WIDTH = 45;
    private static final int STATUS_WIDTH = 39;
    private static final int ROW_START = 41;
    private static final int COMPACT_ROW_START = 33;
    private static final int FOOTER_HEIGHT = 54;
    private static final int NOTICE_MARGIN = 6;
    private static final int NOTICE_HEIGHT = 40;

    private final CanvasDrawTarget target;
    private final CanvasRenderAdapter renderer;
    private final UnaryOperator<String> translate;

    /** A missing completion count is represented by null. For offline members this is the last known count. */
    public record Member(String name, EnumPartyStatus role, boolean online, Integer completion, boolean viewer) {}

    public record Roster(String name, boolean leader, boolean sharesRewards, Integer partyTotal, List<Member> members) {
        public Roster(String name, boolean leader, boolean sharesRewards, List<Member> members) {
            this(name, leader, sharesRewards, null, members);
        }

        public Roster {
            members = members.stream().sorted(Comparator
                .comparing((Member member) -> member.role() != EnumPartyStatus.OWNER)
                .thenComparing(Member::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Member::name)).toList();
        }

        public Integer viewerCompletion() {
            for (Member member : members) {
                if (member.viewer()) return member.completion();
            }
            return null;
        }

        /** Averages every online member, rounding exact halfway values up to the next tenth. */
        public Optional<BigDecimal> onlineAverage() {
            long total = 0;
            int online = 0;
            for (Member member : members) {
                if (!member.online()) continue;
                if (member.completion() == null) return Optional.empty();
                total += member.completion();
                online++;
            }
            return online == 0 ? Optional.empty()
                : Optional.of(BigDecimal.valueOf(total).divide(BigDecimal.valueOf(online), 1, RoundingMode.HALF_UP));
        }
    }

    public enum InvitationAction {
        ACCEPT("accept"), DECLINE("decline"), IGNORE("ignore");

        private final String key;

        InvitationAction(String key) {
            this.key = key;
        }
    }

    public PartyPanel(CanvasDrawTarget target, UnaryOperator<String> translate) {
        this.target = target;
        this.renderer = new CanvasRenderAdapter(target);
        this.translate = translate;
    }

    public static CanvasRect bounds(int width, int height) {
        int panelWidth = Math.min(404, width - 16);
        int panelHeight = Math.min(258, height - 58);
        if (panelWidth < 214 || panelHeight < rowStart(panelWidth) + rowHeight(panelWidth) + FOOTER_HEIGHT) return null;
        return new CanvasRect((width - panelWidth) / 2, height - panelHeight - 8, panelWidth, panelHeight);
    }

    public static CanvasRect rosterBounds(CanvasRect panel) {
        return new CanvasRect(panel.x() + 8, panel.y() + rowStart(panel.width()), panel.width() - 16,
            rowCapacity(panel) * rowHeight(panel.width()));
    }

    public static int maxOffset(CanvasRect panel, Roster roster) {
        return roster == null ? 0 : Math.max(0, roster.members().size() - rowCapacity(panel));
    }

    private static int rowCapacity(CanvasRect panel) {
        return (panel.height() - rowStart(panel.width()) - FOOTER_HEIGHT) / rowHeight(panel.width());
    }

    private static int rowStart(int panelWidth) {
        return panelWidth < COMPACT_WIDTH ? COMPACT_ROW_START : ROW_START;
    }

    private static int rowHeight(int panelWidth) {
        return panelWidth < COMPACT_WIDTH ? COMPACT_ROW_HEIGHT : ROW_HEIGHT;
    }

    public void draw(CanvasRect panel, Roster roster, int offset, String syncStatus, String answerStatus) {
        fill(panel, THEME.borderColor());
        fill(new CanvasRect(panel.x() + 1, panel.y() + 1, panel.width() - 2, panel.height() - 2),
            THEME.contentBackground());
        int left = panel.x() + 8;
        int width = panel.width() - 16;
        int top = panel.y();
        int bottom = top + panel.height();
        String title = roster == null || roster.name().isBlank() ? label("title") : roster.name();
        text(left, top + 8, roster == null ? width : width - 68, title, THEME.titleText());

        if (roster == null) {
            if (syncStatus == null) {
                text(left, top + 30, width, label("empty"), THEME.titleText());
                button(new CanvasRect(left, top + 46, 104, 16), label("create"), false, false);
            }
        } else {
            button(new CanvasRect(left + width - 64, top + 3, 64, 16), label("leave"), false, false);
            drawRoster(panel, roster, Math.max(0, Math.min(offset, maxOffset(panel, roster))));
            drawComparison(left, bottom - 51, width, roster);
            drawPartySummary(left, bottom - 31, width, roster);
        }
        String status = syncStatus == null ? label("actions_unavailable") : translate.apply(syncStatus);
        text(left, bottom - 21, width, status, THEME.titleText());
        if (answerStatus != null) {
            text(left, bottom - 11, width, translate.apply(answerStatus), THEME.titleText());
        }
    }

    private void drawComparison(int left, int y, int width, Roster roster) {
        String yours = format("your_completion", completionText(roster.viewerCompletion(), true));
        String average = format("average_completion", roster.onlineAverage().map(BigDecimal::toPlainString).orElse(UNKNOWN));
        String summary = yours + " / " + average;
        if (target.textWidth(summary) > width) {
            text(left, y, width, yours, THEME.titleText());
            text(left, y + 10, width, average, THEME.titleText());
        } else {
            text(left, y, width, summary, THEME.titleText());
        }
    }

    private void drawPartySummary(int left, int y, int width, Roster roster) {
        String rewards = label(roster.sharesRewards() ? "rewards_on" : "rewards_off");
        if (roster.partyTotal() != null) {
            String total = format("party_total", roster.partyTotal().toString());
            int totalWidth = Math.min(width, target.textWidth(total));
            text(left + width - totalWidth, y, totalWidth, total, THEME.titleText());
            width = Math.max(0, width - totalWidth - 6);
        }
        if (width > 0) text(left, y, width, rewards, THEME.titleText());
    }

    private void drawRoster(CanvasRect panel, Roster roster, int offset) {
        CanvasRect rows = rosterBounds(panel);
        int left = rows.x();
        int top = rows.y();
        boolean compact = panel.width() < COMPACT_WIDTH;
        int right = left + rows.width();
        int kickX = right - 108;
        int completionX = (compact ? right : kickX) - COMPLETION_WIDTH;
        int roleX = compact ? left : completionX - ROLE_WIDTH - STATUS_WIDTH;
        int onlineX = roleX + ROLE_WIDTH;
        int nameWidth = (compact ? completionX : roleX) - left - 3;
        text(left, top - 14, nameWidth, label("name"), THEME.accentColor());
        if (!compact) {
            text(roleX, top - 14, ROLE_WIDTH - 3, label("role"), THEME.accentColor());
            text(onlineX, top - 14, STATUS_WIDTH - 3, label("status"), THEME.accentColor());
        }
        text(completionX, top - 14, COMPLETION_WIDTH - 3, label("completion"), THEME.accentColor());
        int count = Math.min(rowCapacity(panel), roster.members().size() - offset);
        for (int row = 0; row < count; row++) {
            Member member = roster.members().get(offset + row);
            int y = top + row * rowHeight(panel.width());
            int nameY = y + (compact ? 1 : 4);
            int statusY = y + (compact ? 13 : 4);
            boolean leader = member.role() == EnumPartyStatus.OWNER;
            text(left, nameY, nameWidth, member.name(), THEME.titleText());
            text(roleX, statusY, ROLE_WIDTH - 3, label(leader ? "leader" : "member"), THEME.titleText());
            text(onlineX, statusY, STATUS_WIDTH - 3, label(member.online() ? "online" : "offline"), THEME.titleText());
            text(completionX, nameY, COMPLETION_WIDTH - 3, completionText(member.completion(), member.online()),
                THEME.titleText());
            if (roster.leader() && !leader) {
                int buttonY = y + (compact ? 10 : 0);
                button(new CanvasRect(kickX, buttonY, 38, 16), label("kick"), false, false);
                button(new CanvasRect(kickX + 42, buttonY, 66, 16), label("transfer"), false, false);
            }
        }
        int maxOffset = maxOffset(panel, roster);
        if (maxOffset > 0) {
            int height = rows.height();
            int x = rows.x() + rows.width() + 3;
            int thumb = Math.max(4, height * count / roster.members().size());
            fill(new CanvasRect(x, top, 2, height), THEME.contentBackground());
            fill(new CanvasRect(x, top + (height - thumb) * offset / maxOffset, 2, thumb), THEME.accentColor());
        }
    }

    public static CanvasRect invitationBounds(int screenWidth) {
        int width = Math.min(204, screenWidth - 2 * NOTICE_MARGIN);
        return width >= 126
            ? new CanvasRect(screenWidth - width - NOTICE_MARGIN, NOTICE_MARGIN, width, NOTICE_HEIGHT) : null;
    }

    public void drawInvitation(CanvasRect bounds, String title, String keyHint, int mouseX, int mouseY) {
        fill(bounds, THEME.accentColor());
        fill(new CanvasRect(bounds.x() + 1, bounds.y() + 1, bounds.width() - 2, bounds.height() - 2),
            THEME.titleBackground());
        text(bounds.x() + 6, bounds.y() + 5, bounds.width() - 12, title, THEME.titleText());
        if (keyHint != null) {
            text(bounds.x() + 6, bounds.y() + 23, bounds.width() - 12, keyHint, THEME.titleText());
        } else {
            for (InvitationAction action : InvitationAction.values()) {
                CanvasRect button = invitationButton(bounds, action);
                button(button, label("invite." + action.key), true, button.contains(mouseX, mouseY));
            }
        }
    }

    public static InvitationAction invitationAction(CanvasRect bounds, int x, int y) {
        if (bounds == null || !bounds.contains(x, y)) return null;
        for (InvitationAction action : InvitationAction.values()) {
            if (invitationButton(bounds, action).contains(x, y)) return action;
        }
        return null;
    }

    private static CanvasRect invitationButton(CanvasRect bounds, InvitationAction action) {
        int width = (bounds.width() - 16) / 3;
        int x = bounds.x() + 4 + action.ordinal() * (width + 4);
        return new CanvasRect(x, bounds.y() + 19, width, 16);
    }

    private String label(String suffix) {
        return translate.apply(KEY + suffix);
    }

    private String format(String suffix, String value) {
        return String.format(Locale.ROOT, label(suffix), value);
    }

    private String completionText(Integer completion, boolean online) {
        return completion == null ? UNKNOWN : format(online ? "completed_count" : "last_completed", completion.toString());
    }

    private void button(CanvasRect bounds, String label, boolean enabled, boolean hovered) {
        BqButton button = new BqButton("party", bounds, label, enabled);
        button.updatePointer(hovered, false);
        renderer.draw(button.canvas(THEME, label), bounds);
    }

    private void fill(CanvasRect bounds, int color) {
        target.fillRectangle(bounds.x(), bounds.y(), bounds.width(), bounds.height(), color);
    }

    private void text(int x, int y, int width, String text, int color) {
        if (text.isEmpty()) return;
        if (target.textWidth(text) <= width) {
            target.drawText(x, y, text, color);
        } else {
            target.beginClip(x, y, width, target.textHeight());
            try {
                target.drawText(x, y, text, color);
            } finally {
                target.endClip();
            }
        }
    }
}
