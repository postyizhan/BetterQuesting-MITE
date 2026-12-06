package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;

/** Party roster and invite notification drawn in scaled GUI coordinates. */
public final class PartyPanel {
    private static final String KEY = "betterquesting.gui.party.";
    private static final BQTheme THEME = BQTheme.DEFAULT;
    private static final int ROW_HEIGHT = 18;
    private static final int ROW_START = 41;
    private static final int FOOTER_HEIGHT = 54;
    private static final int NOTICE_MARGIN = 6;
    private static final int NOTICE_HEIGHT = 40;

    private final CanvasDrawTarget target;
    private final CanvasRenderAdapter renderer;
    private final UnaryOperator<String> translate;

    public record Member(String name, EnumPartyStatus role, boolean online) {}

    public record Roster(String name, boolean leader, boolean sharesRewards, List<Member> members) {
        public Roster {
            members = members.stream().sorted(Comparator
                .comparing((Member member) -> member.role() != EnumPartyStatus.OWNER)
                .thenComparing(Member::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Member::name)).toList();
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
        if (panelWidth < 214 || panelHeight < ROW_START + ROW_HEIGHT + FOOTER_HEIGHT) return null;
        return new CanvasRect((width - panelWidth) / 2, height - panelHeight - 8, panelWidth, panelHeight);
    }

    public static CanvasRect rosterBounds(CanvasRect panel) {
        return new CanvasRect(panel.x() + 8, panel.y() + ROW_START, panel.width() - 16,
            rowCapacity(panel) * ROW_HEIGHT);
    }

    public static int maxOffset(CanvasRect panel, Roster roster) {
        return roster == null ? 0 : Math.max(0, roster.members().size() - rowCapacity(panel));
    }

    private static int rowCapacity(CanvasRect panel) {
        return (panel.height() - ROW_START - FOOTER_HEIGHT) / ROW_HEIGHT;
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
        text(left, top + 8, width, title, THEME.titleText());

        if (roster == null) {
            if (syncStatus == null) {
                text(left, top + 30, width, label("empty"), THEME.titleText());
                button(new CanvasRect(left, top + 46, 104, 16), label("create"), false, false);
            }
        } else {
            drawRoster(panel, roster, Math.max(0, Math.min(offset, maxOffset(panel, roster))));
            text(left, bottom - 49, width, label("progress_unavailable"), THEME.titleText());
            text(left, bottom - 36, width, label(roster.sharesRewards() ? "rewards_on" : "rewards_off"),
                THEME.titleText());
            button(new CanvasRect(left + width - 64, bottom - 48, 64, 16), label("leave"), false, false);
        }
        String status = syncStatus == null ? label("actions_unavailable") : translate.apply(syncStatus);
        text(left, bottom - 23, width, status, THEME.titleText());
        if (answerStatus != null) {
            text(left, bottom - 11, width, translate.apply(answerStatus), THEME.titleText());
        }
    }

    private void drawRoster(CanvasRect panel, Roster roster, int offset) {
        CanvasRect rows = rosterBounds(panel);
        int left = rows.x();
        int top = rows.y();
        int kickX = left + rows.width() - 108;
        int onlineX = kickX - 39;
        int roleX = onlineX - 45;
        text(left, top - 14, roleX - left - 3, label("name"), THEME.accentColor());
        text(roleX, top - 14, 42, label("role"), THEME.accentColor());
        text(onlineX, top - 14, 36, label("status"), THEME.accentColor());
        int count = Math.min(rowCapacity(panel), roster.members().size() - offset);
        for (int row = 0; row < count; row++) {
            Member member = roster.members().get(offset + row);
            int y = top + row * ROW_HEIGHT;
            boolean leader = member.role() == EnumPartyStatus.OWNER;
            text(left, y + 4, roleX - left - 3, member.name(), THEME.titleText());
            text(roleX, y + 4, 42, label(leader ? "leader" : "member"), THEME.titleText());
            text(onlineX, y + 4, 36, label(member.online() ? "online" : "offline"), THEME.titleText());
            if (roster.leader() && !leader) {
                button(new CanvasRect(kickX, y, 38, 16), label("kick"), false, false);
                button(new CanvasRect(kickX + 42, y, 66, 16), label("transfer"), false, false);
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
