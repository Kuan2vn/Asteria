package com.limelight.preferences;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.preference.PreferenceManager;

import com.limelight.QuickMenu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which settings are in front, which are folded away as advanced, and which belong together across pages. */
final class SettingsPlan {
    private static final String MOVED = "settings_moved", PINNED = "settings_pinned";

    /** Hardly ever changed. Details follow the setting they belong to, so they are not listed. */
    static final Set<String> ADVANCED = new HashSet<>(Arrays.asList(
            "checkbox_enforce_display_mode", "checkbox_unlock_fps", "checkbox_full_range", "checkbox_prevent_packet_loss",
            "checkbox_enable_view_top_center", "seekbar_resolution_scale_factor", "checkbox_enable_fullexdisplay", "render_mode_list",
            "checkbox_enable_clear_default_special_button", "import_special_button_file", "option_help_custom_keys",
            "import_keyboard_file", "export_keyboard_file", "checkbox_back_as_guide", "checkbox_multi_controller",
            "checkbox_gamepad_motion_sensors", "checkbox_gamepad_motion_fallback", "checkbox_gamepad_touchpad_as_mouse",
            "checkbox_usb_driver", "checkbox_enable_joyconfix", "checkbox_gamepad_enable_battery_report",
            "checkbox_mouse_nav_buttons", "checkbox_ignore_synth_events", "checkbox_trackpad_swap_axis",
            "checkbox_trackpad_drag_drop_vibration", "seekbar_trackpad_drag_drop_threshold", "checkbox_right_alt_as_meta",
            "checkbox_force_qwerty", "checkbox_enable_audiofx", "checkbox_hide_clipboard_content", "checkbox_enable_sops",
            "checkbox_enable_perf_logging", "share_performance_logs", "option_view_shared_pref_logs", "look_bend", "look_sixty"));

    /** Settings of other sections that are often wanted next. Shown as shortcuts below a section. */
    static final Map<String, String[]> RELATED = new HashMap<>();

    /** Settings that also have an entry in the Back menu. */
    static final Map<String, QuickMenu.Item> MENU = new HashMap<>();

