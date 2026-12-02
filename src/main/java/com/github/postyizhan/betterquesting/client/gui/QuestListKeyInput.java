package com.github.postyizhan.betterquesting.client.gui;

import java.util.Optional;

/**
 * Pure parser that turns one key event into the next {@link QuestListQueryState}, or reports that
 * the key is not a search edit.
 *
 * <p>This is the "key → new query session" step only. It holds no screen, no
 * {@link PanelInteractionController} and no static state; it dispatches nothing, draws nothing,
 * and never throws, because {@link QuestListSearch} already fails closed on its own inputs. The
 * caller remains responsible for installing the returned session's canvas through
 * {@link PanelInteractionController#replaceContent(CanvasModel, int)} and for everything the
 * platform does with a key this class does not claim.</p>
 *
 * <p>An {@link Optional#empty()} result means <em>this key is not the search's business</em>. The
 * caller must then continue with the platform's default handling instead of swallowing the event:
 * {@link #KEY_ESCAPE} closes the screen, a backspace on an already empty query has nothing to
 * delete, and control characters never become query text.</p>
 *
 * <p>Only printable characters ({@code >= ' '} and not {@code DEL}) are typed into the query. A
 * printable character the query ignores — a lone surrogate half, which can never form a valid pair
 * on its own — also yields {@link Optional#empty()} because the session did not change.</p>
 */
public final class QuestListKeyInput {
    /** 1.6.4 {@code Keyboard} key code: Escape; left to the platform, which closes the screen. */
    public static final int KEY_ESCAPE = 1;
    /** 1.6.4 {@code Keyboard} key code: Backspace; removes the last code point of the query. */
    public static final int KEY_BACKSPACE = 14;

    private QuestListKeyInput() {
    }

    /**
     * Applies one key event to {@code state}.
     *
     * @param state the current query session; {@code null} means the screen takes no text input
     * @param character the character the platform reported for the event
     * @param keyCode the platform key code of the event
     * @return the session with the query edited by this key, or {@link Optional#empty()} when the
     *     key is not a search edit, the session is {@code null}, or the query did not change
     */
    public static Optional<QuestListQueryState> apply(
        QuestListQueryState state, char character, int keyCode) {
        if (state == null || keyCode == KEY_ESCAPE) {
            return Optional.empty();
        }
        if (keyCode == KEY_BACKSPACE) {
            return edited(state.withoutLastCharacter(), state);
        }
        if (character < ' ' || character == 127) {
            return Optional.empty();
        }
        return edited(state.appended(character), state);
    }

    private static Optional<QuestListQueryState> edited(QuestListQueryState next, QuestListQueryState current) {
        return next == current ? Optional.empty() : Optional.of(next);
    }
}
