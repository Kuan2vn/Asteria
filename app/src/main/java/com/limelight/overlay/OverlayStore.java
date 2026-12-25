package com.limelight.overlay;

import android.content.Context;
import android.content.SharedPreferences;

import com.limelight.LimeLog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Keeps the layouts, and where the keyboard and touchpad windows were left. */
final class OverlayStore {
    private static final String FILE = "screen_controls";
    private static final String LAYOUTS = "layouts", ACTIVE = "active", WINDOWS = "windows";

    /** Place, size and opacity of a floating window. */
    static final class WindowState {
        /** Center, as a share of the screen. Negative until it was moved. */
        float x = -1, y = -1;
        /** Multiples of the default size. */
        float width = 1, height = 1;
        /** Null to follow the opacity of the layout. */
        Integer opacity;

        private JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject().put("x", x).put("y", y).put("width", width).put("height", height);
            if (opacity != null) o.put("opacity", opacity.intValue());
            return o;
        }

        private static WindowState fromJson(JSONObject o) {
            WindowState s = new WindowState();
            if (o == null) return s;
            s.x = (float) o.optDouble("x", -1);
            s.y = (float) o.optDouble("y", -1);
            s.width = Math.max(0.4f, Math.min(3, (float) o.optDouble("width", 1)));
            s.height = Math.max(0.4f, Math.min(3, (float) o.optDouble("height", 1)));
            s.opacity = o.has("opacity") ? Integer.valueOf(o.optInt("opacity")) : null;
            return s;
        }
    }

    final List<OverlayLayout> layouts = new ArrayList<>();
    private int active;

    // Touchpad and lower half
    int pointerSpeed = 100, scrollSpeed = 100;
    boolean naturalScroll = true, middleClickOnThreeFingers;
    int dockContent;
    float dockHeightLandscape, dockHeightPortrait, dockKeyboardShare;
    private JSONObject windows = new JSONObject();

    private final SharedPreferences prefs;

    OverlayStore(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        try {
            JSONArray list = new JSONArray(prefs.getString(LAYOUTS, "[]"));
            for (int i = 0; i < list.length(); i++) {
                try {
                    layouts.add(OverlayLayout.fromJson(list.getJSONObject(i)));
                } catch (JSONException e) {
                    LimeLog.warning("Skipping a damaged layout: " + e);
                }
            }
            windows = new JSONObject(prefs.getString(WINDOWS, "{}"));
        } catch (JSONException e) {
            LimeLog.warning("Damaged screen controls: " + e);
        }
        active = Math.max(0, Math.min(layouts.size() - 1, prefs.getInt(ACTIVE, 0)));
        pointerSpeed = windows.optInt("pointerSpeed", 100);
        scrollSpeed = windows.optInt("scrollSpeed", 100);
        naturalScroll = windows.optBoolean("naturalScroll", true);
        middleClickOnThreeFingers = windows.optBoolean("middleClick", false);
        dockContent = windows.optInt("dockContent", 0);
        dockHeightLandscape = (float) windows.optDouble("dockHeightLandscape", 0);
        dockHeightPortrait = (float) windows.optDouble("dockHeightPortrait", 0);
        dockKeyboardShare = (float) windows.optDouble("dockKeyboardShare", 0);
    }

    boolean isEmpty() {
        return layouts.isEmpty();
    }

    OverlayLayout active() {
        return layouts.get(active);
    }

    int activeIndex() {
        return active;
    }

    void activate(int index) {
        active = Math.max(0, Math.min(layouts.size() - 1, index));
        prefs.edit().putInt(ACTIVE, active).apply();
    }

    /** Adds the layout, with a number behind its name when the name is taken, and switches to it. */
    void add(OverlayLayout layout) {
        String base = layout.name;
        for (int i = 2; indexOf(layout.name) >= 0; i++) {
            layout.name = base + " " + i;
        }
        layouts.add(layout);
        save();
        activate(layouts.size() - 1);
    }

    int indexOf(String name) {
        for (int i = 0; i < layouts.size(); i++) {
            if (layouts.get(i).name.equals(name)) return i;
        }
        return -1;
    }

    /** The last layout stays, there is always one to show. */
    void remove(int index) {
        if (layouts.size() < 2) return;
        layouts.remove(index);
        save();
        activate(index < active || active >= layouts.size() ? active - 1 : active);
    }

    void save() {
        try {
            JSONArray list = new JSONArray();
            for (OverlayLayout layout : layouts) {
                list.put(layout.toJson());
            }
            prefs.edit().putString(LAYOUTS, list.toString()).apply();
        } catch (JSONException e) {
            LimeLog.warning("Could not save the layouts: " + e);
        }
    }

    WindowState window(String key) {
        return WindowState.fromJson(windows.optJSONObject(key));
    }

    void saveWindow(String key, WindowState state) {
        try {
            windows.put(key, state.toJson());
        } catch (JSONException e) {
            LimeLog.warning("Could not save the window: " + e);
        }
        saveWindows();
    }

    void saveWindows() {
        try {
            windows.put("pointerSpeed", pointerSpeed).put("scrollSpeed", scrollSpeed).put("naturalScroll", naturalScroll)
                    .put("middleClick", middleClickOnThreeFingers).put("dockContent", dockContent)
                    .put("dockHeightLandscape", dockHeightLandscape).put("dockHeightPortrait", dockHeightPortrait)
                    .put("dockKeyboardShare", dockKeyboardShare);
            prefs.edit().putString(WINDOWS, windows.toString()).apply();
        } catch (JSONException e) {
            LimeLog.warning("Could not save the windows: " + e);
        }
    }
}