    static {
        RELATED.put("main.picture", new String[]{"frame_pacing", "video_format", "seekbar_metered_bitrate_kbps", "seekbar_resolution_scale_factor"});
        RELATED.put("main.stream", new String[]{"arrange_quick_menu", "checkbox_enable_perf_logging", "checkbox_disable_warnings"});
        RELATED.put("look.colors", new String[]{"look_stream", "edit_screen_controls"});
        RELATED.put("look.blocks", new String[]{"look_stream_glass"});
        RELATED.put("look.stream", new String[]{"arrange_quick_menu", "edit_screen_controls"});
        RELATED.put("video.speed", new String[]{"list_fps", "list_resolution", "checkbox_enable_perf_overlay"});
        RELATED.put("video.lsfg", new String[]{"list_fps", "checkbox_enable_perf_overlay"});
        RELATED.put("video.color", new String[]{"seekbar_bitrate_kbps", "list_resolution"});
        RELATED.put("video.network", new String[]{"seekbar_bitrate_kbps", "checkbox_disable_warnings"});
        RELATED.put("screen.window", new String[]{"list_video_scale_mode", "checkbox_use_virtual_display"});
        RELATED.put("screen.full", new String[]{"list_video_scale_mode", "list_resolution"});
        RELATED.put("screen.zoom", new String[]{"list_video_scale_mode", "mouse_mode_list"});
        RELATED.put("screen.virtual", new String[]{"list_resolution"});
        RELATED.put("menu.quick", new String[]{"list_tap_three", "look_stream", "checkbox_show_overlay_zoom_toggle_button", "checkbox_enable_perf_overlay"});
        RELATED.put("menu.notice", new String[]{"checkbox_enable_perf_overlay", "checkbox_smart_clipboard_sync"});
        RELATED.put("touch.mode", new String[]{"edit_screen_controls", "checkbox_show_overlay_zoom_toggle_button", "checkbox_vibrate_keyboard"});
        RELATED.put("touch.tap", new String[]{"arrange_quick_menu", "checkbox_enable_floating_button"});
        RELATED.put("touch.trackpad", new String[]{"seekbar_trackpad_sensitivity_x", "edit_screen_controls"});
        RELATED.put("overlay.pad", new String[]{"mouse_mode_list", "checkbox_flip_face_buttons", "arrange_quick_menu"});
        RELATED.put("overlay.keyboard", new String[]{"list_tap_three", "checkbox_enable_commit_text"});
        RELATED.put("pad.buttons", new String[]{"checkbox_show_onscreen_controls", "checkbox_usb_driver"});
        RELATED.put("pad.rumble", new String[]{"checkbox_show_onscreen_controls", "checkbox_vibrate_keyboard"});
        RELATED.put("pad.mouse", new String[]{"seekbar_touchpad_sensitivity_opacity"});
        RELATED.put("mouse.mouse", new String[]{"mouse_mode_list", "checkbox_mouse_emulation"});
        RELATED.put("mouse.trackpad", new String[]{"seekbar_touchpad_sensitivity_opacity"});
        RELATED.put("mouse.keyboard", new String[]{"checkbox_enable_sticky_modifier_key_virtual_keyboard", "import_special_button_file"});
        RELATED.put("sound.clipboard", new String[]{"arrange_quick_menu"});
        RELATED.put("about.apps", new String[]{"look_palette"});
        RELATED.put("about.stats", new String[]{"checkbox_enable_perf_overlay"});

        MENU.put("list_resolution", QuickMenu.Item.QUALITY);
        MENU.put("list_fps", QuickMenu.Item.QUALITY);
        MENU.put("seekbar_bitrate_kbps", QuickMenu.Item.QUALITY);
        MENU.put("list_video_scale_mode", QuickMenu.Item.ASPECT);
        MENU.put("checkbox_enable_perf_overlay", QuickMenu.Item.STATS);
        MENU.put("lsfg_on", QuickMenu.Item.LSFG);
        MENU.put("mouse_mode_list", QuickMenu.Item.TOUCH_MODE);
        MENU.put("checkbox_enable_touch_sensitivity", QuickMenu.Item.TOUCH_SPEED);
        MENU.put("checkbox_show_onscreen_controls", QuickMenu.Item.GAMEPAD);
        MENU.put("checkbox_enable_keyboard", QuickMenu.Item.SHORTCUTS);
        MENU.put("edit_screen_controls", QuickMenu.Item.EDIT);
        MENU.put("checkbox_enable_floating_button", QuickMenu.Item.FLOATING_BUTTON);
        MENU.put("checkbox_show_overlay_zoom_toggle_button", QuickMenu.Item.ZOOM);
        MENU.put("checkbox_smart_clipboard_sync", QuickMenu.Item.SEND_CLIPBOARD);
        MENU.put("look_palette", QuickMenu.Item.APP_LOOK);
        MENU.put("look_block", QuickMenu.Item.APP_LOOK);
    }

    private SettingsPlan() {
    }

    static String[] related(String section) {
        String[] keys = RELATED.get(section);
        return keys == null ? new String[0] : keys;
    }

    // ---- What the user has moved. Belongs to the app, not to a profile. ----

    private static SharedPreferences preferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    private static Set<String> read(Context context, String key) {
        String stored = preferences(context).getString(key, "");
        return new LinkedHashSet<>(stored.isEmpty() ? Collections.emptyList() : Arrays.asList(stored.split(",")));
    }

    private static void write(Context context, String key, Set<String> keys) {
        preferences(context).edit().putString(key, TextUtils.join(",", keys)).apply();
    }

    private static void flip(Context context, String set, String key) {
        Set<String> keys = read(context, set);
        if (!keys.remove(key)) keys.add(key);
        write(context, set, keys);
    }

    /** Stores only what differs from the usual place, so later versions can still improve the rest. */
    static boolean isAdvanced(Context context, String key) {
        return ADVANCED.contains(key) != read(context, MOVED).contains(key);
    }

    static void switchPlace(Context context, String key) {
        flip(context, MOVED, key);
    }

    static boolean isPinned(Context context, String key) {
        return read(context, PINNED).contains(key);
    }

    static List<String> pinned(Context context) {
        return new ArrayList<>(read(context, PINNED));
    }

    static void switchPin(Context context, String key) {
        flip(context, PINNED, key);
    }

    static boolean isPlanKey(String key) {
        return MOVED.equals(key) || PINNED.equals(key);
    }
}
