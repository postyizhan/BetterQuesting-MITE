package com.github.postyizhan.betterquesting.api2.client.gui.themes.presets;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IThemeRegistry;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;

public enum PresetIcon {
    ICON_TICK("icon_tick"),
    ICON_CROSS("icon_cross"),

    ICON_POSITIVE("icon_positive"),
    ICON_NEGATIVE("icon_negative"),

    ICON_LEFT("icon_left"),
    ICON_RIGHT("icon_right"),
    ICON_UP("icon_up"),
    ICON_DOWN("icon_down"),
    ICON_INFO("icon_info"),
    ICON_DESC("icon_desc"),
    ICON_IMAGE("icon_image"),
    ICON_BOOKS("icon_books"),

    ICON_PROPS("icon_props"),
    ICON_GEAR("icon_gear"),
    ICON_TRASH("icon_trash"),
    ICON_SELECTION("icon_selection"),
    ICON_COPY("icon_copy"),
    ICON_GRAB("icon_grab"),
    ICON_NEW("icon_new"),
    ICON_GRID("icon_grid"),
    ICON_TWO_WAY("icon_two_way"),
    ICON_LINK("icon_link"),
    ICON_SORT("icon_sort"),
    ICON_VIEW("icon_view"),
    ICON_FUNC("icon_func"),
    ICON_CURSOR("icon_cursor"),
    ICON_REFRESH("icon_refresh"),
    ICON_ITEM("icon_item"),
    ICON_SCALE("icon_scale"),
    ICON_PAINT("icon_paint"),

    ICON_EXIT("icon_exit"),
    ICON_NOTICE("icon_notice"),
    ICON_PARTY("icon_party"),
    ICON_THEME("icon_theme"),
    ICON_HOME("icon_home"),

    ICON_AV_PLAY("icon_av_play"),
    ICON_AV_PAUSE("icon_av_pause"),
    ICON_AV_STOP("icon_av_stop"),
    ICON_AV_BACK("icon_av_back"),
    ICON_AV_SKIP("icon_av_skip"),
    ICON_AV_FF("icon_av_fastforward"),
    ICON_AV_REWIND("icon_av_rewind"),
    ICON_AV_SOUND("icon_av_sound"),
    ICON_AV_VOL_UP("icon_av_vol_up"),
    ICON_AV_VOL_DOWN("icon_av_vol_down"),
    ICON_AV_VOL_MUTE("icon_av_vol_mute"),

    ICON_FILE("icon_file"),
    ICON_FOLDER_OPEN("icon_folder_open"),
    ICON_FOLDER_CLOSED("icon_folder_closed"),
    ICON_DIR_UP("icon_dir_up"),
    ICON_PG_NEXT("icon_pg_next"),
    ICON_PG_PREV("icon_pg_prev"),
    ICON_UPLOAD("icon_upload"),
    ICON_SAVE("icon_save"),

    ICON_VISIBILITY_HIDDEN("icon_visibility_hidden"),
    ICON_VISIBILITY_NORMAL("icon_visibility_normal"),
    ICON_VISIBILITY_IMPLICIT("icon_visibility_implicit"),

    ICON_LOCKED("icon_locked"),
    ICON_UNLOCKED("icon_unlocked"),

    ICON_VIEW_MODE_OFF("icon_view_mode_off"),
    ICON_VIEW_MODE_ON("icon_view_mode_on"),

    ICON_QUEST_LINES_SHOWN("icon_quest_lines_shown"),

    ICON_BOX_FIT("icon_box_fit"),
    ICON_ZOOM("icon_zoom"),
    ICON_ZOOM_IN("icon_zoom_in"),
    ICON_ZOOM_OUT("icon_zoom_out"),

    ICON_BOOKMARK("icon_bookmark"),
    ICON_QUEST("icon_quest"),

    ICON_CHEST("icon_chest"),
    ICON_CHEST_ALL("icon_chest_all"),
    ICON_MENU("icon_menu"),

    ICON_PATREON("icon_patreon"),
    ICON_TWITCH("icon_twitch");

    public static final ResourceKey TX_ICONS = new ResourceKey(
        BetterQuestingConstants.RESOURCE_DOMAIN, "textures/gui/editor_icons.png");

    private final ResourceKey key;

    PresetIcon(String key) {
        this.key = new ResourceKey(BetterQuestingConstants.RESOURCE_DOMAIN, key);
    }

    public IGuiTexture getTexture() {
        return ThemeRegistry.INSTANCE.getTexture(this.key);
    }

    public ResourceKey getKey() {
        return this.key;
    }

