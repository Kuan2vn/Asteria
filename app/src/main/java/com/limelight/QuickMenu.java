package com.limelight;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;

/** What the Back menu can hold: tiles on its first page, and the rest under "Other settings". */
public final class QuickMenu {
    static final String PREF = "quick_menu_order";
    private static final String DIVIDER = "|";

    /** In the order of a fresh install. The ids are stored, so they must not change. */
    public enum Item {
        KEYBOARD("keyboard", R.drawable.ic_ov_keyboard, R.string.ov_keyboard, true),
        TOUCHPAD("touchpad", R.drawable.ic_ov_touchpad, R.string.ov_touchpad, true),
        DOCK("dock", R.drawable.ic_ov_dock, R.string.ov_dock, true),
        GAMEPAD("gamepad", R.drawable.ic_set_pad, R.string.ov_gamepad, true),
        SHORTCUTS("shortcuts", R.drawable.ic_ov_shortcuts, R.string.ov_shortcuts, true),
        ANDROID_KEYBOARD("android_keyboard", R.drawable.ic_android_keyboard, R.string.qm_android_keyboard, true),
        ASPECT("aspect", R.drawable.ic_set_screen, R.string.qm_aspect, true),
        QUALITY("quality", R.drawable.ic_set_video, R.string.qm_quality, true),
        DISPLAY("display", R.drawable.ic_ov_displays, R.string.qm_display, true),
        TOUCH_MODE("touch_mode", R.drawable.ic_set_touch, R.string.qm_touch_mode, true),
        SEND_KEYS("send_keys", R.drawable.ic_ov_windows, R.string.qm_send_keys, true),
        ZOOM("zoom", R.drawable.ic_set_search, R.string.qm_zoom, true),
        STATS("stats", R.drawable.ic_set_about, R.string.qm_stats, true),
        LSFG("lsfg", R.drawable.ic_ov_frames, R.string.qm_lsfg, true),

        APP_LOOK("app_look", R.drawable.ic_ov_palette, R.string.set_page_look, false),
        EDIT("edit", R.drawable.ic_ov_edit, R.string.ov_editor, false),
        LAYOUTS("layouts", R.drawable.ic_ov_layers, R.string.ov_layouts, false),
        LOOK("look", R.drawable.ic_set_overlay, R.string.qm_look, false),
        SEND_CLIPBOARD("send_clipboard", R.drawable.ic_ov_copy, R.string.qm_send_clipboard, false),
        GET_CLIPBOARD("get_clipboard", R.drawable.ic_ov_copy, R.string.qm_get_clipboard, false),
        TASK_MANAGER("task_manager", R.drawable.ic_ov_window, R.string.qm_task_manager, false),
        ROTATE("rotate", R.drawable.ic_ov_reset, R.string.game_menu_rotate_screen, false),
        FLOATING_BUTTON("floating_button", R.drawable.ic_set_menu, R.string.qm_floating_button, false),
        TOUCH_SPEED("touch_speed", R.drawable.ic_ov_timer, R.string.qm_touch_speed, false),
        SERVER_COMMANDS("server_commands", R.drawable.ic_ov_play, R.string.game_menu_server_cmd, false);

        final String id;
        public final int icon, title;
        final boolean quick;

        Item(String id, int icon, int title, boolean quick) {
            this.id = id;
            this.icon = icon;
            this.title = title;
            this.quick = quick;
        }

        private static Item find(String id) {
            for (Item item : values()) {
                if (item.id.equals(id)) return item;
            }
            return null;
        }
    }

    public final List<Item> quick = new ArrayList<>(), other = new ArrayList<>();

    private QuickMenu() {
    }

    public static QuickMenu load(Context context) {
        return parse(preferences(context).getString(PREF, ""));
    }

    static QuickMenu parse(String stored) {
        QuickMenu menu = new QuickMenu();
        List<Item> section = menu.quick;
        for (String id : stored.split(",")) {
            if (id.equals(DIVIDER)) {
                section = menu.other;
                continue;
            }
            Item item = Item.find(id);
            if (item != null && !menu.quick.contains(item) && !menu.other.contains(item)) section.add(item);
        }
        // All of them on a fresh install, and what a later version brings after that
        for (Item item : Item.values()) {
            if (!menu.quick.contains(item) && !menu.other.contains(item)) {
                (item.quick ? menu.quick : menu.other).add(item);
            }
        }
        return menu;
    }

    static String format(List<Item> quick, List<Item> other) {
        StringBuilder text = new StringBuilder();
        for (Item item : quick) text.append(item.id).append(',');
        text.append(DIVIDER);
        for (Item item : other) text.append(',').append(item.id);
        return text.toString();
    }

    static void save(Context context, List<Item> quick, List<Item> other) {
        preferences(context).edit().putString(PREF, format(quick, other)).apply();
    }

    /** Sends an item to the end of the first page, or to the start of the other settings. */
    public static void place(Context context, Item item, boolean quick) {
        QuickMenu menu = load(context);
        if (menu.quick.contains(item) == quick) return;
        menu.quick.remove(item);
        menu.other.remove(item);
        if (quick) menu.quick.add(item);
        else menu.other.add(0, item);
        save(context, menu.quick, menu.other);
    }

    /** Moves a tile one place towards the start or the end. */
    static boolean shift(Context context, Item item, int by) {
        QuickMenu menu = load(context);
        int from = menu.quick.indexOf(item), to = from + by;
        if (from < 0 || to < 0 || to >= menu.quick.size()) return false;
        java.util.Collections.swap(menu.quick, from, to);
        save(context, menu.quick, menu.other);
        return true;
    }

    static void reset(Context context) {
        preferences(context).edit().remove(PREF).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
