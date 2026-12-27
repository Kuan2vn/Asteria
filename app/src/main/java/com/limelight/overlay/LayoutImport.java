package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.RectF;

import com.limelight.GameMenu;
import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.utils.KeyConfigHelper;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Layouts to start with, those made with older versions, and layouts from files. */
public final class LayoutImport {
    private static final String OLD_GAMEPAD = "OSC", OLD_KEYS = "OSC_Keyboard";
    private static final String FORMAT = "artemis-plus-layout";
    /** Element numbers of the old gamepad, from 1. */
    private static final int[] OLD_PAD = {0, 0, PAD_LT, PAD_RT, PAD_LB, PAD_RB, PAD_A, PAD_B, PAD_X, PAD_Y, PAD_BACK, PAD_START,
            0, 0, PAD_L3, PAD_R3, PAD_GUIDE};

    private LayoutImport() {
    }

    static void firstLayouts(Context context, OverlayStore store, int screenWidth, int screenHeight, Mm mm) {
        float width = screenWidth / mm.x, height = screenHeight / mm.y;
        store.add(OverlayLayout.create(OverlayLayout.GAMEPAD_AND_SHORTCUTS, context.getString(R.string.ov_layout_gamepad), width, height));
        store.add(OverlayLayout.create(OverlayLayout.KEYBOARD_AND_MOUSE, context.getString(R.string.ov_layout_keys), width, height));
        store.activate(0);
        // Old layouts were kept in pixels of the screen held sideways
        width = Math.max(screenWidth, screenHeight) / mm.x;
        height = Math.min(screenWidth, screenHeight) / mm.y;
        OverlayLayout old = empty(context.getString(R.string.ov_layout_old), width, height);
        addOld(context, strings(context, OLD_GAMEPAD), old, mm);
        for (String suffix : new String[]{"", "_2", "_3", "_4", "_5"}) {
            Map<String, String> saved = strings(context, OLD_KEYS + suffix);
            if (saved.isEmpty()) continue;
            OverlayLayout target = suffix.isEmpty() ? old : empty(old.name, width, height);
            addOld(context, saved, target, mm);
            if (target != old && !target.items.isEmpty()) store.add(target);
        }
        if (!old.items.isEmpty()) {
            store.add(old);
        } else {
            store.activate(0);
        }
    }

    private static OverlayLayout empty(String name, float width, float height) {
        OverlayLayout layout = new OverlayLayout();
        layout.name = name;
        layout.landscapeWidth = width;
        layout.landscapeHeight = height;
        return layout;
    }

