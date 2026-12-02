package com.github.postyizhan.betterquesting.client.gui;

/**
 * Immutable colour set for the read-only quest list, as plain ARGB {@code int}s.
 *
 * <p>Upstream BetterQuesting keeps its GUI colours in a theme/resource registry
 * ({@code betterquesting.api2.client.gui.resources.colors.GuiColorStatic} and friends). That
 * registry cannot be ported as-is: its values resolve through OpenGL colour calls, and this
 * package must stay free of platform dependencies. This type therefore takes <em>only the
 * part of the upstream theme the quest list needs</em>: the panel chrome colours and border
 * thickness plus the five text colours. The full theme registry and resource packs are deliberately
 * not migrated in this step.</p>
 *
 * <p>This is a pure value type. It performs no drawing, holds no platform references, and knows
 * nothing about coordinates: {@link CanvasPanelChrome} and {@link QuestListCanvasModel} read it to
 * decide <em>colours</em> (and the border thickness, which belongs to the panel chrome), never
 * geometry or command counts.</p>
 *
 * <h2>Default equals the legacy constants</h2>
 * <p>{@link #DEFAULT} carries exactly the values that {@link CanvasPanelChrome} and
 * {@link QuestListCanvasModel} previously hardcoded, which is what makes the migration a pure
 * refactor: the zero-argument entry points delegate to {@link #DEFAULT} and keep producing the same
 * commands.</p>
 *
 * <h2>Fail-closed</h2>
 * <p>Every API taking a theme treats {@code null} as {@link #DEFAULT}; a missing theme never throws
 * and never yields unstyled output.</p>
 *
 * @param background      ARGB fill of the whole panel, drawn underneath everything else
 * @param border          ARGB colour of the four border strips
 * @param borderThickness  thickness of every border strip, in canvas units; at least {@code 1}
 * @param title           ARGB colour of the title line
 * @param name            ARGB colour of each quest's name line
 * @param id              ARGB colour of each quest's UUID line
 * @param description     ARGB colour of each quest's description line
 * @param notice          ARGB colour of the empty / no-match label and the overflow notice
 */
public record QuestListTheme(
    int background,
    int border,
    int borderThickness,
    int title,
    int name,
    int id,
    int description,
    int notice
) {
    /** The legacy hardcoded colours: a dark translucent panel with white titles and grey details. */
    public static final QuestListTheme DEFAULT = new QuestListTheme(
        0xE0101010,
        0xFF3C3C3C,
        1,
        0xFFFFFFFF,
        0xFFFFFFFF,
        0xFF808080,
        0xFFC0C0C0,
        0xFF808080);

    /**
     * A light variant: an almost opaque off-white panel with near-black titles and dark grey
     * details.
     *
     * <p>All seven colour fields differ from {@link #DEFAULT}, which is what makes this a
     * genuinely different theme rather than a partial restyle; {@code QuestListThemeTest} locks
     * that in. Only {@code borderThickness} is shared with {@link #DEFAULT}.</p>
     *
     * <p>This value is <em>defined but not wired to anything yet</em>. No theme switch, config
     * option, resource pack, or screen reads it, and nothing falls back to it; {@link #DEFAULT}
     * remains the only theme in use until a later stage introduces theme selection.</p>
     */
    public static final QuestListTheme LIGHT = new QuestListTheme(
        0xF0F2F2F2,
        0xFF9A9A9A,
        1,
        0xFF101010,
        0xFF101010,
        0xFF5A5A5A,
        0xFF2B2B2B,
        0xFF5A5A5A);

    public QuestListTheme {
        if (borderThickness < 1) {
            throw new IllegalArgumentException("borderThickness must be at least 1: " + borderThickness);
        }
    }

    /** Returns this theme with {@code borderThickness} replaced; the colours are kept. */
    public QuestListTheme withBorderThickness(int borderThickness) {
        return new QuestListTheme(
            background, border, borderThickness, title, name, id, description, notice);
    }
}