    public static void registerIcons(IThemeRegistry reg) {
        icon(reg, ICON_TICK, 128, 0);
        icon(reg, ICON_CROSS, 160, 16);
        icon(reg, ICON_POSITIVE, 32, 16);
        icon(reg, ICON_NEGATIVE, 112, 16);
        icon(reg, ICON_LEFT, 208, 16);
        icon(reg, ICON_RIGHT, 224, 16);
        icon(reg, ICON_UP, 176, 16);
        icon(reg, ICON_DOWN, 192, 16);

        icon(reg, ICON_PROPS, 0, 0);
        icon(reg, ICON_GEAR, 0, 16);
        icon(reg, ICON_TRASH, 16, 0);
        icon(reg, ICON_SELECTION, 16, 16);
        icon(reg, ICON_COPY, 32, 0);
        icon(reg, ICON_GRAB, 48, 0);
        icon(reg, ICON_NEW, 48, 16);
        icon(reg, ICON_GRID, 64, 0);
        icon(reg, ICON_TWO_WAY, 64, 16);
        icon(reg, ICON_LINK, 80, 0);
        icon(reg, ICON_SORT, 80, 16);
        icon(reg, ICON_VIEW, 96, 0);
        icon(reg, ICON_FUNC, 96, 16);
        icon(reg, ICON_CURSOR, 112, 0);
        icon(reg, ICON_REFRESH, 128, 16);
        icon(reg, ICON_ITEM, 144, 0);
        icon(reg, ICON_SCALE, 144, 16);
        icon(reg, ICON_PAINT, 48, 48);
        icon(reg, ICON_EXIT, 160, 0);
        icon(reg, ICON_NOTICE, 176, 0);
        icon(reg, ICON_PARTY, 192, 0);
        icon(reg, ICON_THEME, 208, 0);
        icon(reg, ICON_HOME, 224, 0);
        icon(reg, ICON_INFO, 64, 80);
        icon(reg, ICON_DESC, 208, 64);
        icon(reg, ICON_BOOKS, 224, 64);
        icon(reg, ICON_IMAGE, 240, 64);

        icon(reg, ICON_AV_PLAY, 0, 32);
        icon(reg, ICON_AV_PAUSE, 32, 32);
        icon(reg, ICON_AV_STOP, 16, 32);
        icon(reg, ICON_AV_BACK, 48, 32);
        icon(reg, ICON_AV_SKIP, 64, 32);
        icon(reg, ICON_AV_FF, 32, 80);
        icon(reg, ICON_AV_REWIND, 48, 80);
        icon(reg, ICON_AV_VOL_UP, 80, 32);
        icon(reg, ICON_AV_VOL_DOWN, 96, 32);
        icon(reg, ICON_AV_VOL_MUTE, 112, 32);
        icon(reg, ICON_AV_SOUND, 128, 32);

        icon(reg, ICON_FILE, 0, 64);
        icon(reg, ICON_FOLDER_OPEN, 16, 64);
        icon(reg, ICON_FOLDER_CLOSED, 32, 64);
        icon(reg, ICON_DIR_UP, 48, 64);
        icon(reg, ICON_PG_PREV, 224, 48);
        icon(reg, ICON_PG_NEXT, 240, 48);
        icon(reg, ICON_SAVE, 0, 80);

        icon(reg, ICON_VISIBILITY_NORMAL, 192, 80);
        icon(reg, ICON_VISIBILITY_IMPLICIT, 208, 80);
        icon(reg, ICON_VISIBILITY_HIDDEN, 224, 80);

        icon(reg, ICON_LOCKED, 80, 48);
        icon(reg, ICON_UNLOCKED, 96, 48);

        icon(reg, ICON_VIEW_MODE_OFF, 240, 80);
        icon(reg, ICON_VIEW_MODE_ON, 96, 0);
        icon(reg, ICON_QUEST_LINES_SHOWN, 0, 96);

        icon(reg, ICON_BOX_FIT, 80, 64);
        icon(reg, ICON_ZOOM, 96, 64);
        icon(reg, ICON_ZOOM_IN, 112, 64);
        icon(reg, ICON_ZOOM_OUT, 128, 64);
        icon(reg, ICON_CHEST_ALL, 144, 64);
        icon(reg, ICON_CHEST, 160, 64);
        icon(reg, ICON_BOOKMARK, 176, 64);
        icon(reg, ICON_MENU, 192, 64);
        icon(reg, ICON_QUEST, 80, 80);

        icon(reg, ICON_PATREON, 144, 80);
        icon(reg, ICON_TWITCH, 160, 80);
    }

    private static void icon(IThemeRegistry reg, PresetIcon icon, int u, int v) {
        reg.setDefaultTexture(
            icon.key, new SimpleTexture(TX_ICONS, new GuiRectangle(u, v, 16, 16)).maintainAspect(true));
    }
}