    private static Map<String, String> strings(Context context, String file) {
        Map<String, String> values = new HashMap<>();
        SharedPreferences prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getValue() instanceof String) values.put(entry.getKey(), (String) entry.getValue());
        }
        return values;
    }

    private static void addOld(Context context, Map<String, String> saved, OverlayLayout layout, Mm mm) {
        for (Map.Entry<String, String> entry : saved.entrySet()) {
            try {
                JSONObject place = new JSONObject(entry.getValue());
                if (!place.optBoolean("ENABLED", true)) continue;
                OverlayItem item = oldItem(context, entry.getKey());
                if (item == null) continue;
                float left = place.getInt("LEFT") / mm.x, top = place.getInt("TOP") / mm.y;
                RectF rect = new RectF(left, top, left + Math.max(3, place.getInt("WIDTH") / mm.x), top + Math.max(3, place.getInt("HEIGHT") / mm.y));
                layout.setPlace(item, rect, layout.landscapeWidth, layout.landscapeHeight);
                layout.items.add(item);
            } catch (JSONException | RuntimeException e) {
                LimeLog.warning("Skipping old button " + entry.getKey() + ": " + e);
            }
        }
    }

    /** The button behind an id of the old layouts, or null for those that have no use any more. */
    static OverlayItem oldItem(Context context, String id) {
        if (id.matches("\\d+")) {
            int number = Integer.parseInt(id);
            if (number == 1) return OverlayItem.control(OverlayItem.DPAD, OverlayItem.PAD_DPAD);
            if (number == 12) return OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_LEFT);
            if (number == 13) return OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_RIGHT);
            if (number == 65) return OverlayItem.button(PAD_TOUCHPAD);
            return number > 0 && number < OLD_PAD.length ? OverlayItem.button(OLD_PAD[number]) : null;
        }
        if (id.startsWith("rocker_")) return OverlayItem.control(OverlayItem.STICK, OverlayItem.WASD);
        if (id.startsWith("dpad_")) return OverlayItem.control(OverlayItem.DPAD, OverlayItem.WASD);
        if (id.startsWith("custom_")) return oldShortcut(context, id.substring(7));
        boolean mouse = id.startsWith("m_"), key = id.startsWith("key_");
        if (!mouse && !key) return null;
        boolean toggle = id.startsWith("m_s_") || id.startsWith("key_s_");
        int number = Integer.parseInt(id.substring(id.lastIndexOf('_') + 1));
        int code = key ? fromAndroid(number) : number >= 1 && number <= 5 ? MOUSE_LEFT + number - 1 : 0;
        if (code == 0) return null;
        OverlayItem item = OverlayItem.button(code);
        item.toggle = toggle;
        return item;
    }

    private static OverlayItem oldShortcut(Context context, String id) {
        String json = context.getSharedPreferences(GameMenu.PREF_NAME, Context.MODE_PRIVATE).getString(GameMenu.KEY_NAME, "");
        KeyConfigHelper.ShortcutFile file = json.isEmpty() ? null : KeyConfigHelper.parseShortcutFile(json);
        for (int i = 0; file != null && file.data != null && i < file.data.size(); i++) {
            KeyConfigHelper.Shortcut shortcut = file.data.get(i);
            String its = shortcut.id == null || shortcut.id.isEmpty() ? String.valueOf(i) : shortcut.id;
            if (!its.equals(id)) continue;
            short[] codes = KeyConfigHelper.toCodes(shortcut);
            Integer[] boxed = new Integer[codes.length];
            for (int k = 0; k < codes.length; k++) boxed[k] = codes[k] & 0xFF;
            OverlayItem item = OverlayItem.button(boxed);
            item.label = shortcut.name == null ? "" : shortcut.name;
            item.toggle = shortcut.sticky;
            return item;
        }
        return null;
    }

    // ---- Files ----

    /** File content of the layout in use. */
    public static String export(Context context) throws JSONException {
        OverlayStore store = new OverlayStore(context);
        return store.isEmpty() ? null : store.active().toJson().put("format", FORMAT).toString(2);
    }

    /** Adds the layout of a file, also one exported by older versions, and returns its name. */
    public static String importFile(Context context, String text) throws JSONException {
        android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
        ((android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
        Mm mm = new Mm(metrics);
        OverlayStore store = new OverlayStore(context);
        mm.read(metrics, store.screen(metrics.widthPixels, metrics.heightPixels).correction);
        if (store.isEmpty()) firstLayouts(context, store, metrics.widthPixels, metrics.heightPixels, mm);
        JSONObject json = new JSONObject(text);
        OverlayLayout layout;
        if (FORMAT.equals(json.optString("format"))) {
            layout = OverlayLayout.fromJson(json);
        } else {
            Map<String, String> saved = new HashMap<>();
            for (Iterator<String> it = json.keys(); it.hasNext(); ) {
                String key = it.next();
                saved.put(key, json.getString(key));
            }
            layout = empty(context.getString(R.string.ov_layout_old), Math.max(metrics.widthPixels, metrics.heightPixels) / mm.x,
                    Math.min(metrics.widthPixels, metrics.heightPixels) / mm.y);
            addOld(context, saved, layout, mm);
            if (layout.items.isEmpty()) throw new JSONException(context.getString(R.string.ov_import_nothing));
        }
        store.add(layout);
        return layout.name;
    }
}
